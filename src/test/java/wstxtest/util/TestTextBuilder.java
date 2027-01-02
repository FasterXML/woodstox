package wstxtest.util;

import com.ctc.wstx.util.TextBuilder;
import org.junit.jupiter.api.Test;

/**
 * Simple unit tests for testing {@link TextBuilder}, in particular
 * growth of the underlying buffer.
 */
public class TestTextBuilder
    extends wstxtest.BaseWstxTest
{
    // [woodstox-core#259]
    @Test
    public void testGrowth()
    {
        TextBuilder tb = new TextBuilder(6);
        assertEquals(96, tb.getCharBuffer().length);

        // Doubles until at least 1024, then grows by 50%
        StringBuilder exp = new StringBuilder();
        for (int expSize : new int[] { 192, 384, 768, 1536, 2304 }) {
            fill(tb, exp, tb.getCharBuffer().length + 1);
            assertEquals(expSize, tb.getCharBuffer().length);
            assertEquals(exp.toString(), tb.toString());
        }

        // and resetting retains the buffer
        tb.reset();
        assertTrue(tb.isEmpty());
        assertEquals(2304, tb.getCharBuffer().length);
    }

    // [woodstox-core#259]
    @Test
    public void testGrowthWithBufferFull()
    {
        TextBuilder tb = new TextBuilder(12);
        assertEquals(192, tb.getCharBuffer().length);
        StringBuilder exp = new StringBuilder();
        fill(tb, exp, 192);

        char[] buf = tb.bufferFull(1);
        assertEquals(384, buf.length);
        assertEquals(192, tb.getCharSize());
        assertEquals(exp.toString(), tb.toString());
    }

    // [woodstox-core#259]
    @Test
    public void testGrowthWithLongAppend()
    {
        TextBuilder tb = new TextBuilder(6);
        StringBuilder exp = new StringBuilder();
        fill(tb, exp, 10);

        // More than doubling would allow for
        char[] src = new char[5002];
        for (int i = 0; i < src.length; ++i) {
            src[i] = (char) ('a' + (i % 26));
        }
        tb.append(src, 1, 5000);
        exp.append(src, 1, 5000);
        assertEquals(5010, tb.getCharSize());
        assertEquals(exp.toString(), tb.toString());
    }

    private void fill(TextBuilder tb, StringBuilder exp, int targetSize)
    {
        while (tb.getCharSize() < targetSize) {
            char c = (char) ('a' + (exp.length() % 26));
            tb.append(c);
            exp.append(c);
        }
    }
}
