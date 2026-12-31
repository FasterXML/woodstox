package wstxtest.stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.*;

import org.codehaus.stax.test.SimpleResolver;
import org.codehaus.stax2.validation.XMLValidationSchema;
import org.codehaus.stax2.validation.XMLValidationSchemaFactory;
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

    // Must fail while reading the subset: since it is not terminated, would get
    // different exception if limit was only checked after it
    @Test
    public void testInternalSubset() throws Exception {
        String xml = "<!DOCTYPE r [" + repeat("<!--" + repeat("y", 100) + "-->", 500);
        for (boolean supportDTD : new boolean[] { true, false }) {
            XMLInputFactory f = factory(null, LIMIT, false);
            f.setProperty(XMLInputFactory.SUPPORT_DTD, supportDTD);
            try {
                streamThrough(constructStreamReader(f, xml));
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

    // Input of external subset has to be closed on failure (limit or other), too
    @Test
    public void testExternalSubsetClosed() throws Exception {
        final String dtd = repeat("<!--" + repeat("y", 100) + "-->", 500);
        verifySubsetClosed(dtd, Long.MAX_VALUE, null);
        verifySubsetClosed(dtd, LIMIT, "Maximum document characters limit");
        verifySubsetClosed("<!BOGUS>" + dtd, Long.MAX_VALUE, "BOGUS");
        // failure within parameter entity: has to close enclosing input too
        verifySubsetClosed("<!ENTITY % p '<!BOGUS>'>%p;" + dtd, Long.MAX_VALUE, "BOGUS");
    }

    private void verifySubsetClosed(String dtd, long limit, String expError) throws Exception {
        final boolean[] closed = new boolean[1];
        XMLInputFactory f = factory(null, limit, false);
        f.setXMLResolver((publicId, systemId, baseURI, ns) ->
            new ByteArrayInputStream(dtd.getBytes(StandardCharsets.UTF_8)) {
                @Override
                public void close() {
                    closed[0] = true;
                }
            });
        try {
            streamThrough(constructStreamReader(f, "<!DOCTYPE r SYSTEM 'x.dtd'><r/>"));
            assertNull(expError);
        } catch (XMLStreamException e) {
            assertNotNull(expError);
            verifyException(e, expError);
        }
        assertTrue(closed[0]);
    }

    @Test
    public void testLimitViaSchemaFactory() throws Exception {
        final String prop = WstxInputProperties.P_MAX_CHARACTERS;
        final String dtd = repeat("<!--" + repeat("y", 100) + "-->", 500);
        XMLValidationSchemaFactory f = XMLValidationSchemaFactory.newInstance(
                XMLValidationSchema.SCHEMA_ID_DTD);
        assertTrue(f.isPropertySupported(prop));
        assertNotNull(f.createSchema(new StringReader(dtd)));

        assertTrue(f.setProperty(prop, LIMIT));
        try {
            f.createSchema(new StringReader(dtd));
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum document characters limit");
            return;
        }
        fail("Should have failed");
    }

    // Location information must not be affected by the total
    @Test
    public void testLocationAfterExpansion() throws Exception {
        String xml = "<!DOCTYPE r [<!ENTITY a 'xxxxx'>]><r>&a;&a;<e/></r>";
        XMLStreamReader sr = constructStreamReader(factory(null, LIMIT, false), xml);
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
        streamThrough(constructStreamReader(factory(extSubset, limit, coalesce), xml));
    }

    private XMLInputFactory factory(String extSubset, long limit, boolean coalesce)
        throws Exception
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(WstxInputProperties.P_MAX_CHARACTERS, limit);
        // no lazy parsing, to get regular exceptions
        setLazyParsing(f, false);
        setCoalescing(f, coalesce);
        if (extSubset != null) {
            f.setXMLResolver(new SimpleResolver(extSubset));
        }
        return f;
    }
}
