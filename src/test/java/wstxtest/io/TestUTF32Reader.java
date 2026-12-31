package wstxtest.io;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.ReaderConfig;
import com.ctc.wstx.cfg.XmlConsts;
import com.ctc.wstx.io.UTF32Reader;

public class TestUTF32Reader extends wstxtest.BaseJUnit4Test
{
    @SuppressWarnings("resource")
    private UTF32Reader reader(byte[] input, boolean bigEndian) {
        ReaderConfig cfg = ReaderConfig.createFullDefaults();
        return new UTF32Reader(cfg, new ByteArrayInputStream(input),
                new byte[16], 0, 0, false, bigEndian);
    }

    // Code points above U+10FFFF must be rejected, not truncated to 16 bits.
    // The high byte's top bit sign-extends the int negative, which previously
    // slipped past the range checks and decoded e.g. 80 00 00 3C to '<'.
    @Test
    public void testOutOfRangeBigEndian() throws Exception {
        try {
            int n = reader(new byte[]{(byte)0x80, 0x00, 0x00, 0x3C}, true)
                    .read(new char[8], 0, 8);
            fail("Expected CharConversionException, got "+n+" char(s)");
        } catch (CharConversionException expected) { }
    }

    @Test
    public void testOutOfRangeLittleEndian() throws Exception {
        try {
            int n = reader(new byte[]{0x3C, 0x00, 0x00, (byte)0x80}, false)
                    .read(new char[8], 0, 8);
            fail("Expected CharConversionException, got "+n+" char(s)");
        } catch (CharConversionException expected) { }
    }

    // Legal astral character (U+10000) still decodes to a surrogate pair.
    @Test
    public void testValidAstral() throws Exception {
        char[] cbuf = new char[8];
        int n = reader(new byte[]{0x00, 0x01, 0x00, 0x00}, true).read(cbuf, 0, 8);
        assertEquals(2, n);
        assertEquals('\uD800', cbuf[0]);
        assertEquals('\uDC00', cbuf[1]);
    }

    @Test
    public void testValidContent() throws Exception {
        // 1, 2, 3 and 4-byte UTF-8 ranges; plus last char before surrogates, first after
        final String text = "aB<\u00E9\u0085\u2028\u20AC\uD7FF\uE000\uFFFD\uD83D\uDE00\uDBFF\uDFFFz";
        for (boolean bigEndian : new boolean[] { true, false }) {
            // Both with single-char reads (which split surrogate pairs) and bigger ones
            for (int readLen : new int[] { 1, 2, 3, 100 }) {
                assertEquals("bigEndian="+bigEndian+", readLen="+readLen, text,
                        readAll(reader(encode(text, bigEndian), bigEndian), readLen));
            }
        }
    }

    // Stream may return content in chunks that do not align with characters
    @Test
    public void testPartialReads() throws Exception {
        final String text = "abc\uD83D\uDE00defghijkl";
        for (final int chunk : new int[] { 1, 3, 5, 7 }) {
            for (boolean recycle : new boolean[] { true, false }) {
                InputStream in = new ByteArrayInputStream(encode(text, true)) {
                    @Override
                    public synchronized int read(byte[] b, int off, int len) {
                        return super.read(b, off, Math.min(len, chunk));
                    }
                };
                // If reader does not own the buffer, can not move content: so make it big enough
                UTF32Reader r = new UTF32Reader(ReaderConfig.createFullDefaults(), in,
                        new byte[recycle ? 16 : 4000], 0, 0, recycle, true);
                assertEquals("chunk="+chunk+", recycle="+recycle, text, readAll(r, 100));
            }
        }
    }

    // Single-char read() has separate implementation
    @Test
    public void testSingleCharRead() throws Exception {
        UTF32Reader r = reader(encode("a\uD83D\uDE00", false), false);
        assertEquals('a', r.read());
        assertEquals(0xD83D, r.read());
        assertEquals(0xDE00, r.read());
        assertEquals(-1, r.read());
    }

    // Xml 1.1 adds linefeeds (NEL, LSEP), disallows other C1 control characters
    @Test
    public void testXml11() throws Exception {
        UTF32Reader r = reader(encode("a\u0085b\u2028c\u00A0", true), true);
        r.setXmlCompliancy(XmlConsts.XML_V_11);
        assertEquals("a\nb\nc\u00A0", readAll(r, 100));

        // but only if enabled
        assertEquals("\u007F\u009F", readAll(reader(encode("\u007F\u009F", true), true), 100));
        for (int ch : new int[] { 0x7F, 0x84, 0x86, 0x9F }) {
            r = reader(encode(ch, true), true);
            r.setXmlCompliancy(XmlConsts.XML_V_11);
            verifyInvalid(r, "0x"+Integer.toHexString(ch));
        }
    }

    @Test
    public void testInvalidCodePoints() throws Exception {
        for (int ch : new int[] { 0xD800, 0xDFFF, 0xFFFE, 0xFFFF, 0x110000 }) {
            for (boolean bigEndian : new boolean[] { true, false }) {
                verifyInvalid(reader(encode(ch, bigEndian), bigEndian), "0x"+Integer.toHexString(ch));
            }
        }
    }

    @Test
    public void testTruncatedInput() throws Exception {
        for (int len = 1; len < 4; ++len) {
            // truncated right away, and after a valid character
            verifyInvalid(reader(Arrays.copyOf(encode("a", true), len), true), "Unexpected EOF");

            UTF32Reader r = reader(Arrays.copyOf(encode("ab", true), 4 + len), true);
            assertEquals('a', r.read());
            verifyInvalid(r, "Unexpected EOF");
        }
    }

    @SuppressWarnings("resource")
    @Test
    public void testStreamReturningNoBytes() throws Exception {
        InputStream in = new InputStream() {
            @Override
            public int read() { return 0; }
            @Override
            public int read(byte[] b, int off, int len) { return 0; }
        };
        // Both with empty buffer, and one with partial character
        for (int buffered : new int[] { 0, 2 }) {
            UTF32Reader r = new UTF32Reader(ReaderConfig.createFullDefaults(), in,
                    new byte[16], 0, buffered, false, true);
            try {
                r.read(new char[8], 0, 8);
                fail("Should not pass");
            } catch (IOException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("returned 0 bytes"));
            }
        }
    }

    @Test
    public void testReadArguments() throws Exception {
        UTF32Reader r = reader(encode("ab", true), true);
        char[] cbuf = new char[4];
        assertEquals(0, r.read(cbuf, 0, 0));
        for (int[] args : new int[][] { { -1, 2 }, { 3, 2 } }) {
            try {
                r.read(cbuf, args[0], args[1]);
                fail("Should not pass");
            } catch (IndexOutOfBoundsException expected) { }
        }
        // none of which should consume anything; also, offset is to be obeyed
        assertEquals(2, r.read(cbuf, 1, 3));
        assertEquals("\0ab\0", new String(cbuf));
    }

    private static void verifyInvalid(Reader r, String msg) throws IOException {
        try {
            int n = r.read(new char[8], 0, 8);
            fail("Expected CharConversionException ("+msg+"), got "+n+" char(s)");
        } catch (CharConversionException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(msg));
        }
    }

    private static String readAll(Reader r, int readLen) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[readLen];
        int count;
        while ((count = r.read(buf, 0, readLen)) > 0) {
            sb.append(buf, 0, count);
        }
        assertEquals(-1, count);
        return sb.toString();
    }

    private static byte[] encode(String text, boolean bigEndian) throws IOException {
        return text.getBytes(bigEndian ? "UTF-32BE" : "UTF-32LE");
    }

    // For code points that JDK codec would not encode
    private static byte[] encode(int ch, boolean bigEndian) {
        return ByteBuffer.allocate(4)
                .order(bigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN)
                .putInt(ch).array();
    }
}
