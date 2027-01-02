package wstxtest.stream;

import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.charset.spi.CharsetProvider;
import java.util.Collections;
import java.util.Iterator;

/**
 * Provider of a charset JDK does not have (same as ISO-8859-1, except for name);
 * registered via {@code META-INF/services}.
 */
public class CustomCharsetProvider extends CharsetProvider
{
    static final String NAME = "cp99999";

    private final Charset charset = new Charset(NAME, null) {
        @Override
        public boolean contains(Charset cs) {
            return StandardCharsets.ISO_8859_1.contains(cs);
        }

        @Override
        public CharsetDecoder newDecoder() {
            return StandardCharsets.ISO_8859_1.newDecoder();
        }

        @Override
        public CharsetEncoder newEncoder() {
            return StandardCharsets.ISO_8859_1.newEncoder();
        }
    };

    @Override
    public Iterator<Charset> charsets() {
        return Collections.singleton(charset).iterator();
    }

    @Override
    public Charset charsetForName(String name) {
        return NAME.equalsIgnoreCase(name) ? charset : null;
    }
}
