package wstxtest.wstream;

import java.io.*;

import javax.xml.stream.*;

import org.codehaus.stax2.*;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.InvalidCharHandler;
import com.ctc.wstx.api.WstxOutputProperties;

/**
 * This unit test suite verifies that output-side content validation
 * works as expected, when enabled.
 */
public class TestContentValidation
    extends BaseWriterTest
{
    final String COMMENT_CONTENT_IN = "can not have -- in there";
    final String COMMENT_CONTENT_OUT = "can not have - - in there";

    final String CDATA_CONTENT_IN = "CData in: <![CDATA[text]]>";
    final String CDATA_CONTENT_OUT = "CData in: <![CDATA[text]]>";
    // Prepended to CDATA content to test writing a slice not at array start
    final static String CDATA_PREFIX = "0123456789";

    final String PI_CONTENT_IN = "this should end PI: ?> shouldn't it?";
    final String PI_CONTENT_OUT = "this should end PI: ?> shouldn't it?";

    /**
     * NEL: the one char in 0x7F-0x9F that XML 1.1 does <b>not</b> restrict.
     */
    final static int NEL = 0x85;

    /**
     * Number of content types that can not use character entities, and thus
     * have to reject restricted chars outright; see
     * {@link #writeUnescapable}.
     */
    final static int UNESCAPABLE_KINDS = 6;

    /**
     * Number of content types that escape illegal chars as character
     * entities; see {@link #writeEscapable}.
     */
    final static int ESCAPABLE_KINDS = 3;

    /*
    ////////////////////////////////////////////////////
    // Main test methods
    ////////////////////////////////////////////////////
    */

    @Test
    public void testCommentChecking()
        throws XMLStreamException
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            for (int enc = 0; enc < 3; ++enc) {
                XMLStreamWriter2 sw;
                
                if (enc == 0) {
                    StringWriter strw = new StringWriter();
                    sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
                } else {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    String encStr = (enc == 1) ? "UTF-8" : "ISO-8859-1";
                    sw = (XMLStreamWriter2) f.createXMLStreamWriter(bos, encStr);
                }
                sw.writeStartDocument();
                sw.writeStartElement("root");
                try {
                    sw.writeComment(COMMENT_CONTENT_IN);
                    fail("Expected an XMLStreamException for illegal comment content (contains '--') in checking + non-fixing mode (type "+i+")");
                } catch (XMLStreamException sex) {
                    // good
                } catch (Throwable t) {
                    fail("Expected an XMLStreamException for illegal comment content (contains '--') in checking + non-fixing mode; got: "+t);
                }
            }
        }
    }

    @Test
    public void testCommentFixing()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, true);
            
            /* 24-Aug-2006, TSa: Let's also test with output stream-based
             *    output... writers may use different code
             */
            for (int enc = 0; enc < 3; ++enc) {
                XMLStreamWriter2 sw;
                StringWriter strw = null;
                ByteArrayOutputStream bos = null;
                String encStr = null;
                
                if (enc == 0) {
                    strw = new StringWriter();
                    sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
                } else {
                    bos = new ByteArrayOutputStream();
                    encStr = (enc == 1) ? "UTF-8" : "ISO-8859-1";
                        sw = (XMLStreamWriter2) f.createXMLStreamWriter(bos, encStr);
                }
                sw.writeStartDocument();
                sw.writeStartElement("root");
                /* now it should be ok, and result in one padded or
                 * 2 separate comments...
                 */
                sw.writeComment(COMMENT_CONTENT_IN);
                sw.writeEndElement();
                sw.writeEndDocument();
                sw.close();
                
                String output;
                if (strw != null) {
                    output = strw.toString();
                } else {
                    output = new String(bos.toByteArray(), encStr);
                }
                
                // so far so good; but let's ensure it also parses:
                XMLStreamReader sr = getReader(output);
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(COMMENT, sr.next());
                StringBuilder sb = new StringBuilder();
                sb.append(getAndVerifyText(sr));
                
                // May get another one too...?
                int type;
                
                while ((type = sr.next()) == COMMENT) {
                    sb.append(getAndVerifyText(sr));
                }
                
                /* Ok... now, except for additional spaces, we should have
                 * about the same content:
                 */
                /* For now, since it's wstx-specific, let's just hard-code
                 * exactly what we are to get:
                 */
                String act = sb.toString();
                if (!COMMENT_CONTENT_OUT.equals(act)) {
                    failStrings("Failed to properly quote comment content (type "+i+")",
                                COMMENT_CONTENT_OUT, act);
                }
                assertTokenType(END_ELEMENT, type);
            }
        }
    }

    @Test
    public void testCDataChecking()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            for (int itype = 0; itype < 3; ++itype) {
                XMLOutputFactory2 f = getFactory(i, true, false);
                
                /* 24-Aug-2006, TSa: Let's also test with output stream-based
                 *    output... writers may use different code
                 */
                for (int enc = 0; enc < 3; ++enc) {
                    XMLStreamWriter2 sw;
                    
                    if (enc == 0) {
                        StringWriter strw = new StringWriter();
                        sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
                    } else {
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        sw = (XMLStreamWriter2) f.createXMLStreamWriter
                            (bos, (enc == 1) ? "UTF-8" : "ISO-8859-1");
                    }
                    sw.writeStartDocument();
                    sw.writeStartElement("root");
                    try {
                        writeCData(sw, itype);
                        fail("Expected an XMLStreamException for illegal CDATA content (contains ']]>') in checking + non-fixing mode (type "+i+", itype "+itype+")");
                    } catch (XMLStreamException sex) {
                        // good; index is that within the char array passed
                        verifyException(sex, "(index "+(CDATA_CONTENT_IN.indexOf("]]>") + ((itype == 2) ? CDATA_PREFIX.length() : 0))+")");
                    } catch (Exception t) {
                        fail("Expected an XMLStreamException for illegal CDATA content (contains ']]>') in checking + non-fixing mode; got: "+t);
                    }
                }
            }
        }
    }

    @Test
    public void testCDataFixing()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            for (int itype = 0; itype < 3; ++itype) {
                XMLOutputFactory2 f = getFactory(i, true, true);
                
                /* 24-Aug-2006, TSa: Let's also test with output stream-based
                 *    output... writers may use different code
                 */
                for (int enc = 0; enc < 3; ++enc) {
                    XMLStreamWriter2 sw;
                    StringWriter strw = null;
                    ByteArrayOutputStream bos = null;
                    String encStr = null;
                    
                    if (enc == 0) {
                        strw = new StringWriter();
                        sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
                    } else {
                        bos = new ByteArrayOutputStream();
                        encStr = (enc == 1) ? "UTF-8" : "ISO-8859-1";
                        sw = (XMLStreamWriter2) f.createXMLStreamWriter(bos, encStr);
                    }
                    
                    sw.writeStartDocument();
                    sw.writeStartElement("root");
                    /* now it should be ok, and result in two separate CDATA
                     * segments...
                     */
                    writeCData(sw, itype);
                    sw.writeEndElement();
                    sw.writeEndDocument();
                    sw.close();
                    
                    String output;
                    if (strw != null) {
                        output = strw.toString();
                    } else {
                        output = new String(bos.toByteArray(), encStr);
                    }
                    
                    // so far so good; but let's ensure it also parses:
                    XMLStreamReader sr = getReader(output);
                    assertTokenType(START_ELEMENT, sr.next());
                    int type = sr.next();
                    
                    assertTokenType(CDATA, type);
                    StringBuilder sb = new StringBuilder();
                    sb.append(getAndVerifyText(sr));
                    
                    // Should be getting one or more segments...
                    while ((type = sr.next()) == CDATA) {
                        sb.append(getAndVerifyText(sr));
                    }
                    
                    String act = sb.toString();
                    if (!CDATA_CONTENT_OUT.equals(act)) {
                        failStrings("Failed to properly quote CDATA content (type "+i+", itype "+itype+")",
                                    CDATA_CONTENT_OUT, act);
                    }
                    assertTokenType(END_ELEMENT, type);
                }
            }
        }
    }

    // Error index must be relative to caller's array even when invalid
    // chars were replaced (in a copy) before "]]>" check
    @Test
    public void testCDataCheckingIndexWithReplacedChars()
        throws Exception
    {
        final String content = "\u0001" + CDATA_CONTENT_IN;
        final char[] ch = (CDATA_PREFIX + content + "xy").toCharArray();
        final int expIndex = CDATA_PREFIX.length() + content.indexOf("]]>");

        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            f.setProperty(WstxOutputProperties.P_OUTPUT_INVALID_CHAR_HANDLER,
                    new InvalidCharHandler.ReplacingHandler('x'));
            for (int enc = 0; enc < 3; ++enc) {
                XMLStreamWriter2 sw = createWriter(f, enc, null);
                sw.writeStartDocument();
                sw.writeStartElement("root");
                try {
                    sw.writeCData(ch, CDATA_PREFIX.length(), content.length());
                    fail("Expected an XMLStreamException for illegal CDATA content (type "+i+", enc "+enc+")");
                } catch (XMLStreamException e) {
                    verifyException(e, "(index "+expIndex+")");
                }
            }
        }
    }

    @Test
    public void testPIChecking()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            
            /* 24-Aug-2006, TSa: Let's also test with output stream-based
             *    output... writers may use different code
             */
            for (int enc = 0; enc < 3; ++enc) {
                XMLStreamWriter2 sw;
                
                if (enc == 0) {
                    StringWriter strw = new StringWriter();
                    sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
                } else {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    sw = (XMLStreamWriter2) f.createXMLStreamWriter
                        (bos, (enc == 1) ? "UTF-8" : "ISO-8859-1");
                }
                sw.writeStartDocument();
                sw.writeStartElement("root");
                try {
                    sw.writeProcessingInstruction("target", PI_CONTENT_IN);
                    fail("Expected an XMLStreamException for illegal PI content (contains '?>') in checking + non-fixing mode (type "+enc+")");
                } catch (XMLStreamException sex) {
                    // good
                } catch (Exception t) {
                    fail("Expected an XMLStreamException for illegal PI content (contains '?>') in checking + non-fixing mode; got: "+t);
                }
            }
        }
    }
    
    // // Note: no way (currently?) to fix PI content; thus, no test:

    final String COMMENT_TRAILING_HYPHEN_IN = "comment ends with-";
    final String COMMENT_TRAILING_HYPHEN_OUT = "comment ends with- ";

    /**
     * A comment must not end with a hyphen either: the trailing '-' merges
     * with the appended "-->" to form the illegal "--->" end marker. This is
     * checked for the StringWriter/UTF-8 paths, but the ISO-8859-1 and
     * US-ASCII paths use different writer classes.
     */
    @Test
    public void testCommentTrailingHyphenChecking()
        throws XMLStreamException
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            for (int enc = 0; enc < 4; ++enc) {
                XMLStreamWriter2 sw = createWriter(f, enc, null);
                sw.writeStartDocument();
                sw.writeStartElement("root");
                try {
                    sw.writeComment(COMMENT_TRAILING_HYPHEN_IN);
                    fail("Expected an XMLStreamException for comment ending in '-' in checking + non-fixing mode (type "+i+", enc "+enc+")");
                } catch (XMLStreamException sex) {
                    // good
                } catch (Throwable t) {
                    fail("Expected an XMLStreamException for comment ending in '-' in checking + non-fixing mode; got: "+t);
                }
            }
        }
    }

    @Test
    public void testCommentTrailingHyphenFixing()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, true);
            for (int enc = 0; enc < 4; ++enc) {
                ByteArrayOutputStream bos = (enc == 0) ? null : new ByteArrayOutputStream();
                String encStr = encodingFor(enc);
                StringWriter strw = (enc == 0) ? new StringWriter() : null;
                XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { strw, bos });
                sw.writeStartDocument();
                sw.writeStartElement("root");
                sw.writeComment(COMMENT_TRAILING_HYPHEN_IN);
                sw.writeEndElement();
                sw.writeEndDocument();
                sw.close();

                String output = (strw != null) ? strw.toString()
                    : new String(bos.toByteArray(), encStr);

                // The fixed output must round-trip as a single comment:
                XMLStreamReader sr = getReader(output);
                assertTokenType(START_ELEMENT, sr.next());
                assertTokenType(COMMENT, sr.next());
                String act = getAndVerifyText(sr);
                if (!COMMENT_TRAILING_HYPHEN_OUT.equals(act)) {
                    failStrings("Failed to properly pad comment ending in '-' (type "+i+", enc "+enc+")",
                                COMMENT_TRAILING_HYPHEN_OUT, act);
                }
                assertTokenType(END_ELEMENT, sr.next());
            }
        }
    }

    /**
     * [woodstox-core#316]: U+009F is a restricted character in XML 1.1, as is
     * the rest of the C1 range 0x7F-0x9F bar NEL (0x85). In comment, CDATA, PI
     * and raw content it can not be replaced by a character entity, so the
     * ISO-8859-1 writer has to reject it. The C1 check in
     * {@code ISOLatin1XmlWriter} used '&lt;' where the matching reader-side
     * check ({@code ISOLatinReader}) uses '&lt;=', so 0x9F alone slipped
     * through and was emitted as a raw byte -- output that Woodstox itself
     * then refuses to read.
     */
    @Test
    public void testXml11RestrictedC1InIsoLatin1()
        throws XMLStreamException
    {
        for (int c1 = 0x7F; c1 <= 0x9F; ++c1) {
            if (c1 == NEL) { // not restricted; see testXml11NelNotRejectedInIsoLatin1()
                continue;
            }
            for (int i = 0; i <= 2; ++i) {
                XMLOutputFactory2 f = getFactory(i, true, false);
                for (int kind = 0; kind < UNESCAPABLE_KINDS; ++kind) {
                    XMLStreamWriter2 sw = startXml11Latin1Doc(f, new ByteArrayOutputStream());
                    try {
                        writeUnescapable(sw, kind, "x" + ((char) c1) + "y");
                        fail("Expected an XMLStreamException for restricted XML 1.1 char U+00"
                                +Integer.toHexString(c1).toUpperCase()
                                +" in unescapable ISO-8859-1 content (type "+i+", kind "+kind+")");
                    } catch (XMLStreamException sex) {
                        // good
                    }
                }
            }
        }
    }

    /**
     * NEL (U+0085) is deliberately excluded from the XML 1.1 restricted range,
     * so it must keep being written literally: the [woodstox-core#316] fix
     * widened the rejected range by one character and must not widen it by two.
     */
    @Test
    public void testXml11NelNotRejectedInIsoLatin1()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            for (int kind = 0; kind < UNESCAPABLE_KINDS; ++kind) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                XMLStreamWriter2 sw = startXml11Latin1Doc(f, bos);
                writeUnescapable(sw, kind, "x" + ((char) NEL) + "y");
                sw.writeEndElement();
                sw.writeEndDocument();
                sw.close();

                if (indexOfByte(bos.toByteArray(), NEL) < 0) {
                    fail("NEL (U+0085) not written literally in XML 1.1 ISO-8859-1 output (type "+i+", kind "+kind+")");
                }
            }
        }
    }

    /**
     * The [woodstox-core#316] fix must not touch valid ISO-8859-1 chars
     * (0xA0-0xFF), which remain legal literal XML 1.1 content.
     */
    @Test
    public void testXml11ValidHighLatin1Unaffected()
        throws Exception
    {
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 sw = startXml11Latin1Doc(f, bos);
            // NBSP, e-acute, y-diaeresis (escaped to keep this file pure ASCII)
            final String content = "x\u00A0\u00E9\u00FFy";
            sw.writeCData(content);
            sw.writeEndElement();
            sw.writeEndDocument();
            sw.close();

            // Must be emitted as single literal bytes, not escaped or replaced
            byte[] doc = bos.toByteArray();
            for (int ch : new int[] { 0xA0, 0xE9, 0xFF }) {
                if (indexOfByte(doc, ch) < 0) {
                    fail("Valid high ISO-8859-1 char 0x"+Integer.toHexString(ch)
                            +" missing from raw XML 1.1 output (type "+i+")");
                }
            }

            XMLStreamReader sr = getReader(new String(doc, "ISO-8859-1"));
            assertTokenType(START_ELEMENT, sr.next());
            assertTokenType(CDATA, sr.next());
            if (!content.equals(getAndVerifyText(sr))) {
                fail("Valid high ISO-8859-1 CDATA content was altered (type "+i+")");
            }
        }
    }

    /**
     * [woodstox-core#352]: U+FFFE and U+FFFF are excluded from production [2]
     * Char, so they can be written neither literally nor as a character
     * reference. Text and attribute values took the "not representable in
     * this encoding" branch instead, and were emitted as "&amp;#xfffe;" --
     * output Woodstox itself then refuses to read.
     */
    @Test
    public void testNonCharsRejectedInEscapableContent()
        throws XMLStreamException
    {
        verifyNonCharsRejected(true, 3, ESCAPABLE_KINDS);
    }

    /**
     * [woodstox-core#352], unescapable half: the char-backed backend
     * ({@code BufferingXmlWriter}, used for Writer output and for UTF-8/UTF-16
     * byte output) wrote U+FFFE/U+FFFF straight through into CDATA, comments
     * and PI bodies.
     */
    @Test
    public void testNonCharsRejectedInUnescapableContent()
        throws XMLStreamException
    {
        // encodings: StringWriter, UTF-8; kinds: comment, CDATA x2, PI
        verifyNonCharsRejected(false, 1, 4);
    }

    /**
     * The [woodstox-core#352] fix must go through the configured
     * {@link InvalidCharHandler} like every other invalid char, so that
     * callers which opt into replacement keep getting readable output.
     */
    @Test
    public void testNonCharsReplacedByHandler()
        throws Exception
    {
        for (int enc = 0; enc <= 3; ++enc) {
            XMLOutputFactory2 f = getFactory(1, true, false);
            f.setProperty(WstxOutputProperties.P_OUTPUT_INVALID_CHAR_HANDLER,
                    new InvalidCharHandler.ReplacingHandler('?'));
            StringWriter strw = new StringWriter();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { strw, bos });
            sw.writeStartElement("root");
            // non-chars escaped to keep this file pure ASCII
            sw.writeAttribute("attr", "x\uFFFEy");
            sw.writeCharacters("a\uFFFFb");
            if (enc <= 1) { // CDATA has no character-entity fallback at all
                sw.writeCData("c\uFFFEd");
            }
            sw.writeEndElement();
            sw.writeEndDocument();
            sw.close();

            XMLStreamReader sr = getReader(outputAsString(enc, strw, bos));
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals("x?y", sr.getAttributeValue(0));
            assertTokenType(CHARACTERS, sr.next());
            assertEquals("a?b", getAndVerifyText(sr));
            if (enc <= 1) {
                assertTokenType(CDATA, sr.next());
                assertEquals("c?d", getAndVerifyText(sr));
            }
        }
    }

    /**
     * With content validation disabled, ISO-8859-1 and US-ASCII writers
     * escape control chars instead of reporting them: [woodstox-core#352]
     * fix must not make U+FFFE/U+FFFF any stricter than that.
     */
    @Test
    public void testNonCharsNotCheckedIfValidationDisabled()
        throws Exception
    {
        for (int enc = 2; enc <= 3; ++enc) {
            for (int kind = 0; kind < ESCAPABLE_KINDS; ++kind) {
                XMLOutputFactory2 f = getFactory(1, false, false);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { null, bos });
                sw.writeStartElement("root");
                writeEscapable(sw, kind, "a\u0001b\uFFFEc\uFFFFd");
                sw.writeEndElement();
                sw.close();

                String doc = outputAsString(enc, null, bos);
                if (!doc.contains("a&#x1;b&#xfffe;c&#xffff;d")) {
                    fail("Unexpected output (enc "+enc+", kind "+kind+"): "+doc);
                }
            }
        }
    }

    /**
     * U+FDD0-U+FDEF and the supplementary non-characters (U+1FFFE here) are
     * discouraged but <b>are</b> production [2] Char, so the
     * [woodstox-core#352] fix must leave them alone.
     */
    @Test
    public void testOtherNonCharactersStillWritten()
        throws Exception
    {
        for (int enc = 0; enc <= 3; ++enc) {
            XMLOutputFactory2 f = getFactory(1, true, false);
            StringWriter strw = new StringWriter();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { strw, bos });
            sw.writeStartElement("root");
            // U+FDD0 and U+1FFFE, escaped to keep this file pure ASCII
            sw.writeCharacters("a\uFDD0b\uD83F\uDFFEc");
            sw.writeEndElement();
            sw.writeEndDocument();
            sw.close();

            XMLStreamReader sr = getReader(outputAsString(enc, strw, bos));
            assertTokenType(START_ELEMENT, sr.next());
            assertTokenType(CHARACTERS, sr.next());
            assertEquals("a\uFDD0b\uD83F\uDFFEc", getAndVerifyText(sr));
        }
    }

    /**
     * Encoding pseudo-attribute of the xml declaration is written as is,
     * within quotes, so it has to be a legal {@code EncName}: otherwise
     * a quote in it ends the value and the rest is taken as part of the
     * declaration.
     */
    @Test
    public void testXmlDeclEncodingChecking()
        throws Exception
    {
        final String[] invalid = new String[] {
            "x' y='z", "UTF-8\" standalone=\"yes", "UTF-8'?><!--", "UTF 8", "8859_1"
        };
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            for (int enc = 0; enc <= 3; ++enc) {
                for (String encName : invalid) {
                    // Both the basic Stax and the Stax2 variant
                    for (boolean stax2 : new boolean[] { false, true }) {
                        XMLStreamWriter2 sw = createWriter(f, enc, null);
                        try {
                            if (stax2) {
                                sw.writeStartDocument("1.0", encName, true);
                            } else {
                                sw.writeStartDocument(encName, "1.0");
                            }
                            fail("Expected an XMLStreamException for encoding '"+encName
                                    +"' (type "+i+", enc "+enc+", stax2 "+stax2+")");
                        } catch (XMLStreamException sex) {
                            verifyException(sex, "Illegal encoding argument");
                        }
                    }
                }
            }
        }
    }

    /**
     * Counterpart of {@link #testXmlDeclEncodingChecking}: legal encoding
     * names are written out exactly as before.
     */
    @Test
    public void testXmlDeclValidEncodingUnaffected()
        throws Exception
    {
        final String[] valid = new String[] {
            "UTF-8", "ISO-8859-1", "US-ASCII", "Shift_JIS", "x-MS932_0213", "ANSI_X3.4-1968"
        };
        for (int enc = 0; enc <= 3; ++enc) {
            for (String encName : valid) {
                assertEquals("enc "+enc,
                        "<?xml version='1.0' encoding='"+encName+"'?><root/>",
                        writeXmlDeclDoc(enc, true, encName));
            }
        }
    }

    /**
     * If no encoding is passed for xml declaration, one that the writer was
     * created with is used: if that is a JDK alias that is not a legal
     * {@code EncName}, canonical name is to be written instead.
     */
    @Test
    public void testXmlDeclEncodingAliasFromFactory()
        throws Exception
    {
        final String[][] aliases = new String[][] {
            { "8859_1", "ISO-8859-1" },
            { "ISO_8859-1:1987", "ISO-8859-1" },
            { "646", "US-ASCII" },
            // but legal names are not changed, even if not canonical
            { "latin1", "latin1" }
        };
        for (String[] alias : aliases) {
            for (boolean passVersion : new boolean[] { false, true }) {
                assertEquals("encoding "+alias[0]+", passVersion "+passVersion,
                        "<?xml version='1.0' encoding='"+alias[1]+"'?><root/>",
                        writeFactoryEncodingDoc(alias[0], true, passVersion));
                // and nothing is changed if validation disabled
                assertEquals("encoding "+alias[0]+", passVersion "+passVersion,
                        "<?xml version='1.0' encoding='"+alias[0]+"'?><root/>",
                        writeFactoryEncodingDoc(alias[0], false, passVersion));
            }
        }
    }

    /**
     * Public id of DOCTYPE declaration is written as is, within double
     * quotes, so it may only have {@code PubidChar} characters: otherwise
     * a double quote in it ends the literal and the rest is taken as part
     * of the declaration.
     */
    @Test
    public void testDoctypePublicIdChecking()
        throws Exception
    {
        final String[] invalid = new String[] {
            "a\"b",
            "-//me//EN\" \"other.dtd\" [<!ENTITY e \"x\">]><!--",
            "a<b", "a>b", "a&b", "a\tb", "caf\u00E9"
        };
        for (int i = 0; i <= 2; ++i) {
            XMLOutputFactory2 f = getFactory(i, true, false);
            for (int enc = 0; enc <= 3; ++enc) {
                for (String publicId : invalid) {
                    XMLStreamWriter2 sw = createWriter(f, enc, null);
                    try {
                        sw.writeDTD("root", "sys.dtd", publicId, null);
                        fail("Expected an XMLStreamException for public id '"+publicId
                                +"' (type "+i+", enc "+enc+")");
                    } catch (XMLStreamException sex) {
                        verifyException(sex, "in DOCTYPE public id");
                    }
                }
            }
        }
    }

    /**
     * Counterpart of {@link #testDoctypePublicIdChecking}: public ids that
     * only have {@code PubidChar} characters (apostrophe included) are
     * written out exactly as before.
     */
    @Test
    public void testDoctypeValidPublicIdUnaffected()
        throws Exception
    {
        final String[] valid = new String[] {
            "-//W3C//DTD XHTML 1.0 Strict//EN", "", "a'b (c)+,./:=?;!*#@$_%"
        };
        for (int enc = 0; enc <= 3; ++enc) {
            for (String publicId : valid) {
                assertEquals("enc "+enc,
                        "<!DOCTYPE root PUBLIC \""+publicId+"\" \"sys.dtd\"><root/>",
                        writeDoctypeDoc(enc, true, publicId));
            }
        }
    }

    /**
     * Checks of xml declaration encoding and DOCTYPE public id are part of
     * content validation: nothing is checked if that is disabled.
     */
    @Test
    public void testXmlDeclAndDoctypeNotCheckedIfValidationDisabled()
        throws Exception
    {
        for (int enc = 0; enc <= 3; ++enc) {
            assertEquals("enc "+enc, "<?xml version='1.0' encoding='x' y='z'?><root/>",
                    writeXmlDeclDoc(enc, false, "x' y='z"));
            assertEquals("enc "+enc, "<!DOCTYPE root PUBLIC \"a\"b\" \"sys.dtd\"><root/>",
                    writeDoctypeDoc(enc, false, "a\"b"));
        }
    }

    /*
////////////////////////////////////////////////////
// Internal methods
////////////////////////////////////////////////////
*/

    private void verifyNonCharsRejected(boolean escapable, int maxEnc, int kinds)
        throws XMLStreamException
    {
        for (int c = 0xFFFE; c <= 0xFFFF; ++c) {
            String content = "x" + ((char) c) + "y";
            for (int i = 0; i <= 2; ++i) {
                XMLOutputFactory2 f = getFactory(i, true, false);
                for (int enc = 0; enc <= maxEnc; ++enc) {
                    for (int kind = 0; kind < kinds; ++kind) {
                        XMLStreamWriter2 sw = createWriter(f, enc, null);
                        sw.writeStartDocument();
                        sw.writeStartElement("root");
                        try {
                            if (escapable) {
                                writeEscapable(sw, kind, content);
                            } else {
                                writeUnescapable(sw, kind, content);
                            }
                            fail("Expected an XMLStreamException for U+"
                                    +Integer.toHexString(c).toUpperCase()
                                    +" (escapable? "+escapable+", type "+i+", enc "+enc+", kind "+kind+")");
                        } catch (XMLStreamException sex) {
                            // good
                        }
                    }
                }
            }
        }
    }

    private String writeXmlDeclDoc(int enc, boolean checkAll, String encName)
        throws Exception
    {
        XMLOutputFactory2 f = getFactory(1, checkAll, false);
        StringWriter strw = new StringWriter();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { strw, bos });
        sw.writeStartDocument(encName, "1.0");
        sw.writeEmptyElement("root");
        sw.writeEndDocument();
        sw.close();
        return outputAsString(enc, strw, bos);
    }

    private String writeFactoryEncodingDoc(String encName, boolean checkAll,
            boolean passVersion)
        throws Exception
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter sw = getFactory(1, checkAll, false).createXMLStreamWriter(bos, encName);
        if (passVersion) {
            sw.writeStartDocument("1.0");
        } else {
            sw.writeStartDocument();
        }
        sw.writeEmptyElement("root");
        sw.writeEndDocument();
        sw.close();
        return bos.toString("ISO-8859-1");
    }

    private String writeDoctypeDoc(int enc, boolean checkAll, String publicId)
        throws Exception
    {
        XMLOutputFactory2 f = getFactory(1, checkAll, false);
        StringWriter strw = new StringWriter();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 sw = createWriter(f, enc, new Object[] { strw, bos });
        sw.writeDTD("root", "sys.dtd", publicId, null);
        sw.writeEmptyElement("root");
        sw.writeEndDocument();
        sw.close();
        return outputAsString(enc, strw, bos);
    }

    private String outputAsString(int enc, StringWriter strw, ByteArrayOutputStream bos)
        throws IOException
    {
        return (enc == 0) ? strw.toString()
                : new String(bos.toByteArray(), encodingFor(enc));
    }

    /**
     * Writes given content as one of the content types that escape illegal
     * characters as character entities; covers both the String and char[]
     * variants, since writers implement them separately.
     */
    private void writeEscapable(XMLStreamWriter2 sw, int kind, String content)
        throws XMLStreamException
    {
        char[] ch = content.toCharArray();

        switch (kind) {
        case 0:
            sw.writeCharacters(content);
            break;
        case 1:
            sw.writeCharacters(ch, 0, ch.length);
            break;
        default:
            sw.writeAttribute("attr", content);
            break;
        }
    }

    // enc: 0 -> StringWriter, 1 -> UTF-8, 2 -> ISO-8859-1, 3 -> US-ASCII
    private String encodingFor(int enc)
    {
        switch (enc) {
        case 1: return "UTF-8";
        case 2: return "ISO-8859-1";
        case 3: return "US-ASCII";
        default: return null;
        }
    }

    private XMLStreamWriter2 createWriter(XMLOutputFactory2 f, int enc, Object[] sinks)
        throws XMLStreamException
    {
        if (enc == 0) {
            StringWriter strw = (sinks == null) ? new StringWriter() : (StringWriter) sinks[0];
            return (XMLStreamWriter2) f.createXMLStreamWriter(strw);
        }
        ByteArrayOutputStream bos = (sinks == null) ? new ByteArrayOutputStream() : (ByteArrayOutputStream) sinks[1];
        return (XMLStreamWriter2) f.createXMLStreamWriter(bos, encodingFor(enc));
    }

    private XMLOutputFactory2 getFactory(int type, boolean checkAll, boolean fixAll)
        throws XMLStreamException
    {
        XMLOutputFactory2 f = getOutputFactory();
        // type 0 -> non-ns, 1 -> ns, non-repairing, 2 -> ns, repairing
        setNamespaceAware(f, type > 0); 
        setRepairing(f, type > 1); 
        setValidateAll(f, checkAll);
        setFixContent(f, fixAll);
        return f;
    }

    /**
     * @param itype 0 for String, 1 for whole char array, 2 for part of
     *        a char array (not at its start)
     */
    private void writeCData(XMLStreamWriter2 sw, int itype)
        throws XMLStreamException
    {
        if (itype == 0) {
            sw.writeCData(CDATA_CONTENT_IN);
        } else if (itype == 1) {
            char[] ch = CDATA_CONTENT_IN.toCharArray();
            sw.writeCData(ch, 0, ch.length);
        } else {
            char[] ch = (CDATA_PREFIX + CDATA_CONTENT_IN + "xy").toCharArray();
            sw.writeCData(ch, CDATA_PREFIX.length(), CDATA_CONTENT_IN.length());
        }
    }

    private XMLStreamReader getReader(String content)
        throws XMLStreamException
    {
        XMLInputFactory2 f = getInputFactory();
        setCoalescing(f, false);
        return f.createXMLStreamReader(new StringReader(content));
    }

    private XMLStreamWriter2 startXml11Latin1Doc(XMLOutputFactory2 f, ByteArrayOutputStream bos)
        throws XMLStreamException
    {
        XMLStreamWriter2 sw = (XMLStreamWriter2) f.createXMLStreamWriter(bos, "ISO-8859-1");
        sw.writeStartDocument("ISO-8859-1", "1.1");
        sw.writeStartElement("root");
        return sw;
    }

    /**
     * Writes given content as one of the content types that can not fall back
     * on character entities; covers both the String and char[] variants, since
     * writers implement them separately.
     */
    private void writeUnescapable(XMLStreamWriter2 sw, int kind, String content)
        throws XMLStreamException
    {
        char[] ch = content.toCharArray();

        switch (kind) {
        case 0:
            sw.writeComment(content);
            break;
        case 1:
            sw.writeCData(content);
            break;
        case 2:
            sw.writeCData(ch, 0, ch.length);
            break;
        case 3:
            sw.writeProcessingInstruction("target", content);
            break;
        case 4:
            sw.writeRaw(content);
            break;
        default:
            sw.writeRaw(ch, 0, ch.length);
            break;
        }
    }

    private int indexOfByte(byte[] data, int b)
    {
        for (int i = 0; i < data.length; ++i) {
            if ((data[i] & 0xFF) == b) {
                return i;
            }
        }
        return -1;
    }
}

