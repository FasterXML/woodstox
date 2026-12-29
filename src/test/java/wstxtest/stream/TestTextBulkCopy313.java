package wstxtest.stream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.WstxInputProperties;

/**
 * Tests for [woodstox-core#313]: bulk-copying of plain text runs when text has to be
 * copied from the input buffer. Verifies that nothing gets lost, duplicated or
 * reordered regardless of how runs align with input buffer and output segment
 * boundaries.
 */
public class TestTextBulkCopy313 extends BaseStreamTest
{
    private final static int[] BUFFER_LENGTHS = { 8, 61, 500, 4000 };

    // Pairs of XML content that ends a plain run, and the text expected for it
    private final static String[][] SEPARATORS = {
        { "&amp;", "&" },
        { "\r\n", "\n" },
        { "\n", "\n" },
        { "\r", "\n" }, // must not directly precede "\n", in case of empty runs
        { "\t", "\t" },
        { ">", ">" },
        { "&#x1F600;", "\uD83D\uDE00" }
    };

    // Short runs: all lengths, to get all alignments with small input buffers
    @Test
    public void testShortRuns() throws Exception {
        for (int runLen = 0; runLen <= 70; ++runLen) {
            _testRuns(runLen, 3);
        }
    }

    // Long runs: cross boundaries of output segments, too
    @Test
    public void testLongRuns() throws Exception {
        for (int runLen : new int[] { 255, 499, 500, 501, 1999, 4000, 9001 }) {
            _testRuns(runLen, 2);
        }
    }

    // Maximum text length must be verified for a single run crossing segments
    @Test
    public void testMaxTextLengthWithLongRun() throws Exception {
        // Limit is only checked when output segment gets full: and since segments are
        // recycled, need to exceed the maximum segment size (256k)
        final String xml = "<root>&amp;" + run(0, 300 * 1024) + "</root>";
        for (int bufferLen : BUFFER_LENGTHS) {
            XMLInputFactory f = factory(bufferLen, true);
            f.setProperty(WstxInputProperties.P_MAX_TEXT_LENGTH, Integer.valueOf(1000));
            XMLStreamReader sr = constructStreamReader(f, xml);
            assertTokenType(START_ELEMENT, sr.next());
            try {
                sr.next();
                sr.getText();
                fail("Should fail due to maximum text length, buffer length "+bufferLen);
            } catch (Exception e) { // may get deferred, so not always XMLStreamException
                verifyException(e, "Text size limit (1000) exceeded");
            }
            sr.close();
        }
    }

    /*
    ///////////////////////////////////////////////////////////////////////
    // Helper methods
    ///////////////////////////////////////////////////////////////////////
     */

    private void _testRuns(int runLen, int rounds) throws Exception {
        // Starts with entity to ensure use of the copying code path
        StringBuilder xml = new StringBuilder("<root>&lt;");
        StringBuilder exp = new StringBuilder("<");
        for (int i = 0; i < rounds; ++i) {
            for (String[] sep : SEPARATORS) {
                String run = run(exp.length(), runLen);
                xml.append(run).append(sep[0]);
                exp.append(run).append(sep[1]);
            }
            // so that separators from adjacent rounds are not combined
            xml.append('.');
            exp.append('.');
        }
        xml.append("</root>");

        for (int bufferLen : BUFFER_LENGTHS) {
            for (boolean coalescing : new boolean[] { false, true }) {
                XMLStreamReader sr = constructStreamReader(factory(bufferLen, coalescing),
                        xml.toString());
                assertTokenType(START_ELEMENT, sr.next());
                StringBuilder actual = new StringBuilder();
                while (sr.next() == CHARACTERS) {
                    actual.append(sr.getText());
                }
                assertTokenType(END_ELEMENT, sr.getEventType());
                assertEquals("runLen="+runLen+", bufferLen="+bufferLen+", coalescing="+coalescing,
                        exp.toString(), actual.toString());
                sr.close();
            }
        }
    }

    // Contents vary by position, to detect misplaced (and not just missing) characters
    private static String run(int offset, int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; ++i) {
            sb.append((char) ('a' + ((offset + i) % 23)));
        }
        return sb.toString();
    }

    private static XMLInputFactory factory(int bufferLen, boolean coalescing) throws XMLStreamException {
        XMLInputFactory f = getNewInputFactory();
        setCoalescing(f, coalescing);
        f.setProperty(WstxInputProperties.P_INPUT_BUFFER_LENGTH, Integer.valueOf(bufferLen));
        return f;
    }
}
