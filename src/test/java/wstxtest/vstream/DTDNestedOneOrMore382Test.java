package wstxtest.vstream;

import java.io.StringReader;
import java.util.regex.Pattern;

import javax.xml.stream.*;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.validation.XMLValidationException;

import org.junit.jupiter.api.Test;

/**
 * Tests for [woodstox-core#382]: size of the model tree (and of the DFA built
 * from it) must not grow exponentially with nesting of '+' groups.
 */
public class DTDNestedOneOrMore382Test
    extends BaseValidationTest
{
    private final static int NESTING = 100;

    @Test
    public void testDeeplyNestedSequences() throws Exception
    {
        String model = "(a,a)+";
        for (int i = 1; i < NESTING; ++i) {
            model = "(" + model + ",a)+";
        }
        // Innermost group needs 2 elements, each enclosing one 1 more
        assertTrue(isValid(model, repeat("a", NESTING + 1)));
        assertFalse(isValid(model, repeat("a", NESTING)));
        // and repeating innermost group adds 2: can not have just 1 more
        assertTrue(isValid(model, repeat("a", NESTING + 3)));
        assertFalse(isValid(model, repeat("a", NESTING + 2)));
    }

    @Test
    public void testDeeplyNestedChoices() throws Exception
    {
        String model = "(a|b)+";
        for (int i = 1; i < NESTING; ++i) {
            model = "(" + model + "|c)+";
        }
        assertTrue(isValid(model, "a"));
        assertTrue(isValid(model, "cabbac"));
        assertFalse(isValid(model, ""));
        assertFalse(isValid(model, "abd"));
    }

    /**
     * Content models map directly to regular expressions, so compare results
     * for all possible child sequences up to given length.
     */
    @Test
    public void testOneOrMoreSemantics() throws Exception
    {
        final String[] models = {
            "(a+,b)", "(a,b+)", "(a+,b+,c+)", "(a+|b)", "(a+,a)",
            "((a,b)+,c)", "((a|b)+,c)", "((a,b?)+,(b|c)+)",
            "((a+,b)+,c)+", "((a+|b)+,c)+", "((a,b)+|(b,c)+)+",
            // nullable content within '+':
            "((a?,b?)+,c)", "((a*|b)+,c)", "(a?,(b*,c?)+)+",
            // nested, combined with other arity markers:
            "((a,b)+,c)*", "((a,b)+,c)?", "((a,b)*,c)+", "((a,b)?,c+)+"
        };
        int valid = 0;
        for (String model : models) {
            Pattern p = Pattern.compile(model.replace(",", ""));
            for (int len = 0; len <= 5; ++len) {
                int count = (int) Math.pow(3, len);
                for (int i = 0; i < count; ++i) {
                    StringBuilder sb = new StringBuilder();
                    for (int j = 0, v = i; j < len; ++j, v /= 3) {
                        sb.append((char) ('a' + (v % 3)));
                    }
                    String children = sb.toString();
                    boolean exp = p.matcher(children).matches();
                    assertEquals("Model " + model + ", children '" + children + "'",
                            exp, isValid(model, children));
                    if (exp) {
                        ++valid;
                    }
                }
            }
        }
        // sanity check: must have exercised valid cases too
        assertTrue(valid > 100);
    }

    private boolean isValid(String model, String children) throws XMLStreamException
    {
        StringBuilder sb = new StringBuilder("<!DOCTYPE root [<!ELEMENT root ")
            .append(model).append('>');
        for (char c = 'a'; c <= 'd'; ++c) {
            sb.append("<!ELEMENT ").append(c).append(" EMPTY>");
        }
        sb.append("]><root>");
        for (int i = 0; i < children.length(); ++i) {
            sb.append('<').append(children.charAt(i)).append("/>");
        }
        sb.append("</root>");

        XMLInputFactory2 f = getInputFactory();
        setValidating(f, true);
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(sb.toString()));
        try {
            while (sr.hasNext()) {
                sr.next();
            }
            return true;
        } catch (XMLValidationException e) {
            return false;
        } finally {
            sr.close();
        }
    }

    private static String repeat(String str, int count)
    {
        StringBuilder sb = new StringBuilder();
        while (--count >= 0) {
            sb.append(str);
        }
        return sb.toString();
    }
}
