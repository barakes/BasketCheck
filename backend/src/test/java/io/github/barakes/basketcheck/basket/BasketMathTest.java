package io.github.barakes.basketcheck.basket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.barakes.basketcheck.catalog.Catalog;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The arithmetic of a basket, with no database. */
class BasketMathTest {

    static final Catalog.Store SHUFERSAL = new Catalog.Store(1, "shufersal", "שופרסל", "שלי חורב", null, "חיפה");
    static final Catalog.Store RAMI_LEVY = new Catalog.Store(2, "ramilevy", "רמי לוי", "צ'ק פוסט", null, "חיפה");
    static final Catalog.Store OSHER_AD = new Catalog.Store(3, "osherad", "אושר עד", "קריית ים", null, "קריית ים");

    static final long MILK = 10;
    static final long BREAD = 11;
    static final long TOMATOES = 12;

    static final Map<Long, String> NAMES = Map.of(MILK, "חלב", BREAD, "לחם", TOMATOES, "עגבניות");

    static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    static LinkedHashMap<Long, BigDecimal> list(Object... productAndQuantity) {
        LinkedHashMap<Long, BigDecimal> list = new LinkedHashMap<>();
        for (int i = 0; i < productAndQuantity.length; i += 2) {
            list.put((Long) productAndQuantity[i], d((String) productAndQuantity[i + 1]));
        }
        return list;
    }

    static Basket.Price p(Catalog.Store store, long product, String price) {
        return new Basket.Price(store.id(), product, d(price));
    }

    @Test
    void totalsInEachBranchCheapestFirst() {
        Basket.Answer answer = BasketMath.compare(List.of(SHUFERSAL, RAMI_LEVY), NAMES,
                list(MILK, "2", BREAD, "1"),
                List.of(p(SHUFERSAL, MILK, "6.90"), p(SHUFERSAL, BREAD, "8.00"),
                        p(RAMI_LEVY, MILK, "6.50"), p(RAMI_LEVY, BREAD, "8.20")));

        assertEquals(List.of(2L, 1L), answer.stores().stream().map(Basket.StoreBasket::storeId).toList());
        assertEquals(d("21.20"), answer.stores().get(0).total()); // 2 × 6.50 + 8.20
        assertEquals(d("21.80"), answer.stores().get(1).total()); // 2 × 6.90 + 8.00
        assertEquals(d("13.00"), answer.stores().get(0).lines().get(0).total());
        assertEquals("חלב", answer.stores().get(0).lines().get(0).name());
    }

    @Test
    void aBranchMissingSomethingComesAfterTheCompleteOnes() {
        // Osher Ad is cheapest, but has no bread: its total is for milk only, so it can't come first.
        Basket.Answer answer = BasketMath.compare(List.of(SHUFERSAL, OSHER_AD), NAMES,
                list(MILK, "1", BREAD, "1"),
                List.of(p(SHUFERSAL, MILK, "6.90"), p(SHUFERSAL, BREAD, "8.00"), p(OSHER_AD, MILK, "5.00")));

        assertEquals(1L, answer.stores().get(0).storeId());
        assertEquals(List.of(), answer.stores().get(0).missing());
        assertEquals(3L, answer.stores().get(1).storeId());
        assertEquals(List.of(BREAD), answer.stores().get(1).missing());
        assertEquals(d("5.00"), answer.stores().get(1).total());
    }

    @Test
    void weightedProductsByTheKilo() {
        Basket.Answer answer = BasketMath.compare(List.of(SHUFERSAL), NAMES,
                list(TOMATOES, "1.5"), List.of(p(SHUFERSAL, TOMATOES, "7.99")));
        assertEquals(d("11.99"), answer.stores().get(0).total()); // 11.985, rounded
    }

    @Test
    void theCheapestWayInSeveralBranches() {
        Basket.Answer answer = BasketMath.compare(List.of(SHUFERSAL, RAMI_LEVY, OSHER_AD), NAMES,
                list(MILK, "2", BREAD, "1", TOMATOES, "1"),
                List.of(p(SHUFERSAL, MILK, "6.90"), p(SHUFERSAL, BREAD, "7.50"),
                        p(RAMI_LEVY, MILK, "6.50"), p(RAMI_LEVY, BREAD, "8.20"),
                        p(OSHER_AD, MILK, "6.80")));

        Basket.Split split = answer.split();
        assertEquals(List.of(2L, 1L), split.picks().stream().map(Basket.Pick::storeId).toList());
        assertEquals(d("20.50"), split.total()); // 2 × 6.50 at Rami Levy + 7.50 at Shufersal
        assertEquals(List.of(TOMATOES), split.missing()); // nobody sells them
    }

    @Test
    void aTieGoesToTheBranchChosenFirst() {
        Basket.Answer answer = BasketMath.compare(List.of(OSHER_AD, SHUFERSAL), NAMES,
                list(MILK, "1"), List.of(p(SHUFERSAL, MILK, "6.90"), p(OSHER_AD, MILK, "6.90")));
        assertEquals(3L, answer.split().picks().get(0).storeId());
    }
}
