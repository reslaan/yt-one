package com.reslan.ytone.filter;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Read-only multimap from a 64-bit key to text lines: sorted keys plus one block of bytes, decoded on demand. */
final class HashIndex {
    static final String[] NONE = new String[0];

    private final long[] keys;
    private final int[] offsets;
    private final byte[] text;

    private HashIndex(long[] keys, int[] offsets, byte[] text) {
        this.keys = keys;
        this.offsets = offsets;
        this.text = text;
    }

    String[] get(long key) {
        int i = find(key);
        return i < 0 ? NONE : at(i);
    }

    int find(long key) {
        return Arrays.binarySearch(keys, key);
    }

    String[] at(int i) {
        return new String(text, offsets[i], offsets[i + 1] - offsets[i], StandardCharsets.UTF_8).split("\n");
    }

    int size() {
        return keys.length;
    }

    static HashIndex read(DataInputStream in) throws IOException {
        long[] keys = readLongs(in);
        byte[] raw = new byte[(keys.length + 1) * 4];
        in.readFully(raw);
        int[] offsets = new int[keys.length + 1];
        ByteBuffer.wrap(raw).asIntBuffer().get(offsets);
        byte[] text = new byte[offsets[keys.length]];
        in.readFully(text);
        return new HashIndex(keys, offsets, text);
    }

    static long[] readLongs(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 4000000) throw new IOException("bad index size " + n);
        byte[] raw = new byte[n * 8];
        in.readFully(raw);
        long[] out = new long[n];
        ByteBuffer.wrap(raw).asLongBuffer().get(out);
        return out;
    }

    static void writeLongs(DataOutputStream out, long[] values) throws IOException {
        out.writeInt(values.length);
        for (long v : values) out.writeLong(v);
    }

    /** Collects lines by key and writes the index. */
    static final class Builder {
        private final TreeMap<Long, List<String>> lines = new TreeMap<Long, List<String>>();

        void add(long key, String line) {
            List<String> l = lines.get(key);
            if (l == null) lines.put(key, l = new ArrayList<String>(1));
            if (!l.contains(line)) l.add(line);
        }

        void write(DataOutputStream out) throws IOException {
            long[] keys = new long[lines.size()];
            byte[][] blocks = new byte[keys.length][];
            int i = 0;
            for (Map.Entry<Long, List<String>> e : lines.entrySet()) {
                StringBuilder b = new StringBuilder();
                for (String s : e.getValue()) {
                    if (b.length() > 0) b.append('\n');
                    b.append(s);
                }
                keys[i] = e.getKey();
                blocks[i++] = b.toString().getBytes(StandardCharsets.UTF_8);
            }
            writeLongs(out, keys);
            int offset = 0;
            out.writeInt(0);
            for (byte[] b : blocks) out.writeInt(offset += b.length);
            for (byte[] b : blocks) out.write(b);
        }
    }
}
