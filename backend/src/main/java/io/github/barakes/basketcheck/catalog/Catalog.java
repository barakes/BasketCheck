package io.github.barakes.basketcheck.catalog;

import java.math.BigDecimal;
import java.util.List;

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

    /**
     * A search result: the product, and its promotions on now (in the chosen branches, when the search had some),
     * so the user knows before adding it that "4 for 10" is worth taking four.
     */
    public record Found(long id, String code, boolean barcode, String name, String manufacturer,
                        BigDecimal quantity, String unit, boolean weighted,
                        BigDecimal minPrice, BigDecimal maxPrice, int storeCount, List<Deal> promotions) {

        static Found of(Product p, List<Deal> promotions) {
            return new Found(p.id(), p.code(), p.barcode(), p.name(), p.manufacturer(), p.quantity(), p.unit(),
                    p.weighted(), p.minPrice(), p.maxPrice(), p.storeCount(), promotions);
        }
    }

    /** A promotion on a product in one chain, and in how many of the branches it's on. */
    public record Deal(String description, String chainName, int branches) {
    }

    /** A product's price in one branch. */
    public record StorePrice(long storeId, String chainId, String chainName, String storeName, String city,
                             BigDecimal price) {
    }
}
