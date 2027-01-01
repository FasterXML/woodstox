package wstxtest.stream;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
        Stax2BlockSource src = new Stax2BlockSource() {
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

    @Test
    public void testByteOrderMarks() throws Exception
    {
        for (String enc : new String[] { "UTF-8", "UTF-16BE", "UTF-16LE" }) {
            verifyText(saxSource(("\uFEFF<root>"+TEXT+"</root>").getBytes(enc), enc));
        }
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

    private static Source saxSource(byte[] doc, String enc)
    {
        InputSource src = new InputSource(new ByteArrayInputStream(doc));
        src.setEncoding(enc);
        return new SAXSource(src);
    }

    private void verifyText(Source src) throws Exception
    {
        XMLStreamReader sr = getNewInputFactory().createXMLStreamReader(src);
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(TEXT, sr.getElementText());
        sr.close();
    }

    private static byte[] doc() {
        return ("<root>"+TEXT+"</root>").getBytes(StandardCharsets.ISO_8859_1);
    }
}
