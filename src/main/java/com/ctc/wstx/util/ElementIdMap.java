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
 * Used by both DTDValidator and MSV-based validators.
 *<p>
 * Entries are kept in a {@link HashMap}, which copes with (possibly
 * maliciously) colliding String keys.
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
     * Only retained for {@link #getHashSeed}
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
     * @deprecated since 7.4; retained for binary compatibility. Hash codes
     *   are not used by this class any more.
     */
    @Deprecated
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
     */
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
     * @deprecated since 7.4; retained for binary compatibility. Use
     *   {@link #addReferenced(String, Location, PrefixedName, PrefixedName)}:
     *   <code>hash</code> is not used any more.
     */
    @Deprecated
    public ElementId addReferenced(char[] buffer, int start, int len, int hash,
                                   Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        return addReferenced(new String(buffer, start, len), loc, elemName, attrName);
    }

    /**
     * Method called when an id definition is encountered. If so, need
     * to check if specified id entry (ref or definiton) exists. If not,
     * need to add the definition marker. If it does exist, need to
     * 'upgrade it', if it was a reference marker; otherwise need to
     * just return the old entry, and expect caller to check for dups
     * and report the error.
     */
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
     * @deprecated since 7.4; retained for binary compatibility. Use
     *   {@link #addDefined(String, Location, PrefixedName, PrefixedName)}:
     *   <code>hash</code> is not used any more.
     */
    @Deprecated
    public ElementId addDefined(char[] buffer, int start, int len, int hash,
                                Location loc, PrefixedName elemName, PrefixedName attrName)
    {
        return addDefined(new String(buffer, start, len), loc, elemName, attrName);
    }

    /**
     * @deprecated since 7.4; retained for binary compatibility. Hash codes
     *   are not used by this class any more.
     */
    @Deprecated
    public static int calcHash(char[] buffer, int start, int len, int seed)
    {
        return SymbolTable.calcHash(buffer, start, len, seed);
    }

    /**
     * @deprecated since 7.4; retained for binary compatibility. Hash codes
     *   are not used by this class any more.
     */
    @Deprecated
    public static int calcHash(String key, int seed)
    {
        return SymbolTable.calcHash(key, seed);
    }

    /**
     * @deprecated since 7.2; retained for binary compatibility. Hash codes
     *   are not used by this class any more.
     */
    @Deprecated
    public static int calcHash(char[] buffer, int start, int len)
    {
        return SymbolTable.calcHash(buffer, start, len);
    }

    /**
     * @deprecated since 7.2; retained for binary compatibility. Hash codes
     *   are not used by this class any more.
     */
    @Deprecated
    public static int calcHash(String key)
    {
        return SymbolTable.calcHash(key);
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
