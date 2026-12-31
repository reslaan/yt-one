package com.reslan.ytone.filter;

/** 64-bit FNV-1a over chars: the key of every index, so no strings are kept in memory for lookups. */
final class Hashing {
    static final long SEED = 0xcbf29ce484222325L;
    private static final long PRIME = 0x100000001b3L;

    private Hashing() {}

    static long hash(CharSequence s, int from, int to) {
        long h = SEED;
        for (int i = from; i < to; i++) h = (h ^ s.charAt(i)) * PRIME;
        return h;
    }

    static long hash(String s) {
        return hash(s, 0, s.length());
    }
}
