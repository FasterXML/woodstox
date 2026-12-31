package wstxtest.sax;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;

import org.junit.jupiter.api.Test;
import org.xml.sax.*;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.helpers.DefaultHandler;

import com.ctc.wstx.sax.WstxSAXParserFactory;
import com.ctc.wstx.stax.WstxInputFactory;

import wstxtest.BaseWstxTest;

/**
 * Tests for configuring {@link WstxSAXParserFactory}, both using standard JAXP
 * setters and matching SAX features.
 */
public class TestWstxSAXParserFactory extends BaseWstxTest
{
    private final static String FEAT_NS = "http://xml.org/sax/features/namespaces";
    private final static String FEAT_NS_PREFIXES = "http://xml.org/sax/features/namespace-prefixes";
    private final static String FEAT_VALIDATION = "http://xml.org/sax/features/validation";

    @Test
    public void testDefaults() throws Exception
    {
        SAXParserFactory spf = new WstxSAXParserFactory();
        verifyNamespaceAware(spf, true);
        verifyValidating(spf, false);
    }

    @Test
    public void testNamespaceAware() throws Exception
    {
        SAXParserFactory spf = new WstxSAXParserFactory();
        for (boolean state : new boolean[] { false, true }) {
            spf.setNamespaceAware(state);
            verifyNamespaceAware(spf, state);
        }
        for (boolean state : new boolean[] { false, true }) {
            spf.setFeature(FEAT_NS, state);
            verifyNamespaceAware(spf, state);
        }
    }

    @Test
    public void testValidating() throws Exception
    {
        SAXParserFactory spf = new WstxSAXParserFactory();
        for (boolean state : new boolean[] { true, false }) {
            spf.setValidating(state);
            verifyValidating(spf, state);
        }
        for (boolean state : new boolean[] { true, false }) {
            spf.setFeature(FEAT_VALIDATION, state);
            verifyValidating(spf, state);
        }
    }

    // Entities not expanded by default, but have to be to validate their content
    @Test
    public void testValidatingEntityContent() throws Exception
    {
        final String DTD = "<!DOCTYPE root [<!ELEMENT root (leaf)><!ELEMENT leaf EMPTY>"
                +"<!ENTITY ok '<leaf/>'><!ENTITY bad '<other/>'>]>";
        for (boolean lexical : new boolean[] { false, true }) {
            SAXParserFactory spf = new WstxSAXParserFactory();
            spf.setValidating(true);
            XMLReader r = spf.newSAXParser().getXMLReader();
            assertEquals(Arrays.asList("root", "leaf"),
                    parseEntity(r, lexical, DTD+"<root>&ok;</root>"));
            List<String> events = parseEntity(r, lexical, DTD+"<root>&bad;</root>");
            assertTrue(""+events, events.contains("error") && events.contains("other"));

            // but if not validating, not expanded; even if parser reused
            r.setFeature(FEAT_VALIDATION, false);
            assertEquals(Arrays.asList("root", lexical ? "entity:ok" : "skipped:ok"),
                    parseEntity(r, lexical, DTD+"<root>&ok;</root>"));
        }
    }

    private List<String> parseEntity(XMLReader r, boolean lexical, String xml) throws Exception
    {
        final List<String> events = new ArrayList<>();
        DefaultHandler2 h = new DefaultHandler2() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a) { events.add(qn); }
            @Override
            public void startEntity(String name) { events.add("entity:"+name); }
            @Override
            public void skippedEntity(String name) { events.add("skipped:"+name); }
            @Override
            public void error(SAXParseException e) { events.add("error"); }
        };
        r.setContentHandler(h);
        r.setErrorHandler(h);
        r.setProperty("http://xml.org/sax/properties/lexical-handler", lexical ? h : null);
        r.parse(source(xml));
        return events;
    }

    // External entities are read when validating, unless disabled
    @Test
    public void testValidatingExternalEntity() throws Exception
    {
        final String XML = "<!DOCTYPE root [<!ELEMENT root (#PCDATA)>"
                +"<!ENTITY ext SYSTEM 'http://example.com/ext.xml'>]><root>&ext;</root>";
        for (boolean validating : new boolean[] { false, true }) {
            for (boolean external : new boolean[] { false, true }) {
                final List<String> resolved = new ArrayList<>();
                SAXParserFactory spf = new WstxSAXParserFactory();
                spf.setValidating(validating);
                spf.setFeature("http://xml.org/sax/features/external-general-entities", external);
                XMLReader r = spf.newSAXParser().getXMLReader();
                r.setEntityResolver((publicId, systemId) -> {
                    resolved.add(systemId);
                    return source("text");
                });
                InputSource src = source(XML);
                src.setSystemId("http://example.com/doc.xml");
                try {
                    r.parse(src);
                } catch (SAXException e) { // may fail if support disabled
                    assertFalse("Should not fail: "+e.getMessage(), external);
                }
                assertEquals("validating="+validating+", external="+external,
                        (validating && external) ? 1 : 0, resolved.size());
            }
        }
    }

    // Settings of the factory passed must be retained
    @Test
    public void testExistingInputFactory() throws Exception
    {
        WstxInputFactory f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        f.setProperty(XMLInputFactory.IS_VALIDATING, true);
        SAXParserFactory spf = new WstxSAXParserFactory(f);
        verifyNamespaceAware(spf, false);
        verifyValidating(spf, true);
    }

    // Must be the same for factory and parser
    @Test
    public void testNamespacePrefixes() throws Exception
    {
        for (boolean ns : new boolean[] { true, false }) {
            for (boolean prefixes : new boolean[] { true, false }) {
                SAXParserFactory spf = new WstxSAXParserFactory();
                spf.setNamespaceAware(ns);
                spf.setFeature(FEAT_NS_PREFIXES, prefixes);
                String desc = "namespaces="+ns+", namespace-prefixes="+prefixes;
                boolean exp = prefixes || !ns;
                assertEquals(desc, exp, spf.getFeature(FEAT_NS_PREFIXES));
                assertEquals(desc, exp, spf.newSAXParser().getXMLReader().getFeature(FEAT_NS_PREFIXES));
            }
        }
    }

    private void verifyNamespaceAware(SAXParserFactory spf, boolean state) throws Exception
    {
        assertEquals(state, spf.isNamespaceAware());
        assertEquals(state, spf.getFeature(FEAT_NS));
        SAXParser p = spf.newSAXParser();
        assertEquals(state, p.isNamespaceAware());

        final List<String> uris = new ArrayList<>();
        p.parse(source("<root xmlns='urn:def'/>"), new DefaultHandler() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a) {
                uris.add(uri);
            }
        });
        assertEquals(Arrays.asList(state ? "urn:def" : ""), uris);
    }

    private void verifyValidating(SAXParserFactory spf, boolean state) throws Exception
    {
        assertEquals(state, spf.isValidating());
        assertEquals(state, spf.getFeature(FEAT_VALIDATION));
        SAXParser p = spf.newSAXParser();
        assertEquals(state, p.isValidating());

        final String XML = "<!DOCTYPE root [<!ELEMENT root EMPTY>]><root><leaf/></root>";
        final List<SAXParseException> errors = new ArrayList<>();
        p.parse(source(XML), new DefaultHandler() {
            @Override
            public void error(SAXParseException e) { errors.add(e); }
        });
        assertEquals(state, !errors.isEmpty());
        if (state) {
            verifyException(errors.get(0), "leaf");
        }
    }

    private static InputSource source(String xml) {
        return new InputSource(new StringReader(xml));
    }
}
