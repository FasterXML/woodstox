package com.ctc.wstx.dtd;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import com.ctc.wstx.util.PrefixedName;

/**
 * Implementation of {@link PrefixedNameSet} suitable for storing large number
 * of entries; basically anything above trivially small sets (4 or less).
 *<p>
 * Notes about usage:
 * <ul>
 *  <li>All Strings contained in {@link PrefixedName} instances are assumed
 *   interned, so that equality comparison can be done (both for values
 *   stored and keys used)
 *   </li>
 *  <li>It is assumed that sets are never empty, ie. always contain at
 *    least one entry.
 *   </li>
 *  <li>It is assumed that caller has ensured that there are no duplicates
 *    in the set -- this data structure does no further validation.
 *   </li>
 * </ul>
 */
public final class LargePrefixedNameSet
    extends PrefixedNameSet
{
    final boolean mNsAware;

    /**
     * Names contained. Note that {@link HashSet} is used (instead of a simpler
     * custom hash area) since it bounds cost of hash collisions: colliding
     * entries are kept in trees, as {@link PrefixedName} is {@link Comparable}.
     */
    private final Set<PrefixedName> mNames;

    public LargePrefixedNameSet(boolean nsAware, PrefixedName[] names)
    {
        mNsAware = nsAware;
        mNames = new HashSet<>(Arrays.asList(names));
    }

    @Override
    public boolean hasMultiple() { return true; }

    /**
     * @return True if the set contains specified name; false if not.
     */
    @Override
    public boolean contains(PrefixedName name)
    {
        return mNames.contains(name);
    }

    /**
     * Method called by debug/error handling code, to get a list of
     * all names contained.
     */
    @Override
    public void appendNames(StringBuilder sb, String sep)
    {
        // Let's append names in alphabetic order
        boolean first = true;
        for (PrefixedName name : new TreeSet<>(mNames)) {
            if (first) {
                first = false;
            } else {
                sb.append(sep);
            }
            sb.append(name.toString());
        }
    }
}
