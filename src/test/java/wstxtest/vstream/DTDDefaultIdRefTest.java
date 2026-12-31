package wstxtest.vstream;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.XMLStreamWriter2;
import org.codehaus.stax2.validation.XMLValidationException;
import org.codehaus.stax2.validation.XMLValidationProblem;
import org.codehaus.stax2.validation.XMLValidationSchema;
import org.codehaus.stax2.validation.XMLValidationSchemaFactory;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.stax.WstxOutputFactory;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests to verify that ids referenced by defaulted {@code IDREF}/{@code IDREFS}
 * attributes have to be defined, same as with explicit attributes.
 */
public class DTDDefaultIdRefTest
    extends BaseValidationTest
{
    private final static String ELEMENTS = "<!ELEMENT root (a*)><!ELEMENT a EMPTY>";

    private final static String[] UNDEFINED_REFS = {
        "IDREF 'nope'", "IDREF #FIXED 'nope'", "IDREFS 'x nope'", "IDREFS #FIXED 'x nope'"
    };

    @Test
    public void testUndefined() throws Exception
    {
        for (String def : UNDEFINED_REFS) {
            List<XMLValidationProblem> problems = read(def, "<root><a id='x'/></root>", true);
            assertEquals("Number of problems for " + def, 1, problems.size());
            verifyUndefined(problems.get(0).getMessage());
        }
    }

    // Reference may come before or after definition
    @Test
    public void testDefined() throws Exception
    {
        for (String def : new String[] { "IDREF 'x'", "IDREF #FIXED 'x'", "IDREFS 'x y'" }) {
            for (String ids : new String[] { "<a id='x'/><a id='y'/>", "<a/><a id='y'/><a id='x'/>" }) {
                verifyNoProblems(read(def, "<root>" + ids + "</root>", true));
            }
        }
    }

    @Test
    public void testDefaultNotUsed() throws Exception
    {
        verifyNoProblems(read("IDREF 'nope'", "<root/>", true));
        verifyNoProblems(read("IDREF 'nope'", "<root><a id='x' ref='x'/></root>", true));
    }

    @Test
    public void testNotValidating() throws Exception
    {
        for (String def : UNDEFINED_REFS) {
            verifyNoProblems(read(def, "<root><a/></root>", false));
        }
    }

    @Test
    public void testUndefinedWithWriter() throws Exception
    {
        for (String def : UNDEFINED_REFS) {
            XMLValidationSchema schema = XMLValidationSchemaFactory
                    .newInstance(XMLValidationSchema.SCHEMA_ID_DTD)
                    .createSchema(new StringReader(dtd(def)));
            XMLStreamWriter2 sw = (XMLStreamWriter2) new WstxOutputFactory()
                    .createXMLStreamWriter(new StringWriter());
            sw.validateAgainst(schema);
            sw.writeStartDocument();
            sw.writeStartElement("root");
            sw.writeEmptyElement("a");
            sw.writeAttribute("id", "x");
            sw.writeEndElement();
            XMLValidationException e = assertThrows(XMLValidationException.class,
                    sw::writeEndDocument);
            verifyUndefined(e.getMessage());
        }
    }

    @Test
    public void testWrongRootMessage() throws Exception
    {
        verifyWrongRoot("root", "<other/>", "<other>; expected <root>");
        verifyWrongRoot("p:root", "<root/>", "<root>; expected <p:root>");
        verifyWrongRoot("root", "<p:root xmlns:p='urn:p'/>", "<p:root>; expected <root>");
    }

    private void verifyWrongRoot(String declared, String doc, String exp) throws XMLStreamException
    {
        for (boolean nsAware : new boolean[] { true, false }) {
            XMLInputFactory2 f = getNewInputFactory();
            setValidating(f, true);
            setNamespaceAware(f, nsAware);
            List<XMLValidationProblem> problems = readAll(f,
                    "<!DOCTYPE " + declared + " [<!ELEMENT root ANY>]>" + doc);
            String msg = "Unexpected root element " + exp + " as per DOCTYPE declaration";
            assertTrue("Expected message '" + msg + "', got: " + problems,
                    problems.stream().anyMatch(p -> msg.equals(p.getMessage())));
        }
    }

    private static String dtd(String def) {
        return ELEMENTS + "<!ATTLIST a id ID #IMPLIED ref " + def + ">";
    }

    private List<XMLValidationProblem> read(String def, String doc, boolean validating)
        throws XMLStreamException
    {
        XMLInputFactory2 f = getNewInputFactory();
        setSupportDTD(f, true);
        setValidating(f, validating);
        return readAll(f, "<!DOCTYPE root [" + dtd(def) + "]>" + doc);
    }

    private List<XMLValidationProblem> readAll(XMLInputFactory2 f, String xml)
        throws XMLStreamException
    {
        List<XMLValidationProblem> problems = new ArrayList<>();
        XMLStreamReader2 sr = constructStreamReader(f, xml);
        sr.setValidationProblemHandler(problems::add);
        while (sr.hasNext()) {
            sr.next();
        }
        sr.close();
        return problems;
    }

    private void verifyNoProblems(List<XMLValidationProblem> problems)
    {
        assertTrue("Unexpected problems: " + problems, problems.isEmpty());
    }

    private void verifyUndefined(String msg)
    {
        assertTrue("Unexpected message: " + msg, msg.contains("Undefined id 'nope'"));
    }
}
