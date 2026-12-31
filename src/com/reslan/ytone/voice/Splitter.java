package com.reslan.ytone.voice;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * Leaves people's voices in a stretch of sound and takes the music out, with Deezer's Spleeter: one network guesses how
 * loud the voices are at every moment and pitch, another how loud the rest is, and each sound keeps the voices' share.
 * Spleeter learned from sound at 44100 a second in windows of 4096. YouTube's is at 48000, so the windows are longer
 * here by as much, and every pitch falls in the place the networks know.
 */
public final class Splitter implements AutoCloseable {
    public static final int RATE = 48000;
    /** The networks halve time six times over. */
    private static final int STEP = 64, STRONG_STEP = 32, STRONG_PITCHES = 2048;
    public static final int MOST = 480 * 1120;
    private static final int N = 4480, HOP = N / 4, PITCHES = 1024, HALF = N / 2;
    private static final float SCALE = 4096f / N, TINY = 1e-10f;

    private final OrtEnvironment env;
    private final OrtSession voices, rest;
    /** The one that takes twenty times as long and hears better; null while nobody asked for it. */
    private OrtSession strong;
    private final int threads;
    private final ExecutorService hands;
    private final Fourier[] fourier;
    private final float[][] workRe, workIm;
    private final float[] window = new float[N], square = new float[N];
    private float[] specLeftRe = {}, specLeftIm = {}, specRightRe = {}, specRightIm = {}, loud = {}, guessed = {}, others = {};
    private FloatBuffer input;

    public Splitter(ByteBuffer voicesModel, ByteBuffer restModel, int threads) throws OrtException {
        this.threads = threads;
        env = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions o = options()) {
            voices = env.createSession(voicesModel, o);
            rest = env.createSession(restModel, o);
        }
        for (int i = 0; i < N; i++) {
            window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));
            square[i] = window[i] * window[i];
        }
        fourier = new Fourier[threads];
        workRe = new float[threads][N];
        workIm = new float[threads][N];
        for (int i = 0; i < threads; i++) fourier[i] = new Fourier(N);
        hands = Executors.newFixedThreadPool(threads, new ThreadFactory() {
            @Override public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "voices-hand");
                t.setDaemon(true);
                return t;
            }
        });
    }

    private OrtSession.SessionOptions options() throws OrtException {
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(threads);
        // waiting threads sleep; the phone has a video to show meanwhile
        o.addConfigEntry("session.intra_op.allow_spinning", "0");
        // stretches differ in length, and memory kept for the longest would stay
        o.setMemoryPatternOptimization(false);
        o.setCPUArenaAllocator(false);
        return o;
    }

    /** With null it goes back to the quick one alone. */
    public void strengthen(ByteBuffer model) throws OrtException {
        if (strong != null) strong.close();
        strong = null;
        if (model == null) return;
        try (OrtSession.SessionOptions o = options()) {
            strong = env.createSession(model, o);
        }
    }

    public boolean isStrong() {
        return strong != null;
    }

    private interface Part {
        void run(int hand, int from, int to);
    }

    /** Shares a row of work among the threads, and waits for all of them. */
    private void share(int from, int to, final Part part) {
        List<Future<?>> all = new ArrayList<Future<?>>();
        for (int i = 0; i < threads; i++) {
            final int hand = i, a = from + (to - from) * i / threads, b = from + (to - from) * (i + 1) / threads;
            all.add(hands.submit(new Runnable() {
                @Override public void run() {
                    part.run(hand, a, b);
                }
            }));
        }
        try {
            for (Future<?> f : all) f.get();
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * @param length at most MOST samples to listen to
     * @param from what is before this place, and from "to" on, is only listened to
     * @param outLeft the voices, from its beginning on
     * @param well with the strong one, which works out the sound itself rather than a share of it
     */
    public void split(final float[] left, final float[] right, final int length, final int from, final int to, float[] outLeft, float[] outRight, final boolean well) throws OrtException {
        final int padded = (length + HOP - 1) / HOP * HOP, frames = padded / HOP + 1, step = well ? STRONG_STEP : STEP, all = (frames + step - 1) / step * step, ahead = all - frames;
        final int bins = HALF + 1, size = frames * bins, cells = all * PITCHES;
        if (specLeftRe.length < size) {
            specLeftRe = new float[size];
            specLeftIm = new float[size];
            specRightRe = new float[size];
            specRightIm = new float[size];
        }
        // the strong one wants both halves of every number, for both sides, one pitch after another
        final int needs = well ? 4 * STRONG_PITCHES * all : 2 * cells, lane = STRONG_PITCHES * all;
        if (loud.length < needs) {
            loud = new float[needs];
            guessed = new float[needs];
            input = ByteBuffer.allocateDirect(4 * needs).order(ByteOrder.nativeOrder()).asFloatBuffer();
        }
        if (!well && others.length < needs) others = new float[needs];
        if (well) Arrays.fill(loud, 0, needs, 0);
        else {
            Arrays.fill(loud, 0, ahead * PITCHES, 0);
            Arrays.fill(loud, cells, cells + ahead * PITCHES, 0);
        }
        share(0, frames, new Part() {
            @Override public void run(int hand, int first, int end) {
                float[] re = workRe[hand], im = workIm[hand];
                for (int t = first; t < end; t++) {
                    int start = t * HOP - HALF;
                    if (start >= 0 && start + N <= length) {
                        for (int i = 0; i < N; i++) {
                            re[i] = left[start + i] * window[i];
                            im[i] = right[start + i] * window[i];
                        }
                    } else for (int i = 0; i < N; i++) {
                        re[i] = at(left, start + i, length, padded) * window[i];
                        im[i] = at(right, start + i, length, padded) * window[i];
                    }
                    fourier[hand].run(re, im);
                    // two real sounds went through as one: the even part is the left's, the odd part the right's
                    for (int k = 0, o = t * bins; k < bins; k++, o++) {
                        int m = k == 0 ? 0 : N - k;
                        specLeftRe[o] = (re[k] + re[m]) * 0.5f;
                        specLeftIm[o] = (im[k] - im[m]) * 0.5f;
                        specRightRe[o] = (im[k] + im[m]) * 0.5f;
                        specRightIm[o] = (re[m] - re[k]) * 0.5f;
                    }
                    if (well) {
                        // the lowest three are nothing but rumble to it
                        for (int k = 3, o = t * bins + 3, c = 3 * all + ahead + t; k < STRONG_PITCHES; k++, o++, c += all) {
                            loud[c] = SCALE * specLeftRe[o];
                            loud[lane + c] = SCALE * specLeftIm[o];
                            loud[2 * lane + c] = SCALE * specRightRe[o];
                            loud[3 * lane + c] = SCALE * specRightIm[o];
                        }
                    } else for (int k = 0, o = t * bins, c = (ahead + t) * PITCHES; k < PITCHES; k++, o++, c++) {
                        loud[c] = SCALE * (float) Math.sqrt(specLeftRe[o] * specLeftRe[o] + specLeftIm[o] * specLeftIm[o]);
                        loud[cells + c] = SCALE * (float) Math.sqrt(specRightRe[o] * specRightRe[o] + specRightIm[o] * specRightIm[o]);
                    }
                }
            }
        });
        input.clear();
        input.put(loud, 0, needs).flip();
        if (well) try (OnnxTensor x = OnnxTensor.createTensor(env, input, new long[] {1, 4, STRONG_PITCHES, all})) {
            guess(strong, "input", x, guessed, needs);
        } else try (OnnxTensor x = OnnxTensor.createTensor(env, input, new long[] {2, 1, all, PITCHES})) {
            guess(voices, "x", x, guessed, needs);
            guess(rest, "x", x, others, needs);
        }
        // only the frames that reach into what is wanted go back to sound
        int firstFrame = Math.max(0, (from - HALF) / HOP), lastFrame = Math.min(frames, (to + HALF) / HOP + 1);
        final float[][] sums = new float[threads][];
        final int[] begins = new int[threads];
        share(firstFrame, lastFrame, new Part() {
            @Override public void run(int hand, int first, int end) {
                float[] re = workRe[hand], im = workIm[hand];
                int begin = begins[hand] = first * HOP - HALF, reach = end > first ? (end - first - 1) * HOP + N : 0;
                float[] sum = sums[hand] = new float[2 * reach];
                for (int t = first; t < end; t++) {
                    if (well) for (int k = 0, o = t * bins, c = ahead + t; k < bins; k++, o++, c += all) {
                        boolean told = k < STRONG_PITCHES;
                        specLeftRe[o] = told ? guessed[c] / SCALE : 0;
                        specLeftIm[o] = told ? guessed[lane + c] / SCALE : 0;
                        specRightRe[o] = told ? guessed[2 * lane + c] / SCALE : 0;
                        specRightIm[o] = told ? guessed[3 * lane + c] / SCALE : 0;
                    } else {
                        keep((ahead + t) * PITCHES, specLeftRe, specLeftIm, t * bins, bins);
                        keep(cells + (ahead + t) * PITCHES, specRightRe, specRightIm, t * bins, bins);
                    }
                    for (int k = 0, o = t * bins; k < bins; k++, o++) {
                        float lr = specLeftRe[o], li = specLeftIm[o], rr = specRightRe[o], ri = specRightIm[o];
                        re[k] = lr - ri;
                        im[k] = li + rr;
                        if (k > 0 && k < HALF) {
                            re[N - k] = lr + ri;
                            im[N - k] = rr - li;
                        }
                    }
                    fourier[hand].run(im, re);
                    for (int i = 0, s = t * HOP - HALF - begin; i < N; i++, s++) {
                        sum[s] += re[i] * window[i];
                        sum[reach + s] += im[i] * window[i];
                    }
                }
            }
        });
        Arrays.fill(outLeft, 0, to - from, 0);
        Arrays.fill(outRight, 0, to - from, 0);
        for (int h = 0; h < threads; h++) {
            int reach = sums[h].length / 2;
            for (int i = Math.max(0, from - begins[h]), end = Math.min(reach, to - begins[h]), o = begins[h] + i - from; i < end; i++, o++) {
                outLeft[o] += sums[h][i];
                outRight[o] += sums[h][reach + i];
            }
        }
        for (int i = from; i < to; i++) {
            float weight = 0;
            for (int t = Math.max(0, (i - HALF) / HOP), end = Math.min(frames - 1, (i + HALF) / HOP); t <= end; t++) {
                int w = i - t * HOP + HALF;
                if (w >= 0 && w < N) weight += square[w];
            }
            weight = weight > 1e-6f ? 1 / (N * weight) : 0;
            outLeft[i - from] *= weight;
            outRight[i - from] *= weight;
        }
    }

    private static float at(float[] x, int i, int length, int padded) {
        if (i < 0) i = -i;
        if (i >= padded) i = 2 * padded - 2 - i;
        return i >= 0 && i < length ? x[i] : 0;
    }

    private static void guess(OrtSession s, String way, OnnxTensor x, float[] to, int count) throws OrtException {
        try (OrtSession.Result r = s.run(Collections.singletonMap(way, x))) {
            // straight from the engine's memory
            ((OnnxTensor) r.get(0)).getByteBuffer().order(ByteOrder.nativeOrder()).asFloatBuffer().get(to, 0, count);
        }
    }

    private void keep(int cell, float[] re, float[] im, int o, int bins) {
        float top = 0;
        for (int k = 0; k < bins; k++) {
            float m;
            if (k < PITCHES) {
                // to the power of one and a half, which came out closest to the voices alone
                float x = guessed[cell + k], y = others[cell + k];
                x *= (float) Math.sqrt(x);
                m = (x + TINY / 2) / (x + y * (float) Math.sqrt(y) + TINY);
                if (k >= 900) top += m / (PITCHES - 900);
            } else m = top; // the networks don't hear above 11 kHz; what is there goes with the pitches just below
            re[o + k] *= m;
            im[o + k] *= m;
        }
    }

    @Override public void close() throws OrtException {
        hands.shutdown();
        strengthen(null);
        voices.close();
        rest.close();
    }
}
