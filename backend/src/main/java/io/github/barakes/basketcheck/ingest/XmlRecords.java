package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Reads a chain's XML one record at a time, without loading the whole file (some are tens of MB).
 *
 * Every chain names things a little differently (ItemName or ItemNm, STOREID or StoreId,
 * Item inside Items or Product inside Products), so this doesn't look for a given element.
 * It collects the plain values inside each element, with lower-case names, and hands over
 * every element whose values look like a record (e.g. have an itemcode and an itemprice).
 */
public final class XmlRecords {

    private static final XMLInputFactory FACTORY = XMLInputFactory.newFactory();

    static {
        // These files come from outside: no DTDs, no outside entities.
        FACTORY.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        FACTORY.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        FACTORY.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
    }

    private XmlRecords() {
    }

    private static final class Frame {
        final Map<String, String> values = new HashMap<>();
        final StringBuilder text = new StringBuilder();
        boolean hasChildren;
    }

    /** Hands each record to out; returns how many there were. */
    public static int read(Reader reader, Predicate<Map<String, String>> isRecord, Consumer<Map<String, String>> out)
            throws IOException {
        int count = 0;
        try (reader) {
            XMLStreamReader xml = FACTORY.createXMLStreamReader(reader);
            Deque<Frame> open = new ArrayDeque<>();
            while (xml.hasNext()) {
                switch (xml.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        if (!open.isEmpty()) {
                            open.peek().hasChildren = true;
                        }
                        open.push(new Frame());
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (!open.isEmpty()) {
                            open.peek().text.append(xml.getText());
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        Frame done = open.pop();
                        String name = xml.getLocalName().toLowerCase(Locale.ROOT);
                        if (!done.hasChildren) {
                            if (!open.isEmpty()) {
                                open.peek().values.put(name, done.text.toString().strip());
                            }
                        } else if (isRecord.test(done.values)) {
                            out.accept(done.values);
                            count++;
                        }
                    }
                    default -> {
                    }
                }
            }
            xml.close();
        } catch (XMLStreamException e) {
            throw new IOException("not readable XML: " + e.getMessage(), e);
        }
        return count;
    }
}
