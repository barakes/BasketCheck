package io.github.barakes.basketcheck.ingest;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipInputStream;

/**
 * Opens a downloaded chain file as text.
 * The name lies (Rami Levy sends a zip called .gz), so the first bytes decide: gzip, zip or plain.
 * The text is UTF-8 or UTF-16, sometimes against what the XML header says, so the bytes decide that too.
 */
public final class ChainFiles {

    private ChainFiles() {
    }

    public static Reader open(Path file) throws IOException {
        return open(Files.newInputStream(file));
    }

    public static Reader open(InputStream raw) throws IOException {
        InputStream in = unpack(new BufferedInputStream(raw));
        return text(in);
    }

    private static InputStream unpack(BufferedInputStream in) throws IOException {
        in.mark(4);
        int a = in.read();
        int b = in.read();
        in.reset();
        if (a == 0x1f && b == 0x8b) {
            return new GZIPInputStream(in, 64 * 1024);
        }
        if (a == 'P' && b == 'K') {
            ZipInputStream zip = new ZipInputStream(in);
            if (zip.getNextEntry() == null) {
                throw new IOException("an empty zip");
            }
            return zip; // the first file in it
        }
        return in;
    }

    private static Reader text(InputStream in) throws IOException {
        PushbackInputStream p = new PushbackInputStream(in, 3);
        byte[] head = new byte[3];
        int n = p.readNBytes(head, 0, 3);
        int b0 = n > 0 ? head[0] & 0xff : -1;
        int b1 = n > 1 ? head[1] & 0xff : -1;
        int b2 = n > 2 ? head[2] & 0xff : -1;

        Charset charset;
        int skip;
        if (b0 == 0xff && b1 == 0xfe) {
            charset = StandardCharsets.UTF_16LE;
            skip = 2;
        } else if (b0 == 0xfe && b1 == 0xff) {
            charset = StandardCharsets.UTF_16BE;
            skip = 2;
        } else if (b0 == 0xef && b1 == 0xbb && b2 == 0xbf) {
            charset = StandardCharsets.UTF_8;
            skip = 3;
        } else if (b0 == '<' && b1 == 0) {
            charset = StandardCharsets.UTF_16LE; // UTF-16 without its mark
            skip = 0;
        } else {
            charset = StandardCharsets.UTF_8;
            skip = 0;
        }
        if (n > skip) {
            p.unread(head, skip, n - skip);
        }
        return new InputStreamReader(p, charset);
    }
}
