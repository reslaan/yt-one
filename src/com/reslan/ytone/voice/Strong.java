package com.reslan.ytone.voice;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;

/** The network that hears better and takes longer: UVR-MDX-NET 1 (9703), as it is published. */
public final class Strong {
    public static final String ADDRESS = "https://github.com/k2-fsa/sherpa-onnx/releases/download/source-separation-models/UVR_MDXNET_1_9703.onnx";
    public static final int SIZE = 29704740;
    private static final String SUM = "1edd6f6891afd845cdc5b325d008075007ccffa6965861ae88411396d60fcc03";
    /** Where it says that sound comes and goes 256 windows at a time; it works with any number that 32 goes into. */
    private static final int[] LENGTHS = {29704383, 29704429};
    private static final byte[] FIXED = {8, (byte) 0x80, 2}, ANY = {0x12, 1, 'T'};

    private Strong() {}

    /** Checks what was fetched and makes it the file that Splitter reads. */
    public static void open(File fetched, File to) throws IOException {
        MessageDigest sum = Package.sum();
        byte[] b = new byte[65536];
        try (InputStream in = new FileInputStream(fetched)) {
            for (int n; (n = in.read(b)) > 0; ) sum.update(b, 0, n);
        }
        if (!SUM.equals(Package.hex(sum))) throw new IOException("not the file it should be");
        try (RandomAccessFile f = new RandomAccessFile(fetched, "rw")) {
            for (int place : LENGTHS) {
                byte[] was = new byte[3];
                f.seek(place);
                f.readFully(was);
                if (!java.util.Arrays.equals(was, FIXED)) throw new IOException("other file");
                f.seek(place);
                f.write(ANY);
            }
            f.getFD().sync();
        }
        if (!fetched.renameTo(to)) throw new IOException("can't keep it");
    }
}
