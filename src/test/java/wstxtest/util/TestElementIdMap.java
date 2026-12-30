package wstxtest.util;

import com.ctc.wstx.io.WstxInputLocation;
import com.ctc.wstx.util.ElementId;
import com.ctc.wstx.util.ElementIdMap;
import com.ctc.wstx.util.PrefixedName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ElementIdMap}.
 */
public class TestElementIdMap
    extends wstxtest.BaseJUnit4Test
{
    private static final PrefixedName ELEM = new PrefixedName(null, "elem");
    private static final PrefixedName ATTR = new PrefixedName(null, "attr");

    private static WstxInputLocation loc() {
        return new WstxInputLocation(null, null, "test", -1L, -1, -1);
    }

    @Test
    public void testLookupRoundTripCharBuf()
    {
        // Deprecated char[] overloads must ignore hash code passed
        ElementIdMap map = new ElementIdMap();
        String[] ids = { "alpha", "beta", "gamma", "Aa", "BB", "x", "longish-id" };

        ElementId[] defined = new ElementId[ids.length];
        for (int i = 0; i < ids.length; ++i) {
            char[] buf = ids[i].toCharArray();
            defined[i] = map.addDefined(buf, 0, buf.length, i, loc(), ELEM, ATTR);
            assertNotNull(defined[i]);
            assertEquals(ids[i], defined[i].getId());
        }

        // Re-lookup as a *reference*: must return the already-defined entry,
        // not a new one.
        for (int i = 0; i < ids.length; ++i) {
            char[] buf = ids[i].toCharArray();
            ElementId found = map.addReferenced(buf, 0, buf.length, -i, loc(), ELEM, ATTR);
            assertSame("Reference lookup must hit the defined entry for " + ids[i],
                    defined[i], found);
        }
    }

    @Test
    public void testLookupRoundTripString()
    {
        // Mirror of the char[] test, exercising the String overload used by
        // validators.
        ElementIdMap map = new ElementIdMap();
        String[] ids = { "one", "two", "three", "Aa", "BB" };

        ElementId[] defined = new ElementId[ids.length];
        for (int i = 0; i < ids.length; ++i) {
            defined[i] = map.addDefined(ids[i], loc(), ELEM, ATTR);
            assertEquals(ids[i], defined[i].getId());
        }
        for (int i = 0; i < ids.length; ++i) {
            ElementId found = map.addReferenced(ids[i], loc(), ELEM, ATTR);
            assertSame("Reference lookup must hit defined entry for " + ids[i],
                    defined[i], found);
        }
    }

    @Test
    public void testCollidingIds()
    {
        // Same seed-independent collisions as in TestSymbolTable; mixes the
        // (deprecated) char[] and String entry points over the same ids
        ElementIdMap map = new ElementIdMap(16);
        String[] ids = TestSymbolTable.collidingNames(10);
        ElementId[] refs = new ElementId[ids.length];
        for (int i = 0; i < ids.length; i += 2) {
            char[] buf = ids[i].toCharArray();
            refs[i] = map.addReferenced(buf, 0, buf.length,
                    0, loc(), ELEM, ATTR);
        }
        assertSame(refs[0], map.getFirstUndefined());

        ElementId[] defined = new ElementId[ids.length];
        for (int i = 0; i < ids.length; ++i) {
            char[] buf = ids[i].toCharArray();
            defined[i] = map.addDefined(buf, 0, buf.length,
                    0, loc(), ELEM, ATTR);
            assertEquals(ids[i], defined[i].getId());
            assertTrue(defined[i].isDefined());
            if (refs[i] != null) { // reference must have been upgraded, not duplicated
                assertSame(refs[i], defined[i]);
            }
        }
        assertNull(map.getFirstUndefined());

        // Redefinition must find the first entry (that is how duplicates are reported)
        for (int i = 0; i < ids.length; ++i) {
            assertSame(defined[i], map.addDefined(ids[i], loc(), ELEM, ATTR));
            assertSame(defined[i], map.addReferenced(ids[i], loc(), ELEM, ATTR));
        }
    }

    @Test
    public void testResizePreservesLookups()
    {
        // Initial size of 16 with 500 entries forces multiple resizes
        ElementIdMap map = new ElementIdMap(16);
        final int n = 500;
        String[] ids = new String[n];
        ElementId[] defined = new ElementId[n];
        for (int i = 0; i < n; ++i) {
            ids[i] = "id-" + i;
            defined[i] = map.addDefined(ids[i], loc(), ELEM, ATTR);
        }
        for (int i = 0; i < n; ++i) {
            assertSame("Entry " + ids[i] + " must survive resize",
                    defined[i], map.addReferenced(ids[i], loc(), ELEM, ATTR));
        }
    }
}
