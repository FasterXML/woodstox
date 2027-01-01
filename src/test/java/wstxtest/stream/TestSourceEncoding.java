package wstxtest.stream;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.Source;
import javax.xml.transform.sax.SAXSource;

import org.codehaus.stax2.io.Stax2BlockSource;
import org.codehaus.stax2.io.Stax2ByteArraySource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.InputSource;

import wstxtest.BaseWstxTest;

/**
 * Tests to verify that encoding explicitly specified for a {@link Source} is used
 * for decoding bytes.
 */
public class TestSourceEncoding extends BaseWstxTest
{
    private final static String ENC = "ISO-8859-1";
    private final static String TEXT = "caf\u00e9";

    @Test
    public void testSAXSourceWithStream() throws Exception
    {
        verifyText(saxSource(doc(), ENC));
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
        verifyText(saxSource(doc, ENC));
    }

    // Documents too short to have xml declaration
    @Test
    public void testByteOrderMarkShortDoc() throws Exception
    {
        for (String enc : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE" }) {
            verifyText("", saxSource("\uFEFF<a/>".getBytes(enc), enc));
        }
    }

    // BOM has precedence over both explicit encoding and xml declaration
    @Test
    public void testConflictingByteOrderMark() throws Exception
    {
        for (String actual : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
            for (String enc : new String[] { ENC, "windows-1252", "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32" }) {
                for (String decl : new String[] { "", "<?xml version='1.0' encoding='"+ENC+"'?>" }) {
                    verifyText(saxSource(("\uFEFF"+decl+"<root>"+TEXT+"</root>").getBytes(actual), enc));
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
                    verifyText(saxSource(("<?xml version='1.0'"+decl+"?><root>"+TEXT+"</root>")
                            .getBytes(actual), enc));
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
                verifyText(saxSource(doc.getBytes(actual), enc));
                verifyText(saxSource(("\uFEFF"+doc).getBytes(actual), enc));
            }
            // and when it can not be detected, one specified must be used
            for (String enc : new String[] { "UTF-16", "UTF-32" }) {
                verifyText(saxSource(("\n<root>"+TEXT+"</root>").getBytes(enc+order), enc+order));
            }
        }
    }

    // Name must be accepted if JDK knows it, or if Woodstox does
    @Test
    public void testEncodingAliases() throws Exception
    {
        verifyText(saxSource(doc(), "latin1"));
        verifyText(saxSource(doc(), "cp1252"));
        final String text = "\u043F\u0440\u0438";
        verifyText(text, saxSource(("<root>"+text+"</root>").getBytes("windows-1251"), "cp1251"));
    }

    // XML 1.1 linefeeds must be normalized as without explicit encoding
    @Test
    public void testXml11Linefeeds() throws Exception
    {
        byte[] doc = "<?xml version='1.1'?><root>a\u0085b\u2028c</root>".getBytes(StandardCharsets.UTF_8);
        for (String enc : new String[] { null, "UTF-8" }) {
            verifyText("a\nb\nc", saxSource(doc, enc));
        }
    }

    @Test
    public void testUnsupportedEncoding() throws Exception
    {
        final boolean[] closed = new boolean[1];
        Stax2BlockSource src = stax2Source(closed);
        src.setEncoding("bogus");
        try {
            getNewInputFactory().createXMLStreamReader(src);
            fail("Should not pass");
        } catch (XMLStreamException e) {
            verifyException(e, "Unsupported encoding");
        }
        // Stream owned by Woodstox, must be closed
        assertTrue(closed[0]);
    }

    // Without explicit encoding (null or empty), must use auto-detection
    @Test
    public void testNoExplicitEncoding() throws Exception
    {
        byte[] doc = ("<?xml version='1.0' encoding='"+ENC+"'?><root>"+TEXT+"</root>")
                .getBytes(StandardCharsets.ISO_8859_1);
        for (String enc : new String[] { null, "" }) {
            verifyText(saxSource(doc, enc));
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

    private static Source saxSource(byte[] doc, String enc)
    {
        InputSource src = new InputSource(new ByteArrayInputStream(doc));
        src.setEncoding(enc);
        return new SAXSource(src);
    }

    private void verifyText(Source src) throws Exception
    {
        verifyText(TEXT, src);
    }

    private void verifyText(String expText, Source src) throws Exception
    {
        XMLStreamReader sr = getNewInputFactory().createXMLStreamReader(src);
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(expText, sr.getElementText());
        sr.close();
    }

    private static byte[] doc() {
        return ("<root>"+TEXT+"</root>").getBytes(StandardCharsets.ISO_8859_1);
    }
}
