package com.ctc.wstx.dtd;

import java.util.BitSet;
import java.util.List;

/**
 * Abstract base class for classes constructed from {@link ContentSpec}
 * objects, when they get rewritten (when their {@link ContentSpec#rewrite}
 * gets called). These nodes are then used for constructing complete DFA
 * states for validation.
 */
public abstract class ModelNode
{
    /*
    ///////////////////////////////////////////////////
    // Methods needed for DFA construction
    ///////////////////////////////////////////////////
     */

    /**
     * Method that has to create a deep copy of the model, without
     * sharing any of existing Objects.
     */
    public abstract ModelNode cloneModel();

    public abstract boolean isNullable();

    public abstract void indexTokens(List<TokenModel> tokens);

    public abstract void addFirstPos(BitSet firstPos);

    public abstract void addLastPos(BitSet firstPos);

    /**
     * @return Amount of work done, as the number of 64-bit words merged
     *   into follow-position sets
     */
    public abstract long calcFollowPos(BitSet[] followPosSets);

    /**
     * Helper method that adds given follow positions for all given tokens.
     *
     * @return Number of 64-bit words merged
     *
     * @since 7.4
     */
    static long addFollowPos(BitSet[] followPosSets, BitSet tokens, BitSet toAdd)
    {
        int ix = 0; // need to/can skip the null entry (index 0)
        while ((ix = tokens.nextSetBit(ix+1)) >= 0) {
            // Ok; so token at this index needs to have follow positions added...
            followPosSets[ix].or(toAdd);
        }
        return (long) tokens.cardinality() * wordCount(toAdd.length());
    }

    /**
     * @return Number of 64-bit words needed for given number of bits
     *
     * @since 7.4
     */
    static int wordCount(int bits) {
        return (bits + 63) >> 6;
    }
}
