/* Woodstox XML processor
 *
 * Copyright (c) 2004- Tatu Saloranta, tatu.saloranta@iki.fi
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

package com.ctc.wstx.util;

import java.util.HashMap;
import java.util.concurrent.ThreadLocalRandom;

import javax.xml.stream.Location;


/**
 * This class is a specialized type-safe linked hash map used for
 * storing {@link ElementId} instances. {@link ElementId} instances
 * represent both id definitions (values of element attributes that
 * have type ID in DTD), and references (values of element attributes
 * of type IDREF and IDREFS). These definitions and references are
 * stored for the purpose of verifying
 * that all referenced id values are defined, and that none are defined
 * more than once.
 *<p>
 * Note: there are 2 somewhat distinct usage modes, by DTDValidator and
 * by MSV-based validators. 
 * DTDs pass raw character arrays, whereas
 * MSV-based validators operate on Strings. This is the main reason
 * for 2 distinct sets of methods.
 *<p>
 * Entries are kept in a {@link HashMap}, which copes with (possibly
 * maliciously) colliding String keys. Hash codes passed by callers
 * are not used any more.
 */

public final class ElementIdMap
{
    /**
     * Default initial table size; set so that usually it need not
     * be expanded.
     */
    protected static final int DEFAULT_SIZE = 128;

    /**
     * All ids seen so far, both defined and only referenced ones.
     */
    private final HashMap<String,ElementId> mIds;

    /*
    ////////////////////////////////////////
    // Linked list info
    ////////////////////////////////////////
     */

    protected ElementId mHead;

    protected ElementId mTail;

    /**
     * Seed for {@link #calcHash}; only retained for callers that calculate
     * hash codes.
     */
    protected final int mHashSeed;

    /*
    ////////////////////////////////////////
    // Life-cycle:
    ////////////////////////////////////////
     */

    public ElementIdMap()
    {
        this(DEFAULT_SIZE);
    }

    /**
     * This constructor is mainly used for testing, as it can be sized
     * appropriately to test resizing etc.
     */
    public ElementIdMap(int initialSize)
    {
        mIds = new HashMap<String,ElementId>(initialSize);
        mHashSeed = ThreadLocalRandom.current().nextInt();
    }

    /**
     * Returns the random seed to use with {@link #calcHash}.
     */
    public int getHashSeed() { return mHashSeed; }

    /*
    ////////////////////////////////////////////////////
    // Public API
    ////////////////////////////////////////////////////
     */

    public ElementId getFirstUndefined()
    {
        /* Since the linked list is pruned to always start with
         * the first (in doc order) undefined id, we can just
         * return head:
         */
        return mHead;
    }

    /**
     * Method called when a reference to id is encountered. If so, need
     * to check if specified id entry (ref or definiton) exists; and if not,
     * to add a reference marker.
     *
     * @param hash Not used
     */
    public ElementId addReferenced(char[] buffer, int start, int len, int hash,
                                   Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        return addReferenced(new String(buffer, start, len), loc, elemName, attrName);
    }

    public ElementId addReferenced(String idStr,
                                   Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        ElementId id = mIds.get(idStr);
        if (id == null) { // Not found, need to create a placeholder...
            id = new ElementId(idStr, loc, false, elemName, attrName);
            mIds.put(idStr, id);

            // And then add the undefined entry at the end of list
            if (mHead == null) {
                mHead = mTail = id;
            } else {
                mTail.linkUndefined(id);
                mTail = id;
            }
        }
        return id;
    }

    /**
     * Method called when an id definition is encountered. If so, need
     * to check if specified id entry (ref or definiton) exists. If not,
     * need to add the definition marker. If it does exist, need to
     * 'upgrade it', if it was a reference marker; otherwise need to
     * just return the old entry, and expect caller to check for dups
     * and report the error.
     *
     * @param hash Not used
     */
    public ElementId addDefined(char[] buffer, int start, int len, int hash,
                                Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        return addDefined(new String(buffer, start, len), loc, elemName, attrName);
    }

    public ElementId addDefined(String idStr,
                                Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        ElementId id = mIds.get(idStr);
        if (id == null) {
            /* Not found, can just add it to the Map; no need to add to the
             * linked list as it's not undefined
             */
            id = new ElementId(idStr, loc, true, elemName, attrName);
            mIds.put(idStr, id);
        } else {
            markDefined(id, loc);
        }
        return id;
    }

    /**
     * Implementation of a hashing method for variable length
     * Strings. Most of the time intention is that this calculation
     * is done by caller during parsing, not here; however, sometimes
     * it needs to be done for parsed "String" too.
     *<p>
     * Seed and finalizer match {@link SymbolTable#calcHash}. Not used by this
     * class itself.
     *
     * @param len Length of String; has to be at least 1 (caller guarantees
     *   this pre-condition)
     * @param seed Per-table seed obtained from {@link #getHashSeed()}
     */
    @SuppressWarnings("cast")
    public static int calcHash(char[] buffer, int start, int len, int seed)
    {
        int hash = seed ^ (int) buffer[start];
        for (int i = 1; i < len; ++i) {
            hash = (hash * 31) + (int) buffer[start+i];
        }
        return SymbolTable.finalizeHash(hash);
    }

    @SuppressWarnings("cast")
    public static int calcHash(String key, int seed)
    {
        int hash = seed ^ (int) key.charAt(0);
        for (int i = 1, len = key.length(); i < len; ++i) {
            hash = (hash * 31) + (int) key.charAt(i);
        }
        return SymbolTable.finalizeHash(hash);
    }

    /**
     * @deprecated since 7.2; retained for binary compatibility. Use
     *   {@link #calcHash(char[], int, int, int)} with {@link #getHashSeed()}.
     */
    @Deprecated
    @SuppressWarnings("cast")
    public static int calcHash(char[] buffer, int start, int len)
    {
        int hash = (int) buffer[start];
        for (int i = 1; i < len; ++i) {
            hash = (hash * 31) + (int) buffer[start+i];
        }
        return hash;
    }

    /**
     * @deprecated since 7.2; retained for binary compatibility. Use
     *   {@link #calcHash(String, int)} with {@link #getHashSeed()}.
     */
    @Deprecated
    @SuppressWarnings("cast")
    public static int calcHash(String key)
    {
        int hash = (int) key.charAt(0);
        for (int i = 1, len = key.length(); i < len; ++i) {
            hash = (hash * 31) + (int) key.charAt(i);
        }
        return hash;
    }

    /*
    //////////////////////////////////////////////////////////
    // Internal methods
    //////////////////////////////////////////////////////////
     */

    /**
     * Method called when definition is found for an existing entry.
     */
    private void markDefined(ElementId id, Location loc)
    {
        /* If already defined, nothing additional to do (we could
         * signal an error here, though... for now, we'll let caller
         * do that
         */
        if (id.isDefined()) {
            return;
        }
        // Not defined, just need to upgrade, and possibly remove from the linked list.
        id.markDefined(loc);

        /* Ok; if it was the first undefined, need to unlink it, as
         * well as potentially next items.
         */
        if (id == mHead) {
            do {
                mHead = mHead.nextUndefined();
            } while (mHead != null && mHead.isDefined());

            // Did we clear up all undefined ids?
            if (mHead == null) {
                mTail = null;
            }
        }
    }
}
