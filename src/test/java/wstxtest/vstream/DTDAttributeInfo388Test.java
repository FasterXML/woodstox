package wstxtest.vstream;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.validation.XMLValidationException;
import org.codehaus.stax2.validation.XMLValidationProblem;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.stax.WstxInputFactory;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for [woodstox-core#388]: failures in handling of undefined entities
 * for ENTITY/ENTITIES attributes, and in attribute type/index information
 * exposed by DTD validators.
 */
public class DTDAttributeInfo388Test
    extends BaseValidationTest
{
    private final static String ENTITY_ATTRS =
        "<!ELEMENT root EMPTY><!ATTLIST root e ENTITY #IMPLIED es ENTITIES #IMPLIED>";

    private final static String DTD_NO_ENTITIES = "<!DOCTYPE root [" + ENTITY_ATTRS + "]>";

    private final static String DTD_OTHER_ENTITY =
        "<!DOCTYPE root [<!ENTITY other 'x'>" + ENTITY_ATTRS + "]>";

    private final static String DTD_ID =
        "<!DOCTYPE root [<!ELEMENT root (a*)><!ELEMENT a EMPTY>"
        +"<!ATTLIST a id ID #IMPLIED x CDATA #IMPLIED>]>";

    @Test
    public void testUndefinedEntityReported() throws Exception
    {
        for (String dtd : new String[] { DTD_NO_ENTITIES, DTD_OTHER_ENTITY }) {
            for (String attr : new String[] { "e", "es" }) {
                XMLStreamReader2 sr = reader(dtd + "<root " + attr + "='nope'/>", true);
                verifyUndefinedEntity(sr);
            }
        }
    }

    @Test
    public void testUndefinedEntityWithProblemHandler() throws Exception
    {
        for (String dtd : new String[] { DTD_NO_ENTITIES, DTD_OTHER_ENTITY }) {
            for (String attr : new String[] { "e", "es" }) {
                XMLStreamReader2 sr = reader(dtd + "<root " + attr + "='nope'/>", true);
                List<XMLValidationProblem> problems = collectProblems(sr);
                nextStartElement(sr);
                assertEquals("Number of problems", 1, problems.size());
                verifyMessage(problems.get(0).getMessage());
                assertEquals("Attribute value", "nope", sr.getAttributeValue(0));
                sr.close();
            }
        }
    }

    @Test
    public void testUndefinedEntityAsDefaultValue() throws Exception
    {
        for (String type : new String[] { "ENTITY", "ENTITIES" }) {
            XMLStreamReader2 sr = reader("<!DOCTYPE root [<!ELEMENT root EMPTY>"
                    +"<!ATTLIST root e " + type + " 'nope'>]><root/>", true);
            verifyUndefinedEntity(sr);
        }
    }

    @Test
    public void testIdIndexNotFromEarlierElement() throws Exception
    {
        for (boolean validating : new boolean[] { true, false }) {
            XMLStreamReader2 sr = reader(DTD_ID + "<root><a x='1' id='i1'/><a/><a x='1'/></root>",
                    validating);
            nextStartElement(sr); // root
            nextStartElement(sr);
            assertEquals("Index of existing id", 1, sr.getAttributeInfo().getIdAttributeIndex());
            nextStartElement(sr);
            assertEquals("No attributes", -1, sr.getAttributeInfo().getIdAttributeIndex());
            nextStartElement(sr);
            assertEquals("No id attribute", -1, sr.getAttributeInfo().getIdAttributeIndex());
            sr.close();
        }
    }

    @Test
    public void testNotationIndexWithUndeclaredAttribute() throws Exception
    {
        XMLStreamReader2 sr = reader("<!DOCTYPE root [<!NOTATION n SYSTEM 'n'>"
                +"<!ELEMENT root ANY><!ATTLIST root not NOTATION (n) #IMPLIED>]>"
                +"<root zzz='1' not='n'><root zzz='1'/></root>", false);
        nextStartElement(sr);
        assertEquals("Index of notation", 1, sr.getAttributeInfo().getNotationAttributeIndex());
        nextStartElement(sr);
        assertEquals("No notation", -1, sr.getAttributeInfo().getNotationAttributeIndex());
        sr.close();
    }

    @Test
    public void testTypesWithUndeclaredAttribute() throws Exception
    {
        XMLStreamReader2 sr = reader(DTD_ID + "<root><a zzz='1' id='i1'/></root>", true);
        List<XMLValidationProblem> problems = collectProblems(sr);
        nextStartElement(sr); // root
        nextStartElement(sr);
        assertEquals("Number of problems", 1, problems.size());
        assertEquals("Type of undeclared attribute", "CDATA", sr.getAttributeType(0));
        assertEquals("Type of id attribute", "ID", sr.getAttributeType(1));
        assertEquals("Index of id", 1, sr.getAttributeInfo().getIdAttributeIndex());
        assertEquals("No notation", -1, sr.getAttributeInfo().getNotationAttributeIndex());
        sr.close();
    }

    private XMLStreamReader2 reader(String xml, boolean validating) throws XMLStreamException
    {
        XMLInputFactory2 f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, true);
        f.setProperty(XMLInputFactory.IS_VALIDATING, validating);
        return (XMLStreamReader2) f.createXMLStreamReader(new StringReader(xml));
    }

    private List<XMLValidationProblem> collectProblems(XMLStreamReader2 sr)
    {
        List<XMLValidationProblem> problems = new ArrayList<>();
        sr.setValidationProblemHandler(problems::add);
        return problems;
    }

    private void nextStartElement(XMLStreamReader2 sr) throws XMLStreamException
    {
        while (sr.next() != START_ELEMENT) { }
    }

    private void verifyUndefinedEntity(XMLStreamReader2 sr) throws XMLStreamException
    {
        XMLValidationException e = assertThrows(XMLValidationException.class,
                () -> nextStartElement(sr));
        verifyMessage(e.getMessage());
        sr.close();
    }

    private void verifyMessage(String msg)
    {
        assertTrue("Unexpected message: " + msg,
                msg.contains("Referenced entity 'nope' not defined"));
    }
}
