package wstxtest.stream;

import java.io.Reader;
import java.io.StringReader;

import javax.xml.stream.*;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.WstxInputProperties;

/**
 * Tests to verify that {@link WstxInputProperties#P_MAX_CHARACTERS} covers all
 * content read: not just main document but also DTD subsets and expanded entities.
 */
public class TestMaxCharactersExpanded extends BaseStreamTest
{
    private final static int LIMIT = 20000;

    // 1000 characters per expansion
    private final static String ENTITY_DTD =
            "<!DOCTYPE r [<!ENTITY a '" + repeat("x", 1000) + "'>]>";

    @Test
    public void testLimitIsExact() throws Exception {
        String xml = "<?xml version='1.0'?><r>" + repeat("x", 10000) + "</r>";
        for (boolean coalesce : new boolean[] { false, true }) {
            parse(xml, null, xml.length(), coalesce);
            verifyFails(xml, null, xml.length() - 1, coalesce);
        }
        // and with entities: document itself plus 5 expansions
        xml = ENTITY_DTD + "<r>" + repeat("&a;", 5) + "</r>";
        parse(xml, null, xml.length() + 5000, false);
        verifyFails(xml, null, xml.length() + 4999, false);
    }

    @Test
    public void testGeneralEntities() throws Exception {
        verifyFails(ENTITY_DTD + "<r>" + repeat("&a;", 50) + "</r>");
    }

    // Text segments are short, so P_MAX_TEXT_LENGTH would not help
    @Test
    public void testGeneralEntitiesSplitByElements() throws Exception {
        verifyFails(ENTITY_DTD + "<r>" + repeat("&a;<e/>", 50) + "</r>");
    }

    @Test
    public void testNestedGeneralEntities() throws Exception {
        verifyFails("<!DOCTYPE r [<!ENTITY a '" + repeat("x", 1000) + "'>"
                + "<!ENTITY b '" + repeat("&a;<e/>", 10) + "'>]><r>"
                + repeat("&b;", 5) + "</r>");
    }

    @Test
    public void testEntitiesInAttributes() throws Exception {
        verifyFails(ENTITY_DTD + "<r>" + repeat("<e a='&a;'/>", 50) + "</r>");
    }

    // Must fail while reading the subset, not after it
    @Test
    public void testInternalSubset() throws Exception {
        final String comment = "<!--" + repeat("y", 100) + "-->";
        for (boolean supportDTD : new boolean[] { true, false }) {
            XMLInputFactory f = factory(null, LIMIT, false);
            f.setProperty(XMLInputFactory.SUPPORT_DTD, supportDTD);
            // never-ending subset
            Reader in = new Reader() {
                private String curr = "<!DOCTYPE r [";
                private int ptr = 0;
                private long total = 0L;

                @Override
                public int read(char[] buf, int offset, int len) {
                    if (ptr == curr.length()) {
                        curr = comment;
                        ptr = 0;
                    }
                    int count = Math.min(len, curr.length() - ptr);
                    curr.getChars(ptr, ptr + count, buf, offset);
                    ptr += count;
                    total += count;
                    if (total > 100 * LIMIT) {
                        throw new IllegalStateException("Limit not enforced");
                    }
                    return count;
                }

                @Override
                public void close() { }
            };
            try {
                streamThrough(f.createXMLStreamReader(in));
                fail("Should have failed");
            } catch (XMLStreamException e) {
                verifyException(e, "Maximum document characters limit");
            }
        }
    }

    @Test
    public void testExternalSubset() throws Exception {
        verifyFails("<!DOCTYPE r SYSTEM 'x.dtd'><r/>",
                repeat("<!--" + repeat("y", 100) + "-->", 500), LIMIT, false);
    }

    // Neither subset nor content over the limit; combination is
    @Test
    public void testExternalSubsetAndContent() throws Exception {
        String dtd = repeat("<!--" + repeat("y", 93) + "-->", 120); // 12000
        String xml = "<!DOCTYPE r SYSTEM 'x.dtd'><r>" + repeat("x", 12000) + "</r>";
        parse(xml, dtd, xml.length() + dtd.length(), false);
        verifyFails(xml, dtd, LIMIT, false);
    }

    @Test
    public void testParameterEntities() throws Exception {
        StringBuilder dtd = new StringBuilder("<!ENTITY % p '" + repeat("x", 1000) + "'>\n");
        for (int i = 0; i < 50; ++i) {
            dtd.append("<!ENTITY e").append(i).append(" '%p;'>\n");
        }
        verifyFails("<!DOCTYPE r SYSTEM 'x.dtd'><r/>", dtd.toString(), LIMIT, false);
    }

    // Location information must not be affected by the total
    @Test
    public void testLocationAfterExpansion() throws Exception {
        String xml = "<!DOCTYPE r [<!ENTITY a 'xxxxx'>]><r>&a;&a;<e/></r>";
        XMLStreamReader sr = factory(null, LIMIT, false).createXMLStreamReader(new StringReader(xml));
        while (sr.next() != XMLStreamConstants.START_ELEMENT || !"e".equals(sr.getLocalName())) { }
        assertEquals(xml.indexOf("<e/>"), sr.getLocation().getCharacterOffset());
        sr.close();
    }

    private void verifyFails(String xml) throws Exception {
        assertTrue(xml.length() < LIMIT);
        verifyFails(xml, null, LIMIT, false);
        verifyFails(xml, null, LIMIT, true);
    }

    private void verifyFails(String xml, String extSubset, long limit, boolean coalesce)
        throws Exception
    {
        try {
            parse(xml, extSubset, limit, coalesce);
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum document characters limit");
            return;
        }
        fail("Should have failed");
    }

    private void parse(String xml, String extSubset, long limit, boolean coalesce)
        throws Exception
    {
        streamThrough(factory(extSubset, limit, coalesce)
                .createXMLStreamReader(new StringReader(xml)));
    }

    private XMLInputFactory factory(final String extSubset, long limit, boolean coalesce)
        throws Exception
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(WstxInputProperties.P_MAX_CHARACTERS, limit);
        // no lazy parsing, to get regular exceptions
        f.setProperty(WstxInputProperties.P_LAZY_PARSING, false);
        f.setProperty(XMLInputFactory.IS_COALESCING, coalesce);
        if (extSubset != null) {
            f.setXMLResolver(new XMLResolver() {
                @Override
                public Object resolveEntity(String publicId, String systemId,
                        String baseURI, String namespace) {
                    return new StringReader(extSubset);
                }
            });
        }
        return f;
    }
}
