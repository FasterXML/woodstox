package wstxtest.util;

import java.net.URL;

import com.ctc.wstx.util.URLUtil;
import org.junit.jupiter.api.Test;


/**
 * Tests for [WSTX-275]
 */
public class TestURLUtil extends wstxtest.BaseJUnit4Test
{
    @Test
    public void testUriCreationFromSystemIdWithPipe() throws Exception {
        URLUtil.uriFromSystemId("file:///C|/InfoShare/Web/Author/ASP/DocTypes/dita-oasis/1.2/technicalContent/dtd/map.dtd");
        URLUtil.urlFromSystemId("file:///C|/InfoShare/Web/Author/ASP/DocTypes/dita-oasis/1.2/technicalContent/dtd/map.dtd");
    }

    // Pipe should only be replaced in "file:///X|" Windows drive form, not elsewhere
    @Test
    public void testPipeOutsideWindowsDriveIsKept() throws Exception {
        // URLs
        assertEquals("/C:/dtd/map.dtd",
                URLUtil.urlFromSystemId("file:///C|/dtd/map.dtd").getPath());
        assertEquals("/dtd/a|b.dtd",
                URLUtil.urlFromSystemId("http://example.com/dtd/a|b.dtd").getPath());

        // URIs
        assertEquals("/C:/dtd/map.dtd",
                URLUtil.uriFromSystemId("file:///C|/dtd/map.dtd").getPath());
        // '|' is not a legal URI char, so must be escaped (but not become ':')
        assertEquals("http://example.com/dtd/a%7Cb.dtd",
                URLUtil.uriFromSystemId("http://example.com/dtd/a|b.dtd").toString());
        assertEquals("http://example.com/dtd/a%7Cb.dtd",
                URLUtil.uriFromURL(new URL("http://example.com/dtd/a|b.dtd")).toString());
        // Only the drive separator is replaced
        assertEquals("file:///C:/dtd/a%7Cb.dtd",
                URLUtil.uriFromSystemId("file:///C|/dtd/a|b.dtd").toString());
    }

    @Test
    public void testPipeInWindowsDriveVariants() throws Exception {
        final URL ctxt = new URL("http://example.com/doc.xml");
        for (String prefix : new String[] { "file:/", "file:///", "file://localhost/", "FILE:///" }) {
            final String sysId = prefix + "C|/dtd/map.dtd";
            assertEquals(sysId, "/C:/dtd/map.dtd", URLUtil.urlFromSystemId(sysId).getPath());
            assertEquals(sysId, "/C:/dtd/map.dtd", URLUtil.urlFromSystemId(sysId, ctxt).getPath());
            assertEquals(sysId, "/C:/dtd/map.dtd", URLUtil.uriFromSystemId(sysId).getPath());
        }

        // Plain path: absolute on Windows, relative elsewhere, so only check the end
        String path = URLUtil.urlFromSystemId("C|/dtd/map.dtd").getPath();
        assertTrue(path, path.endsWith("/C:/dtd/map.dtd"));
        path = URLUtil.uriFromSystemId("C|/dtd/map.dtd").getPath();
        assertTrue(path, path.endsWith("/C:/dtd/map.dtd"));
        // but with context it is a regular relative reference
        assertEquals("/C|/dtd/map.dtd",
                URLUtil.urlFromSystemId("C|/dtd/map.dtd", ctxt).getPath());
    }

    @Test
    public void testRelativePath() throws Exception {
        URLUtil.uriFromSystemId("relative/path/to/dtd");
        URLUtil.urlFromSystemId("relative/path/to/dtd");
    }

    @Test
    public void testAbsoluteUnixPath() throws Exception {
        URLUtil.uriFromSystemId("file:///absolute/path/to/dtd");
        URLUtil.urlFromSystemId("file:///absolute/path/to/dtd");
    }
}
