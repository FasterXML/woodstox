package wstxtest.vstream;

import java.util.concurrent.TimeUnit;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.ctc.wstx.dtd.LargePrefixedNameSet;
import com.ctc.wstx.util.PrefixedName;

import wstxtest.util.TestSymbolTable;

/**
 * Tests for {@link LargePrefixedNameSet}, in particular for names with
 * colliding hash codes: see [woodstox-core#380].
 */
public class LargePrefixedNameSet380Test
    extends BaseValidationTest
{
    @Test
    public void testContainsWithPrefixes()
    {
        PrefixedName[] names = new PrefixedName[] {
                name(null, "e"), name("p", "d"), name(null, "c"),
                name("p", "b"), name(null, "a"), name("p", "a")
        };
        LargePrefixedNameSet set = new LargePrefixedNameSet(true, names);

        assertTrue(set.hasMultiple());
        for (PrefixedName n : names) {
            assertTrue("Should contain "+n,
                    set.contains(name(n.getPrefix(), n.getLocalName())));
        }
        assertFalse(set.contains(name(null, "b")));
        assertFalse(set.contains(name("p", "c")));
        assertFalse(set.contains(name("q", "a")));
        // Alphabetic, un-prefixed first
        assertEquals("a, c, e, p:a, p:b, p:d", set.toString());
    }

    @Test
    public void testContainsWithCollidingNames()
    {
        String[] locals = TestSymbolTable.collidingNames(8);
        PrefixedName[] names = new PrefixedName[locals.length / 2];
        for (int i = 0; i < names.length; ++i) {
            names[i] = name(null, locals[i]);
        }
        LargePrefixedNameSet set = new LargePrefixedNameSet(true, names);
        for (int i = 0; i < locals.length; ++i) {
            assertEquals("Entry #"+i, i < names.length,
                    set.contains(name(null, locals[i])));
        }
    }

    // Quadratic handling would need billions of (cache-unfriendly) comparisons
    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    public void testMixedContentWithCollidingNames() throws XMLStreamException
    {
        String[] names = TestSymbolTable.collidingNames(17);
        StringBuilder sb = new StringBuilder("<!DOCTYPE r [\n<!ELEMENT r (#PCDATA");
        for (String name : names) {
            sb.append('|').append(name);
        }
        sb.append(")*>\n");
        for (String name : names) {
            sb.append("<!ELEMENT ").append(name).append(" EMPTY>\n");
        }
        sb.append("]>\n<r>");
        for (String name : names) {
            sb.append('<').append(name).append("/>");
        }
        sb.append("</r>");

        XMLInputFactory f = getNewInputFactory();
        setValidating(f, true);
        XMLStreamReader sr = constructStreamReader(f, sb.toString());
        int count = 0;
        while (sr.hasNext()) {
            if (sr.next() == START_ELEMENT) {
                ++count;
            }
        }
        sr.close();
        assertEquals(names.length + 1, count);
    }

    // Names must be interned as PrefixedName compares them by identity
    private static PrefixedName name(String prefix, String localName) {
        return new PrefixedName(prefix, localName.intern());
    }
}
