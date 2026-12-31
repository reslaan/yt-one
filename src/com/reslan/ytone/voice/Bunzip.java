package com.reslan.ytone.voice;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/** Opens what was packed with bzip2, which Android has nothing for. Whoever uses it checks what comes out. */
public final class Bunzip extends InputStream {
    private static final int GROUP = 50, LONGEST = 20;
    private final InputStream in;
    private final byte[] buffer = new byte[65536];
    private int have, at, bits, count;
    private int[] block;
    private int left, next, repeat, same, last = -1;
    private boolean over;

    public Bunzip(InputStream in) throws IOException {
        this.in = in;
        if (bits(8) != 'B' || bits(8) != 'Z' || bits(8) != 'h') throw new IOException("not bzip2");
        int size = bits(8) - '0';
        if (size < 1 || size > 9) throw new IOException("not bzip2");
        block = new int[size * 100000];
    }

    private int bits(int n) throws IOException {
        while (count < n) {
            if (at == have) {
                have = in.read(buffer);
                at = 0;
                if (have <= 0) {
                    have = 0;
                    throw new EOFException("cut short");
                }
            }
            bits = bits << 8 | buffer[at++] & 255;
            count += 8;
        }
        count -= n;
        return bits >>> count & (1 << n) - 1;
    }

    @Override public int read() throws IOException {
        byte[] one = new byte[1];
        return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
    }

    @Override public int read(byte[] to, int from, int length) throws IOException {
        int done = 0;
        while (done < length) {
            if (repeat > 0) {
                int n = Math.min(repeat, length - done);
                java.util.Arrays.fill(to, from + done, from + done + n, (byte) last);
                repeat -= n;
                done += n;
                continue;
            }
            if (left == 0) {
                if (over || !open()) break;
                continue;
            }
            next = block[next];
            int b = next & 255;
            next >>>= 8;
            left--;
            // four in a row are followed by how many more there are
            if (same == 4) {
                repeat = b;
                same = 0;
                continue;
            }
            same = b == last ? same + 1 : 1;
            last = b;
            to[from + done++] = (byte) b;
        }
        return done > 0 || length == 0 ? done : -1;
    }

    /** The next block. @return false when there is none */
    private boolean open() throws IOException {
        int a = bits(24), b = bits(24);
        bits(16);
        bits(16);
        if (a == 0x177245 && b == 0x385090) {
            over = true;
            return false;
        }
        if (a != 0x314159 || b != 0x265359 || bits(1) != 0) throw new IOException("damaged");
        int origin = bits(24), used = bits(16), kinds = 0;
        int[] order = new int[256];
        for (int i = 0; i < 16; i++) if ((used >> 15 - i & 1) != 0) {
            int some = bits(16);
            for (int j = 0; j < 16; j++) if ((some >> 15 - j & 1) != 0) order[kinds++] = i * 16 + j;
        }
        int tables = bits(3), groups = bits(15), end = kinds + 1;
        if (kinds == 0 || tables < 2 || tables > 6 || groups == 0) throw new IOException("damaged");
        int[] front = {0, 1, 2, 3, 4, 5};
        byte[] choice = new byte[groups];
        for (int i = 0; i < groups; i++) {
            int j = 0;
            while (bits(1) != 0) if (++j >= tables) throw new IOException("damaged");
            int t = front[j];
            for (; j > 0; j--) front[j] = front[j - 1];
            choice[i] = (byte) (front[0] = t);
        }
        int[][] limit = new int[tables][LONGEST + 2], base = new int[tables][LONGEST + 2], sorted = new int[tables][end + 1];
        int[] shortest = new int[tables];
        for (int t = 0; t < tables; t++) table(end + 1, limit[t], base[t], sorted[t], shortest, t);
        int[] seen = new int[256];
        int size = 0, group = -1, rest = 0, run = 0, weight = 1;
        while (true) {
            if (rest-- == 0) {
                if (++group >= groups) throw new IOException("damaged");
                rest = GROUP - 1;
            }
            int t = choice[group], n = shortest[t], code = bits(n);
            while (code > limit[t][n]) {
                if (++n > LONGEST) throw new IOException("damaged");
                code = code << 1 | bits(1);
            }
            int place = code - base[t][n];
            if (place < 0 || place > end) throw new IOException("damaged");
            int symbol = sorted[t][place];
            if (symbol < 2) {
                run += weight << symbol;
                weight <<= 1;
                if (run > block.length) throw new IOException("damaged");
                continue;
            }
            if (run > 0) {
                int v = order[0];
                if (size + run > block.length) throw new IOException("damaged");
                seen[v] += run;
                while (run > 0) {
                    block[size++] = v;
                    run--;
                }
            }
            weight = 1;
            if (symbol == end) break;
            int j = symbol - 1, v = order[j];
            System.arraycopy(order, 0, order, 1, j);
            order[0] = v;
            if (size >= block.length) throw new IOException("damaged");
            seen[v]++;
            block[size++] = v;
        }
        if (origin >= size) throw new IOException("damaged");
        for (int i = 0, sum = 0; i < 256; i++) {
            int n = seen[i];
            seen[i] = sum;
            sum += n;
        }
        // each place gets where the following one is, above the byte itself
        for (int i = 0; i < size; i++) block[seen[block[i] & 255]++] |= i << 8;
        next = block[origin] >>> 8;
        left = size;
        same = 0;
        last = -1;
        return true;
    }

    private void table(int symbols, int[] limit, int[] base, int[] sorted, int[] shortest, int t) throws IOException {
        int[] length = new int[symbols], many = new int[LONGEST + 2];
        int n = bits(5);
        for (int i = 0; i < symbols; i++) {
            while (true) {
                if (n < 1 || n > LONGEST) throw new IOException("damaged");
                if (bits(1) == 0) break;
                n += bits(1) == 0 ? 1 : -1;
            }
            length[i] = n;
            many[n]++;
        }
        int k = 0, code = 0;
        shortest[t] = 0;
        for (int l = 1; l <= LONGEST; l++) {
            for (int i = 0; i < symbols; i++) if (length[i] == l) sorted[k++] = i;
            if (many[l] > 0 && shortest[t] == 0) shortest[t] = l;
            base[l] = code - (k - many[l]);
            code += many[l];
            limit[l] = code - 1;
            code <<= 1;
        }
        limit[LONGEST + 1] = Integer.MAX_VALUE;
    }
}
