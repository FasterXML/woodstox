package wstxtest.stream;

import java.io.StringReader;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLResolver;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.ctc.wstx.api.WstxInputProperties;
import com.ctc.wstx.stax.WstxInputFactory;

/**
 * Tests for [woodstox-core#358]: pipe character in DOCTYPE system id must
 * not prevent custom DTD resolver from being called.
 */
public class DTDSystemIdWithPipe358Test extends wstxtest.BaseJUnit4Test
{
    private static final String DTD_ID = "http://example.com/dtd/a|b.dtd";

    @Test
    public void testWithoutContext() throws Exception {
        _testResolve(null);
    }

    @Test
    public void testWithContext() throws Exception {
        _testResolve("http://example.com/doc.xml");
    }

    private void _testResolve(String docId) throws Exception
    {
        final String[] resolved = new String[1];
        final XMLInputFactory f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, true);
        f.setProperty(WstxInputProperties.P_DTD_RESOLVER, new XMLResolver() {
            @Override
            public Object resolveEntity(String publicID, String systemID, String baseURI, String namespace) {
                resolved[0] = systemID;
                return new StringReader("<!ELEMENT root (#PCDATA)><!ENTITY e 'value'>");
            }
        });
        final StringReader doc = new StringReader(
                "<!DOCTYPE root SYSTEM \"" + DTD_ID + "\"><root>&e;</root>");
        final XMLStreamReader sr = (docId == null) ? f.createXMLStreamReader(doc)
                : f.createXMLStreamReader(docId, doc);
        assertEquals(XMLStreamReader.DTD, sr.next());
        assertEquals(XMLStreamReader.START_ELEMENT, sr.next());
        assertEquals("value", sr.getElementText());
        assertEquals(DTD_ID, resolved[0]);
        sr.close();
    }
}
