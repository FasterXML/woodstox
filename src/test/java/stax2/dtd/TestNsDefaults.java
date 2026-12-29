package stax2.dtd;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.*;

import stax2.BaseStax2Test;
import org.junit.jupiter.api.Test;

/**
 * Test class that checks whether namespace declarations gained via
 * attribute defaulting work.
 */
public class TestNsDefaults
    extends BaseStax2Test
{
    @Test
    public void testValidNsFromDefaultAttrs()
        throws XMLStreamException
    {
        final String XML =
            "<!DOCTYPE node [\n"
            +"<!ELEMENT node ANY>\n"
            +"<!ATTLIST node xmlns:ns CDATA 'http://default'>\n"
            +"]><node xmlns:ns='http://expl' ns:attr='123'>"
            +"<node attr='456' /></node>"
            ;

        XMLStreamReader2 sr = getReader(XML, true);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("node", sr.getLocalName());
        assertElemNotInNamespace(sr);
        assertNoElemPrefix(sr);
        assertEquals(1, sr.getAttributeCount());
        assertEquals(1, sr.getNamespaceCount());
        
        assertEquals("ns", sr.getNamespacePrefix(0));
        assertEquals("http://expl", sr.getNamespaceURI(0));
        
        assertEquals("attr", sr.getAttributeLocalName(0));
        assertEquals("ns", sr.getAttributePrefix(0));
        assertEquals("http://expl", sr.getAttributeNamespace(0));
        assertEquals("123", sr.getAttributeValue(0));
        
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("node", sr.getLocalName());
        assertElemNotInNamespace(sr);
        assertNoElemPrefix(sr);

        assertEquals(1, sr.getAttributeCount());
        assertEquals(1, sr.getNamespaceCount());
        
        assertEquals("ns", sr.getNamespacePrefix(0));
        assertEquals("http://default", sr.getNamespaceURI(0));
        
        assertEquals("attr", sr.getAttributeLocalName(0));
        assertNoAttrPrefix(sr.getAttributePrefix(0));
        assertNoAttrNamespace(sr.getAttributeNamespace(0));
        assertEquals("456", sr.getAttributeValue(0));
        
        assertTokenType(END_ELEMENT, sr.next());
        assertEquals("node", sr.getLocalName());
        
        assertTokenType(END_ELEMENT, sr.next());
        assertEquals("node", sr.getLocalName());
    }

    /**
     * Reserved prefixes and reserved namespace URIs are constrained the same
     * way whether the declaration is explicit or comes from an attribute
     * default (Namespaces in XML 1.0/1.1 #3).
     */
    @Test
    public void testReservedPrefixFromDefaultAttrs()
        throws XMLStreamException
    {
        // "xmlns" can not be declared at all
        _verifyNsFailure("<!ATTLIST node xmlns:xmlns CDATA 'http://evil'>",
                "<node />", "declare prefix \"xmlns\"");
        // ... "xml" only to its own URI
        _verifyNsFailure("<!ATTLIST node xmlns:xml CDATA 'http://evil'>",
                "<node />", "redeclare prefix \"xml\"");
    }

    /**
     * Explicit declaration overrides attribute default, so an invalid default
     * for "xml" must be ignored if there is a valid explicit declaration; but
     * only for the element that has the declaration.
     */
    @Test
    public void testExplicitXmlPrefixOverridesDefault()
        throws XMLStreamException
    {
        final String ATTLIST = "<!ATTLIST node xmlns:xml CDATA 'http://evil'>";
        final String START = "<node xmlns:xml='"+XMLConstants.XML_NS_URI+"'";

        XMLStreamReader2 sr = getReader("<!DOCTYPE node [\n<!ELEMENT node ANY>\n"
                +ATTLIST+"\n]>"+START+" xml:lang='en' />", true);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(0, sr.getNamespaceCount());
        assertEquals("en", sr.getAttributeValue(XMLConstants.XML_NS_URI, "lang"));
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();

        // but declaration of parent does not apply to child
        sr = getReader("<!DOCTYPE node [\n<!ELEMENT node ANY>\n"
                +ATTLIST+"\n]>"+START+"><node /></node>", true);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        try {
            sr.next();
            fail("Expected a failure for child element");
        } catch (XMLStreamException e) {
            verifyException(e, "redeclare prefix \"xml\"");
        } finally {
            sr.close();
        }
    }

    @Test
    public void testReservedNsUriFromDefaultAttrs()
        throws XMLStreamException
    {
        final String XML_URI = XMLConstants.XML_NS_URI;
        final String XMLNS_URI = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;

        _verifyNsFailure("<!ATTLIST node xmlns:ns CDATA '"+XML_URI+"'>",
                "<node />", "can only bind to");
        _verifyNsFailure("<!ATTLIST node xmlns:ns CDATA '"+XMLNS_URI+"'>",
                "<node />", "can not be explicitly bound");
        // same for the default namespace
        _verifyNsFailure("<!ATTLIST node xmlns CDATA '"+XML_URI+"'>",
                "<node />", "can only bind to");
        _verifyNsFailure("<!ATTLIST node xmlns CDATA '"+XMLNS_URI+"'>",
                "<node />", "can not be explicitly bound");
    }

    /**
     * Error messages must contain the actual prefix/URI, not an unformatted
     * "{0}" placeholder, for both defaulted and explicit declarations.
     */
    @Test
    public void testReservedNsErrorMessages()
        throws XMLStreamException
    {
        final String[] uris = { XMLConstants.XML_NS_URI, XMLConstants.XMLNS_ATTRIBUTE_NS_URI };
        for (String uri : uris) {
            _verifyNsFailure("<!ATTLIST node xmlns:ns CDATA '"+uri+"'>",
                    "<node />", "to prefix \"ns\"");
            _verifyNsFailure("<!ATTLIST node xmlns CDATA '"+uri+"'>",
                    "<node />", "to prefix \"\"");
            _verifyNsFailure("", "<node xmlns:ns='"+uri+"' />", "to prefix \"ns\"");
            _verifyNsFailure("", "<node xmlns='"+uri+"' />", "to prefix \"\"");
        }
        _verifyNsFailure("<!ATTLIST node xmlns:xml CDATA ''>",
                "<node />", "\" to \"\"");
    }

    /**
     * Declaring "xml" to its own URI is legal, but the declaration is not
     * exposed, whether it is explicit or comes from an attribute default.
     */
    @Test
    public void testValidXmlPrefixNotExposed()
        throws XMLStreamException
    {
        final String XML_URI = XMLConstants.XML_NS_URI;
        _verifyXmlPrefixNotExposed("<!ATTLIST node xmlns:xml CDATA '"+XML_URI+"'>",
                "<node xml:lang='en' />");
        _verifyXmlPrefixNotExposed("",
                "<node xmlns:xml='"+XML_URI+"' xml:lang='en' />");
    }

    private void _verifyXmlPrefixNotExposed(String attlist, String docElem)
        throws XMLStreamException
    {
        XMLStreamReader2 sr = getReader("<!DOCTYPE node [\n<!ELEMENT node ANY>\n"
                +attlist+"\n]>"+docElem, true);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("node", sr.getLocalName());
        assertEquals(0, sr.getNamespaceCount());
        assertEquals(XMLConstants.XML_NS_URI, sr.getNamespaceURI("xml"));
        assertEquals("en", sr.getAttributeValue(XMLConstants.XML_NS_URI, "lang"));
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }

    /*
    ////////////////////////////////////////
    // Private methods
    ////////////////////////////////////////
     */

    private void _verifyNsFailure(String attlist, String docElem, String match)
        throws XMLStreamException
    {
        final String XML = "<!DOCTYPE node [\n<!ELEMENT node ANY>\n"
            +attlist+"\n]>"+docElem;
        XMLStreamReader2 sr = getReader(XML, true);
        try {
            assertTokenType(DTD, sr.next());
            assertTokenType(START_ELEMENT, sr.next());
            fail("Expected a failure for ["+attlist+"]");
        } catch (XMLStreamException e) {
            verifyException(e, match);
        } finally {
            sr.close();
        }
    }

    private XMLStreamReader2 getReader(String contents, boolean nsAware)
        throws XMLStreamException
    {
        XMLInputFactory2 f = getInputFactory();
        setNamespaceAware(f, nsAware);
        setCoalescing(f, false);
        setSupportDTD(f, true);
        setValidating(f, false);
        return constructStreamReader(f, contents);
    }
}
