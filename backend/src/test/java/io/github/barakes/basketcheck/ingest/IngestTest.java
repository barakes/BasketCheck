package io.github.barakes.basketcheck.ingest;

import static io.github.barakes.basketcheck.ingest.Fixtures.item;
import static io.github.barakes.basketcheck.ingest.Fixtures.portalStore;
import static io.github.barakes.basketcheck.ingest.Fixtures.portalStores;
import static io.github.barakes.basketcheck.ingest.Fixtures.prices;
import static io.github.barakes.basketcheck.ingest.Fixtures.shufersalStore;
import static io.github.barakes.basketcheck.ingest.Fixtures.shufersalStores;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.barakes.basketcheck.TestcontainersConfiguration;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A whole import into a real (temporary) PostgreSQL, with fake chain sites. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class IngestTest {

    @Autowired
    IngestRepository repo;

    @Autowired
    JdbcClient db;

    /** A fake site: file names mapped to their contents, as gzip like the real ones. */
    static final class FakeSite implements ChainSource {
        final Map<Chain, Map<String, byte[]>> files = new HashMap<>();
        final Map<Chain, String> stores = new HashMap<>();
        final Map<Chain, Map<Integer, String>> priceFiles = new HashMap<>();
        final Map<Chain, Map<Integer, String>> promoFiles = new HashMap<>();

        void stores(Chain chain, String xml) throws IOException {
            stores.put(chain, "Stores-" + chain.id());
            files.computeIfAbsent(chain, c -> new HashMap<>()).put("Stores-" + chain.id(), Fixtures.gzip(xml));
        }

        void prices(Chain chain, int branch, String xml) throws IOException {
            String name = "PriceFull-" + chain.id() + "-" + branch;
            priceFiles.computeIfAbsent(chain, c -> new HashMap<>()).put(branch, name);
            files.computeIfAbsent(chain, c -> new HashMap<>()).put(name, Fixtures.zip(xml));
        }

        void promotions(Chain chain, int branch, String xml) throws IOException {
            String name = "PromoFull-" + chain.id() + "-" + branch;
            promoFiles.computeIfAbsent(chain, c -> new HashMap<>()).put(branch, name);
            files.computeIfAbsent(chain, c -> new HashMap<>()).put(name, Fixtures.gzip(xml));
        }

        @Override
        public Session open(Chain chain) throws IOException {
            if (!stores.containsKey(chain)) {
                throw new IOException("the site is down");
            }
            return new Session() {
                @Override
                public String storesFile() {
                    return stores.get(chain);
                }

                @Override
                public Optional<String> priceFull(int branch) {
                    return Optional.ofNullable(priceFiles.getOrDefault(chain, Map.of()).get(branch));
                }

                @Override
                public Optional<String> promoFull(int branch) {
                    return Optional.ofNullable(promoFiles.getOrDefault(chain, Map.of()).get(branch));
                }

                @Override
                public Path download(String file) throws IOException {
                    Path local = Files.createTempFile("fake-", ".gz");
                    Files.write(local, files.get(chain).get(file));
                    return local;
                }
            };
        }
    }

    FakeSite site;
    IngestService ingest;

    @BeforeEach
    void clean() {
        db.sql("truncate promotion_products, promotions, price_changes, prices, products, stores").update();
        site = new FakeSite();
        ingest = new IngestService(site, repo);
    }

    private BigDecimal price(String chain, int branch, String code) {
        return db.sql("""
                        select p.price from prices p
                        join stores s on s.id = p.store_id join products pr on pr.id = p.product_id
                        where s.chain_id = ? and s.store_code = ? and pr.code = ?""")
                .params(chain, branch, code).query(BigDecimal.class).optional().orElse(null);
    }

    private int count(String sql) {
        return db.sql(sql).query(Integer.class).single();
    }

    @Test
    void importsOnlyBranchesInTheArea() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(
                shufersalStore(1, "שלי חיפה", "חיפה"),
                shufersalStore(2, "דיל קרית ים", "קרית ים"),
                shufersalStore(3, "דיל תל אביב", "תל אביב")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב תנובה 3%", "6.90")));
        site.prices(Chain.SHUFERSAL, 2, prices(2, item("7290004131074", "ItemName", "חלב תנובה 3%", "7.20")));
        site.prices(Chain.SHUFERSAL, 3, prices(3, item("7290004131074", "ItemName", "חלב תנובה 3%", "5.00")));

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.SHUFERSAL));

        assertEquals(List.of(new IngestService.ChainResult(Chain.SHUFERSAL, 2, 2, 0, null)), results);
        assertEquals(2, count("select count(*) from stores"));
        assertEquals("קריית ים", db.sql("select city from stores where store_code = 2").query(String.class).single());
        assertEquals(new BigDecimal("6.90"), price("shufersal", 1, "7290004131074"));
        assertEquals(new BigDecimal("7.20"), price("shufersal", 2, "7290004131074"));
        assertEquals(1, count("select count(*) from products"));
    }

    @Test
    void sameBarcodeInTwoChainsIsOneProduct() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב תנובה 3% 1 ליטר", "6.90")));
        site.stores(Chain.RAMI_LEVY, portalStores(portalStore(7, "רמי לוי צ'ק פוסט", "4000")));
        site.prices(Chain.RAMI_LEVY, 7, prices(7, item("7290004131074", "ItemNm", "חלב תנובה 3%", "6.50")));

        ingest.run(List.of(Chain.SHUFERSAL, Chain.RAMI_LEVY));

        assertEquals(1, count("select count(*) from products"));
        // The longer name stays, whichever chain came last.
        assertEquals("חלב תנובה 3% 1 ליטר", db.sql("select name from products").query(String.class).single());
        assertEquals(new BigDecimal("6.50"), price("ramilevy", 7, "7290004131074"));
    }

    @Test
    void historyOnlyWhenThePriceChanges() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "6.90")));
        ingest.run(List.of(Chain.SHUFERSAL));
        ingest.run(List.of(Chain.SHUFERSAL)); // same price: no new history

        assertEquals(1, count("select count(*) from price_changes"));

        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "7.10")));
        ingest.run(List.of(Chain.SHUFERSAL));

        assertEquals(2, count("select count(*) from price_changes"));
        assertEquals(new BigDecimal("7.10"), price("shufersal", 1, "7290004131074"));
    }

    @Test
    void productsNoLongerSoldDisappearFromTheBranch() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1,
                item("7290004131074", "ItemName", "חלב", "6.90"),
                item("7290000042442", "ItemName", "קוטג'", "5.90")));
        ingest.run(List.of(Chain.SHUFERSAL));

        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "6.90")));
        ingest.run(List.of(Chain.SHUFERSAL));

        assertNotNull(price("shufersal", 1, "7290004131074"));
        assertNull(price("shufersal", 1, "7290000042442"));
    }

    @Test
    void anEmptyFileDoesNotEmptyTheShelf() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "6.90")));
        ingest.run(List.of(Chain.SHUFERSAL));

        site.prices(Chain.SHUFERSAL, 1, prices(1));
        ingest.run(List.of(Chain.SHUFERSAL));

        assertNotNull(price("shufersal", 1, "7290004131074"));
    }

    @Test
    void manyProductsAreSavedInBatches() throws IOException {
        String[] items = new String[2500];
        for (int i = 0; i < items.length; i++) {
            items[i] = item(String.valueOf(7290000000000L + i), "ItemName", "מוצר " + i, "1.00");
        }
        site.stores(Chain.OSHER_AD, portalStores(portalStore(5, "אושר עד חיפה", "חיפה")));
        site.prices(Chain.OSHER_AD, 5, prices(5, items));

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.OSHER_AD));

        assertEquals(2500, results.get(0).prices());
        assertEquals(2500, count("select count(*) from prices"));
    }

    @Test
    void oneChainFailingDoesNotStopTheOthers() throws IOException {
        // Rami Levy has no site here, so opening it fails.
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "6.90")));

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.RAMI_LEVY, Chain.SHUFERSAL));

        assertEquals("the site is down", results.get(0).error());
        assertNull(results.get(1).error());
        assertEquals(new BigDecimal("6.90"), price("shufersal", 1, "7290004131074"));
    }

    @Test
    void promotionsOfTheProductsTheBranchSells() throws IOException {
        site.stores(Chain.RAMI_LEVY, portalStores(portalStore(7, "רמי לוי צ'ק פוסט", "4000")));
        site.prices(Chain.RAMI_LEVY, 7, prices(7,
                item("7290004131074", "ItemNm", "חלב", "6.50"),
                item("7290000042442", "ItemNm", "קוטג'", "5.90")));
        site.promotions(Chain.RAMI_LEVY, 7, Fixtures.promotions(
                Fixtures.ramiLevyPromotion("1", "קוטג' 2 ב-10", "2", "10", "7290000042442", "7290000000999"),
                Fixtures.ramiLevyPromotion("2", "משהו שלא נמכר כאן", "3", "12", "7290000000999")));

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.RAMI_LEVY));

        assertEquals(1, results.get(0).promotions()); // the second has no product the branch sells
        assertEquals("קוטג' 2 ב-10", db.sql("select description from promotions").query(String.class).single());
        assertEquals(1, count("select count(*) from promotion_products"));

        // The next night's file replaces them.
        site.promotions(Chain.RAMI_LEVY, 7, Fixtures.promotions(
                Fixtures.ramiLevyPromotion("3", "חלב 3 ב-18", "3", "18", "7290004131074")));
        ingest.run(List.of(Chain.RAMI_LEVY));
        assertEquals("חלב 3 ב-18", db.sql("select description from promotions").query(String.class).single());
    }

    @Test
    void aBrokenPromotionsFileDoesNotStopThePrices() throws IOException {
        site.stores(Chain.SHUFERSAL, shufersalStores(shufersalStore(1, "שלי חיפה", "חיפה")));
        site.prices(Chain.SHUFERSAL, 1, prices(1, item("7290004131074", "ItemName", "חלב", "6.90")));
        site.promotions(Chain.SHUFERSAL, 1, "<Root><Promotions><Promotion>");

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.SHUFERSAL));

        assertNull(results.get(0).error());
        assertEquals(new BigDecimal("6.90"), price("shufersal", 1, "7290004131074"));
    }

    @Test
    void salachDabachToo() throws IOException {
        site.stores(Chain.SALACH_DABACH, portalStores(portalStore(3, "סאלח דבאח קריית ביאליק", "קרית ביאליק")));
        site.prices(Chain.SALACH_DABACH, 3, prices(3, item("7290004131074", "ItemName", "חלב תנובה 3%", "5.90")));

        ingest.run(List.of(Chain.SALACH_DABACH));

        assertEquals(new BigDecimal("5.90"), price("salachdabach", 3, "7290004131074"));
        assertEquals("סאלח דבאח", db.sql("select name from chains where id = 'salachdabach'").query(String.class).single());
    }

    @Test
    void aBranchWithoutAPriceFileIsKeptEmpty() throws IOException {
        site.stores(Chain.YOCHANANOF, portalStores(portalStore(12, "יוחננוף נשר", "נשר")));

        List<IngestService.ChainResult> results = ingest.run(List.of(Chain.YOCHANANOF));

        assertEquals(new IngestService.ChainResult(Chain.YOCHANANOF, 1, 0, 0, null), results.get(0));
    }
}
