package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One product and its price in one branch, from a PriceFull file.
 *
 * @param code    the barcode, or "chain:code" for the chain's own internal code (see the products table)
 * @param barcode whether code is a real barcode, the same in every chain
 */
public record PriceRow(String code, boolean barcode, String name, String manufacturer, BigDecimal price,
                       BigDecimal quantity, String unit, boolean weighted) {

    /** Hands over every product in a PriceFull file; returns how many there were. */
    public static int readAll(Reader file, Chain chain, Consumer<PriceRow> out) throws IOException {
        int[] good = {0};
        XmlRecords.read(file, v -> v.containsKey("itemcode") && v.containsKey("itemprice"),
                v -> from(v, chain).ifPresent(row -> {
                    good[0]++;
                    out.accept(row);
                }));
        return good[0];
    }

    static Optional<PriceRow> from(Map<String, String> v, Chain chain) {
        String rawCode = Text.clean(v.get("itemcode"));
        BigDecimal price = Text.number(v.get("itemprice"));
        // Rami Levy calls the name ItemNm; some chains leave it empty and fill only the description.
        String name = Text.first(v.get("itemname"), v.get("itemnm"), v.get("manufactureritemdescription"));
        if (rawCode == null || !rawCode.matches("\\d{1,20}") || name == null
                || price == null || price.signum() <= 0) {
            return Optional.empty();
        }

        String digits = rawCode.replaceFirst("^0+(?=\\d)", "");
        // ItemType 0 is the chain's own code (vegetables, bakery...). Real barcodes are 8 to 14 digits.
        boolean barcode = !"0".equals(Text.clean(v.get("itemtype"))) && digits.length() >= 8 && digits.length() <= 14;
        String code = barcode ? digits : chain.id() + ":" + digits;

        BigDecimal quantity = Text.number(v.get("quantity"));
        if (quantity != null && (quantity.signum() <= 0 || quantity.precision() - quantity.scale() > 9)) {
            quantity = null; // nonsense like 0 or a giant number
        }
        if (quantity != null) {
            quantity = quantity.setScale(3, RoundingMode.HALF_UP);
        }
        String weighted = Text.clean(v.get("bisweighted"));

        return Optional.of(new PriceRow(
                code,
                barcode,
                name,
                Text.first(v.get("manufacturername"), v.get("manufacturename")),
                price.setScale(2, RoundingMode.HALF_UP),
                quantity,
                Text.first(v.get("unitqty"), v.get("unitofmeasure")),
                "1".equals(weighted) || "true".equalsIgnoreCase(weighted)));
    }
}
