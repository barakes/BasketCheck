package io.github.barakes.basketcheck.ingest;

import java.util.Optional;

/**
 * Turns a chain's item code into ours (see the products table): a real barcode stays as it is, without
 * leading zeros, so the same product in two chains is one; the chain's own code becomes "chain:code".
 * Prices and promotions both use it, so a promotion finds its products.
 */
final class Codes {

    record Code(String code, boolean barcode) {
    }

    private Codes() {
    }

    static Optional<Code> of(String rawCode, String itemType, Chain chain) {
        String raw = Text.clean(rawCode);
        if (raw == null || !raw.matches("\\d{1,20}")) {
            return Optional.empty();
        }
        String digits = raw.replaceFirst("^0+(?=\\d)", "");
        // ItemType 0 is the chain's own code (vegetables, bakery...). Real barcodes are 8 to 14 digits.
        boolean barcode = !"0".equals(Text.clean(itemType)) && digits.length() >= 8 && digits.length() <= 14;
        return Optional.of(new Code(barcode ? digits : chain.id() + ":" + digits, barcode));
    }
}
