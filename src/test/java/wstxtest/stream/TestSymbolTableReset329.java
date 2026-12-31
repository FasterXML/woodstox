package wstxtest.stream;

import java.io.StringReader;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.stax.WstxInputFactory;
import com.ctc.wstx.util.SymbolTable;

/**
 * Tests for [woodstox-core#329]: factories used to share a single symbol table
 * that was never really reset, so that after enough updates no factory
 * would retain new symbols.
 */
public class TestSymbolTableReset329
    extends BaseStreamTest
{
    // More than WstxInputFactory.MAX_SYMBOL_TABLE_GENERATIONS (500)
    private final static int DOC_COUNT = 600;

    @Test
    public void testSymbolsRetainedAfterReset() throws Exception
    {
        WstxInputFactory f = new WstxInputFactory();
        for (int i = 0; i < DOC_COUNT; ++i) {
            parse(f, "<reset329_" + i + "/>");
        }
        assertFalse("Early symbol should have been dropped by reset",
                hasSymbol(f, "reset329_0"));
        parse(f, "<reset329_last/>");
        assertTrue("Should retain new symbols after reset",
                hasSymbol(f, "reset329_last"));
    }

    @Test
    public void testSymbolsNotSharedBetweenFactories() throws Exception
    {
        WstxInputFactory f1 = new WstxInputFactory();
        WstxInputFactory f2 = new WstxInputFactory();
        parse(f1, "<isolated329/>");
        assertTrue("Factory should retain symbols of its own documents",
                hasSymbol(f1, "isolated329"));
        assertFalse("Symbols should not leak to another existing factory",
                hasSymbol(f2, "isolated329"));
        assertFalse("Symbols should not leak to a new factory",
                hasSymbol(new WstxInputFactory(), "isolated329"));
    }

    private static void parse(WstxInputFactory f, String doc) throws XMLStreamException
    {
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(doc));
        while (sr.hasNext()) {
            sr.next();
        }
        sr.close();
    }

    private static boolean hasSymbol(WstxInputFactory f, String name)
    {
        SymbolTable symbols = f.createPrivateConfig().getSymbols();
        char[] ch = name.toCharArray();
        return symbols.findSymbolIfExists(ch, 0, ch.length,
                SymbolTable.calcHash(ch, 0, ch.length, symbols.getHashSeed())) != null;
    }
}
