package io.github.barakes.basketcheck.ingest;

import java.math.BigDecimal;

/** Small helpers for the values in the chains' files. */
final class Text {

    private Text() {
    }

    /** Trimmed, single spaces, and null when there's nothing. */
    static String clean(String s) {
        if (s == null) {
            return null;
        }
        String t = s.replaceAll("\\s+", " ").strip();
        return t.isEmpty() ? null : t;
    }

    /** The first value that has something in it. */
    static String first(String... values) {
        for (String v : values) {
            String c = clean(v);
            if (c != null) {
                return c;
            }
        }
        return null;
    }

    /** A number, or null when it isn't one. */
    static BigDecimal number(String s) {
        String c = clean(s);
        if (c == null) {
            return null;
        }
        try {
            return new BigDecimal(c.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
