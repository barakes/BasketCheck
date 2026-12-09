package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A branch as the chain's Stores file describes it. */
public record StoreRow(int code, String name, String address, String city) {

    /** All the branches in a Stores file, wherever they are. */
    public static List<StoreRow> readAll(Reader file) throws IOException {
        List<StoreRow> rows = new ArrayList<>();
        XmlRecords.read(file, v -> v.containsKey("storeid") && v.containsKey("storename"),
                v -> from(v).ifPresent(rows::add));
        return rows;
    }

    static Optional<StoreRow> from(Map<String, String> v) {
        String id = v.getOrDefault("storeid", "");
        if (!id.matches("\\d{1,9}")) {
            return Optional.empty();
        }
        return Optional.of(new StoreRow(
                Integer.parseInt(id),
                Text.clean(v.get("storename")),
                Text.clean(v.get("address")),
                Text.clean(v.get("city"))));
    }
}
