package wstxtest.sax;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import org.xml.sax.*;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.ext.Locator2;
import org.xml.sax.helpers.DefaultHandler;

import com.ctc.wstx.sax.WstxSAXParser;
import com.ctc.wstx.stax.WstxInputFactory;

import wstxtest.BaseWstxTest;

/**
 * Tests for parts of {@link WstxSAXParser} beyond basic content events:
 * configuration, {@code Attributes2} and {@code Locator2} access,
 * DTD declaration events, SAX1 support, and error reporting.
 */
@SuppressWarnings("deprecation")
public class TestWstxSAXParser extends BaseWstxTest
{
    private final static String FEATURE_BASE = "http://xml.org/sax/features/";
    private final static String PROPERTY_BASE = "http://xml.org/sax/properties/";

    /** System id for documents with relative references */
    private final static String BASE_ID = "http://example.com/dir/doc.xml";

    private final static String PROP_LEXICAL = PROPERTY_BASE+"lexical-handler";
    private final static String PROP_DECL = PROPERTY_BASE+"declaration-handler";

    /*
    ///////////////////////////////////////////////////////////
    // Configuration
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testModifiableFeatures() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        for (String name : new String[] { "external-general-entities", "namespaces",
                "namespace-prefixes", "validation" }) {
            for (boolean state : new boolean[] { true, false, true }) {
                p.setFeature(FEATURE_BASE+name, state);
                assertEquals(name, state, p.getFeature(FEATURE_BASE+name));
            }
        }
        assertTrue(p.isNamespaceAware());
        assertTrue(p.isValidating());
        p.setFeature(FEATURE_BASE+"namespaces", false);
        p.setFeature(FEATURE_BASE+"validation", false);
        assertFalse(p.isNamespaceAware());
        assertFalse(p.isValidating());
    }

    // "namespace-prefixes" disabled by default; but without namespace support
    // declarations are always reported as attributes, regardless of setting
    @Test
    public void testNamespacePrefixesFeature() throws Exception
    {
        verifyNamespacePrefixes(true, null, false);
        verifyNamespacePrefixes(true, false, false);
        verifyNamespacePrefixes(true, true, true);
        verifyNamespacePrefixes(false, null, true);
        verifyNamespacePrefixes(false, false, true);
        verifyNamespacePrefixes(false, true, true);
    }

    private void verifyNamespacePrefixes(boolean ns, Boolean prefixes, boolean exp) throws Exception
    {
        final String desc = "namespaces="+ns+", namespace-prefixes="+prefixes;
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"namespaces", ns);
        if (prefixes != null) {
            p.setFeature(FEATURE_BASE+"namespace-prefixes", prefixes);
        }
        assertEquals(desc, ns, p.getFeature(FEATURE_BASE+"namespaces"));
        assertEquals(desc, exp, p.getFeature(FEATURE_BASE+"namespace-prefixes"));

        // and value must match what is actually reported
        assertEquals(desc, Collections.singletonList(exp ? 2 : 1), attributeCounts(p));
    }

    // Parses document with one attribute, one namespace declaration; returns
    // number of attributes reported for each start element
    private List<Integer> attributeCounts(WstxSAXParser p) throws Exception
    {
        final List<Integer> counts = new ArrayList<>();
        p.setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a) {
                counts.add(a.getLength());
            }
        });
        p.parse(source("<root xmlns='urn:def' attr='x'/>"));
        return counts;
    }

    @Test
    public void testReadOnlyFeatures() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        for (String name : new String[] { "is-standalone", "use-attributes2",
                "use-locator2", "use-entity-resolver2", "xml-1.1" }) {
            try {
                p.setFeature(FEATURE_BASE+name, true);
                fail("Should not be able to change feature '"+name+"'");
            } catch (SAXNotSupportedException e) {
                verifyException(e, "read-only");
            }
        }
        assertFalse(p.getFeature(FEATURE_BASE+"is-standalone"));
        assertTrue(p.getFeature(FEATURE_BASE+"use-attributes2"));
        assertTrue(p.getFeature(FEATURE_BASE+"use-locator2"));
        assertTrue(p.getFeature(FEATURE_BASE+"use-entity-resolver2"));
        assertTrue(p.getFeature(FEATURE_BASE+"xml-1.1"));
    }

    // Features for which only one of the values is supported
    @Test
    public void testFixedValueFeatures() throws Exception
    {
        verifyFixedFeature("string-interning", true);
        verifyFixedFeature("xmlns-uris", true);
        verifyFixedFeature("unicode-normalization-checking", false);
    }

    private void verifyFixedFeature(String name, boolean value) throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+name, value);
        assertEquals(name, value, p.getFeature(FEATURE_BASE+name));
        try {
            p.setFeature(FEATURE_BASE+name, !value);
            fail("Should not be able to change feature '"+name+"'");
        } catch (SAXNotSupportedException e) {
            verifyException(e, "invalid value");
        }
        assertEquals(name, value, p.getFeature(FEATURE_BASE+name));
    }

    @Test
    public void testUnknownFeatureAndProperty() throws Exception
    {
        final String NAME = "http://example.com/no-such-thing";
        WstxSAXParser p = new WstxSAXParser();
        verifyFailure(SAXNotRecognizedException.class, NAME,
                () -> p.getFeature(NAME));
        verifyFailure(SAXNotRecognizedException.class, NAME,
                () -> p.setFeature(NAME, true));
        verifyFailure(SAXNotRecognizedException.class, NAME,
                () -> p.getProperty(NAME));
        verifyFailure(SAXNotRecognizedException.class, NAME,
                () -> p.setProperty(NAME, "x"));
    }

    @Test
    public void testProperties() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        DefaultHandler2 h = new DefaultHandler2();
        assertNull(p.getProperty(PROP_LEXICAL));
        assertNull(p.getProperty(PROP_DECL));
        p.setProperty(PROP_LEXICAL, h);
        p.setProperty(PROP_DECL, h);
        assertSame(h, p.getProperty(PROP_LEXICAL));
        assertSame(h, p.getProperty(PROP_DECL));

        for (String name : new String[] { "document-xml-version", "dom-node", "xml-string" }) {
            assertNull(p.getProperty(PROPERTY_BASE+name));
            try {
                p.setProperty(PROPERTY_BASE+name, "1.0");
                fail("Should not be able to change property '"+name+"'");
            } catch (SAXNotSupportedException e) {
                verifyException(e, "read-only");
            }
        }

        p.parse(source("<?xml version='1.1' standalone='yes'?><root/>"));
        assertEquals("1.1", p.getProperty(PROPERTY_BASE+"document-xml-version"));
        assertTrue(p.getFeature(FEATURE_BASE+"is-standalone"));
    }

    // Handlers passed to parse() must not replace ones set explicitly
    @Test
    public void testExplicitHandlersRetained() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        Recorder explicit = new Recorder();
        p.setContentHandler(explicit);
        p.setDTDHandler(explicit);
        p.setEntityResolver(explicit);
        p.setErrorHandler(explicit);

        Recorder other = new Recorder();
        p.parse(source("<root/>"), other);
        p.parse(source("<root/>"), new HandlerBase());

        assertSame(explicit, p.getContentHandler());
        assertSame(explicit, p.getDTDHandler());
        assertSame(explicit, p.getEntityResolver());
        assertSame(explicit, p.getErrorHandler());
        assertEquals(Collections.<String>emptyList(), other.events);
        assertEquals(Arrays.asList("start(root)", "end(root)", "start(root)", "end(root)"),
                explicit.events);
    }

    /*
    ///////////////////////////////////////////////////////////
    // Attributes2, Locator2
    ///////////////////////////////////////////////////////////
     */

    private final static String ATTR_DOC = "<!DOCTYPE root [\n"
            +"<!ELEMENT root ANY>\n"
            +"<!ATTLIST root id ID #IMPLIED type (a|b) 'b'>\n"
            +"]>\n"
            +"<root xmlns='urn:def' xmlns:p='urn:p' id='x1' p:attr='v'/>";

    @Test
    public void testAttributes() throws Exception
    {
        final boolean[] called = new boolean[1];
        WstxSAXParser p = new WstxSAXParser();
        // before parsing nothing should be found
        assertEquals(-1, p.getIndex("id"));
        assertEquals(-1, p.getIndex("", "id"));

        p.setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a0) {
                called[0] = true;
                Attributes2 a = (Attributes2) a0;
                assertEquals(3, a.getLength());

                int ix = a.getIndex("urn:p", "attr");
                assertTrue(ix >= 0);
                assertEquals("attr", a.getLocalName(ix));
                assertEquals("p:attr", a.getQName(ix));
                assertEquals("urn:p", a.getURI(ix));
                assertEquals("v", a.getValue(ix));
                assertEquals("v", a.getValue("urn:p", "attr"));
                assertTrue(a.isSpecified("urn:p", "attr"));

                ix = a.getIndex("id");
                assertEquals("id", a.getQName(ix));
                assertEquals("", a.getURI(ix));
                assertEquals("ID", a.getType(ix));
                assertEquals("ID", a.getType("id"));
                assertEquals("x1", a.getValue("id"));
                assertTrue(a.isSpecified("id"));

                // Defaulted; and enumerated type to be reported as NMTOKEN
                assertEquals("NMTOKEN", a.getType("type"));
                assertEquals("b", a.getValue("type"));
                assertFalse(a.isSpecified("type"));

                assertEquals(-1, a.getIndex("nosuch"));
                assertNull(a.getValue("nosuch"));
                assertNull(a.getType("urn:p", "nosuch"));
                verifyFailure(IllegalArgumentException.class, "nosuch",
                        () -> a.isSpecified("nosuch"));
                verifyFailure(IllegalArgumentException.class, "nosuch",
                        () -> a.isSpecified("urn:p", "nosuch"));
                verifyNoAttribute(a, -1);
                verifyNoAttribute(a, 3);
            }
        });
        p.parse(source(ATTR_DOC));
        assertTrue(called[0]);
    }

    // With "namespace-prefixes", declarations are reported after real attributes
    @Test
    public void testAttributesWithNsPrefixes() throws Exception
    {
        final Map<String,String> decls = new TreeMap<>();
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"namespace-prefixes", true);
        p.setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a0) {
                Attributes2 a = (Attributes2) a0;
                assertEquals(5, a.getLength());
                for (int i = 3; i < 5; ++i) {
                    assertEquals(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, a.getURI(i));
                    assertEquals("CDATA", a.getType(i));
                    assertTrue(a.isSpecified(i));
                    assertTrue(a.isDeclared(i));
                    decls.put(a.getQName(i)+"/"+a.getLocalName(i), a.getValue(i));
                }
                verifyNoAttribute(a, 5);
            }
        });
        p.parse(source(ATTR_DOC));

        Map<String,String> exp = new TreeMap<>();
        exp.put("xmlns/xmlns", "urn:def");
        exp.put("xmlns:p/p", "urn:p");
        assertEquals(exp, decls);
    }

    // Declarations must not be reported after disabling the feature for a reused parser
    @Test
    public void testNsPrefixesDisabledOnReuse() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        for (boolean state : new boolean[] { true, false, true }) {
            p.setFeature(FEATURE_BASE+"namespace-prefixes", state);
            assertEquals(Collections.singletonList(state ? 2 : 1), attributeCounts(p));
        }
    }

    private void verifyNoAttribute(Attributes2 a, int index)
    {
        assertNull(a.getLocalName(index));
        assertNull(a.getQName(index));
        assertNull(a.getURI(index));
        assertNull(a.getType(index));
        assertNull(a.getValue(index));
        verifyFailure(IllegalArgumentException.class, "No attribute with index",
                () -> a.isSpecified(index));
        verifyFailure(IllegalArgumentException.class, "No attribute with index",
                () -> a.isDeclared(index));
    }

    @Test
    public void testLocator() throws Exception
    {
        final List<String> locs = new ArrayList<>();
        WstxSAXParser p = new WstxSAXParser();
        p.setContentHandler(new DefaultHandler() {
            private Locator2 loc;

            @Override
            public void setDocumentLocator(Locator l) { loc = (Locator2) l; }

            @Override
            public void startElement(String uri, String ln, String qn, Attributes a) {
                locs.add(ln+"@"+loc.getLineNumber()+":"+loc.getColumnNumber());
                assertEquals("pub-id", loc.getPublicId());
                assertEquals("http://example.com/doc.xml", loc.getSystemId());
                assertEquals("1.0", loc.getXMLVersion());
                assertEquals("UTF-8", loc.getEncoding());
            }
        });
        InputSource src = new InputSource(new ByteArrayInputStream(
                utf8Bytes("<?xml version='1.0' encoding='UTF-8'?>\n<root>\n  <leaf/></root>")));
        src.setPublicId("pub-id");
        src.setSystemId("http://example.com/doc.xml");
        p.parse(src);
        assertEquals(Arrays.asList("root@2:1", "leaf@3:3"), locs);

        // No location available when not parsing
        assertEquals(-1, p.getLineNumber());
        assertEquals(-1, p.getColumnNumber());
        assertNull(p.getPublicId());
        assertNull(p.getSystemId());
    }

    /*
    ///////////////////////////////////////////////////////////
    // Lexical, DTD events
    ///////////////////////////////////////////////////////////
     */

    private final static String DTD_DOC = "<!DOCTYPE root [\n"
            +"<!--dtd comment-->\n"
            +"<?dtdpi data?>\n"
            +"<!ELEMENT root (#PCDATA)>\n"
            +"<!ATTLIST root attr CDATA #REQUIRED>\n"
            +"<!NOTATION gif PUBLIC 'gif-id'>\n"
            +"<!NOTATION png SYSTEM 'png.exe'>\n"
            +"<!ENTITY pic SYSTEM 'pic.gif' NDATA gif>\n"
            +"]>\n";

    @Test
    public void testDtdEvents() throws Exception
    {
        Recorder h = new Recorder();
        WstxSAXParser p = parserWithDtdHandlers(h);
        InputSource src = source(DTD_DOC+"<root attr='x'><![CDATA[a]]><!--c--></root><!--post--> ", BASE_ID);
        p.parse(src);
        assertEquals(Arrays.asList(
                "startDTD(root)",
                "comment(dtd comment)",
                "pi(dtdpi,data)",
                "notation(gif,gif-id,null)",
                "notation(png,null,http://example.com/dir/png.exe)",
                "unparsed(pic,http://example.com/dir/pic.gif,gif)",
                "endDTD",
                "start(root)",
                "startCDATA", "chars(a)", "endCDATA",
                "comment(c)",
                "end(root)",
                "comment(post)"
                ), h.events);
    }

    // SAXExceptions by handlers called from within DTD reader get through
    @Test
    public void testExceptionsFromDtdHandlers() throws Exception
    {
        for (String event : new String[] {
                "comment(dtd", "pi(dtdpi", "notation(", "unparsed("
        }) {
            Recorder h = new Recorder();
            h.failOn = event;
            InputSource src = source(DTD_DOC+"<root attr='x'/>", BASE_ID);
            try {
                parserWithDtdHandlers(h).parse(src);
                fail("Should have failed on "+event);
            } catch (SAXException e) {
                verifyException(e, "failed: "+event);
            }
            assertFalse("Should not continue after "+event, h.events.contains("endDTD"));
        }
    }

    /*
    ///////////////////////////////////////////////////////////
    // SAX1
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testSax1() throws Exception
    {
        final List<String> events = new ArrayList<>();
        HandlerBase h = new HandlerBase() {
            @Override
            public void setDocumentLocator(Locator l) { events.add("locator"); }
            @Override
            public void startDocument() { events.add("startDoc"); }
            @Override
            public void endDocument() { events.add("endDoc"); }
            @Override
            public void startElement(String name, AttributeList a) {
                StringBuilder sb = new StringBuilder("start(").append(name);
                for (int i = 0; i < a.getLength(); ++i) {
                    sb.append(',').append(a.getName(i)).append('=').append(a.getValue(i))
                        .append('/').append(a.getType(i));
                    assertEquals(a.getValue(i), a.getValue(a.getName(i)));
                    assertEquals(a.getType(i), a.getType(a.getName(i)));
                }
                events.add(sb.append(')').toString());
            }
            @Override
            public void endElement(String name) { events.add("end("+name+")"); }
            @Override
            public void characters(char[] ch, int start, int len) {
                events.add("chars("+new String(ch, start, len)+")");
            }
            @Override
            public void ignorableWhitespace(char[] ch, int start, int len) {
                events.add("ws("+len+")");
            }
            @Override
            public void processingInstruction(String target, String data) {
                events.add("pi("+target+","+data+")");
            }
        };
        final String XML = "<!DOCTYPE a:root [<!ELEMENT a:root (leaf)><!ELEMENT leaf (#PCDATA)>\n"
                +"<!ATTLIST a:root xmlns:a CDATA #IMPLIED>\n"
                +"<!ATTLIST leaf id ID #IMPLIED>]>"
                +"<a:root xmlns:a='urn:a'>  <leaf id='x'>abc</leaf><?p d?></a:root>";
        final List<String> EXP = Arrays.asList("locator", "startDoc", "start(a:root)", "ws(2)",
                "start(leaf,id=x/ID)", "chars(abc)", "end(leaf)", "pi(p,d)", "end(a:root)", "endDoc");

        // Either by passing handler to parse()
        new WstxSAXParser().parse(source(XML), h);
        assertEquals(EXP, events);

        // or via explicitly configured SAX1 Parser
        events.clear();
        Parser p = new WstxSAXParser().getParser();
        p.setLocale(Locale.ENGLISH); // no-op
        p.setDocumentHandler(h);
        p.parse(source(XML));
        assertEquals(EXP, events);
    }

    /*
    ///////////////////////////////////////////////////////////
    // Input sources, entity resolution
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testParseBySystemId(@TempDir Path dir) throws Exception
    {
        Path f = dir.resolve("doc.xml");
        Files.write(f, utf8Bytes("<root/>"));
        Recorder h = new Recorder();
        WstxSAXParser p = new WstxSAXParser();
        p.setContentHandler(h);
        p.parse(f.toUri().toString());
        assertEquals(Arrays.asList("start(root)", "end(root)"), h.events);

        try {
            p.parse(dir.resolve("missing.xml").toUri().toString());
            fail("Should not pass");
        } catch (SAXException e) {
            assertTrue("Unexpected cause: "+e.getCause(), e.getCause() instanceof IOException);
        }
        verifyFailure(SAXException.class, "Invalid InputSource",
                () -> p.parse(new InputSource()));
    }

    private final static String ENTITY_DOC =
            "<!DOCTYPE root [<!ENTITY e PUBLIC 'pub' 'ent.xml'>]><root>&e;</root>";

    @Test
    public void testEntityResolverResults() throws Exception
    {
        assertEquals("bytes", parseWithResolver((pubId, sysId) -> {
            assertEquals("pub", pubId);
            assertEquals("http://example.com/dir/ent.xml", sysId);
            return new InputSource(new ByteArrayInputStream(utf8Bytes("bytes")));
        }));
        assertEquals("chars", parseWithResolver((pubId, sysId) ->
            new InputSource(new StringReader("chars"))));
    }

    @Test
    public void testEntityResolverFailures() throws Exception
    {
        verifyFailure(SAXException.class, "io-fail",
                () -> parseWithResolver((pubId, sysId) -> { throw new IOException("io-fail"); }));
        verifyFailure(SAXException.class, "sax-fail",
                () -> parseWithResolver((pubId, sysId) -> { throw new SAXException("sax-fail"); }));
    }

    private String parseWithResolver(EntityResolver resolver) throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        // SAX parser does not expand entities by default
        p.getStaxConfig().doReplaceEntityRefs(true);
        TestBasicSax.TextExtractor h = new TestBasicSax.TextExtractor();
        p.setEntityResolver(resolver);
        p.setContentHandler(h);
        InputSource src = source(ENTITY_DOC, BASE_ID);
        p.parse(src);
        return h.getText();
    }

    /*
    ///////////////////////////////////////////////////////////
    // Error reporting
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testFatalErrorReported() throws Exception
    {
        for (String xml : new String[] { "<root>\n</wrong>", "<root>\n", "\n<!-- no root -->" }) {
            final List<SAXParseException> errors = new ArrayList<>();
            WstxSAXParser p = new WstxSAXParser();
            p.setErrorHandler(new DefaultHandler() {
                @Override
                public void fatalError(SAXParseException e) { errors.add(e); }
            });
            try {
                p.parse(source(xml));
                fail("Should not pass: "+xml);
            } catch (SAXParseException e) {
                assertEquals(xml, 2, e.getLineNumber());
                assertFalse("Error handler should be called for: "+xml, errors.isEmpty());
                assertSame(errors.get(errors.size()-1), e);
            }
        }
    }

    private final static String INVALID_DOC = "<!DOCTYPE root [<!ELEMENT root EMPTY>]>\n"
            +"<root>\n<a/><b/></root>";

    // Validation errors are not fatal: parsing continues if handler allows it
    @Test
    public void testValidationErrorsReported() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"validation", true);
        Recorder h = new Recorder();
        p.setContentHandler(h);
        p.setErrorHandler(h);
        p.parse(source(INVALID_DOC, BASE_ID));
        assertEquals(Arrays.asList("start(root)", "start(a)", "end(a)",
                "start(b)", "end(b)", "end(root)"), withoutText(h.events));
        assertFalse(h.errors.isEmpty());
        SAXParseException e = h.errors.get(0);
        assertEquals(BASE_ID, e.getSystemId());
        assertTrue("Line: "+e.getLineNumber(), e.getLineNumber() >= 2);
        assertTrue(h.fatalErrors.isEmpty());

        // Not validating: nothing to report
        p.setFeature(FEATURE_BASE+"validation", false);
        h.errors.clear();
        p.parse(source(INVALID_DOC));
        assertTrue(h.errors.isEmpty());
    }

    // Also for problems in DTD itself, not just content
    @Test
    public void testValidationErrorInDtd() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"validation", true);
        Recorder h = new Recorder();
        p.setContentHandler(h);
        p.setErrorHandler(h);
        p.parse(source("<!DOCTYPE root [<!ELEMENT root EMPTY>\n"
                +"<!ATTLIST root type (a|b) 'c'>]><root type='a'/>"));
        assertEquals(Arrays.asList("start(root)", "end(root)"), h.events);
        assertEquals(1, h.errors.size());
        verifyException(h.errors.get(0), "Invalid default value");
        assertTrue(h.fatalErrors.isEmpty());
    }

    // Exception by ErrorHandler ends parsing; passed as is. Problems both in content
    // and in DTD; latter handled differently if there is a LexicalHandler
    @Test
    public void testExceptionFromErrorHandler() throws Exception
    {
        final String INVALID_DTD =
                "<!DOCTYPE root [<!ELEMENT root ANY><!ATTLIST root type (a|b) 'c'>]><root/>";
        for (String xml : new String[] { INVALID_DOC, INVALID_DTD }) {
            for (boolean lexical : new boolean[] { false, true }) {
                verifyErrorHandlerException(xml, lexical, new SAXException("from handler"));
                verifyErrorHandlerException(xml, lexical, new SAXParseException("from handler", null));
            }
        }
    }

    private void verifyErrorHandlerException(String xml, boolean lexical, SAXException ex)
        throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"validation", true);
        Recorder h = new Recorder() {
            @Override
            public void error(SAXParseException e) throws SAXException { throw ex; }
        };
        p.setErrorHandler(h);
        if (lexical) {
            p.setProperty(PROP_LEXICAL, h);
        }
        String desc = "lexical="+lexical+": "+xml;
        assertSame(desc, ex, Assertions.assertThrows(SAXException.class,
                () -> p.parse(source(xml))));
        assertTrue(desc, h.fatalErrors.isEmpty());
    }

    @Test
    public void testValidationErrorWithoutHandler() throws Exception
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setFeature(FEATURE_BASE+"validation", true);
        verifyFailure(SAXParseException.class, "EMPTY content", () -> p.parse(source(INVALID_DOC)));
    }

    // Reporter of the Stax factory is still called, with or without ErrorHandler
    @Test
    public void testValidationErrorWithStaxReporter() throws Exception
    {
        for (boolean useHandler : new boolean[] { false, true }) {
            final List<String> reported = new ArrayList<>();
            WstxInputFactory f = new WstxInputFactory();
            f.setProperty(XMLInputFactory.IS_VALIDATING, true);
            f.setXMLReporter((msg, type, info, loc) -> reported.add(msg));
            WstxSAXParser p = new WstxSAXParser(f, false);
            Recorder h = new Recorder();
            if (useHandler) {
                p.setErrorHandler(h);
            }
            p.parse(source(INVALID_DOC));
            assertFalse(reported.isEmpty());
            assertEquals(useHandler ? reported.size() : 0, h.errors.size());
        }
    }

    // SAXParseException by handler is to be passed as is, not wrapped
    @Test
    public void testParseExceptionFromHandler() throws Exception
    {
        final SAXParseException ex = new SAXParseException("from handler", null);
        WstxSAXParser p = new WstxSAXParser();
        p.setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(String uri, String ln, String qn, Attributes a)
                    throws SAXException {
                throw ex;
            }
        });
        try {
            p.parse(source("<root/>"));
            fail("Should not pass");
        } catch (SAXException e) {
            assertSame(ex, e);
        }
    }

    /*
    ///////////////////////////////////////////////////////////
    // Helpers
    ///////////////////////////////////////////////////////////
     */

    private void verifyFailure(Class<? extends Exception> type, String msg, Executable call)
    {
        verifyException(Assertions.assertThrows(type, call), msg);
    }

    private static List<String> withoutText(List<String> events) {
        List<String> result = new ArrayList<>(events);
        result.removeIf(e -> e.startsWith("chars("));
        return result;
    }

    private static InputSource source(String xml) {
        return new InputSource(new StringReader(xml));
    }

    private static InputSource source(String xml, String systemId) {
        InputSource src = source(xml);
        src.setSystemId(systemId);
        return src;
    }

    private static WstxSAXParser parserWithDtdHandlers(Recorder h) throws SAXException
    {
        WstxSAXParser p = new WstxSAXParser();
        p.setContentHandler(h);
        p.setDTDHandler(h);
        p.setProperty(PROP_LEXICAL, h);
        // Note: DeclHandler not included, as its methods are never called
        // (DTD reader does not produce matching DTDEventListener calls)
        return p;
    }

    private static class Recorder extends DefaultHandler2
    {
        final List<String> events = new ArrayList<>();

        final List<SAXParseException> errors = new ArrayList<>();
        final List<SAXParseException> fatalErrors = new ArrayList<>();

        /** Prefix of event to throw an exception for, if any */
        String failOn;

        private void add(String event) throws SAXException {
            if (failOn != null && event.startsWith(failOn)) {
                throw new SAXException("failed: "+event);
            }
            events.add(event);
        }

        @Override
        public void startElement(String uri, String ln, String qn, Attributes a) throws SAXException {
            add("start("+qn+")");
        }
        @Override
        public void endElement(String uri, String ln, String qn) throws SAXException {
            add("end("+qn+")");
        }
        @Override
        public void characters(char[] ch, int start, int len) throws SAXException {
            add("chars("+new String(ch, start, len)+")");
        }
        @Override
        public void processingInstruction(String target, String data) throws SAXException {
            add("pi("+target+","+data+")");
        }
        @Override
        public void comment(char[] ch, int start, int len) throws SAXException {
            add("comment("+new String(ch, start, len)+")");
        }
        @Override
        public void error(SAXParseException e) throws SAXException { errors.add(e); }
        @Override
        public void fatalError(SAXParseException e) { fatalErrors.add(e); }
        @Override
        public void startCDATA() throws SAXException { add("startCDATA"); }
        @Override
        public void endCDATA() throws SAXException { add("endCDATA"); }
        @Override
        public void startDTD(String name, String pubId, String sysId) throws SAXException {
            add("startDTD("+name+")");
        }
        @Override
        public void endDTD() throws SAXException { add("endDTD"); }
        @Override
        public void notationDecl(String name, String pubId, String sysId) throws SAXException {
            add("notation("+name+","+pubId+","+sysId+")");
        }
        @Override
        public void unparsedEntityDecl(String name, String pubId, String sysId, String notation)
                throws SAXException {
            add("unparsed("+name+","+sysId+","+notation+")");
        }
    }
}
