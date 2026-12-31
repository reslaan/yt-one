package com.reslan.ytone.voice;

import ai.onnxruntime.OrtException;

/**
 * The sound of one video, which comes in pieces. The networks hear the last seconds before a piece again, and a moment
 * of what comes after it, to know what goes on.
 */
public final class Stretch {
    private static final int BEFORE = 3 * Splitter.RATE, MOST = Splitter.MOST - BEFORE, SMOOTH = Splitter.RATE / 5, STEP = 480, STRONG_BEFORE = Splitter.RATE / 2;
    private final float[] left = new float[Splitter.MOST], right = new float[Splitter.MOST], outLeft = new float[Splitter.MOST], outRight = new float[Splitter.MOST];
    /** What was guessed for the moment after the last piece, when there was one. */
    private final float[] tailLeft = new float[SMOOTH], tailRight = new float[SMOOTH];
    private float[] hearLeft = {}, hearRight = {};
    private int kept, tail;
    private float lastLeft, lastRight;

    /** Another place in the video, or another video. */
    public void forget() {
        kept = tail = 0;
    }

    /**
     * @param sound 16 bits, left and right in turns, the small byte first; what comes before "after" is overwritten with the voices
     * @param after how many samples at the end belong to the next piece, and will come again with it
     * @param well with the strong network, when there is one
     */
    public void voices(Splitter s, byte[] sound, int after, boolean well) throws OrtException {
        int all = sound.length / 4, end = all - after;
        for (int from = 0; from < end; ) {
            // two halves rather than a full piece and a scrap
            int rest = end - from, most = MOST - Math.max(after, SMOOTH), take = rest <= most ? rest : rest < 2 * most ? rest / 2 : most;
            piece(s, sound, from, take, well && s.isStrong(), Math.min(Math.max(after, SMOOTH), all - from - take));
            from += take;
        }
    }

    private void piece(Splitter s, byte[] sound, int from, int count, boolean well, int ahead) throws OrtException {
        for (int i = 0, b = 4 * from; i < count + ahead; i++, b += 4) {
            left[kept + i] = (short) (sound[b] & 255 | sound[b + 1] << 8) / 32768f;
            right[kept + i] = (short) (sound[b + 2] & 255 | sound[b + 3] << 8) / 32768f;
        }
        int before = Math.min(1, kept), next = Math.min(ahead, SMOOTH);
        // the strong one gains little from hearing much again, and pays for every moment of it
        int skip = well ? Math.max(0, kept - STRONG_BEFORE) : 0;
        if (skip > 0) {
            if (hearLeft.length == 0) {
                hearLeft = new float[Splitter.MOST];
                hearRight = new float[Splitter.MOST];
            }
            System.arraycopy(left, skip, hearLeft, 0, kept + count + ahead - skip);
            System.arraycopy(right, skip, hearRight, 0, kept + count + ahead - skip);
        }
        s.split(skip > 0 ? hearLeft : left, skip > 0 ? hearRight : right, kept + count + ahead - skip, kept - before - skip, kept + count + next - skip, outLeft, outRight, well);
        // the same moment was guessed twice, first without knowing what follows: one goes over into the other
        float stepLeft = tail == 0 && before == 1 ? lastLeft - outLeft[0] : 0, stepRight = tail == 0 && before == 1 ? lastRight - outRight[0] : 0;
        for (int i = 0, b = 4 * from, o = before; i < count; i++, o++, b += 4) {
            float l = outLeft[o], r = outRight[o];
            if (i < tail) {
                float old = 1 - (i + 1f) / (tail + 1);
                l += (tailLeft[i] - l) * old;
                r += (tailRight[i] - r) * old;
            } else if (i < STEP) {
                l += stepLeft * (1 - (float) i / STEP);
                r += stepRight * (1 - (float) i / STEP);
            }
            put(sound, b, lastLeft = l);
            put(sound, b + 2, lastRight = r);
        }
        tail = next;
        System.arraycopy(outLeft, before + count, tailLeft, 0, next);
        System.arraycopy(outRight, before + count, tailRight, 0, next);
        int heard = kept + count, keep = Math.min(heard, BEFORE);
        System.arraycopy(left, heard - keep, left, 0, keep);
        System.arraycopy(right, heard - keep, right, 0, keep);
        kept = keep;
    }

    private static void put(byte[] sound, int at, float x) {
        int v = Math.max(-32768, Math.min(32767, Math.round(x * 32768)));
        sound[at] = (byte) v;
        sound[at + 1] = (byte) (v >> 8);
    }
}
