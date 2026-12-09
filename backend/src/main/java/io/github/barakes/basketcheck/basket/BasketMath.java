package io.github.barakes.basketcheck.basket;

import io.github.barakes.basketcheck.catalog.Catalog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The comparison itself: plain arithmetic on the prices, no database, so it's easy to test. */
public final class BasketMath {

    private BasketMath() {
    }

    /**
     * @param stores   the user's branches
     * @param names    every product in the list, by id
     * @param quantity how many of each product (each product once)
     * @param prices   the prices of these products in these branches
     */
    public static Basket.Answer compare(List<Catalog.Store> stores, Map<Long, String> names,
                                        LinkedHashMap<Long, BigDecimal> quantity, List<Basket.Price> prices) {
        // price of product in branch: priceOf.get(storeId).get(productId)
        Map<Long, Map<Long, BigDecimal>> priceOf = new HashMap<>();
        for (Basket.Price p : prices) {
            priceOf.computeIfAbsent(p.storeId(), s -> new HashMap<>()).put(p.productId(), p.price());
        }

        List<Basket.StoreBasket> baskets = new ArrayList<>();
        for (Catalog.Store store : stores) {
            Map<Long, BigDecimal> here = priceOf.getOrDefault(store.id(), Map.of());
            List<Basket.Line> lines = new ArrayList<>();
            List<Long> missing = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (Map.Entry<Long, BigDecimal> item : quantity.entrySet()) {
                BigDecimal price = here.get(item.getKey());
                if (price == null) {
                    missing.add(item.getKey());
                    continue;
                }
                BigDecimal lineTotal = money(price.multiply(item.getValue()));
                lines.add(new Basket.Line(item.getKey(), names.get(item.getKey()), item.getValue(), price, lineTotal));
                total = total.add(lineTotal);
            }
            baskets.add(new Basket.StoreBasket(store.id(), store.chainId(), store.chainName(), store.name(),
                    store.city(), money(total), lines, missing));
        }
        // Complete baskets first, then by fewest missing; within each, cheapest first.
        baskets.sort(Comparator.comparingInt((Basket.StoreBasket b) -> b.missing().size())
                .thenComparing(Basket.StoreBasket::total)
                .thenComparingLong(Basket.StoreBasket::storeId));

        return new Basket.Answer(baskets, split(stores, names, quantity, priceOf));
    }

    private static Basket.Split split(List<Catalog.Store> stores, Map<Long, String> names,
                                      LinkedHashMap<Long, BigDecimal> quantity, Map<Long, Map<Long, BigDecimal>> priceOf) {
        List<Basket.Pick> picks = new ArrayList<>();
        List<Long> missing = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> item : quantity.entrySet()) {
            Long bestStore = null;
            BigDecimal bestPrice = null;
            for (Catalog.Store store : stores) { // in the user's order, so a tie goes to the branch they listed first
                BigDecimal price = priceOf.getOrDefault(store.id(), Map.of()).get(item.getKey());
                if (price != null && (bestPrice == null || price.compareTo(bestPrice) < 0)) {
                    bestPrice = price;
                    bestStore = store.id();
                }
            }
            if (bestStore == null) {
                missing.add(item.getKey());
                continue;
            }
            BigDecimal lineTotal = money(bestPrice.multiply(item.getValue()));
            picks.add(new Basket.Pick(item.getKey(), names.get(item.getKey()), bestStore, item.getValue(), bestPrice, lineTotal));
            total = total.add(lineTotal);
        }
        return new Basket.Split(money(total), picks, missing);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
