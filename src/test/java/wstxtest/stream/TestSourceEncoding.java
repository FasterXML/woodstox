package wstxtest.stream;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.Source;
import javax.xml.transform.sax.SAXSource;

import org.codehaus.stax2.io.Stax2BlockSource;
import org.codehaus.stax2.io.Stax2ByteArraySource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

import com.ctc.wstx.sax.WstxSAXParserFactory;

import wstxtest.BaseWstxTest;

/**
 * Tests to verify that encoding explicitly specified for a {@link Source}, for
 * {@link InputSource} (SAX), or along with a stream, is used
 * for decoding bytes.
 */
public class TestSourceEncoding extends BaseWstxTest
{
    private final static String ENC = "ISO-8859-1";
    private final static String TEXT = "caf\u00e9";

    @Test
    public void testExplicitEncoding() throws Exception
    {
        verifyText(doc(), ENC);
    }

    @Test
    public void testSAXSourceWithSystemId(@TempDir Path dir) throws Exception
    {
        Path f = dir.resolve("doc.xml");
        Files.write(f, doc());
        InputSource src = new InputSource(f.toUri().toString());
        src.setEncoding(ENC);
        verifyText(new SAXSource(src));
    }

    @Test
    public void testStax2SourceWithStream() throws Exception
    {
        final boolean[] closed = new boolean[1];
        Stax2BlockSource src = stax2Source(closed);
        src.setEncoding(ENC);
        verifyText(src);
        // Stream owned by Woodstox, must be closed
        assertTrue(closed[0]);
    }

    @Test
    public void testStax2ByteArraySource() throws Exception
    {
        // Use an offset, to verify only specified part is read
        byte[] doc = ("##<root>"+TEXT+"</root>##").getBytes(StandardCharsets.ISO_8859_1);
        Stax2ByteArraySource src = new Stax2ByteArraySource(doc, 2, doc.length - 4);
        src.setEncoding(ENC);
        verifyText(src);
    }

    // Explicit encoding has precedence over one in xml declaration
    @Test
    public void testConflictingDeclaration() throws Exception
    {
        byte[] doc = ("<?xml version='1.0' encoding='UTF-8'?><root>"+TEXT+"</root>")
                .getBytes(StandardCharsets.ISO_8859_1);
        verifyText(doc, ENC);
    }

    // Conflict must be reported as a warning
    @Test
    public void testConflictingDeclarationWarning() throws Exception
    {
        byte[] doc = ("<?xml version='1.0' encoding='UTF-8'?><root>"+TEXT+"</root>")
                .getBytes(StandardCharsets.ISO_8859_1);
        for (String enc : new String[] { ENC, "UTF-8" }) {
            final List<String> warnings = new ArrayList<>();
            XMLInputFactory f = getNewInputFactory();
            f.setXMLReporter((msg, type, info, loc) -> warnings.add(msg));
            f.createXMLStreamReader(new ByteArrayInputStream(doc), enc).close();
            f.createXMLStreamReader(saxSource(doc, enc)).close();
            assertEquals(ENC.equals(enc) ? 2 : 0, warnings.size());
            for (String msg : warnings) {
                assertTrue(msg, msg.startsWith("Inconsistent text encoding"));
            }
        }
    }

    // Documents too short to have xml declaration
    @Test
    public void testByteOrderMarkShortDoc() throws Exception
    {
        for (String enc : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE" }) {
            verifyText("", "\uFEFF<a/>".getBytes(enc), enc);
        }
    }

    // BOM has precedence over both explicit encoding and xml declaration
    @Test
    public void testConflictingByteOrderMark() throws Exception
    {
        for (String actual : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
            for (String enc : new String[] { ENC, "windows-1252", "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32" }) {
                for (String decl : new String[] { "", "<?xml version='1.0' encoding='"+ENC+"'?>" }) {
                    verifyText(("\uFEFF"+decl+"<root>"+TEXT+"</root>").getBytes(actual), enc);
                }
            }
        }
    }

    // Same if UTF-16 or UTF-32 is detected from xml declaration
    @Test
    public void testConflictingMultiByteEncoding() throws Exception
    {
        for (String actual : new String[] { "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
            for (String enc : new String[] { ENC, "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
                for (String decl : new String[] { "", " encoding='"+actual+"'" }) {
                    verifyText(("<?xml version='1.0'"+decl+"?><root>"+TEXT+"</root>")
                            .getBytes(actual), enc);
                }
            }
        }
    }

    // BOM must be found at the start of the document, not of the underlying array
    @Test
    public void testByteOrderMarkWithOffset() throws Exception
    {
        for (String actual : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
            for (String enc : new String[] { null, ENC }) {
                byte[] doc = ("\uFEFF<root>"+TEXT+"</root>").getBytes(actual);
                byte[] b = new byte[doc.length + 5];
                System.arraycopy(doc, 0, b, 5, doc.length);
                Stax2ByteArraySource src = new Stax2ByteArraySource(b, 5, doc.length);
                src.setEncoding(enc);
                verifyText(src);
            }
        }
    }

    // Byte order must be detected if encoding does not specify it
    @Test
    public void testByteOrderDetection() throws Exception
    {
        for (String order : new String[] { "BE", "LE" }) {
            for (String enc : new String[] { "UTF-16", "UTF-32", "UCS-2", "UCS-4", "unicode" }) {
                String actual = (enc.contains("32") || enc.contains("4") ? "UTF-32" : "UTF-16") + order;
                String doc = "<?xml version='1.0'?><root>"+TEXT+"</root>";
                verifyText(doc.getBytes(actual), enc);
                verifyText(("\uFEFF"+doc).getBytes(actual), enc);
            }
            // and when it can not be detected, one specified must be used
            for (String enc : new String[] { "UTF-16", "UTF-32" }) {
                byte[] doc = ("\n<root>"+TEXT+"</root>").getBytes(enc+order);
                verifyText(doc, enc+order);
                // or the order of the first character, if none specified
                verifyText(doc, enc);
            }
            verifyText(("<root>"+TEXT+"</root>").getBytes("UTF-16"+order), "UTF-16");
        }
    }

    // Name must be accepted if JDK knows it, or if Woodstox does
    @Test
    public void testEncodingAliases() throws Exception
    {
        verifyText(doc(), "latin1");
        verifyText(doc(), "cp1252");
        final String text = "\u043F\u0440\u0438";
        verifyText(text, ("<root>"+text+"</root>").getBytes("windows-1251"), "cp1251");
    }

    // Fragments may start with any character, not just '<' or white space
    @Test
    public void testByteOrderDetectionFragment() throws Exception
    {
        for (String text : new String[] { "abc", "\u043f\u0440\u0438", "\u4e00\u4e8c", "\u0100",
                "\uD83D\uDE00", "\u2000ab", "\u0900" }) {
            for (String enc : new String[] { "UTF-16", "UTF-32" }) {
                for (String order : new String[] { "BE", "LE" }) {
                    byte[] doc = (text+"<root/>").getBytes(enc+order);
                    verifyFragment(text, doc, enc+order);
                    // Order of UTF-16 not detected without BOM: defaults to big-endian
                    if (!(enc+order).equals("UTF-16LE")) {
                        verifyFragment(text, doc, enc);
                    }
                }
            }
        }
    }

    // Letters of single-byte encodings may look like BOM of UTF-16
    @Test
    public void testNonBOMFragment() throws Exception
    {
        for (String text : new String[] { "\u044e\u044f\u0431\u0430", "\u044f\u044e" }) {
            verifyFragment(text, (text+"<root/>").getBytes("windows-1251"), "windows-1251");
        }
        for (String order : new String[] { "BE", "LE" }) { // but these do have one
            verifyFragment(TEXT, ("\uFEFF"+TEXT+"<root/>").getBytes("UTF-16"+order), "UTF-16");
        }
    }

    @Test
    public void testOnlyBOMFragment() throws Exception
    {
        for (String enc : new String[] { "UTF-8", "UTF-16", "UTF-32" }) {
            for (String order : new String[] { "BE", "LE" }) {
                byte[] doc = "\uFEFF".getBytes(enc.equals("UTF-8") ? enc : enc+order);
                XMLStreamReader sr = fragmentReader(doc, enc);
                assertTokenType(END_DOCUMENT, sr.next());
                sr.close();
            }
        }
    }

    private XMLStreamReader fragmentReader(byte[] doc, String enc) throws Exception
    {
        javax.xml.stream.XMLInputFactory f = getNewInputFactory();
        f.setProperty(com.ctc.wstx.api.WstxInputProperties.P_INPUT_PARSING_MODE,
                com.ctc.wstx.api.WstxInputProperties.PARSING_MODE_FRAGMENT);
        return f.createXMLStreamReader(new ByteArrayInputStream(doc), enc);
    }

    private void verifyFragment(String expText, byte[] doc, String enc) throws Exception
    {
        XMLStreamReader sr = fragmentReader(doc, enc);
        assertTokenType(CHARACTERS, sr.next());
        assertEquals(expText, getAndVerifyText(sr));
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("root", sr.getLocalName());
        sr.close();
    }

    // Encodings with BOM that auto-detection does not know, or considers UTF-8
    @Test
    public void testByteOrderMarkOtherEncodings() throws Exception
    {
        for (String enc : new String[] { "GB18030", "CESU-8", "x-MacThai" }) {
            if (Charset.isSupported(enc)) { // optional for JDKs
                String text = enc.equals("x-MacThai") ? "\u0E01" : (TEXT + "\uD83D\uDE00");
                for (String decl : new String[] { "", "<?xml version='1.0'?>" }) {
                    verifyText(text, ("\uFEFF"+decl+"<root>"+text+"</root>").getBytes(enc), enc);
                }
            }
        }
    }

    // Reads may end anywhere, including within a character of xml declaration
    @Test
    public void testSplitReads() throws Exception
    {
        for (String enc : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE",
                "IBM037" }) {
            final byte[] doc = ("<?xml version='1.0'\r\n encoding\r =  '"+enc+"' ?>\n<root>"
                    +TEXT+"</root>").getBytes(enc);
            for (int split = 0; split < doc.length; ++split) { // 0 for single-byte reads
                String desc = enc+", split at "+split;
                verifySplit(desc, getNewInputFactory().createXMLStreamReader(
                        new SplitInputStream(doc, split), enc));
                verifySplit(desc+", auto-detect", getNewInputFactory().createXMLStreamReader(
                        new SplitInputStream(doc, split)));
            }
        }
    }

    private void verifySplit(String desc, XMLStreamReader sr) throws Exception
    {
        sr.nextTag();
        assertEquals(desc, TEXT, sr.getElementText());
        sr.close();
    }

    private static class SplitInputStream extends ByteArrayInputStream
    {
        private final int split;

        SplitInputStream(byte[] doc, int split) {
            super(doc);
            this.split = split;
        }

        @Override
        public synchronized int read(byte[] b, int off, int len) {
            int max = (split == 0) ? 1 : ((pos < split) ? (split - pos) : len);
            return super.read(b, off, Math.min(len, max));
        }
    }

    // Declared name does not matter, but rest of declaration must be handled
    @Test
    public void testLongDeclaredEncoding() throws Exception
    {
        StringBuilder name = new StringBuilder();
        while (name.length() < 80) {
            name.append('a');
            verifyText(("<?xml version='1.0' encoding='"+name+"' standalone='yes'?><root>"
                    +TEXT+"</root>").getBytes(ENC), ENC);
        }
    }

    // Name must not be changed to one JDK does not know ("IBM99999")
    @Test
    public void testCustomCharset() throws Exception
    {
        verifyText(doc(), CustomCharsetProvider.NAME);
    }

    // Name passed is to be returned, if that encoding was used
    @Test
    public void testGetEncoding() throws Exception
    {
        verifyGetEncoding("latin1", doc(), "latin1");
        verifyGetEncoding("UTF-16LE", "<?xml version='1.0'?><root/>".getBytes("UTF-16LE"), "UTF-16");
        verifyGetEncoding("UTF-8", "\uFEFF<root/>".getBytes("UTF-8"), ENC);
    }

    private void verifyGetEncoding(String exp, byte[] doc, String enc) throws Exception
    {
        XMLStreamReader sr = getNewInputFactory().createXMLStreamReader(
                new ByteArrayInputStream(doc), enc);
        assertEquals(exp, sr.getEncoding());
        sr.close();
    }

    // Not all EBCDIC variants can be detected from xml declaration
    @Test
    public void testEBCDIC() throws Exception
    {
        for (String enc : new String[] { "IBM037", "IBM1047", "IBM1026", "IBM290", "x-IBM930" }) {
            if (Charset.isSupported(enc)) { // optional for JDKs
                for (String decl : new String[] { "", "<?xml version='1.0'?>",
                        "<?xml version='1.0' encoding='"+enc+"'?>\n",
                        "<?xml version=\"1.0\" encoding=\""+enc+"\"?>" }) {
                    verifyText("abc", (decl+"<root>abc</root>").getBytes(enc), enc);
                }
            }
        }
    }

    // XML 1.1 linefeeds must be normalized as without explicit encoding
    @Test
    public void testXml11Linefeeds() throws Exception
    {
        byte[] doc = "<?xml version='1.1'?><root>a\u0085b\u2028c</root>".getBytes(StandardCharsets.UTF_8);
        for (String enc : new String[] { null, "UTF-8" }) {
            verifyText("a\nb\nc", doc, enc);
        }
    }

    @Test
    public void testUnsupportedEncoding() throws Exception
    {
        final boolean[] closed = new boolean[1];
        // Latter is a valid name, but not supported by JDK; must not use another EBCDIC variant
        for (String enc : new String[] { "bogus", "ebcdic-cp-tr" }) {
            closed[0] = false;
            Stax2BlockSource src = stax2Source(closed);
            src.setEncoding(enc);
            try {
                getNewInputFactory().createXMLStreamReader(src);
                fail("Should not pass");
            } catch (XMLStreamException e) {
                verifyException(e, "Unsupported encoding");
            }
            // Stream owned by Woodstox, must be closed
            assertTrue(closed[0]);
        }
    }

    // Without explicit encoding (null or empty), must use auto-detection
    @Test
    public void testNoExplicitEncoding() throws Exception
    {
        byte[] doc = ("<?xml version='1.0' encoding='"+ENC+"'?><root>"+TEXT+"</root>")
                .getBytes(StandardCharsets.ISO_8859_1);
        for (String enc : new String[] { null, "" }) {
            verifyText(doc, enc);
            Stax2ByteArraySource src = new Stax2ByteArraySource(doc, 0, doc.length);
            src.setEncoding(enc);
            verifyText(src);
        }
    }

    private static Stax2BlockSource stax2Source(final boolean[] closed)
    {
        return new Stax2BlockSource() {
            @Override
            public Reader constructReader() { return null; }

            @Override
            public InputStream constructInputStream() {
                return new ByteArrayInputStream(doc()) {
                    @Override
                    public void close() { closed[0] = true; }
                };
            }
        };
    }

    private static InputSource inputSource(byte[] doc, String enc)
    {
        InputSource src = new InputSource(new ByteArrayInputStream(doc));
        src.setEncoding(enc);
        return src;
    }

    private static Source saxSource(byte[] doc, String enc)
    {
        return new SAXSource(inputSource(doc, enc));
    }

    private void verifyText(byte[] doc, String enc) throws Exception
    {
        verifyText(TEXT, doc, enc);
    }

    // Verifies reading via `Source`, `InputStream` and SAX
    private void verifyText(String expText, byte[] doc, String enc) throws Exception
    {
        verifyText(expText, saxSource(doc, enc));
        verifyText(expText, getNewInputFactory().createXMLStreamReader(
                new ByteArrayInputStream(doc), enc));

        final StringBuilder sb = new StringBuilder();
        new WstxSAXParserFactory().newSAXParser().parse(inputSource(doc, enc), new DefaultHandler() {
            @Override
            public void characters(char[] ch, int start, int length) {
                sb.append(ch, start, length);
            }
        });
        assertEquals(expText, sb.toString());
    }

    private void verifyText(Source src) throws Exception
    {
        verifyText(TEXT, src);
    }

    private void verifyText(String expText, Source src) throws Exception
    {
        verifyText(expText, getNewInputFactory().createXMLStreamReader(src));
    }

    private void verifyText(String expText, XMLStreamReader sr) throws Exception
    {
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(expText, sr.getElementText());
        sr.close();
    }

    private static byte[] doc() {
        return ("<root>"+TEXT+"</root>").getBytes(StandardCharsets.ISO_8859_1);
    }
}
