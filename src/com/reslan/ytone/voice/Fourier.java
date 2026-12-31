package com.reslan.ytone.voice;

/** The Fourier transform of a fixed length made of small factors, without allocating while it works (Stockham's order). */
final class Fourier {
    private final int n;
    private final int[] factors;
    private final float[] cos, sin;
    private float[] workRe, workIm;

    Fourier(int n) {
        this.n = n;
        int[] all = new int[32];
        int count = 0, rest = n;
        for (int f : new int[] {4, 2, 3, 5, 7}) while (rest % f == 0) {
            all[count++] = f;
            rest /= f;
        }
        if (rest != 1) throw new IllegalArgumentException("length " + n);
        factors = java.util.Arrays.copyOf(all, count);
        cos = new float[n];
        sin = new float[n];
        for (int i = 0; i < n; i++) {
            cos[i] = (float) Math.cos(2 * Math.PI * i / n);
            sin[i] = (float) -Math.sin(2 * Math.PI * i / n);
        }
        workRe = new float[n];
        workIm = new float[n];
    }

    /** In place. The way back is this with re and im changing places, and a division by the length. */
    void run(float[] re, float[] im) {
        float[] ar = re, ai = im, br = workRe, bi = workIm;
        int done = 1;
        for (int f : factors) {
            int m = n / (done * f);
            if (f == 4) four(ar, ai, br, bi, done, m);
            else any(ar, ai, br, bi, done, m, f);
            float[] t = ar; ar = br; br = t;
            t = ai; ai = bi; bi = t;
            done *= f;
        }
        if (ar != re) {
            System.arraycopy(ar, 0, re, 0, n);
            System.arraycopy(ai, 0, im, 0, n);
        }
    }

    // "s" pieces are done already; each of "m" groups takes its turn with its own twiddle
    private void four(float[] ar, float[] ai, float[] br, float[] bi, int s, int m) {
        int quarter = n / 4;
        for (int p = 0; p < m; p++) {
            float c1 = cos[p * s], s1 = sin[p * s], c2 = cos[2 * p * s], s2 = sin[2 * p * s], c3 = cos[3 * p * s], s3 = sin[3 * p * s];
            int in = s * p, out = 4 * s * p;
            for (int q = 0; q < s; q++) {
                int i = in + q, o = out + q;
                float r0 = ar[i], i0 = ai[i], r1 = ar[i + quarter], i1 = ai[i + quarter];
                float r2 = ar[i + 2 * quarter], i2 = ai[i + 2 * quarter], r3 = ar[i + 3 * quarter], i3 = ai[i + 3 * quarter];
                float ar0 = r0 + r2, ai0 = i0 + i2, ar1 = r0 - r2, ai1 = i0 - i2, ar2 = r1 + r3, ai2 = i1 + i3, ar3 = r1 - r3, ai3 = i1 - i3;
                br[o] = ar0 + ar2;
                bi[o] = ai0 + ai2;
                float x = ar1 + ai3, y = ai1 - ar3;
                br[o + s] = x * c1 - y * s1;
                bi[o + s] = x * s1 + y * c1;
                x = ar0 - ar2;
                y = ai0 - ai2;
                br[o + 2 * s] = x * c2 - y * s2;
                bi[o + 2 * s] = x * s2 + y * c2;
                x = ar1 - ai3;
                y = ai1 + ar3;
                br[o + 3 * s] = x * c3 - y * s3;
                bi[o + 3 * s] = x * s3 + y * c3;
            }
        }
    }

    private void any(float[] ar, float[] ai, float[] br, float[] bi, int s, int m, int f) {
        int part = n / f;
        for (int p = 0; p < m; p++) for (int k = 0; k < f; k++) {
            float tc = cos[p * k * s], ts = sin[p * k * s];
            int in = s * p, o = f * s * p + k * s;
            for (int q = 0; q < s; q++) {
                br[o + q] = ar[in + q];
                bi[o + q] = ai[in + q];
            }
            for (int j = 1; j < f; j++) {
                int w = j * k % f * part, i = in + j * part;
                float c = cos[w], d = sin[w];
                for (int q = 0; q < s; q++) {
                    float x = ar[i + q], y = ai[i + q];
                    br[o + q] += x * c - y * d;
                    bi[o + q] += x * d + y * c;
                }
            }
            for (int q = o; q < o + s; q++) {
                float x = br[q], y = bi[q];
                br[q] = x * tc - y * ts;
                bi[q] = x * ts + y * tc;
            }
        }
    }
}
