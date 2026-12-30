/* Woodstox XML processor
 *
 * Copyright (c) 2004 Tatu Saloranta, tatu.saloranta@iki.fi
 *
 * Licensed under the License specified in the file LICENSE which is
 * included with the source code.
 * You may not use this file except in compliance with the License.
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ctc.wstx.dtd;

import java.util.*;

import com.ctc.wstx.util.PrefixedName;

/**
 * Class that represents a state in DFA used for validating complex
 * DTD content models.
 */
public final class DFAState
{
    /**
     * Number of 64-bit words of follow-position sets allocated or merged
     * that cost as much as one state or transition.
     */
    private final static int WORDS_PER_COST_UNIT = 1000;

    private final int mIndex;
    private final boolean mAccepting;

    private BitSet mTokenSet;

    private final HashMap<PrefixedName,DFAState> mNext = new HashMap<>();

    /**
     * Cost of the DFA, see {@link #getCost}; only set for the initial state.
     */
    private int mCost;

    /*
    ///////////////////////////////////////////////////////////
    // Life-cycle:
    ///////////////////////////////////////////////////////////
     */

    public DFAState(int index, BitSet tokenSet)
    {
        mIndex = index;
        // If we have a transition to state 0, it is an accepting state...
        mAccepting = tokenSet.get(0);
        mTokenSet = tokenSet;
    }

    /**
     * @deprecated Since 7.4 use {@link #constructDFA(ContentSpec, int)} instead:
     *   this variant does not limit the cost of the DFA
     */
    @Deprecated
    public static DFAState constructDFA(ContentSpec rootSpec)
    {
        return constructDFA(rootSpec, Integer.MAX_VALUE);
    }

    /**
     * @param maxCost Maximum cost of the DFA (see {@link #getCost}); also
     *   the maximum size, in 64-bit words, of the (temporary) follow-position
     *   sets needed to construct it
     *
     * @return Initial state of the DFA; or {@code null} if either would
     *   exceed {@code maxCost}
     *
     * @since 7.4
     */
    public static DFAState constructDFA(ContentSpec rootSpec, int maxCost)
    {
        // Let's first create the real model tree:
        ModelNode modelRoot = rootSpec.rewrite();

        /* Then we need to add the dummy end token, and concat node
         * to contain it:
         */
        TokenModel eofToken = TokenModel.getNullToken();
        ConcatModel dummyRoot = new ConcatModel(modelRoot, eofToken);

        /* then need to allocate index numbers for tokens 
         * (which will also calculate nullability)
         */
        ArrayList<TokenModel> tokens = new ArrayList<TokenModel>();
        tokens.add(eofToken); // has to be added first, explicitly
        dummyRoot.indexTokens(tokens);

        /* And then we can request calculation of follow pos; this will
         * also recursively calculate first/last pos as needed:
         */
        int flen = tokens.size();
        /* One follow-position set of flen bits is allocated per token, so
         * memory needed is quadratic in the number of tokens: check the
         * number of 64-bit words against the limit, before allocating them.
         * For models of up to 64 tokens this is just the token count.
         */
        final long followPosWords = (long) flen * ModelNode.wordCount(flen);
        if (followPosWords > maxCost) {
            return null;
        }
        BitSet[] followPos = new BitSet[flen];
        PrefixedName[] tokenNames = new PrefixedName[flen];
        for (int i = 0; i < flen; ++i) {
            followPos[i] = new BitSet(flen);
            tokenNames[i] = tokens.get(i).getName();
        }
        // Merging is repeated for each nesting level, so can be much more work
        // than allocation. Bounded for a single model (since nesting depth is
        // limited too), but has to be included in cost to bound the total
        long words = followPosWords + dummyRoot.calcFollowPos(followPos);

        /* And then we can calculate DFA stuff. First step is to get
         * firstpos set for the root node, for creating the first
         * state:
         */
        BitSet initial = new BitSet(flen);
        dummyRoot.addFirstPos(initial);
        DFAState firstState = new DFAState(0, initial);
        ArrayList<DFAState> stateList = new ArrayList<DFAState>();
        stateList.add(firstState);
        HashMap<TokenSetKey,DFAState> stateMap = new HashMap<>();
        stateMap.put(new TokenSetKey(initial), firstState);

        int i = 0;
        long transitions = 0L;
        long cost = 0L;
        while (i < stateList.size()) {
            DFAState curr = stateList.get(i++);
            // Work for a single state is bounded by size of follow-position sets,
            // so enough to check cost after each state
            words += curr.calcNext(tokenNames, followPos, stateList, stateMap);
            // Subset construction is exponential in the worst case
            transitions += curr.mNext.size();
            cost = stateList.size() + transitions + (words / WORDS_PER_COST_UNIT);
            if (cost > maxCost) {
                return null;
            }
        }
        firstState.mCost = (int) cost;

        // DEBUG:
        /*
        for (i = 0; i < stateList.size(); ++i) {
            //System.out.println(stateList.get(i));
        }
        */

        // And there we have it!
        return firstState;
    }    

    /*
    ///////////////////////////////////////////////////////////
    // Public API, accessors:
    ///////////////////////////////////////////////////////////
     */

    public boolean isAcceptingState() {
        return mAccepting;
    }

    public int getIndex() {
        return mIndex;
    }

    /**
     * @return Cost of the DFA: number of states plus number of transitions,
     *   plus work done on follow-position sets (1 per 1000 64-bit words);
     *   if this is its initial state (as returned by {@link #constructDFA}),
     *   0 otherwise
     *
     * @since 7.4
     */
    int getCost() {
        return mCost;
    }

    public DFAState findNext(PrefixedName elemName) {
        return mNext.get(elemName);
    }

    public TreeSet<PrefixedName> getNextNames() {
        // Let's order them alphabetically
        TreeSet<PrefixedName> names = new TreeSet<PrefixedName>();
        for (PrefixedName n : mNext.keySet()) {
            names.add(n);
        }
        return names;
    }

    /**
     * @return Amount of work done, as the number of 64-bit words of
     *   follow-position sets merged
     */
    long calcNext(PrefixedName[] tokenNames, BitSet[] tokenFPs,
                  List<DFAState> stateList, Map<TokenSetKey,DFAState> stateMap)
    {
        // Need to loop over all included tokens, and find groups of said tokens
        // (all tokens with the same name). Single pass, grouped by name in
        // order of first occurrence, so cost is linear in the size of the set
        LinkedHashMap<PrefixedName,BitSet> groups = new LinkedHashMap<>();
        // Names whose group is a private copy, as opposed to a shared follow set
        Set<PrefixedName> copied = new HashSet<>();
        long words = 0L;
        BitSet tokenSet = mTokenSet;
        // Only needed once, so drop the reference:
        mTokenSet = null;

        for (int ix = tokenSet.nextSetBit(0); ix >= 0; ix = tokenSet.nextSetBit(ix+1)) {
            PrefixedName tokenName = tokenNames[ix];

            // Special case; the dummy end token has null as name;
            // we can skip that one:
            if (tokenName == null) {
                continue;
            }
            // Follow sets are shared and must not be modified, so copy when
            // first merging tokens that have the same name (but only then)
            BitSet nextGroup = groups.get(tokenName);
            if (nextGroup == null) {
                groups.put(tokenName, tokenFPs[ix]);
                continue;
            }
            if (copied.add(tokenName)) {
                nextGroup = (BitSet) nextGroup.clone();
                groups.put(tokenName, nextGroup);
            }
            nextGroup.or(tokenFPs[ix]);
            words += ModelNode.wordCount(tokenFPs[ix].length());
        }

        for (Map.Entry<PrefixedName,BitSet> en : groups.entrySet()) {
            BitSet nextGroup = en.getValue();
            // Ok; is it a new group?
            TokenSetKey key = new TokenSetKey(nextGroup);
            DFAState next = stateMap.get(key);
            if (next == null) { // yup!
                next = new DFAState(stateList.size(), nextGroup);
                stateList.add(next);
                stateMap.put(key, next);
            }
            mNext.put(en.getKey(), next);
        }
        return words;
    }

    /*
    ///////////////////////////////////////////////////////////
    // Other methods
    ///////////////////////////////////////////////////////////
     */

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("State #"+mIndex+":\n");
        sb.append("  Accepting: "+mAccepting);
        sb.append("\n  Next states:\n");
        for (Map.Entry<PrefixedName,DFAState> en : mNext.entrySet()) {
            sb.append(en.getKey());
            sb.append(" -> ");
            DFAState next = en.getValue();
            sb.append(next.getIndex());
            sb.append("\n");
        }
        return sb.toString();
    }
}
