package stax2.dtd;

import java.io.*;
import java.net.URL;

import javax.xml.XMLConstants;
import javax.xml.stream.*;
import javax.xml.transform.stream.StreamSource;

import org.codehaus.stax2.*;

import stax2.BaseStax2Test;
import org.junit.jupiter.api.Test;

/**
 * Unit tests that verify that external DTD subsets are properly
 * referenced and accessed when using various input factory methods
 * that give enough information to reference relative paths (or explicitly
 * pass the whole path)
 */
public class TestExternalDTD
    extends BaseStax2Test
{
    final String EXTERNAL_FILENAME1 = "external1.xml";
    final String EXTERNAL_FILENAME2 = "external2.xml";

    final static String DTD1 = "external.dtd";

    final String EXTERNAL_XML1 =
        "<!DOCTYPE root SYSTEM 'external.dtd'>"
        +"<root>&simpleEntity;</root>"
        ;

    final String EXTERNAL_XML2 =
        "<!DOCTYPE root PUBLIC '//some//public//id' 'external.dtd'>"
        +"<root>&simpleEntity;</root>"
        ;

    final String SIMPLE_EXT_ENTITY_TEXT = "simple textual content";

    /**
     * This tests the basic dereferencing when giving an input stream
     * and system id (to use for figuring out the base); basic Stax 1.0
     * feature
     */
    @Test
    public void testStreamWithSystemId()
        throws IOException, XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            String sysId = constructSystemId(resolveFile(filename));
            String XML = (i == 0) ? EXTERNAL_XML1 : EXTERNAL_XML2;
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;
            try {
                sr = f.createXMLStreamReader(sysId, utf8StreamFromString(XML));
            } catch (XMLStreamException xse) {
                fail("Failed to construct a SystemID-based stream reader: "+xse);
                return; // never gets here
            }
            try {
                assertTokenType(DTD, sr.next());
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(CHARACTERS, sr.next());
                assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
                assertTokenType(END_ELEMENT, sr.next());
            } catch (XMLStreamException xse) {
                fail("Failed to process content using SystemID-based stream reader: "+xse);
            }
        }
    }

    /**
     * This tests the basic dereferencing when giving a Reader
     * and system id (to use for figuring out the base); basic Stax 1.0
     * feature
     */
    @Test
    public void testReaderWithSystemId()
        throws IOException, XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            String sysId = constructSystemId(resolveFile(filename));
            String XML = (i == 0) ? EXTERNAL_XML1 : EXTERNAL_XML2;
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;
            try {
                sr = f.createXMLStreamReader(sysId, new StringReader(XML));
            } catch (XMLStreamException xse) {
                fail("Failed to construct a SystemID-based String reader: "+xse);
                return; // never gets here
            }
            try {
                assertTokenType(DTD, sr.next());
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(CHARACTERS, sr.next());
                assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
                assertTokenType(END_ELEMENT, sr.next());
            } catch (XMLStreamException xse) {
                fail("Failed to process content using SystemID-based String reader: "+xse);
            }
        }
    }

    /**
     * This tests the basic dereferencing when giving an stream source
     * with both system id and input source; Stax 1.0 feature.
     */
    @Test
    public void testStreamWithStreamSource()
        throws IOException, XMLStreamException
    {
        // First, using input source + sys id:
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            String sysId = constructSystemId(resolveFile(filename));
            String XML = (i == 0) ? EXTERNAL_XML1 : EXTERNAL_XML2;
            StreamSource src = new StreamSource(utf8StreamFromString(XML), sysId);
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;
            try {
                sr = f.createXMLStreamReader(src);
            } catch (XMLStreamException xse) {
                fail("Failed to construct a StreamSource-based stream reader: "+xse);
                return; // never gets here
            }
            try {
                assertTokenType(DTD, sr.next());
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(CHARACTERS, sr.next());
                assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
                assertTokenType(END_ELEMENT, sr.next());
            } catch (XMLStreamException xse) {
                fail("Failed to process content using StreamSource-based stream reader: "+xse);
            }
        }

        // Then just passing File:
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            File file = resolveFile(filename);
            StreamSource src = new StreamSource(file);            
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;
            try {
                sr = f.createXMLStreamReader(src);
            } catch (XMLStreamException xse) {
                fail("Failed to construct a StreamSource/file-based stream reader: "+xse);
                return; // never gets here
            }
            try {
                assertTokenType(DTD, sr.next());
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(CHARACTERS, sr.next());
                assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
                assertTokenType(END_ELEMENT, sr.next());
            } catch (XMLStreamException xse) {
                fail("Failed to process content using StreamSource/file-based stream reader: "+xse);
            }
        }
    }

    /**
     * Deref'ing with Stax2 factory method that takes a {@link java.net.URL}.
     */
    @Test
    public void testURL()
        throws IOException, XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            URL src = resolveFile(filename).toURI().toURL();
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;

            try {
                sr = f.createXMLStreamReader(src);
            } catch (XMLStreamException xse) {
                fail("Failed to construct an URL-based stream reader: "+xse);
                return; // never gets here
            }
            assertTokenType(DTD, sr.next());
            assertTokenType(START_ELEMENT, sr.next());
            assertTokenType(CHARACTERS, sr.next());
            assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
            assertTokenType(END_ELEMENT, sr.next());
        }
    }

    /**
     * Deref'ing with Stax2 factory method that takes a {@link java.io.File}
     */
    @Test
    public void testFile()
        throws IOException, XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            String filename = (i == 0) ? EXTERNAL_FILENAME1 : EXTERNAL_FILENAME2;
            File file = resolveFile(filename);
            XMLInputFactory2 f = getFactory();
            XMLStreamReader sr;
            try {
                sr = f.createXMLStreamReader(file);
            } catch (XMLStreamException xse) {
                fail("Failed to construct a file-based stream reader: "+xse);
                return; // never gets here
            }
            assertTokenType(DTD, sr.next());
            assertTokenType(START_ELEMENT, sr.next());
            assertTokenType(CHARACTERS, sr.next());
            assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
            assertTokenType(END_ELEMENT, sr.next());
        }
    }

    @Test
    public void testAccessExternalDtdDeniesFileProtocol()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");

        verifyExternalDtdDenied(f);
    }

    @Test
    public void testAccessExternalDtdAllowsFileProtocol()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, " \nfile\t ");

        verifyExternalDtdRead(f);
    }

    // Allow-list contains a different protocol than the URL Woodstox is
    // about to fetch — access should be denied.
    @Test
    public void testAccessExternalDtdDeniesProtocolMismatch()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "http");

        verifyExternalDtdDenied(f);
    }

    // Allow-list tokens are case-insensitive vs. URL protocols.
    @Test
    public void testAccessExternalDtdIsCaseInsensitive()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "FILE");

        verifyExternalDtdRead(f);
    }

    // The "all" token short-circuits regardless of other entries in the list.
    @Test
    public void testAccessExternalDtdAllTokenShortCircuits()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "bogus, all");

        verifyExternalDtdRead(f);
    }

    // Enabling FEATURE_SECURE_PROCESSING restricts external DTD access
    // (same as the JDK: access list becomes empty), so the external subset
    // referenced from DOCTYPE must not be fetched.
    @Test
    public void testSecureProcessingDeniesExternalDtd()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.TRUE);
        assertEquals("", f.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));

        verifyExternalDtdDenied(f);
    }

    // ... but an explicit allow-list set after enabling secure processing
    // still re-opens access to the listed protocols.
    @Test
    public void testSecureProcessingAllowsExplicitExternalDtdAccess()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.TRUE);
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "file");
        assertEquals("file", f.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));

        verifyExternalDtdRead(f);
    }

    // Explicit allow-list is retained regardless of the order of calls
    @Test
    public void testSecureProcessingRetainsEarlierExternalDtdAccess()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "file");
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.TRUE);
        assertEquals("file", f.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));
        verifyExternalDtdRead(f);

        // and is not lost when disabling either
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.FALSE);
        assertEquals("file", f.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));
    }

    @Test
    public void testDisablingSecureProcessingRestoresExternalDtdAccess()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.TRUE);
        f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.FALSE);
        assertEquals("all", f.getProperty(XMLConstants.ACCESS_EXTERNAL_DTD));
        verifyExternalDtdRead(f);
    }

    // DTD cached while access was allowed must not be used once it is not
    @Test
    public void testAccessExternalDtdDeniesCachedDtd()
        throws IOException, XMLStreamException
    {
        XMLInputFactory2 f = getFactory();
        verifyExternalDtdRead(f);
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        verifyExternalDtdDenied(f);
    }

    // Locations returned by application's own resolver are trusted with secure
    // processing, unless access has been explicitly restricted
    @Test
    public void testSecureProcessingAllowsResolvedExternalDtd()
        throws IOException, XMLStreamException
    {
        File dtd = resolveFile(DTD1);
        Object[] locations = {
                dtd, dtd.toURI().toURL(), new StreamSource(dtd.toURI().toString())
        };
        for (Object location : locations) {
            XMLInputFactory2 f = getFactory();
            f.setXMLResolver((pubId, sysId, baseURI, ns) -> location);
            f.setProperty(XMLConstants.FEATURE_SECURE_PROCESSING, Boolean.TRUE);
            verifyExternalDtdRead(f);

            f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            verifyExternalDtdDenied(f);
        }
    }

    // Support for external entities may also be changed via reader, after its
    // construction: cached DTD must match the current setting
    @Test
    public void testCachedDtdWithEntitySupportChangedViaReader()
        throws IOException, XMLStreamException
    {
        final String sysId = getClass().getResource("/wstxtest/sax/external-subset-with-pe.dtd").toString();
        final String doc = "<!DOCTYPE root SYSTEM '"+sysId+"'><root />";

        // First: DTD cached with support enabled, then disabled via reader
        XMLInputFactory2 f = getFactory();
        assertEquals(1, attrCountOfRoot(f.createXMLStreamReader(new StringReader(doc))));
        XMLStreamReader2 sr = (XMLStreamReader2) f.createXMLStreamReader(new StringReader(doc));
        sr.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        verifyExternalEntityDenied(sr);

        // Then: enabled via reader, must not affect readers with support disabled
        f = getFactory();
        setSupportExternalEntities(f, false);
        sr = (XMLStreamReader2) f.createXMLStreamReader(new StringReader(doc));
        sr.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.TRUE);
        assertEquals(1, attrCountOfRoot(sr));
        verifyExternalEntityDenied(f.createXMLStreamReader(new StringReader(doc)));
    }

    /*
    ////////////////////////////////////////
    // Private methods
    ////////////////////////////////////////
     */

    private void verifyExternalDtdRead(XMLInputFactory2 f)
        throws IOException, XMLStreamException
    {
        String sysId = constructSystemId(resolveFile(EXTERNAL_FILENAME1));
        XMLStreamReader sr = f.createXMLStreamReader(sysId, utf8StreamFromString(EXTERNAL_XML1));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertEquals(SIMPLE_EXT_ENTITY_TEXT, getAndVerifyText(sr));
        assertTokenType(END_ELEMENT, sr.next());
    }

    private void verifyExternalDtdDenied(XMLInputFactory2 f)
        throws IOException, XMLStreamException
    {
        String sysId = constructSystemId(resolveFile(EXTERNAL_FILENAME1));
        XMLStreamReader sr = f.createXMLStreamReader(sysId, utf8StreamFromString(EXTERNAL_XML1));
        try {
            while (sr.hasNext()) {
                sr.next();
            }
            fail("Expected external DTD access to be denied");
        } catch (XMLStreamException e) {
            verifyException(e, DTD1);
            verifyException(e, "not allowed");
            verifyException(e, XMLConstants.ACCESS_EXTERNAL_DTD);
        }
    }

    private int attrCountOfRoot(XMLStreamReader sr) throws XMLStreamException
    {
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        return sr.getAttributeCount();
    }

    private void verifyExternalEntityDenied(XMLStreamReader sr)
    {
        try {
            attrCountOfRoot(sr);
            fail("Should not resolve external parameter entity");
        } catch (XMLStreamException e) {
            verifyException(e, XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES);
        }
    }

    private XMLInputFactory2 getFactory()
        throws XMLStreamException
    {
        // New factory each time, so DTD cache is not shared between tests
        XMLInputFactory2 f = getNewInputFactory();
        // Need to support all entities
        setReplaceEntities(f, true);
        setSupportExternalEntities(f, true);
        // Need dtd support but not validation
        setSupportDTD(f, true);
        setValidating(f, false);
        // And to make test robust, coalescing
        setCoalescing(f, true);
        return f;
    }

    /**
     * Could/should make this more robust (refer as a resource via
     * class loader or such), but for now this should work:
     */
    private File resolveFile(String relName)
        throws IOException
    {
    	// not good -- fragile... but has to do for now
        File f = new File("src");
        f = new File(f, "test");
        f = new File(f, "java");
        f = new File(f, "stax2");
        f = new File(f, "stream");
        f = new File(f, relName);
        return f.getAbsoluteFile();
    }

    private String constructSystemId(File f)
    {
        return f.getAbsolutePath();
    }

    private InputStream utf8StreamFromString(String str)
        throws java.io.UnsupportedEncodingException
    {
        byte[] bytes = str.getBytes("UTF-8");
        return new ByteArrayInputStream(bytes);
    }
}
