package wstxtest.stream;

import java.io.ByteArrayInputStream;

import javax.xml.stream.*;

import org.junit.jupiter.api.Test;

/**
 * Verifies that malformed input in encodings decoded by the JDK (as
 * opposed to Woodstox's own UTF-8/Latin1/ASCII/UTF-32 readers) is reported
 * as an error (XML 1.0 #4.3.3) instead of being replaced with U+FFFD.
 * The JDK UTF-16 decoder replaces an unpaired high surrogate together with
 * the code unit that follows it, so replacement used to silently drop a
 * markup character: below, the {@code '<'} that opens the comment.
 */
public class TestMalformedJdkDecodedInput
    extends BaseStreamTest
{
    // Unpaired high surrogate right before "<!--", which it used to swallow
    private final static String DOC = "<root>\uD800<!--<x/>--></root>";

    @Test
    public void testUnpairedHighSurrogateUtf16BE() throws Exception
    {
        byte[] doc = getUtf16Bytes("\uFEFF" + DOC, true);
        streamThroughFailing(getReader(doc), "unpaired high surrogate (UTF-16BE)");
    }

    @Test
    public void testUnpairedHighSurrogateUtf16LE() throws Exception
    {
        byte[] doc = getUtf16Bytes("\uFEFF" + DOC, false);
        streamThroughFailing(getReader(doc), "unpaired high surrogate (UTF-16LE)");
    }

    @Test
    public void testUnpairedHighSurrogateAppEncoding() throws Exception
    {
        // Encoding passed by the application: different reader construction path
        byte[] doc = getUtf16Bytes(DOC, true);
        try {
            // may already fail here, as the start of input is decoded eagerly
            XMLStreamReader sr = getInputFactory()
                    .createXMLStreamReader(new ByteArrayInputStream(doc), "UTF-16BE");
            streamThrough(sr);
            fail("Expected an exception for unpaired high surrogate (application-specified UTF-16BE)");
        } catch (XMLStreamException expected) { }
    }

    @Test
    public void testUnpairedLowSurrogate() throws Exception
    {
        byte[] doc = getUtf16Bytes("\uFEFF<root>\uDC00</root>", true);
        streamThroughFailing(getReader(doc), "unpaired low surrogate (UTF-16BE)");
    }

    @Test
    public void testValidSurrogatePair() throws Exception
    {
        byte[] doc = getUtf16Bytes("\uFEFF<root>\uD834\uDD1E<!--c--></root>", true);
        XMLStreamReader sr = getReader(doc);
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertEquals("\uD834\uDD1E", getAndVerifyText(sr));
        assertTokenType(COMMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }

    @Test
    public void testUnmappableStillReplaced() throws Exception
    {
        // 0x81 is well-formed but has no mapping in windows-1252: still
        // replaced, as before (only malformed input is reported)
        byte[] doc = "<?xml version='1.0' encoding='windows-1252'?><root>a\u0081b</root>"
                .getBytes("ISO-8859-1");
        XMLStreamReader sr = getReader(doc);
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertEquals("a\uFFFDb", getAndVerifyText(sr));
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }
}
