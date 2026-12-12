package wstxtest.stream;

import java.io.StringWriter;

import javax.xml.stream.*;

import org.codehaus.stax2.XMLStreamReader2;

import org.junit.jupiter.api.Test;

/**
 * The supplementary part of the XML <code>NameStartChar</code> /
 * <code>NameChar</code> productions stops at <code>[#x10000-#xEFFFF]</code>,
 * in XML 1.0 (5th ed) as well as XML 1.1. Names are classified one UTF-16 code
 * unit at a time and the whole high surrogate range used to be accepted, so
 * code points from U+F0000 up (planes 15 and 16) passed as name characters
 * everywhere a name is read or written.
 */
public class TestNonBmpNames
    extends BaseStreamTest
{
    final static String CP_10000 = new String(Character.toChars(0x10000));
    final static String CP_EFFFF = new String(Character.toChars(0xEFFFF));
    final static String CP_F0000 = new String(Character.toChars(0xF0000));
    final static String CP_10FFFF = new String(Character.toChars(0x10FFFF));

    @Test
    public void testLegalSupplementaryNames() throws Exception
    {
        for (String decl : new String[] { "", "<?xml version='1.1'?>" }) {
            for (String cp : new String[] { CP_10000, CP_EFFFF }) {
                readFully(decl+"<"+cp+" a"+cp+"='1'><?"+cp+" d?></"+cp+">");
            }
        }
    }

    @Test
    public void testIllegalSupplementaryNames() throws Exception
    {
        for (String decl : new String[] { "", "<?xml version='1.1'?>" }) {
            for (String cp : new String[] { CP_F0000, CP_10FFFF }) {
                expectFailure(decl+"<"+cp+"/>");
                expectFailure(decl+"<r"+cp+"/>");
                expectFailure(decl+"<r a"+cp+"='1'/>");
                expectFailure(decl+"<r><?p"+cp+" d?></r>");
                expectFailure(decl+"<!DOCTYPE r"+cp+"><r"+cp+"/>");
            }
        }
    }

    @Test
    public void testIllegalSupplementaryNameOnWrite() throws Exception
    {
        XMLOutputFactory f = getOutputFactory();
        setValidateNames(f, true);

        // legal plane still writes
        XMLStreamWriter sw = f.createXMLStreamWriter(new StringWriter());
        sw.writeStartElement("e"+CP_EFFFF);
        sw.writeEndElement();
        sw.close();

        for (String cp : new String[] { CP_F0000, CP_10FFFF }) {
            sw = f.createXMLStreamWriter(new StringWriter());
            try {
                sw.writeStartElement("e"+cp);
                fail("Expected a failure for element name with code point past U+EFFFF");
            } catch (XMLStreamException expected) {
                assertTrue("Expected message about an illegal name character, got: "
                        +expected.getMessage(),
                        expected.getMessage().indexOf("Illegal name character") >= 0);
            }
        }
    }

    /*
    ///////////////////////////////////////////////////////////
    // Helper methods
    ///////////////////////////////////////////////////////////
     */

    private void readFully(String xml) throws XMLStreamException
    {
        XMLStreamReader2 sr = constructStreamReader(getInputFactory(), xml);
        while (sr.hasNext()) {
            sr.next();
        }
        sr.close();
    }

    private void expectFailure(String xml) throws XMLStreamException
    {
        try {
            readFully(xml);
        } catch (XMLStreamException expected) {
            return;
        }
        fail("Expected a failure for name with code point past U+EFFFF, input: "+xml);
    }
}
