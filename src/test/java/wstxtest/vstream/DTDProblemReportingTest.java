package wstxtest.vstream;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.stream.*;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.ctc.wstx.api.WstxInputProperties;
import com.ctc.wstx.sax.WstxSAXParser;
import com.ctc.wstx.stax.WstxInputFactory;

import wstxtest.BaseWstxTest;

/**
 * Tests for validity errors in DTD itself, when these do not end processing:
 * that is, with {@code XMLReporter} (Stax) or {@code ErrorHandler} (SAX) that
 * does not throw an exception.
 */
public class DTDProblemReportingTest extends BaseWstxTest
{
    private final static String EXT_DTD_DOC =
            "<!DOCTYPE root SYSTEM 'http://example.com/root.dtd'><root type='a'/>";

    // Used to fail with NullPointerException after reporting the problem
    @Test
    public void testInvalidDefaultValues() throws Exception
    {
        for (boolean sax : new boolean[] { false, true }) {
            verifyInvalidDefault(sax, "IDREFS ' '");
            verifyInvalidDefault(sax, "IDREFS #FIXED ''");
            verifyInvalidDefault(sax, "ENTITIES ' '");
            verifyInvalidDefault(sax, "ENTITIES #FIXED ''");
            verifyInvalidDefault(sax, "NOTATION (n) 'other'");
            verifyInvalidDefault(sax, "NOTATION (n) #FIXED 'other'");
            verifyInvalidDefault(sax, "NOTATION (n) ' '");
            verifyInvalidDefault(sax, "(a|b) 'other'");
        }
    }

    private void verifyInvalidDefault(boolean sax, String def) throws Exception
    {
        List<String> problems = parse(newFactory(), sax,
                "<!DOCTYPE root [<!NOTATION n SYSTEM 'n'><!ELEMENT root ANY>"
                +"<!ATTLIST root attr "+def+">]><root/>");
        String desc = "sax="+sax+", "+def+": "+problems;
        assertFalse(desc, problems.isEmpty());
        assertTrue(desc, problems.get(0).contains("Invalid default value"));
    }

    // External subset with errors must not be cached: errors would not be
    // reported for documents that use the cached instance
    @Test
    public void testInvalidExternalSubsetNotCached() throws Exception
    {
        for (boolean sax : new boolean[] { false, true }) {
            WstxInputFactory f = newFactory();
            List<String> resolved = setDtd(f, "<!ELEMENT root EMPTY><!ATTLIST root type (a|b) 'c'>");
            for (int i = 1; i <= 3; ++i) {
                List<String> problems = parse(f, sax, EXT_DTD_DOC);
                assertEquals("sax="+sax+", #"+i+": "+problems, 1, problems.size());
                assertEquals(i, resolved.size());
            }
        }
    }

    @Test
    public void testValidExternalSubsetCached() throws Exception
    {
        for (boolean sax : new boolean[] { false, true }) {
            WstxInputFactory f = newFactory();
            List<String> resolved = setDtd(f, "<!ELEMENT root EMPTY><!ATTLIST root type (a|b) 'b'>");
            for (int i = 1; i <= 3; ++i) {
                assertEquals(Collections.<String>emptyList(), parse(f, sax, EXT_DTD_DOC));
                assertEquals(1, resolved.size());
            }
        }
    }

    private WstxInputFactory newFactory()
    {
        WstxInputFactory f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.IS_VALIDATING, true);
        return f;
    }

    // Returns List that system ids of external subsets read get added to
    private List<String> setDtd(WstxInputFactory f, String dtd)
    {
        final List<String> resolved = new ArrayList<>();
        f.setProperty(WstxInputProperties.P_DTD_RESOLVER,
                (XMLResolver) (publicId, systemId, baseUri, ns) -> {
            resolved.add(systemId);
            return new StringReader(dtd);
        });
        return resolved;
    }

    // Returns messages of problems reported
    private List<String> parse(WstxInputFactory f, boolean sax, String xml) throws Exception
    {
        final List<String> problems = new ArrayList<>();
        if (sax) {
            WstxSAXParser p = new WstxSAXParser(f, false);
            p.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException e) { problems.add(e.getMessage()); }
            });
            InputSource src = new InputSource(new StringReader(xml));
            src.setSystemId("http://example.com/doc.xml");
            p.parse(src);
        } else {
            f.setXMLReporter((msg, type, info, loc) -> problems.add(msg));
            XMLStreamReader sr = constructStreamReader(f, xml);
            while (sr.hasNext()) {
                sr.next();
            }
            sr.close();
        }
        return problems;
    }
}
