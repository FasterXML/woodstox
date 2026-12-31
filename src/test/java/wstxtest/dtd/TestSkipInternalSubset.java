package wstxtest.dtd;

import java.io.StringReader;

import javax.xml.stream.*;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.WstxInputProperties;

import wstxtest.BaseWstxTest;

/**
 * Tests for skipping of the internal DTD subset when DTD support is disabled
 * ({@code MinimalDTDReader}): subset is not parsed, but its end must be found.
 */
public class TestSkipInternalSubset extends BaseWstxTest
{
    @Test
    public void testDeclarations() throws Exception
    {
        verifySkipped("");
        verifySkipped(" \r\n\t ");
        verifySkipped("<!ELEMENT root (#PCDATA)>\n<!ATTLIST root a CDATA 'x'>");
        verifySkipped("<!NOTATION n PUBLIC\r\n 'id'\n>\r<!ENTITY e SYSTEM 'nosuch.xml'>");
        // Unknown ones are not validated
        verifySkipped("<!BOGUS stuff><!lower case>");
    }

    // End markers within quoted literals must not end declaration or subset
    @Test
    public void testLiterals() throws Exception
    {
        verifySkipped("<!ENTITY e ']><x>'><!ENTITY f \"]>'\">");
        verifySkipped("<!ENTITY e 'line\nline\r\n]>\rline'>");
    }

    @Test
    public void testComments() throws Exception
    {
        verifySkipped("<!-- ]> <!ELEMENT ' \" -->");
        verifySkipped("<!-- a - b\n -\r\n - \r-->");
        // Empty; and ones starting with a hyphen
        verifySkipped("<!---->");
        verifySkipped("<!---x-->");
        verifySkipped("<!---\n]>-->");
    }

    @Test
    public void testProcessingInstructions() throws Exception
    {
        verifySkipped("<?pi ]> ' ?>");
        verifySkipped("<?pi a?b\n>\r\n ? > ???>");
    }

    // Parameter entities are not expanded, even undeclared ones are fine
    @Test
    public void testParameterEntities() throws Exception
    {
        verifySkipped("<!ENTITY % pe '<!ELEMENT root ANY>'>%pe;");
        verifySkipped("%undeclared; %ns:other;\n<!ELEMENT root ANY>");
        verifySkipped("<!%pe;ELEMENT root ANY>");
    }

    @Test
    public void testInvalid() throws Exception
    {
        verifyFailure("<!DOCTYPE root [ bogus ]><root/>", "expected a '<' to start a directive");
        verifyFailure("<!DOCTYPE root [<!-- a -- b -->]><root/>", "not allowed in comment");
        // Hyphens of the start marker are not part of the end marker
        verifyFailure("<!DOCTYPE root [<!--->]><root/>", "Unexpected E");
        verifyFailure("<!DOCTYPE root [<!-x-->]><root/>", "expected '-' for a comment");
    }

    @Test
    public void testUnexpectedEnd() throws Exception
    {
        for (String subset : new String[] {
                "", "<", "<!", "<!ELEMENT root", "<!ENTITY e 'abc", "<!-- abc", "<!-- abc --",
                "<?pi abc", "<?pi abc ?", "%", "%pe", "%pe;"
        }) {
            verifyFailure("<!DOCTYPE root ["+subset, "Unexpected E");
        }
    }

    /**
     * Verifies that subset is skipped, and document following it is read
     * as expected, with correct location. Uses different input buffer lengths
     * so that all constructs get split across buffer boundaries.
     */
    private void verifySkipped(String subset) throws Exception
    {
        final String prolog = "<!DOCTYPE root ["+subset+"]>\n";
        final int line = prolog.split("\r\n|\r|\n", -1).length;

        for (int bufLen : new int[] { 8, 9, 10, 11, 4000 }) {
            final String desc = "subset '"+subset+"', buffer "+bufLen;
            XMLStreamReader sr = reader(prolog+"<root>text</root>", bufLen);
            assertTokenType(XMLStreamConstants.DTD, sr.next());
            int type;
            while ((type = sr.next()) == XMLStreamConstants.SPACE) { }
            assertTokenType(XMLStreamConstants.START_ELEMENT, type);
            assertEquals(desc, "root", sr.getLocalName());
            // DTD not processed, no defaults
            assertEquals(desc, 0, sr.getAttributeCount());
            assertEquals(desc, line, sr.getLocation().getLineNumber());
            assertEquals(desc, "text", sr.getElementText());
            assertTokenType(XMLStreamConstants.END_DOCUMENT, sr.next());
            sr.close();
        }
    }

    private void verifyFailure(String xml, String msg) throws Exception
    {
        XMLStreamReader sr = reader(xml, 4000);
        try {
            while (sr.hasNext()) {
                sr.next();
            }
            fail("Should not pass: "+xml);
        } catch (XMLStreamException e) {
            verifyException(e, msg);
        } finally {
            sr.close();
        }
    }

    private XMLStreamReader reader(String xml, int bufLen) throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(WstxInputProperties.P_INPUT_BUFFER_LENGTH, bufLen);
        return f.createXMLStreamReader(new StringReader(xml));
    }
}
