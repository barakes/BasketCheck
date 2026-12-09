package io.github.barakes.basketcheck.catalog;

import java.math.BigDecimal;

/** What the API returns about branches, products and prices. */
public final class Catalog {

    private Catalog() {
    }

    /** A branch in the area. */
    public record Store(long id, String chainId, String chainName, String name, String address, String city) {
    }

    /**
     * A product that matched a search, with its cheapest and dearest price and how many branches sell it
     * (among the chosen branches, when the search had some).
     */
    public record Product(long id, String code, boolean barcode, String name, String manufacturer,
                          BigDecimal quantity, String unit, boolean weighted,
                          BigDecimal minPrice, BigDecimal maxPrice, int storeCount) {
    }

    /** A product's price in one branch. */
    public record StorePrice(long storeId, String chainId, String chainName, String storeName, String city,
                             BigDecimal price) {
    }
}
