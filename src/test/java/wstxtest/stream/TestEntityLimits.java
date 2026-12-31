package wstxtest.stream;

import java.io.Reader;
import java.io.StringReader;

import javax.xml.stream.*;

import org.codehaus.stax2.validation.XMLValidationSchema;
import org.codehaus.stax2.validation.XMLValidationSchemaFactory;

import com.ctc.wstx.api.ReaderConfig;
import com.ctc.wstx.api.WstxInputProperties;
import org.codehaus.stax.test.SimpleResolver;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Tests that verify that it is possible to limit aspects of general parsed
 * entity handling: specifically, total number of expansions per document,
 * maximum nesting depth of entity expansion, and total length of
 * expanded content.
 * 
 * @since 4.3
 */
public class TestEntityLimits
    extends BaseStreamTest
{
    @Test
    public void testMaxEntityNesting() throws XMLStreamException
    {
        String XML = "<!DOCTYPE root [\n"
                +" <!ENTITY top '&middle;'>\n"
                +" <!ENTITY middle '&bottom;'>\n"
                +" <!ENTITY bottom 'yay!'>\n"
                +"]><root>&top;</root>"
               ;

        // First: with default limits (high), should be fine
        XMLInputFactory f = getNewInputFactory();
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();

        // and with max depth of 3 as well
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_DEPTH, 3);
        sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();

        // but not with 2
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_DEPTH, 2);
        sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        try {
            sr.next();
            fail("Should have failed with entity depth limit extension");
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum entity expansion depth");
        }
        sr.close();
    }

    @Test
    public void testMaxEntityExpansionCount() throws XMLStreamException
    {
        String XML = "<!DOCTYPE root [\n"
                +" <!ENTITY top '&middle; &middle; &middle; &middle;'>\n"
                +" <!ENTITY middle '&bottom; &bottom; &bottom; &bottom;'>\n"
                +" <!ENTITY bottom 'yay!'>\n"
                +"]><root>&top;</root>"
               ;
        
        // expands to 16 segments, via 21 expansions (1 -> 4 -> 16)

        // fine with default settings
        XMLInputFactory f = getNewInputFactory();
        setCoalescing(f, true);
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();

        // and with max set to 21 expansions
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_COUNT, 21);
        sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        sr.getText();
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();

        // but not with one less
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_COUNT, 20);
        sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        try {
            sr.next();
            assertTokenType(CHARACTERS, sr.getEventType());
            // may require either reading of content (getText()) or advancing to next;
            // in former case, will get lazily thrown exception unfortunately so:
            sr.next();
            fail("Should have failed with entity count limit extension");
        } catch (XMLStreamException e) {
            verifyException(e, "Maximum entity expansion count");
        }
        sr.close();
    }

    @Test
    public void testMaxEntityExpansionLengthDefault() throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        assertEquals("Default max entity expansion length",
                Long.valueOf(ReaderConfig.DEFAULT_MAX_ENTITY_EXPANSION_LENGTH),
                f.getProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH));
    }

    @Test
    public void testMaxEntityExpansionLength() throws XMLStreamException
    {
        String XML = "<!DOCTYPE root [\n"
                +" <!ENTITY top '&middle;&middle;&middle;&middle;'>\n"
                +" <!ENTITY middle '&bottom;&bottom;&bottom;&bottom;'>\n"
                +" <!ENTITY bottom '0123456789'>\n"
                +"]><root>&top;</root>"
               ;
        // expands to 160 chars of text (plus entity reference text in between)

        // fine with default settings
        XMLInputFactory f = getNewInputFactory();
        setCoalescing(f, true);
        verifyExpandedLength(f, XML, 160);

        // and with a limit comfortably above the expanded size
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, 1000L);
        verifyExpandedLength(f, XML, 160);

        // but not with a limit below it
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, 100L);
        verifyLimitFail(f, XML, "Maximum entity expansion length");
    }

    /**
     * Parameter entity references within entity values (allowed in the external
     * DTD subset) are expanded when the DTD is read, so the limit needs to
     * apply to DTD processing as well.
     */
    @Test
    public void testMaxEntityExpansionLengthInDTD() throws XMLStreamException
    {
        final String XML = "<!DOCTYPE root SYSTEM 'ext.dtd'><root>&top;</root>";

        // fine with a limit comfortably above the expanded size
        verifyExpandedLength(getExtDtdFactory(1000L), XML, 160);

        // but not with a limit below what reading of the DTD itself expands
        // (200 chars), even though expanding "&top;" in content would be fine (160 chars)
        verifyLimitFail(getExtDtdFactory(180L), XML, "Maximum entity expansion length");
    }

    // Text declaration of external entities is read separately from other content,
    // but must be counted as well, every time entity is expanded
    @Test
    public void testMaxEntityExpansionLengthTextDeclaration() throws XMLStreamException
    {
        final String decl = "<?xml version='1.0'"+repeat(" ", 1000)+" encoding='UTF-8'?>";

        // General entity, in content
        String ext = decl + "abc";
        String decls = "<!DOCTYPE root [<!ENTITY e SYSTEM 'ext'>]>";
        verifyTextDeclarationLimit(ext, decls+"<root>&e;</root>", ext.length());
        verifyTextDeclarationLimit(ext, decls+"<root>&e;&e;&e;</root>", 3 * ext.length());

        // Parameter entity, in DTD
        ext = decl + "<!ELEMENT root ANY>";
        verifyTextDeclarationLimit(ext,
                "<!DOCTYPE root [<!ENTITY % e SYSTEM 'ext'> %e;]><root />", ext.length());
    }

    private void verifyTextDeclarationLimit(String ext, String xml, int expLength)
        throws XMLStreamException
    {
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(XMLInputFactory.RESOLVER, new SimpleResolver(ext));
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, (long) expLength);
        streamThrough(f.createXMLStreamReader(new StringReader(xml)));

        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, expLength - 1L);
        verifyLimitFail(f, xml, "Maximum entity expansion length");
        // also when the declaration alone exceeds the limit
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, 500L);
        verifyLimitFail(f, xml, "Maximum entity expansion length");
    }

    private void verifyExpandedLength(XMLInputFactory f, String xml, int expLength)
        throws XMLStreamException
    {
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(xml));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(expLength, sr.getElementText().length());
        sr.close();
    }

    // New factory per call, since external DTD subsets are cached per factory
    private XMLInputFactory getExtDtdFactory(long maxExpansionLength)
        throws XMLStreamException
    {
        final String extDtd = "<!ENTITY % bottom '0123456789'>\n"
                +"<!ENTITY % middle '%bottom;%bottom;%bottom;%bottom;'>\n"
                +"<!ENTITY top '%middle;%middle;%middle;%middle;'>\n"
               ;
        XMLInputFactory f = getNewInputFactory();
        setCoalescing(f, true);
        setSupportDTD(f, true);
        f.setProperty(WstxInputProperties.P_DTD_RESOLVER, new SimpleResolver(extDtd));
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH, maxExpansionLength);
        return f;
    }

    // Parameter entity references in an entity value are expanded into
    // the value, so doubling a value takes 2 expansions per level and
    // P_MAX_ENTITY_COUNT never trips
    @Test
    public void testMaxEntityValueSize() throws XMLStreamException
    {
        // 16 chars doubled 3 times: 128 chars
        String XML = doublingPEs(3);
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_VALUE_SIZE, 128);
        streamThrough(f.createXMLStreamReader(new StringReader(XML)));

        f.setProperty(WstxInputProperties.P_MAX_ENTITY_VALUE_SIZE, 127);
        verifyLimitFail(f, XML, "Maximum entity value size");

        // and with default limit: 16 chars doubled 16 times, 1M chars
        verifyLimitFail(getNewInputFactory(), doublingPEs(16),
                "Maximum entity value size");
    }

    // Attribute default values in DTD must obey P_MAX_ATTRIBUTE_SIZE
    // just like attribute values in content
    @Test
    public void testMaxAttributeSizeOfDefault() throws XMLStreamException
    {
        String XML = "<!DOCTYPE root [\n"
                +" <!ENTITY a '0123456789'>\n"
                +" <!ENTITY b '&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;'>\n"
                +" <!ENTITY c '&b;&b;&b;&b;&b;&b;&b;&b;&b;&b;'>\n"
                +" <!ATTLIST root attr CDATA '&c;'>\n"
                +"]><root />"
               ;
        // default value is 1000 chars
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(WstxInputProperties.P_MAX_ATTRIBUTE_SIZE, 1000);
        XMLStreamReader sr = f.createXMLStreamReader(new StringReader(XML));
        assertTokenType(DTD, sr.next());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(1000, sr.getAttributeValue(0).length());
        sr.close();

        f.setProperty(WstxInputProperties.P_MAX_ATTRIBUTE_SIZE, 999);
        verifyLimitFail(f, XML, "Maximum attribute size");
    }

    // Limits must be enforced while reading a value, not just when it ends
    @Test
    public void testLimitsForUnterminatedValues() throws XMLStreamException
    {
        verifyUnterminatedFail("<!DOCTYPE root [<!ENTITY a '", "Maximum entity value size");
        // also within (unexpanded) general entity reference
        verifyUnterminatedFail("<!DOCTYPE root [<!ENTITY a '&", "Maximum entity value size");
        verifyUnterminatedFail("<!DOCTYPE root [<!ATTLIST root attr CDATA '",
                "Maximum attribute size");
    }

    private void verifyUnterminatedFail(String prefix, String msg)
        throws XMLStreamException
    {
        final int maxChars = 5000000;
        int[] count = new int[1];
        Reader r = new Reader() {
            @Override
            public int read(char[] buf, int offset, int len) {
                if (count[0] >= maxChars) {
                    return -1;
                }
                for (int i = 0; i < len; ++i) {
                    int ix = count[0]++;
                    buf[offset+i] = (ix < prefix.length()) ? prefix.charAt(ix) : 'x';
                }
                return len;
            }

            @Override
            public void close() { }
        };
        XMLStreamReader sr = getNewInputFactory().createXMLStreamReader(r);
        verifyLimitFail(() -> streamAndSkip(sr), msg);
        sr.close();
        // default limit is 512k; may overshoot by a buffer segment
        assertTrue("Should stop reading soon after limit, read: "+count[0],
                count[0] < 1000000);
    }

    // Surrogate pair from character entity, split across buffer segments
    // at any position, must not corrupt the value
    @Test
    public void testSurrogatePairInAttributeDefault() throws XMLStreamException
    {
        // Segment boundaries at 500 and 1500 chars
        final String tail = repeat("y", 2500);
        XMLInputFactory f = getNewInputFactory();
        for (int i = 0; i < 1600; ++i) {
            final String head = repeat("x", i);
            XMLStreamReader sr = constructStreamReader(f,
                    "<!DOCTYPE root [<!ATTLIST root attr CDATA '"
                    +head+"&#x10000;"+tail+"'>]><root />");
            assertTokenType(DTD, sr.next());
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals("Offset "+i, head+"\uD800\uDC00"+tail, sr.getAttributeValue(0));
            sr.close();
        }
    }

    // When contents of internal subset are copied (as with event reader),
    // failure within an expanded parameter entity, further along than the
    // main input buffer is long, must not be masked by failure to copy
    @Test
    public void testLimitFailWithinPEWhenCopyingSubset() throws XMLStreamException
    {
        final String entity = "<!DOCTYPE root [\n"
                +" <!ENTITY % big '"+repeat("x", 100)+"'>\n"
                +" <!ENTITY % d \""+repeat(" ", 7000)+"<!ENTITY z '&#37;big;&#37;big;'>\">\n"
                +" %d;\n]><root />";
        final String attr = "<!DOCTYPE root [\n"
                +" <!ENTITY big '"+repeat("x", 100)+"'>\n"
                +" <!ENTITY % d \""+repeat(" ", 7000)+"<!ATTLIST root a CDATA '&big;&big;'>\">\n"
                +" %d;\n]><root />";

        for (boolean normalizeLFs : new boolean[] { true, false }) {
            XMLInputFactory f = getNewInputFactory();
            f.setProperty(WstxInputProperties.P_NORMALIZE_LFS, normalizeLFs);
            f.setProperty(WstxInputProperties.P_MAX_ENTITY_VALUE_SIZE, 8000);
            verifyEventsPass(f, entity);
            verifyEventsPass(f, attr);

            f.setProperty(WstxInputProperties.P_MAX_ATTRIBUTE_SIZE, 150);
            verifyLimitFail(() -> verifyEventsPass(f, attr), "Maximum attribute size");
        }
        // Declaration itself is long too, so need long value to exceed limit
        final String longEntity = entity.replace(repeat("x", 100), repeat("x", 5000));
        XMLInputFactory f = getNewInputFactory();
        f.setProperty(WstxInputProperties.P_MAX_ENTITY_VALUE_SIZE, 8000);
        verifyLimitFail(() -> verifyEventsPass(f, longEntity), "Maximum entity value size");
    }

    private void verifyEventsPass(XMLInputFactory f, String XML)
        throws XMLStreamException
    {
        XMLEventReader er = constructEventReader(f, XML);
        while (er.hasNext()) {
            er.nextEvent();
        }
        er.close();
    }

    // Limits have to be configurable when loading DTD via schema factory, too
    @Test
    public void testLimitsViaSchemaFactory() throws XMLStreamException
    {
        final String value = repeat("x", 600000);
        verifySchemaFactoryLimit(WstxInputProperties.P_MAX_ENTITY_VALUE_SIZE,
                ReaderConfig.DEFAULT_MAX_ENTITY_VALUE_SIZE,
                "<!ENTITY a '"+value+"'>", "Maximum entity value size");
        verifySchemaFactoryLimit(WstxInputProperties.P_MAX_ATTRIBUTE_SIZE,
                ReaderConfig.DEFAULT_MAX_ATTRIBUTE_LENGTH,
                "<!ATTLIST root attr CDATA '"+value+"'>", "Maximum attribute size");
    }

    @Test
    public void testMaxEntityExpansionLengthViaSchemaFactory() throws XMLStreamException
    {
        final String prop = WstxInputProperties.P_MAX_ENTITY_EXPANSION_LENGTH;
        // expands to 40 chars
        final String dtd = "<!ENTITY % a '0123456789'>\n<!ENTITY b '%a;%a;%a;%a;'>";
        XMLValidationSchemaFactory f = XMLValidationSchemaFactory.newInstance(
                XMLValidationSchema.SCHEMA_ID_DTD);
        assertTrue(f.isPropertySupported(prop));
        assertEquals(Long.valueOf(ReaderConfig.DEFAULT_MAX_ENTITY_EXPANSION_LENGTH),
                f.getProperty(prop));
        assertTrue(f.setProperty(prop, 39L));
        verifyLimitFail(() -> f.createSchema(new StringReader(dtd)),
                "Maximum entity expansion length");
        assertTrue(f.setProperty(prop, 40L));
        assertNotNull(f.createSchema(new StringReader(dtd)));
    }

    private void verifySchemaFactoryLimit(String prop, int defaultValue, String dtd, String msg)
        throws XMLStreamException
    {
        XMLValidationSchemaFactory f = XMLValidationSchemaFactory.newInstance(
                XMLValidationSchema.SCHEMA_ID_DTD);
        assertTrue(f.isPropertySupported(prop));
        assertEquals(Integer.valueOf(defaultValue), f.getProperty(prop));
        verifyLimitFail(() -> f.createSchema(new StringReader(dtd)), msg);
        assertTrue(f.setProperty(prop, 600000));
        assertNotNull(f.createSchema(new StringReader(dtd)));
    }

    private String doublingPEs(int levels)
    {
        StringBuilder sb = new StringBuilder("<!DOCTYPE root [\n");
        sb.append(" <!ENTITY % e0 '0123456789abcdef'>\n");
        for (int i = 1; i <= levels; ++i) {
            sb.append(" <!ENTITY % d").append(i)
                .append(" \"<!ENTITY &#37; e").append(i)
                .append(" '&#37;e").append(i-1).append(";&#37;e").append(i-1)
                .append(";'>\"> %d").append(i).append(";\n");
        }
        return sb.append("]><root />").toString();
    }

    private void verifyLimitFail(XMLInputFactory f, String XML, String msg)
        throws XMLStreamException
    {
        XMLStreamReader sr = constructStreamReader(f, XML);
        verifyLimitFail(() -> streamAndSkip(sr), msg);
        sr.close();
    }

    private void verifyLimitFail(Executable action, String msg)
    {
        verifyException(Assertions.assertThrows(XMLStreamException.class, action), msg);
    }
}
