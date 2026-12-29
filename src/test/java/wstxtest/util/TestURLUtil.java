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
        assertEquals("/dtd/a|b.dtd",
                URLUtil.urlFromSystemId("http://example.com/dtd/a|b.dtd").getPath());

        // URIs
        // '|' is not a legal URI char, so must be escaped (but not become ':')
        assertEquals("http://example.com/dtd/a%7Cb.dtd",
                URLUtil.uriFromSystemId("http://example.com/dtd/a|b.dtd").toString());
        assertEquals("http://example.com/dtd/a%7Cb.dtd",
                URLUtil.uriFromSystemId("a|b.dtd", new URL("http://example.com/dtd/doc.xml")).toString());
        // Only the drive separator is replaced
        assertEquals("file:///C:/dtd/a%7Cb.dtd",
                URLUtil.uriFromSystemId("file:///C|/dtd/a|b.dtd").toString());
    }

    @Test
    public void testPipeInWindowsDriveVariants() throws Exception {
        final URL ctxt = new URL("http://example.com/doc.xml");
        for (String prefix : new String[] { "file:/", "file:///", "file://localhost/", "FILE:///", "file:////" }) {
            final String sysId = prefix + "C|/dtd/map.dtd";
            assertDrivePath(sysId, URLUtil.urlFromSystemId(sysId).getPath());
            assertDrivePath(sysId, URLUtil.urlFromSystemId(sysId, ctxt).getPath());
            assertDrivePath(sysId, URLUtil.uriFromSystemId(sysId).getPath());
        }

        // Drive directly after "file:" or "file://"
        for (String prefix : new String[] { "file:", "file://" }) {
            final String sysId = prefix + "C|/dtd/map.dtd";
            assertEquals(new URL(prefix + "C:/dtd/map.dtd").toExternalForm(),
                    URLUtil.urlFromSystemId(sysId).toExternalForm());
            assertEquals(prefix + "C:/dtd/map.dtd", URLUtil.uriFromSystemId(sysId).toString());
        }

        // Jar on a drive: only the drive separator is replaced
        final String jarId = "jar:file:///C|/a.jar!/x|y.dtd";
        assertEquals("jar:file:///C:/a.jar!/x|y.dtd",
                URLUtil.urlFromSystemId(jarId).toExternalForm());
        assertEquals("jar:file:///C:/a.jar!/x|y.dtd",
                URLUtil.urlFromSystemId(jarId, ctxt).toExternalForm());
        assertEquals("jar:file:///C:/a.jar!/x%7Cy.dtd",
                URLUtil.uriFromSystemId(jarId).toString());

        // No protocol, but leading slash(es)
        final URL fileCtxt = new URL("file:/D:/docs/doc.xml");
        for (String prefix : new String[] { "/", "///" }) {
            final String sysId = prefix + "C|/dtd/map.dtd";
            assertDrivePath(sysId, URLUtil.urlFromSystemId(sysId, fileCtxt).getPath());
            assertDrivePath(sysId, URLUtil.uriFromSystemId(sysId, fileCtxt).getPath());
            assertDrivePath(sysId, URLUtil.urlFromSystemId(sysId).getPath());
            assertDrivePath(sysId, URLUtil.uriFromSystemId(sysId).getPath());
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

    // Single letter before pipe is not a drive unless it is a whole path segment
    @Test
    public void testPipeInFileNameIsKept() throws Exception {
        assertEquals("/a|b.dtd", URLUtil.urlFromSystemId("file:///a|b.dtd").getPath());
        assertEquals("/a|b.dtd", URLUtil.urlFromSystemId("/a|b.dtd",
                new URL("file:/docs/doc.xml")).getPath());
        assertEquals("/dtd/a|/b.dtd", URLUtil.urlFromSystemId("file:///dtd/a|/b.dtd").getPath());
    }

    private void assertDrivePath(String sysId, String path) {
        // number of leading slashes may vary
        assertTrue(sysId + " -> " + path, path.matches("/+C:/dtd/map\\.dtd"));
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
