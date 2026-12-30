package wstxtest.stream;

import java.io.StringReader;
import java.io.StringWriter;
import java.time.Duration;

import javax.xml.stream.*;

import org.codehaus.stax2.validation.XMLValidationSchema;
import org.codehaus.stax2.validation.XMLValidationSchemaFactory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.ReaderConfig;
import com.ctc.wstx.api.WstxInputProperties;
import com.ctc.wstx.dtd.FullDTDReader;
import com.ctc.wstx.io.DefaultInputResolver;
import com.ctc.wstx.io.WstxInputSource;
import com.ctc.wstx.cfg.XmlConsts;

/**
 * Tests that verify that the size of DFAs built for DTD content models
 * is limited: content models that are not deterministic may otherwise
 * need a DFA exponential in their length.
 */
public class TestDTDContentModelLimits
    extends BaseStreamTest
{
    @Test
    public void testExponentialContentModel() throws XMLStreamException
    {
        final String XML = "<!DOCTYPE root [\n"
                +exponentialDTD()
                +"]><root/>";

        // Fails when validating, with the default limit
        XMLInputFactory f = getValidatingFactory();
        verifyLimitExceeded(f, XML);

        // but can be raised
        f.setProperty(WstxInputProperties.P_MAX_DTD_DFA_SIZE, 1000000);
        XMLStreamReader sr = constructStreamReader(f, XML);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();

        // and content models are not compiled when not validating
        f = getNewInputFactory();
        setSupportDTD(f, true);
        setValidating(f, false);
        sr = constructStreamReader(f, XML);
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }

    @Test
    public void testWideContentModel() throws XMLStreamException
    {
        // Fewer states, but each with hundreds of transitions
        StringBuilder sb = new StringBuilder("((a|b");
        for (int i = 0; i < 800; ++i) {
            sb.append("|c").append(i);
        }
        sb.append(")*,a");
        for (int i = 0; i < 8; ++i) {
            sb.append(",(a|b)");
        }
        sb.append(')');
        final String XML = "<!DOCTYPE root [\n"
                +"<!ELEMENT root "+sb+">\n"
                +"]><root/>";
        verifyLimitExceeded(getValidatingFactory(), XML);
    }

    @Test
    public void testManyNamesInContentModel() throws XMLStreamException
    {
        // Few states and few transitions, but one follow-position set of
        // n bits per name, so n^2 bits before the first state is built
        StringBuilder sb = new StringBuilder("((a");
        for (int i = 0; i < 5000; ++i) {
            sb.append("|e").append(i);
        }
        sb.append(")+,z)");
        final String XML = "<!DOCTYPE root [\n"
                +"<!ELEMENT root "+sb+">\n"
                +"]><root/>";
        verifyLimitExceeded(getValidatingFactory(), XML);
    }

    @Test
    public void testLimitAcrossContentModels() throws XMLStreamException
    {
        final String XML = "<!DOCTYPE root [\n"
                +"<!ELEMENT root (a,b?,a*)>\n"
                +"<!ELEMENT a (b,b?,a*)>\n"
                +"<!ELEMENT b EMPTY>\n"
                +"]><root><a><b/></a></root>";

        // Fine with default limit
        XMLInputFactory f = getValidatingFactory();
        XMLStreamReader sr = constructStreamReader(f, XML);
        streamAndSkip(sr);
        sr.close();

        // Each content model fits in 10, but both together do not
        f.setProperty(WstxInputProperties.P_MAX_DTD_DFA_SIZE, 10);
        verifyLimitExceeded(f, XML);
    }

    // Small DFAs, but follow positions are merged again for each nesting
    // level: work has to be totalled across content models
    @Test
    public void testFollowPosWorkAcrossContentModels() throws XMLStreamException
    {
        // One such content model is fine
        XMLStreamReader sr = constructStreamReader(getValidatingFactory(),
                nestedContentModels(1));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();

        // but not many of them
        verifyLimitExceeded(getValidatingFactory(), nestedContentModels(20));
    }

    // (((a|a|...|a)*,a?)*,a?)* ...
    private String nestedContentModels(int count)
    {
        final int depth = 100;
        StringBuilder model = new StringBuilder();
        for (int i = 0; i < depth; ++i) {
            model.append('(');
        }
        model.append('a');
        for (int i = 0; i < 3000; ++i) {
            model.append("|a");
        }
        model.append(")*");
        for (int i = 1; i < depth; ++i) {
            model.append(",a?)*");
        }
        StringBuilder sb = new StringBuilder("<!DOCTYPE e0 [\n");
        for (int i = 0; i < count; ++i) {
            sb.append("<!ELEMENT e").append(i).append(' ').append(model).append(">\n");
        }
        return sb.append("]><e0/>").toString();
    }

    // Few states and transitions, but each state covers most of the tokens,
    // all with the same name: follow positions of all have to be merged
    @Test
    public void testMergeWorkForStates() throws XMLStreamException
    {
        XMLStreamReader sr = constructStreamReader(getValidatingFactory(),
                optionalsContentModel(500));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();

        verifyLimitExceeded(getValidatingFactory(), optionalsContentModel(3400));
    }

    // (a?,a?,...,a?)
    private String optionalsContentModel(int count)
    {
        StringBuilder sb = new StringBuilder("<!DOCTYPE root [\n<!ELEMENT root (a?");
        for (int i = 1; i < count; ++i) {
            sb.append(",a?");
        }
        return sb.append(")>\n]><root/>").toString();
    }

    // Token sets of states may be made to have the same `BitSet.hashCode()`:
    // must not make looking up states linear (takes hours if so)
    @Test
    public void testCollidingTokenSets() throws XMLStreamException
    {
        // Two copies of the same 63 token model: bits of the second one are in
        // the next 64-bit word, shifted by one, and cancel out those of the first
        StringBuilder sb = new StringBuilder("((a|b)*,a");
        for (int i = 0; i < 30; ++i) {
            sb.append(",(a|b)");
        }
        sb.append(')');
        final String XML = "<!DOCTYPE root [\n"
                +"<!ELEMENT root ("+sb+"|"+sb+")>\n"
                +"]><root/>";
        Assertions.assertTimeoutPreemptively(Duration.ofSeconds(30),
                () -> verifyLimitExceeded(getValidatingFactory(), XML));
    }

    @Test
    public void testMaxDepthViaSchemaFactory() throws XMLStreamException
    {
        final String PROP = WstxInputProperties.P_MAX_DTD_DEPTH;
        final String DTD_SRC = "<!ELEMENT root ((((a,b)))) >\n";
        XMLValidationSchemaFactory f = XMLValidationSchemaFactory.newInstance(
                XMLValidationSchema.SCHEMA_ID_DTD);
        assertTrue(f.isPropertySupported(PROP));
        assertEquals(Integer.valueOf(ReaderConfig.DEFAULT_MAX_DTD_DEPTH), f.getProperty(PROP));
        assertNotNull(f.createSchema(new StringReader(DTD_SRC)));

        assertTrue(f.setProperty(PROP, 2));
        try {
            f.createSchema(new StringReader(DTD_SRC));
            fail("Should have failed with DTD depth limit");
        } catch (XMLStreamException e) {
            verifyException(e, "depth");
        }
    }

    // Limit has to be configurable when loading DTD via schema factory, too
    @Test
    public void testLimitViaSchemaFactory() throws XMLStreamException
    {
        final String PROP = WstxInputProperties.P_MAX_DTD_DFA_SIZE;
        XMLValidationSchemaFactory f = XMLValidationSchemaFactory.newInstance(
                XMLValidationSchema.SCHEMA_ID_DTD);
        assertTrue(f.isPropertySupported(PROP));
        assertEquals(Integer.valueOf(ReaderConfig.DEFAULT_MAX_DTD_DFA_SIZE), f.getProperty(PROP));
        try {
            f.createSchema(new StringReader(exponentialDTD()));
            fail("Should have failed with DTD content model size limit");
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum DTD content model size");
        }

        assertTrue(f.setProperty(PROP, 1000000));
        assertEquals(Integer.valueOf(1000000), f.getProperty(PROP));
        assertNotNull(f.createSchema(new StringReader(exponentialDTD())));
    }

    // ... as well as when flattening
    @Test
    public void testLimitWhenFlattening() throws Exception
    {
        ReaderConfig cfg = ReaderConfig.createFullDefaults();
        try {
            flatten(cfg);
            fail("Should have failed with DTD content model size limit");
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum DTD content model size");
        }

        cfg.setMaxDtdDfaSize(1000000);
        String flattened = flatten(cfg);
        assertTrue(flattened.contains("<!ELEMENT root"));
        assertTrue(flattened.contains("<!ELEMENT b EMPTY>"));
    }

    private String flatten(ReaderConfig cfg) throws Exception
    {
        WstxInputSource src = DefaultInputResolver.sourceFromString(null, cfg,
                "[dtd]", XmlConsts.XML_V_UNKNOWN, exponentialDTD());
        StringWriter sw = new StringWriter();
        FullDTDReader.flattenExternalSubset(src, sw, cfg, true, true, true);
        return sw.toString();
    }

    private String exponentialDTD()
    {
        // ((a|b)*, a, (a|b), ..., (a|b)): DFA needs 2^(n+1) states
        StringBuilder sb = new StringBuilder("<!ELEMENT root ((a|b)*,a");
        for (int i = 0; i < 16; ++i) {
            sb.append(",(a|b)");
        }
        return sb.append(")>\n<!ELEMENT a EMPTY>\n<!ELEMENT b EMPTY>\n").toString();
    }

    private XMLInputFactory getValidatingFactory() throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        setSupportDTD(f, true);
        setValidating(f, true);
        return f;
    }

    private void verifyLimitExceeded(XMLInputFactory f, String xml)
        throws XMLStreamException
    {
        XMLStreamReader sr = constructStreamReader(f, xml);
        try {
            streamAndSkip(sr);
            fail("Should have failed with DTD content model size limit");
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum DTD content model size");
        }
        sr.close();
    }
}
