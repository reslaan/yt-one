package com.reslan.ytone.voice;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** The two networks as they are published, and how they become the files that Splitter reads. */
public final class Package {
    public static final String ADDRESS = "https://github.com/k2-fsa/sherpa-onnx/releases/download/source-separation-models/sherpa-onnx-spleeter-2stems-fp16.tar.bz2";
    public static final int SIZE = 35271738, OPEN = 19681017 + 19681024;
    private static final String SUM = "d54561979bd2e08a51e7dbd99ac36bb47564e089eefd403636dbca93e811bba2";
    private static final String[][] FILES = {
        {"/vocals.fp16.onnx", "voices.onnx", "24cef84aedcd1fe87c0b743ef3370ad34dc1fabf6c9014d6128a75a538c7b668"},
        {"/accompaniment.fp16.onnx", "rest.onnx", "d14cea55793cc531a5875f5f4da08207d1c5ab9292e8e0099a104eecb014fcc0"},
    };
    /** Where both files say that sound comes 512 windows at a time: at the way in, the way out and between. It is a T there instead, any number. */
    private static final int[] LENGTHS = {19670767, 19670814, 19671192, 19680713, 19680771, 19680836};
    private static final byte[] FIXED = {8, (byte) 0x80, 4}, ANY = {0x12, 1, 'T'};

    private Package() {}

    public interface Progress {
        /** @return false to stop */
        boolean at(int percent);
    }

    public static boolean isWhole(File packed) throws IOException {
        if (packed.length() != SIZE) return false;
        MessageDigest sum = sum();
        byte[] b = new byte[65536];
        try (InputStream in = new FileInputStream(packed)) {
            for (int n; (n = in.read(b)) > 0; ) sum.update(b, 0, n);
        }
        return SUM.equals(hex(sum));
    }

    /** Both files, or neither: they get their names once both are right. */
    public static void open(File packed, File folder, Progress p) throws IOException {
        int found = 0;
        long done = 0;
        byte[] b = new byte[65536];
        try (InputStream in = new Bunzip(new FileInputStream(packed))) {
            while (fill(in, b, 512) && b[0] != 0) {
                String name = text(b, 0, 100);
                long size = Long.parseLong(text(b, 124, 12).trim(), 8), left = size;
                String[] file = null;
                for (String[] f : FILES) if (name.endsWith(f[0])) file = f;
                RandomAccessFile out = file == null ? null : new RandomAccessFile(part(folder, file), "rw");
                try {
                    if (out != null) out.setLength(0);
                    MessageDigest sum = sum();
                    while (left > 0) {
                        int n = (int) Math.min(left, b.length);
                        if (!fill(in, b, n)) throw new IOException("cut short");
                        if (out != null) {
                            out.write(b, 0, n);
                            sum.update(b, 0, n);
                            done += n;
                            if (!p.at((int) (done * 100 / OPEN))) throw new IOException("stopped");
                        }
                        left -= n;
                    }
                    if (file != null) {
                        if (!file[2].equals(hex(sum))) throw new IOException("not the file it should be: " + name);
                        for (int place : LENGTHS) {
                            byte[] was = new byte[3];
                            out.seek(place);
                            out.readFully(was);
                            if (!java.util.Arrays.equals(was, FIXED)) throw new IOException("other file");
                            out.seek(place);
                            out.write(ANY);
                        }
                        out.getFD().sync();
                        found++;
                    }
                } finally {
                    if (out != null) out.close();
                }
                int pad = (int) (-size & 511);
                if (!fill(in, b, pad)) throw new IOException("cut short");
            }
        }
        if (found != FILES.length) throw new IOException("files missing");
        for (String[] f : FILES) if (!part(folder, f).renameTo(new File(folder, f[1]))) throw new IOException("can't keep " + f[1]);
    }

    private static File part(File folder, String[] f) {
        return new File(folder, f[1] + ".part");
    }

    private static boolean fill(InputStream in, byte[] b, int size) throws IOException {
        for (int at = 0, n; at < size; at += n) if ((n = in.read(b, at, size - at)) < 0) return false;
        return true;
    }

    private static String text(byte[] b, int from, int most) {
        int n = 0;
        while (n < most && b[from + n] != 0) n++;
        return new String(b, from, n, java.nio.charset.StandardCharsets.US_ASCII);
    }

    static MessageDigest sum() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(MessageDigest d) {
        StringBuilder s = new StringBuilder();
        for (byte x : d.digest()) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }
}
