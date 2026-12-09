package io.github.barakes.basketcheck.basket;

import io.github.barakes.basketcheck.Errors;
import io.github.barakes.basketcheck.catalog.Catalog;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The basket in each of my branches. A POST only because a list doesn't fit nicely in a link;
 * nothing is saved, and anyone may ask.
 */
@RestController
public class BasketController {

    static final int MAX_STORES = 10;
    static final int MAX_ITEMS = 100;
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("99");

    private final BasketRepository repo;

    public BasketController(BasketRepository repo) {
        this.repo = repo;
    }

    @PostMapping("/api/basket")
    public Basket.Answer compare(@RequestBody Basket.Request request) {
        List<Long> storeIds = request.stores() == null ? List.of()
                : request.stores().stream().filter(id -> id != null).distinct().toList();
        if (storeIds.isEmpty() || storeIds.size() > MAX_STORES) {
            throw new Errors.BadRequest("Choose 1 to " + MAX_STORES + " branches");
        }
        if (request.items() == null || request.items().isEmpty() || request.items().size() > MAX_ITEMS) {
            throw new Errors.BadRequest("A basket has 1 to " + MAX_ITEMS + " products");
        }

        // The same product twice in the list is one line with both quantities.
        LinkedHashMap<Long, BigDecimal> quantity = new LinkedHashMap<>();
        for (Basket.Item item : request.items()) {
            if (item == null || item.productId() == null || item.quantity() == null
                    || item.quantity().signum() <= 0 || item.quantity().compareTo(MAX_QUANTITY) > 0
                    || item.quantity().scale() > 3) {
                throw new Errors.BadRequest("Each product needs a quantity above 0 and up to " + MAX_QUANTITY);
            }
            quantity.merge(item.productId(), item.quantity(), BigDecimal::add);
        }

        List<Catalog.Store> found = repo.stores(storeIds);
        if (found.size() != storeIds.size()) {
            throw new Errors.BadRequest("Unknown branch");
        }
        // In the user's own order, so a tie in the split goes to the branch they chose first.
        Map<Long, Catalog.Store> byId = new HashMap<>();
        found.forEach(s -> byId.put(s.id(), s));
        List<Catalog.Store> stores = storeIds.stream().map(byId::get).toList();

        Map<Long, String> names = repo.names(quantity.keySet());
        if (names.size() != quantity.size()) {
            throw new Errors.BadRequest("Unknown product");
        }

        return BasketMath.compare(stores, names, quantity, repo.prices(storeIds, quantity.keySet()),
                repo.promotions(storeIds, quantity.keySet()));
    }
}
