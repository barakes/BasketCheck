package io.github.barakes.basketcheck.basket;

import io.github.barakes.basketcheck.catalog.Catalog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The comparison itself: plain arithmetic on the prices and promotions, no database, so it's easy to test. */
public final class BasketMath {

    private BasketMath() {
    }

    /** Without promotions (shelf prices only). */
    public static Basket.Answer compare(List<Catalog.Store> stores, Map<Long, String> names,
                                        LinkedHashMap<Long, BigDecimal> quantity, List<Basket.Price> prices) {
        return compare(stores, names, quantity, prices, List.of());
    }

    /**
     * @param stores     the user's branches
     * @param names      every product in the list, by id
     * @param quantity   how many of each product (each product once)
     * @param prices     the prices of these products in these branches
     * @param promotions the promotions on these products in these branches
     */
    public static Basket.Answer compare(List<Catalog.Store> stores, Map<Long, String> names,
                                        LinkedHashMap<Long, BigDecimal> quantity, List<Basket.Price> prices,
                                        List<Basket.Promotion> promotions) {
        // price of product in branch: priceOf.get(storeId).get(productId)
        Map<Long, Map<Long, BigDecimal>> priceOf = new HashMap<>();
        for (Basket.Price p : prices) {
            priceOf.computeIfAbsent(p.storeId(), s -> new HashMap<>()).put(p.productId(), p.price());
        }
        Map<Long, List<Basket.Promotion>> promotionsOf = new HashMap<>();
        for (Basket.Promotion p : promotions) {
            promotionsOf.computeIfAbsent(p.storeId(), s -> new ArrayList<>()).add(p);
        }

        List<Basket.StoreBasket> baskets = new ArrayList<>();
        for (Catalog.Store store : stores) {
            baskets.add(basketIn(store, names, quantity, priceOf.getOrDefault(store.id(), Map.of()),
                    promotionsOf.getOrDefault(store.id(), List.of())));
        }
        List<Basket.StoreBasket> inUserOrder = List.copyOf(baskets);
        // Complete baskets first, then by fewest missing; within each, cheapest first.
        baskets.sort(Comparator.comparingInt((Basket.StoreBasket b) -> b.missing().size())
                .thenComparing(Basket.StoreBasket::total)
                .thenComparingLong(Basket.StoreBasket::storeId));

        return new Basket.Answer(baskets, split(inUserOrder, quantity));
    }

    private static Basket.StoreBasket basketIn(Catalog.Store store, Map<Long, String> names,
                                               LinkedHashMap<Long, BigDecimal> quantity, Map<Long, BigDecimal> here,
                                               List<Basket.Promotion> promotions) {
        List<Long> missing = new ArrayList<>();
        for (Long product : quantity.keySet()) {
            if (!here.containsKey(product)) {
                missing.add(product);
            }
        }
        Map<Long, Deal> deals = deals(quantity, here, promotions);

        List<Basket.Line> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal regular = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> item : quantity.entrySet()) {
            BigDecimal price = here.get(item.getKey());
            if (price == null) {
                continue;
            }
            BigDecimal regularTotal = money(price.multiply(item.getValue()));
            Deal deal = deals.get(item.getKey());
            BigDecimal lineTotal = deal == null ? regularTotal : deal.total();
            lines.add(new Basket.Line(item.getKey(), names.get(item.getKey()), item.getValue(), price, lineTotal,
                    regularTotal, deal == null ? null : deal.promotion()));
            total = total.add(lineTotal);
            regular = regular.add(regularTotal);
        }
        return new Basket.StoreBasket(store.id(), store.chainId(), store.chainName(), store.name(), store.city(),
                money(total), money(regular.subtract(total)), lines, missing);
    }

    /** What a line costs when a promotion is used on it. */
    private record Deal(BigDecimal total, String promotion) {
    }

    /**
     * Which promotions to use in one branch, and what each line then costs.
     *
     * A promotion is "minQty of these products for bundlePrice", and its products may be mixed ("any 4 for 10").
     * Its bundles take the dearest units first, as the till does, and the rest stay at the shelf price.
     * When promotions share a product, the one that saves most is used, and a product is in one promotion at most.
     * Products sold by weight (a quantity in kilos) aren't in promotions.
     */
    static Map<Long, Deal> deals(LinkedHashMap<Long, BigDecimal> quantity, Map<Long, BigDecimal> here,
                                 List<Basket.Promotion> promotions) {
        record Option(Basket.Promotion promotion, BigDecimal saving, Map<Long, Deal> deals) {
        }
        List<Option> options = new ArrayList<>();
        for (Basket.Promotion promotion : promotions) {
            Map<Long, Deal> deals = new HashMap<>();
            BigDecimal saving = apply(promotion, quantity, here, deals);
            if (saving.signum() > 0) {
                options.add(new Option(promotion, saving, deals));
            }
        }
        options.sort(Comparator.comparing(Option::saving).reversed().thenComparingLong(o -> o.promotion().id()));

        Map<Long, Deal> chosen = new HashMap<>();
        Set<Long> taken = new HashSet<>();
        for (Option option : options) {
            if (option.deals().keySet().stream().noneMatch(taken::contains)) {
                chosen.putAll(option.deals());
                taken.addAll(option.deals().keySet());
            }
        }
        return chosen;
    }

    /** One promotion alone on this list: fills deals with the lines it changes, returns what it saves. */
    private static BigDecimal apply(Basket.Promotion promotion, LinkedHashMap<Long, BigDecimal> quantity,
                                    Map<Long, BigDecimal> here, Map<Long, Deal> deals) {
        // The units this promotion could cover: whole units of products in it that the branch sells.
        List<Long> products = new ArrayList<>();
        int units = 0;
        for (Long product : promotion.productIds()) {
            BigDecimal qty = quantity.get(product);
            if (qty == null || !here.containsKey(product) || qty.stripTrailingZeros().scale() > 0) {
                continue;
            }
            products.add(product);
            units += qty.intValueExact();
        }
        int bundles = units / promotion.minQty();
        if (bundles == 0) {
            return BigDecimal.ZERO;
        }
        // The dearest units go into the bundles.
        products.sort(Comparator.comparing((Long p) -> here.get(p)).reversed().thenComparingLong(p -> p));
        int toCover = bundles * promotion.minQty();
        Map<Long, Integer> covered = new LinkedHashMap<>();
        BigDecimal coveredValue = BigDecimal.ZERO;
        for (Long product : products) {
            if (toCover == 0) {
                break;
            }
            int n = Math.min(toCover, quantity.get(product).intValueExact());
            covered.put(product, n);
            coveredValue = coveredValue.add(here.get(product).multiply(BigDecimal.valueOf(n)));
            toCover -= n;
        }
        BigDecimal bundlesCost = promotion.bundlePrice().multiply(BigDecimal.valueOf(bundles));
        BigDecimal saving = money(coveredValue.subtract(bundlesCost));
        if (saving.signum() <= 0) {
            return BigDecimal.ZERO;
        }

        // Share the bundles' cost among the lines by their shelf value; the last line takes the rounding.
        BigDecimal shared = BigDecimal.ZERO;
        int i = 0;
        for (Map.Entry<Long, Integer> c : covered.entrySet()) {
            Long product = c.getKey();
            BigDecimal price = here.get(product);
            BigDecimal value = price.multiply(BigDecimal.valueOf(c.getValue()));
            BigDecimal share = ++i == covered.size()
                    ? money(bundlesCost).subtract(shared)
                    : money(bundlesCost.multiply(value).divide(coveredValue, 10, RoundingMode.HALF_UP));
            shared = shared.add(share);
            int rest = quantity.get(product).intValueExact() - c.getValue();
            BigDecimal lineTotal = money(share.add(price.multiply(BigDecimal.valueOf(rest))));
            deals.put(product, new Deal(lineTotal, promotion.description()));
        }
        return saving;
    }

    /**
     * Each product from the branch where its line is cheapest, promotions included (a mixed promotion is counted
     * as it came out in that branch's own basket). A tie goes to the branch the user listed first.
     */
    private static Basket.Split split(List<Basket.StoreBasket> baskets, LinkedHashMap<Long, BigDecimal> quantity) {
        List<Basket.Pick> picks = new ArrayList<>();
        List<Long> missing = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Long product : quantity.keySet()) {
            Basket.Line best = null;
            long bestStore = 0;
            for (Basket.StoreBasket basket : baskets) {
                for (Basket.Line line : basket.lines()) {
                    if (line.productId() == product && (best == null || line.total().compareTo(best.total()) < 0)) {
                        best = line;
                        bestStore = basket.storeId();
                    }
                }
            }
            if (best == null) {
                missing.add(product);
                continue;
            }
            picks.add(new Basket.Pick(product, best.name(), bestStore, best.quantity(), best.price(), best.total(),
                    best.promotion()));
            total = total.add(best.total());
        }
        return new Basket.Split(money(total), picks, missing);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
