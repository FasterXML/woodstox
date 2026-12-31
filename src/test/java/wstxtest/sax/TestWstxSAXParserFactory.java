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
import org.xml.sax.helpers.DefaultHandler;

import com.ctc.wstx.sax.WstxSAXParserFactory;
import com.ctc.wstx.stax.WstxInputFactory;

import wstxtest.BaseWstxTest;

/**
 * Tests for configuring {@link WstxSAXParserFactory}, both using standard JAXP
 * setter and matching SAX feature.
 */
public class TestWstxSAXParserFactory extends BaseWstxTest
{
    private final static String FEAT_NS = "http://xml.org/sax/features/namespaces";
    private final static String FEAT_NS_PREFIXES = "http://xml.org/sax/features/namespace-prefixes";

    @Test
    public void testDefaults() throws Exception
    {
        SAXParserFactory spf = new WstxSAXParserFactory();
        verifyNamespaceAware(spf, true);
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

    // Settings of the factory passed must be retained
    @Test
    public void testExistingInputFactory() throws Exception
    {
        WstxInputFactory f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        SAXParserFactory spf = new WstxSAXParserFactory(f);
        verifyNamespaceAware(spf, false);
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

    private static InputSource source(String xml) {
        return new InputSource(new StringReader(xml));
    }
}
