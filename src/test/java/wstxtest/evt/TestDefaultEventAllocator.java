package wstxtest.evt;

import java.util.*;

import javax.xml.namespace.QName;
import javax.xml.stream.*;
import javax.xml.stream.events.*;
import javax.xml.stream.util.StreamReaderDelegate;
import javax.xml.stream.util.XMLEventAllocator;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.util.StreamReader2Delegate;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.evt.DefaultEventAllocator;

import wstxtest.BaseWstxTest;

/**
 * Tests for using {@link DefaultEventAllocator} directly; both with native
 * Woodstox readers, and ones that only expose standard Stax (or Stax2) API.
 */
public class TestDefaultEventAllocator extends BaseWstxTest
{
    private final static String XML = "<!DOCTYPE root [<!ENTITY ent 'value'>\n"
            +"<!ELEMENT root ANY><!ELEMENT leaf (leaf*)>\n"
            +"<!ATTLIST root def CDATA 'dflt'>]>\n"
            +"<root xmlns='urn:d' xmlns:p='urn:p' a='1' p:b='2'>text<![CDATA[cdata]]>"
            +"<!--comment--><?target data?>&ent;<leaf> </leaf></root>";

    @Test
    public void testWoodstoxReader() throws Exception
    {
        verifyEvents(reader(), true, true);
    }

    // Wrapper that implements Stax2, but not Woodstox internal API
    @Test
    public void testStax2Reader() throws Exception
    {
        verifyEvents(new StreamReader2Delegate(reader()), true, false);
    }

    @Test
    public void testPlainStaxReader() throws Exception
    {
        verifyEvents(new StreamReaderDelegate(reader()), false, false);
    }

    private void verifyEvents(XMLStreamReader sr, boolean stax2, boolean nativeReader)
        throws Exception
    {
        XMLEventAllocator alloc = DefaultEventAllocator.getDefaultInstance();
        assertTrue(alloc.allocate(sr).isStartDocument());

        DTD dtd = (DTD) next(alloc, sr, XMLStreamConstants.DTD);
        // Root name not available via basic Stax API
        if (stax2) {
            assertTrue(dtd.getDocumentTypeDeclaration().startsWith("<!DOCTYPE root"));
            assertEquals(1, dtd.getEntities().size());
        }

        StartElement start = next(alloc, sr, XMLStreamConstants.START_ELEMENT).asStartElement();
        assertEquals(new QName("urn:d", "root"), start.getName());
        assertEquals(4, start.getLocation().getLineNumber());
        verifyAttribute(start, new QName("a"), "1", true);
        verifyAttribute(start, new QName("urn:p", "b"), "2", true);
        verifyAttribute(start, new QName("def"), "dflt", false);
        assertEquals(3, count(start.getAttributes()));

        Map<String,String> ns = new HashMap<>();
        for (Iterator<?> it = start.getNamespaces(); it.hasNext(); ) {
            Namespace n = (Namespace) it.next();
            ns.put(n.getPrefix(), n.getNamespaceURI());
        }
        Map<String,String> expNs = new HashMap<>();
        expNs.put("", "urn:d");
        expNs.put("p", "urn:p");
        assertEquals(expNs, ns);
        assertEquals("urn:p", start.getNamespaceURI("p"));

        Characters ch = next(alloc, sr, XMLStreamConstants.CHARACTERS).asCharacters();
        assertEquals("text", ch.getData());
        assertFalse(ch.isCData());
        ch = next(alloc, sr, XMLStreamConstants.CDATA).asCharacters();
        assertEquals("cdata", ch.getData());
        assertTrue(ch.isCData());

        assertEquals("comment",
                ((Comment) next(alloc, sr, XMLStreamConstants.COMMENT)).getText());
        ProcessingInstruction pi = (ProcessingInstruction)
                next(alloc, sr, XMLStreamConstants.PROCESSING_INSTRUCTION);
        assertEquals("target", pi.getTarget());
        assertEquals("data", pi.getData());

        EntityReference ref = (EntityReference) next(alloc, sr, XMLStreamConstants.ENTITY_REFERENCE);
        assertEquals("ent", ref.getName());
        // Declaration only available from native reader
        if (nativeReader) {
            assertEquals("value", ref.getDeclaration().getReplacementText());
        }

        // Element without attributes, namespace declarations
        start = next(alloc, sr, XMLStreamConstants.START_ELEMENT).asStartElement();
        assertEquals(new QName("urn:d", "leaf"), start.getName());
        assertFalse(start.getAttributes().hasNext());
        assertFalse(start.getNamespaces().hasNext());

        // White space in element-only content
        ch = next(alloc, sr, XMLStreamConstants.SPACE).asCharacters();
        assertTrue(ch.isWhiteSpace());
        assertEquals(" ", ch.getData());

        assertEquals(new QName("urn:d", "leaf"),
                next(alloc, sr, XMLStreamConstants.END_ELEMENT).asEndElement().getName());
        next(alloc, sr, XMLStreamConstants.END_ELEMENT);
        assertTrue(next(alloc, sr, XMLStreamConstants.END_DOCUMENT).isEndDocument());
        sr.close();
    }

    @Test
    public void testUndeclaredEntity() throws Exception
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
        XMLStreamReader2 sr = constructStreamReader(f, "<root>&undeclared;</root>");
        sr.next();
        EntityReference ref = (EntityReference) next(DefaultEventAllocator.getDefaultInstance(),
                sr, XMLStreamConstants.ENTITY_REFERENCE);
        assertEquals("undeclared", ref.getName());
        assertNull(ref.getDeclaration());
        sr.close();
    }

    // "Fast" allocator shares the first location for all events
    @Test
    public void testLocations() throws Exception
    {
        final String DOC = "<root>\n<leaf/></root>";

        assertSame(DefaultEventAllocator.getDefaultInstance(),
                DefaultEventAllocator.getDefaultInstance());
        assertNotSame(DefaultEventAllocator.getFastInstance(),
                DefaultEventAllocator.getFastInstance());

        assertEquals(Arrays.asList(1, 1, 1, 2, 2, 2, 2),
                lines(DefaultEventAllocator.getDefaultInstance(), DOC));
        assertEquals(Arrays.asList(1, 1, 1, 2, 2, 2, 2),
                lines(DefaultEventAllocator.getDefaultInstance().newInstance(), DOC));

        XMLEventAllocator fast = DefaultEventAllocator.getFastInstance();
        assertEquals(Arrays.asList(1, 1, 1, 1, 1, 1, 1), lines(fast, DOC));
        // and new instance has the same setting, but does not share state
        XMLEventAllocator fast2 = fast.newInstance();
        assertNotSame(fast, fast2);
        assertEquals(Arrays.asList(2, 2, 2),
                lines(fast2, "<!--\n--><root/>", 2));
    }

    private List<Integer> lines(XMLEventAllocator alloc, String xml) throws Exception {
        return lines(alloc, xml, 0);
    }

    // Uses the variant that takes XMLEventConsumer
    private List<Integer> lines(XMLEventAllocator alloc, String xml, int skip) throws Exception
    {
        final List<Integer> lines = new ArrayList<>();
        XMLStreamReader2 sr = constructStreamReader(getNewInputFactory(), xml);
        while (--skip >= 0) {
            sr.next();
        }
        while (true) {
            alloc.allocate(sr, evt -> lines.add(evt.getLocation().getLineNumber()));
            if (!sr.hasNext()) {
                break;
            }
            sr.next();
        }
        sr.close();
        return lines;
    }

    private XMLStreamReader2 reader() throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
        return constructStreamReader(f, XML);
    }

    // Skips white space in prolog
    private static XMLEvent next(XMLEventAllocator alloc, XMLStreamReader sr, int expType)
        throws XMLStreamException
    {
        int type = sr.next();
        if (type == XMLStreamConstants.SPACE && expType != type) {
            type = sr.next();
        }
        assertTokenType(expType, type);
        return alloc.allocate(sr);
    }

    private static void verifyAttribute(StartElement start, QName name, String value, boolean specified)
    {
        Attribute attr = start.getAttributeByName(name);
        assertNotNull("Should have attribute "+name, attr);
        assertEquals(value, attr.getValue());
        assertEquals(specified, attr.isSpecified());
    }

    private static int count(Iterator<?> it) {
        int count = 0;
        for (; it.hasNext(); it.next()) {
            ++count;
        }
        return count;
    }
}
