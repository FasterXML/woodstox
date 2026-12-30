package wstxtest.sax;

import java.io.StringReader;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;

import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;

import com.ctc.wstx.sax.WstxSAXParserFactory;
import com.ctc.wstx.stax.WstxInputFactory;

import wstxtest.BaseWstxTest;
import wstxtest.sax.TestBasicSax.MyHandler;
import org.junit.jupiter.api.Test;

public class TestSaxProperties extends BaseWstxTest
{
    private final static String EXTERNAL_GENERAL_ENTITIES = "http://xml.org/sax/features/external-general-entities";

    private final static String EXTERNAL_PARAMETER_ENTITIES = "http://xml.org/sax/features/external-parameter-entities";

    /**
     * Document that pulls in an external parameter entity from the internal DTD
     * subset. The referenced file really does exist and declares a defaulted
     * attribute, so that:
     *<ul>
     * <li>a successful parse is observable ({@code MyHandler._attrs} becomes 1
     *   only if the external subset was actually read), and
     *  </li>
     * <li>a failed parse can only be due to the feature being disabled, not due
     *   to the system id being unresolvable
     *  </li>
     *</ul>
     */
    private static String docWithExternalPE() {
        String systemId = externalDtdSystemId();
        return "<!DOCTYPE root [ <!ENTITY % pe SYSTEM \""+systemId+"\"> %pe; ]><root />";
    }

    /**
     * Document whose DOCTYPE references the same external file as its
     * external subset (no entity references involved).
     */
    private static String docWithExternalSubset() {
        String systemId = externalDtdSystemId();
        return "<!DOCTYPE root SYSTEM \""+systemId+"\"><root />";
    }

    private static String externalDtdSystemId() {
        return TestSaxProperties.class.getResource("external-pe.dtd").toString();
    }

    private void verifyExternalSubsetRead(SAXParser sp) throws Exception
    {
        MyHandler h = new MyHandler();
        sp.parse(new InputSource(new StringReader(docWithExternalSubset())), h);
        assertEquals("Should have defaulted attribute from external subset", 1, h._attrs);
    }

    private void verifyExternalSubsetDenied(XMLReader r) throws Exception
    {
        r.setContentHandler(new MyHandler());
        try {
            r.parse(new InputSource(new StringReader(docWithExternalSubset())));
            fail("Should not fetch external DTD subset");
        } catch (SAXException e) {
            verifyException(e, "not allowed");
            verifyException(e, XMLConstants.ACCESS_EXTERNAL_DTD);
        }
    }

    // [woodstox-core#77]: Don't barf on "secure processing" setting
    @Test
    public void testSecureProcessingFactory() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();        

        // default setting is `false`
        assertFalse(f.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));

        // but may change
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        assertTrue(f.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));

        // as well as revert
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, false);
        assertFalse(f.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));
    }

    @Test
    public void testSecureProcessingReader() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();        
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        SAXParser sp = f.newSAXParser();

        // 13-Jul-2019, tatu: as far as I can see, there is no way to set or get
        //    feature setting via parser instance (only "properties", not "features",
        //    accessible). So... can't verify or change
//        assertNull(sp.getProperty(XMLConstants.FEATURE_SECURE_PROCESSING));


        // so let's simply check that basic parsing still works:
        MyHandler h = new MyHandler();
        InputSource src = new InputSource(new StringReader("<root></root>"));
        sp.parse(src, h);
    }

    // Same feature is settable via the XMLReader the parser exposes
    @Test
    public void testSecureProcessingXmlReader() throws Exception
    {
        XMLReader r = new WstxSAXParserFactory().newSAXParser().getXMLReader();

        assertFalse(r.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));
        r.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        assertTrue(r.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));
        r.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, false);
        assertFalse(r.getFeature(XMLConstants.FEATURE_SECURE_PROCESSING));
    }

    // Positive control for the two tests below: with the feature left at its
    // default, the external parameter entity really is resolved and the
    // declarations it contains take effect
    @Test
    public void testExternalParameterEntitiesEnabled() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();

        // enabled by default, like external general entities
        assertTrue(f.getFeature(EXTERNAL_PARAMETER_ENTITIES));
        assertTrue(f.getFeature(EXTERNAL_GENERAL_ENTITIES));

        MyHandler h = new MyHandler();
        f.newSAXParser().parse(new InputSource(new StringReader(docWithExternalPE())), h);

        assertEquals("Should have parsed the root element", 1, h._elems);
        // and the defaulted attribute only exists if the external subset was read
        assertEquals("Should have defaulted attribute from external parameter entity",
                1, h._attrs);
    }

    @Test
    public void testExternalParameterEntitiesFactory() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();

        // enabled by default, like external general entities
        assertTrue(f.getFeature(EXTERNAL_PARAMETER_ENTITIES));

        f.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
        assertFalse(f.getFeature(EXTERNAL_PARAMETER_ENTITIES));
        assertFalse(f.getFeature(EXTERNAL_GENERAL_ENTITIES));

        try {
            f.newSAXParser().parse(new InputSource(new StringReader(docWithExternalPE())),
                    new MyHandler());
            fail("Should not resolve external parameter entity");
        } catch (SAXException e) {
            verifyException(e, "isSupportingExternalEntities");
        }
    }

    // DTD cached by a parser that read external parameter entities must not be
    // used by another one (of the same factory) that does not support them
    @Test
    public void testExternalParameterEntitiesNotFromCachedDtd() throws Exception
    {
        final String doc = "<!DOCTYPE root SYSTEM \""
                +getClass().getResource("external-subset-with-pe.dtd")+"\"><root />";
        WstxSAXParserFactory f = new WstxSAXParserFactory();
        MyHandler h = new MyHandler();
        f.newSAXParser().parse(new InputSource(new StringReader(doc)), h);
        assertEquals("Should have defaulted attribute from external parameter entity",
                1, h._attrs);

        XMLReader r = f.newSAXParser().getXMLReader();
        r.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
        r.setContentHandler(new MyHandler());
        try {
            r.parse(new InputSource(new StringReader(doc)));
            fail("Should not resolve external parameter entity");
        } catch (SAXException e) {
            verifyException(e, "isSupportingExternalEntities");
        }
    }

    // Positive control: without secure processing the external subset is
    // read and its defaulted attribute applied
    @Test
    public void testExternalSubsetEnabled() throws Exception
    {
        verifyExternalSubsetRead(new WstxSAXParserFactory().newSAXParser());
    }

    // With secure processing enabled, external DTD access is restricted
    // (like the JDK parsers), so the external subset is not fetched
    @Test
    public void testSecureProcessingDeniesExternalSubset() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);

        verifyExternalSubsetDenied(f.newSAXParser().getXMLReader());
    }

    // Parsers of a factory share DTD cache: must not be a way around restriction
    @Test
    public void testSecureProcessingDeniesCachedExternalSubset() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();
        verifyExternalSubsetRead(f.newSAXParser());

        XMLReader r = f.newSAXParser().getXMLReader();
        r.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        verifyExternalSubsetDenied(r);
    }

    // Explicit setting must survive copying of settings from factory to parser
    @Test
    public void testSecureProcessingRetainsFactoryExternalDtdAccess() throws Exception
    {
        WstxInputFactory staxF = new WstxInputFactory();
        staxF.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "file");
        XMLReader r = new WstxSAXParserFactory(staxF).newSAXParser().getXMLReader();
        r.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        assertEquals("file", r.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));
    }

    // Redirecting to a local copy is fine; not resolving is same as no resolver
    @Test
    public void testSecureProcessingWithEntityResolver() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);

        XMLReader r = f.newSAXParser().getXMLReader();
        MyHandler h = new MyHandler();
        r.setContentHandler(h);
        r.setEntityResolver((pubId, sysId) -> new InputSource(externalDtdSystemId()));
        r.parse(new InputSource(new StringReader(
                "<!DOCTYPE root SYSTEM \"http://localhost/no-such.dtd\"><root />")));
        assertEquals("Should have defaulted attribute from local copy", 1, h._attrs);

        r = f.newSAXParser().getXMLReader();
        r.setEntityResolver((pubId, sysId) -> null);
        verifyExternalSubsetDenied(r);
    }

    // With secure processing, access may be re-allowed with the standard JAXP property
    @Test
    public void testSecureProcessingAllowsExplicitExternalDtdAccess() throws Exception
    {
        WstxSAXParserFactory f = new WstxSAXParserFactory();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        SAXParser sp = f.newSAXParser();
        assertEquals("", sp.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));

        sp.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "file");
        assertEquals("file", sp.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));
        verifyExternalSubsetRead(sp);
    }

    // Property may also be used on its own, via XMLReader
    @Test
    public void testAccessExternalDtdXmlReader() throws Exception
    {
        XMLReader r = new WstxSAXParserFactory().newSAXParser().getXMLReader();
        assertEquals("all", r.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));

        for (Object invalid : new Object[] { null, Boolean.TRUE }) {
            try {
                r.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, invalid);
                fail("Should not accept value: "+invalid);
            } catch (SAXNotSupportedException e) {
                verifyException(e, "expected String value");
            }
        }

        r.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        verifyExternalSubsetDenied(r);
    }

    @Test
    public void testExternalParameterEntitiesXmlReader() throws Exception
    {
        XMLReader r = new WstxSAXParserFactory().newSAXParser().getXMLReader();

        assertTrue(r.getFeature(EXTERNAL_PARAMETER_ENTITIES));

        r.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
        assertFalse(r.getFeature(EXTERNAL_PARAMETER_ENTITIES));
        assertFalse(r.getFeature(EXTERNAL_GENERAL_ENTITIES));

        r.setContentHandler(new MyHandler());
        try {
            r.parse(new InputSource(new StringReader(docWithExternalPE())));
            fail("Should not resolve external parameter entity");
        } catch (SAXException e) {
            verifyException(e, "isSupportingExternalEntities");
        }
    }
}
