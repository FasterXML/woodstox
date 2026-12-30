package com.ctc.wstx.dtd;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Immutable key for looking up {@link DFAState}s by the set of tokens they
 * represent. Used instead of {@link BitSet} since content models can be
 * constructed so that (most) token sets have the same hash code: being
 * {@link Comparable} lets {@link java.util.HashMap} avoid linear scan through
 * colliding entries.
 *
 * @since 7.4
 */
final class TokenSetKey
    implements Comparable<TokenSetKey>
{
    // Without trailing zero words, so equal sets have equal contents
    private final long[] mWords;

    private final int mHash;

    TokenSetKey(BitSet tokens)
    {
        mWords = tokens.toLongArray();
        mHash = Arrays.hashCode(mWords);
    }

    /**
     * Arbitrary (but total) ordering, consistent with {@link #equals}
     */
    @Override
    public int compareTo(TokenSetKey other)
    {
        final long[] w1 = mWords;
        final long[] w2 = other.mWords;
        if (w1.length != w2.length) {
            return Integer.compare(w1.length, w2.length);
        }
        for (int i = 0; i < w1.length; ++i) {
            if (w1[i] != w2[i]) {
                return Long.compare(w1[i], w2[i]);
            }
        }
        return 0;
    }

    @Override
    public boolean equals(Object o) {
        return (o instanceof TokenSetKey) && Arrays.equals(mWords, ((TokenSetKey) o).mWords);
    }

    @Override
    public int hashCode() {
        return mHash;
    }
}
