package io.github.barakes.basketcheck.catalog;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.barakes.basketcheck.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Branches, search and prices through real HTTP requests, against a real (temporary) PostgreSQL. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CatalogTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient db;

    MockMvc mvc;

    long shufersal;
    long ramiLevy;
    long osherAd;
    long milk;
    long chocolateMilk;
    long bamba;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).defaultResponseCharacterEncoding(StandardCharsets.UTF_8).build();
        db.sql("truncate promotion_products, promotions, price_changes, prices, products, stores").update();

        shufersal = store("shufersal", 1, "שלי חורב", "חיפה");
        ramiLevy = store("ramilevy", 7, "צ'ק פוסט", "חיפה");
        osherAd = store("osherad", 5, "אושר עד קריית ים", "קריית ים");

        milk = product("7290004131074", "חלב תנובה 3% 1 ליטר");
        chocolateMilk = product("7290004131081", "שוקו בטעם חלב תנובה");
        bamba = product("7290000066318", "במבה אוסם 80 גרם");
        long sale = product("7290000000017", "חלב 50% הנחה");
        product("7290000000024", "חלב שאף סניף כבר לא מוכר"); // no prices: not in any result

        price(shufersal, milk, "6.90");
        price(ramiLevy, milk, "6.50");
        price(osherAd, milk, "7.10");
        price(shufersal, chocolateMilk, "5.00");
        price(ramiLevy, bamba, "4.00");
        price(shufersal, sale, "3.00");
    }

    private long store(String chain, int code, String name, String city) {
        return db.sql("insert into stores (chain_id, store_code, name, city) values (?, ?, ?, ?) returning id")
                .params(chain, code, name, city).query(Long.class).single();
    }

    private long product(String code, String name) {
        return db.sql("insert into products (code, is_barcode, name) values (?, true, ?) returning id")
                .params(code, name).query(Long.class).single();
    }

    private void price(long store, long product, String price) {
        db.sql("insert into prices (store_id, product_id, price, seen_at) values (?, ?, ?, now())")
                .params(store, product, new BigDecimal(price)).update();
    }

    @Test
    void branchesWithTheirChain() throws Exception {
        mvc.perform(get("/api/stores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[?(@.chainId == 'ramilevy')].chainName").value("רמי לוי"))
                .andExpect(jsonPath("$[?(@.chainId == 'osherad')].city").value("קריית ים"));
    }

    @Test
    void everyWordAnywhereInTheName() throws Exception {
        mvc.perform(get("/api/products").param("q", "חלב תנו"))
                .andExpect(status().isOk())
                // Names starting with the first word come first.
                .andExpect(jsonPath("$[*].name", contains("חלב תנובה 3% 1 ליטר", "שוקו בטעם חלב תנובה")));

        mvc.perform(get("/api/products").param("q", "  תנובה   חלב "))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void cheapestDearestAndHowManyBranches() throws Exception {
        mvc.perform(get("/api/products").param("q", "חלב תנובה 3%"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(milk))
                .andExpect(jsonPath("$[0].code").value("7290004131074"))
                .andExpect(jsonPath("$[0].minPrice").value(6.50))
                .andExpect(jsonPath("$[0].maxPrice").value(7.10))
                .andExpect(jsonPath("$[0].storeCount").value(3));
    }

    @Test
    void onlyMyBranches() throws Exception {
        mvc.perform(get("/api/products").param("q", "חלב תנובה 3%")
                        .param("stores", shufersal + "," + osherAd))
                .andExpect(jsonPath("$[0].minPrice").value(6.90))
                .andExpect(jsonPath("$[0].storeCount").value(2));

        // Bamba is sold only at Rami Levy, which isn't one of mine.
        mvc.perform(get("/api/products").param("q", "במבה").param("stores", String.valueOf(shufersal)))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private void promotion(long store, long product, String description, String ends) {
        long id = db.sql("""
                        insert into promotions (store_id, chain_promotion_id, description, ends_at, min_qty, bundle_price)
                        values (?, ?, ?, now() + cast(? as interval), 2, 10) returning id
                        """).params(store, description, description, ends).query(Long.class).single();
        db.sql("insert into promotion_products (promotion_id, product_id) values (?, ?)").params(id, product).update();
    }

    @Test
    void searchShowsThePromotionsOnNow() throws Exception {
        promotion(ramiLevy, milk, "חלב 2 ב-10", "1 day");
        promotion(shufersal, milk, "חלב שנגמר", "-1 day");

        mvc.perform(get("/api/products").param("q", "חלב תנובה 3%"))
                .andExpect(jsonPath("$[0].promotions", hasSize(1)))
                .andExpect(jsonPath("$[0].promotions[0].description").value("חלב 2 ב-10"))
                .andExpect(jsonPath("$[0].promotions[0].chainName").value("רמי לוי"))
                .andExpect(jsonPath("$[0].promotions[0].branches").value(1));

        // Only in my branches: Rami Levy isn't one of them here.
        mvc.perform(get("/api/products").param("q", "חלב תנובה 3%").param("stores", String.valueOf(shufersal)))
                .andExpect(jsonPath("$[0].promotions", hasSize(0)));
    }

    @Test
    void closestNamesWhenThereIsATypo() throws Exception {
        mvc.perform(get("/api/products").param("q", "במבה אסם"))
                .andExpect(jsonPath("$[*].name", contains("במבה אוסם 80 גרם")));
    }

    @Test
    void byBarcode() throws Exception {
        mvc.perform(get("/api/products").param("q", "7290000066318"))
                .andExpect(jsonPath("$[*].name", contains("במבה אוסם 80 גרם")));
        mvc.perform(get("/api/products").param("q", "007290000066318")) // a scanner's leading zeros
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void percentSignIsJustACharacter() throws Exception {
        mvc.perform(get("/api/products").param("q", "50%"))
                .andExpect(jsonPath("$[*].name", contains("חלב 50% הנחה")));
        mvc.perform(get("/api/products").param("q", "%%"))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void searchesThatMakeNoSense() throws Exception {
        mvc.perform(get("/api/products").param("q", "ח")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("q", "ח".repeat(61))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("q", "חלב").param("limit", "500")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("q", "חלב").param("stores", "1,2,3,4,5,6,7,8,9,10,11"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("q", "חלב").param("stores", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pricesOfOneProductCheapestFirst() throws Exception {
        mvc.perform(get("/api/products/" + milk + "/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].chainId", contains("ramilevy", "shufersal", "osherad")))
                .andExpect(jsonPath("$[0].chainName").value("רמי לוי"))
                .andExpect(jsonPath("$[0].storeName").value("צ'ק פוסט"))
                .andExpect(jsonPath("$[0].price").value(6.50));

        mvc.perform(get("/api/products/" + milk + "/prices").param("stores", String.valueOf(osherAd)))
                .andExpect(jsonPath("$[*].chainId", contains("osherad")));
    }

    @Test
    void pricesOfAProductThatIsNotThere() throws Exception {
        mvc.perform(get("/api/products/999999/prices")).andExpect(status().isNotFound());
    }

    @Test
    void onlyThePageMayCallFromABrowser() throws Exception {
        mvc.perform(options("/api/products")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
        mvc.perform(options("/api/products")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthForRender() throws Exception {
        mvc.perform(get("/api/health")).andExpect(jsonPath("$.status").value("ok"));
    }
}
