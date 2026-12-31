package wstxtest.evt;

import java.util.NoSuchElementException;

import javax.xml.stream.*;
import javax.xml.stream.events.XMLEvent;

import org.codehaus.stax2.XMLEventReader2;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.WstxInputProperties;

import wstxtest.BaseWstxTest;

/**
 * Tests for state handling of {@code WstxEventReader}: specifically methods
 * whose handling differs depending on whether {@link XMLEventReader#peek}
 * has been called, and handling of errors, end-of-input.
 */
public class TestEventReaderPeek extends BaseWstxTest
{
    /*
    ///////////////////////////////////////////////////////////
    // getElementText()
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testElementText() throws Exception
    {
        verifyElementText("<root></root>", "");
        verifyElementText("<root>abc</root>", "abc");
        verifyElementText("<root>a<!--x-->b<?p i?><![CDATA[c]]>d</root>", "abcd");
        verifyElementText("<root><!--x-->abc</root>", "abc");
    }

    private void verifyElementText(String xml, String exp) throws Exception
    {
        for (boolean peek : new boolean[] { false, true }) {
            XMLEventReader2 er = reader(xml);
            er.nextEvent();
            assertTrue(er.nextEvent().isStartElement());
            if (peek) {
                er.peek();
            }
            assertEquals("peek="+peek, exp, er.getElementText());
            assertTrue(er.nextEvent().isEndDocument());
            er.close();
        }
    }

    @Test
    public void testElementTextInvalid() throws Exception
    {
        for (boolean peek : new boolean[] { false, true }) {
            // Child element not allowed
            XMLEventReader2 er = reader("<root>abc<leaf/></root>");
            er.nextEvent();
            er.nextEvent();
            if (peek) {
                er.peek();
            }
            try {
                er.getElementText();
                fail("Should not pass");
            } catch (XMLStreamException e) {
                // Without peeking, delegated to the stream reader; different message
                verifyException(e, peek ? "Expected a text token" : "can not contain child");
            }

            // Must be called right after START_ELEMENT
            er = reader("<root>abc<leaf/></root>");
            er.nextEvent();
            er.nextEvent();
            assertTrue(er.nextEvent().isCharacters());
            if (peek) {
                er.peek();
            }
            try {
                er.getElementText();
                fail("Should not pass");
            } catch (XMLStreamException e) {
                verifyException(e, "START_ELEMENT");
            }
        }
    }

    /*
    ///////////////////////////////////////////////////////////
    // nextTag()
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testNextTag() throws Exception
    {
        for (boolean peek : new boolean[] { false, true }) {
            XMLEventReader2 er = reader(
                    "<!--x--><root> <leaf/><!--x--><leaf/><?p i?><leaf/><![CDATA[ ]]></root>");
            verifyNextTag(er, peek, "root", true);
            for (int i = 0; i < 3; ++i) {
                verifyNextTag(er, peek, "leaf", true);
                verifyNextTag(er, peek, "leaf", false);
            }
            verifyNextTag(er, peek, "root", false);
            // Woodstox-specific: null for end-of-document
            if (peek) {
                assertTrue(er.peek().isEndDocument());
            }
            assertNull(er.nextTag());
            er.close();
        }
    }

    private void verifyNextTag(XMLEventReader2 er, boolean peek, String name, boolean start)
        throws Exception
    {
        if (peek) {
            er.peek();
        }
        XMLEvent evt = er.nextTag();
        assertEquals(start, evt.isStartElement());
        assertEquals(!start, evt.isEndElement());
        assertEquals(name, (start ? evt.asStartElement().getName()
                : evt.asEndElement().getName()).getLocalPart());
    }

    @Test
    public void testNextTagInvalid() throws Exception
    {
        for (boolean peek : new boolean[] { false, true }) {
            // Non-white space text
            for (String content : new String[] { "abc", "<![CDATA[abc]]>" }) {
                XMLEventReader2 er = reader("<root>"+content+"</root>");
                er.nextTag();
                if (peek) {
                    er.peek();
                }
                try {
                    er.nextTag();
                    fail("Should not pass");
                } catch (XMLStreamException e) {
                    verifyException(e, "Only all-whitespace");
                }
            }

            // DTD not skippable
            XMLEventReader2 er = reader("<!DOCTYPE root><root/>");
            assertTrue(er.nextEvent().isStartDocument());
            if (peek) {
                er.peek();
            }
            try {
                er.nextTag();
                fail("Should not pass");
            } catch (XMLStreamException e) {
                verifyException(e, "instead of START_ELEMENT");
            }
        }
    }

    /*
    ///////////////////////////////////////////////////////////
    // Iteration
    ///////////////////////////////////////////////////////////
     */

    @Test
    public void testPeekAndEndOfInput() throws Exception
    {
        XMLEventReader2 er = reader("<root/>");
        for (int i = 0; i < 4; ++i) {
            assertTrue(er.hasNext());
            assertTrue(er.hasNextEvent());
            XMLEvent peeked = er.peek();
            assertSame(peeked, er.peek());
            assertSame(peeked, er.next());
        }
        assertFalse(er.hasNext());
        assertFalse(er.hasNextEvent());
        assertNull(er.peek());
        try {
            er.nextEvent();
            fail("Should not pass");
        } catch (NoSuchElementException expected) { }
        try {
            er.next();
            fail("Should not pass");
        } catch (NoSuchElementException expected) { }
        er.close();
    }

    @Test
    public void testRemoveNotSupported() throws Exception
    {
        XMLEventReader2 er = reader("<root/>");
        er.next();
        try {
            er.remove();
            fail("Should not pass");
        } catch (UnsupportedOperationException e) {
            verifyException(e, "Can not remove");
        }
    }

    // Iterator.next() can not throw checked exceptions
    @Test
    public void testIteratorNextWrapsException() throws Exception
    {
        XMLEventReader2 er = reader("<root></wrong>");
        er.next();
        er.next();
        try {
            er.next();
            fail("Should not pass");
        } catch (RuntimeException e) {
            verifyException(e, "wrong");
            assertTrue("Unexpected cause: "+e.getCause(), e.getCause() instanceof XMLStreamException);
        }
    }

    @Test
    public void testProperties() throws Exception
    {
        XMLEventReader2 er = reader("<root/>");
        assertTrue(er.isPropertySupported(WstxInputProperties.P_MIN_TEXT_SEGMENT));
        assertFalse(er.isPropertySupported("no-such-property"));
        assertTrue(er.setProperty(WstxInputProperties.P_MIN_TEXT_SEGMENT, 17));
        assertEquals(17, er.getProperty(WstxInputProperties.P_MIN_TEXT_SEGMENT));
    }

    private XMLEventReader2 reader(String xml) throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(XMLInputFactory.IS_COALESCING, false);
        return constructEventReader(f, xml);
    }
}
