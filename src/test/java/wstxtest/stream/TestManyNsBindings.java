package wstxtest.stream;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

/**
 * Tests that namespace prefixes resolve correctly when a large number of
 * bindings is in scope (prefix lookups then go through an index instead of
 * a scan of all bindings).
 */
public class TestManyNsBindings extends BaseStreamTest
{
    private final static int COUNT = 200;

    @Test
    public void testScopingWithManyBindings() throws Exception
    {
        StringBuilder sb = new StringBuilder("<a:root xmlns:a='urn:outer'");
        appendBindings(sb, "urn:outer", 1);
        sb.append("><mid");
        appendBindings(sb, "urn:inner", 2);
        sb.append(" xmlns:a='urn:inner'><a:leaf p0:x='1' p1:y='2'/></mid>");
        sb.append("<a:leaf p0:x='1' p1:y='2'/></a:root>");

        XMLStreamReader sr = constructNsStreamReader(sb.toString(), true);
        assertTokenType(START_ELEMENT, sr.next()); // root
        assertEquals("urn:outer", sr.getNamespaceURI());
        assertTokenType(START_ELEMENT, sr.next()); // mid
        assertEquals("urn:inner", sr.getNamespaceURI("a"));
        assertEquals("urn:inner10", sr.getNamespaceURI("p10"));
        assertEquals("urn:outer11", sr.getNamespaceURI("p11"));

        assertTokenType(START_ELEMENT, sr.next()); // leaf inside mid
        assertEquals("urn:inner", sr.getNamespaceURI());
        assertEquals("urn:inner0", sr.getAttributeNamespace(0));
        assertEquals("urn:outer1", sr.getAttributeNamespace(1));
        assertTokenType(END_ELEMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next()); // mid

        assertTokenType(START_ELEMENT, sr.next()); // leaf after mid
        assertEquals("urn:outer", sr.getNamespaceURI());
        assertEquals("urn:outer0", sr.getAttributeNamespace(0));
        assertEquals("urn:outer1", sr.getAttributeNamespace(1));
        assertEquals("urn:outer10", sr.getNamespaceURI("p10"));
        assertNull(sr.getNamespaceURI("q"));
        assertTokenType(END_ELEMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }

    // Prefix bound only in a closed scope is no longer bound
    @Test
    public void testUnboundPrefixAfterScopeCloses() throws Exception
    {
        StringBuilder sb = new StringBuilder("<root");
        appendBindings(sb, "urn:x", 1);
        sb.append("><q:a xmlns:q='urn:q'/><q:b/></root>");
        XMLStreamReader sr = constructNsStreamReader(sb.toString(), true);
        assertTokenType(START_ELEMENT, sr.next()); // root
        assertTokenType(START_ELEMENT, sr.next()); // q:a
        assertEquals("urn:q", sr.getNamespaceURI());
        assertTokenType(END_ELEMENT, sr.next());
        try {
            sr.next();
            fail("Should have failed on unbound prefix 'q'");
        } catch (XMLStreamException e) {
            verifyException(e, "Undeclared namespace prefix \"q\"");
        }
        sr.close();
    }

    private static void appendBindings(StringBuilder sb, String uriPrefix, int step)
    {
        for (int i = 0; i < COUNT; i += step) {
            sb.append(" xmlns:p").append(i).append("='").append(uriPrefix).append(i).append("'");
        }
    }
}
