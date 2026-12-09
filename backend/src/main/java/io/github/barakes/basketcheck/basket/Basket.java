package io.github.barakes.basketcheck.basket;

import java.math.BigDecimal;
import java.util.List;

/** What goes into a basket comparison, and what comes back. */
public final class Basket {

    private Basket() {
    }

    /** The user's branches and shopping list. Nothing is saved: the list lives in the user's browser. */
    public record Request(List<Long> stores, List<Item> items) {
    }

    /** quantity is units, or kilos for a weighted product (1.5). */
    public record Item(Long productId, BigDecimal quantity) {
    }

    /** One product's price in one branch, from the database. */
    public record Price(long storeId, long productId, BigDecimal price) {
    }

    /** The whole answer: every branch's basket, best first, and the cheapest way when buying in several. */
    public record Answer(List<StoreBasket> stores, Split split) {
    }

    /**
     * The basket in one branch. missing is what this branch doesn't sell: its total is only for the rest,
     * so a branch with missing products is ranked after the complete ones.
     */
    public record StoreBasket(long storeId, String chainId, String chainName, String storeName, String city,
                              BigDecimal total, List<Line> lines, List<Long> missing) {
    }

    public record Line(long productId, String name, BigDecimal quantity, BigDecimal price, BigDecimal total) {
    }

    /** Each product from the branch where it's cheapest, among the user's branches. */
    public record Split(BigDecimal total, List<Pick> picks, List<Long> missing) {
    }

    public record Pick(long productId, String name, long storeId, BigDecimal quantity, BigDecimal price,
                       BigDecimal total) {
    }
}
