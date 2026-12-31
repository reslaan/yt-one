package com.reslan.ytone.voice;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * What the networks run on: ONNX Runtime for 64-bit ARM. It is published in one zip with those for other processors, so
 * only the stretch with these two files is fetched. Nothing is run that isn't, byte for byte, what the app was tested with.
 */
public final class Engine {
    public static final String ADDRESS = "https://github.com/csukuangfj/onnxruntime-libs/releases/download/v1.23.2/onnxruntime-android-1.23.2.zip";
    public static final int FROM = 247405, SIZE = 7003847, OPEN = 19347616 + 100648;
    public static final String[] NAMES = {"libonnxruntime.so", "libonnxruntime4j_jni.so"};
    private static final int[] AT = {0, 6974698}, PACKED = {6974611, 29149};
    private static final String[] SUMS = {"e40f09d07dc53726b8bfbf48a7907673b8f86718a057655a62790a39874a7302",
        "2cc3f16ab527959a81b572adebcfb71a25ea4b8547c9b92d705b423e9c822d39"};

    private Engine() {}

    /** Both files, or neither. */
    public static void open(File packed, File folder) throws IOException {
        File[] parts = new File[NAMES.length];
        byte[] b = new byte[65536];
        for (int i = 0; i < NAMES.length; i++) {
            parts[i] = new File(folder, NAMES[i] + ".part");
            // one left from before can't be written to
            if (parts[i].exists() && !parts[i].delete()) throw new IOException("in the way: " + NAMES[i]);
            MessageDigest sum = Package.sum();
            try (RandomAccessFile in = new RandomAccessFile(packed, "r"); FileOutputStream out = new FileOutputStream(parts[i])) {
                in.seek(AT[i]);
                InputStream open = new InflaterInputStream(new Stretch(in, PACKED[i]), new Inflater(true), 65536);
                for (int n; (n = open.read(b)) > 0; ) {
                    out.write(b, 0, n);
                    sum.update(b, 0, n);
                }
                out.getFD().sync();
            }
            if (!SUMS[i].equals(Package.hex(sum))) throw new IOException("not the file it should be: " + NAMES[i]);
            // Android is about to run only what nobody can change any more
            if (!parts[i].setReadOnly()) throw new IOException("can't protect " + NAMES[i]);
        }
        for (int i = 0; i < NAMES.length; i++) if (!parts[i].renameTo(new File(folder, NAMES[i]))) throw new IOException("can't keep " + NAMES[i]);
    }

    /** So many bytes of a file, and one more for the Inflater, which asks for it at the end. */
    private static final class Stretch extends InputStream {
        private final RandomAccessFile in;
        private int left;

        Stretch(RandomAccessFile in, int size) {
            this.in = in;
            left = size;
        }

        @Override public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }

        @Override public int read(byte[] b, int from, int most) throws IOException {
            if (left < 0) return -1;
            if (left == 0) {
                left = -1;
                b[from] = 0;
                return 1;
            }
            int n = in.read(b, from, Math.min(left, most));
            if (n > 0) left -= n;
            return n;
        }
    }
}
