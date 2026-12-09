package io.github.barakes.basketcheck.catalog;

import io.github.barakes.basketcheck.Errors;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Branches, product search and prices. All public, nothing to sign in for.
 *
 * stores, where it appears, is the user's own branches, e.g. ?stores=3,7,12: then only their prices count.
 */
@RestController
public class CatalogController {

    static final int MAX_STORES = 10;
    private static final int MAX_RESULTS = 50;

    private final CatalogRepository catalog;

    public CatalogController(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/stores")
    public List<Catalog.Store> stores() {
        return catalog.stores();
    }

    /**
     * Search by name ("חלב תנו": every word, anywhere in the name; with a typo, the closest names)
     * or by barcode (8 to 14 digits, leading zeros aside).
     */
    @GetMapping("/api/products")
    public List<Catalog.Product> search(@RequestParam String q,
                                        @RequestParam(required = false) List<Long> stores,
                                        @RequestParam(defaultValue = "20") int limit) {
        String search = q.strip().replaceAll("\\s+", " ");
        if (search.length() < 2 || search.length() > 60) {
            throw new Errors.BadRequest("A search is 2 to 60 letters long");
        }
        if (limit < 1 || limit > MAX_RESULTS) {
            throw new Errors.BadRequest("limit is 1 to " + MAX_RESULTS);
        }
        List<Long> mine = checked(stores);

        // A barcode, maybe with a scanner's leading zeros: 8 to 14 digits once they're gone.
        String digits = search.replaceFirst("^0+(?=\\d)", "");
        if (search.matches("\\d+") && digits.length() >= 8 && digits.length() <= 14) {
            return catalog.withCode(digits, mine);
        }
        List<String> words = Arrays.stream(search.split(" ")).limit(6).toList();
        List<Catalog.Product> found = catalog.withAllWords(words, mine, limit);
        return found.isEmpty() ? catalog.similar(search, mine, limit) : found;
    }

    /** One product's price in every branch (or in the chosen ones), cheapest first. */
    @GetMapping("/api/products/{id}/prices")
    public List<Catalog.StorePrice> prices(@PathVariable long id,
                                           @RequestParam(required = false) List<Long> stores) {
        List<Long> mine = checked(stores);
        if (!catalog.productExists(id)) {
            throw new Errors.NotFound();
        }
        return catalog.prices(id, mine);
    }

    private static List<Long> checked(List<Long> stores) {
        if (stores == null) {
            return List.of();
        }
        List<Long> distinct = stores.stream().distinct().toList();
        if (distinct.size() > MAX_STORES) {
            throw new Errors.BadRequest("Up to " + MAX_STORES + " branches");
        }
        return distinct;
    }
}
