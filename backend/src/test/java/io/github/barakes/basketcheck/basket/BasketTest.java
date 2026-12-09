package io.github.barakes.basketcheck.basket;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** The basket through a real HTTP request, against a real (temporary) PostgreSQL. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BasketTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient db;

    MockMvc mvc;

    long shufersal;
    long ramiLevy;
    long milk;
    long bread;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).defaultResponseCharacterEncoding(StandardCharsets.UTF_8).build();
        db.sql("truncate promotion_products, promotions, price_changes, prices, products, stores").update();

        shufersal = db.sql("insert into stores (chain_id, store_code, name, city) values ('shufersal', 1, 'שלי חורב', 'חיפה') returning id")
                .query(Long.class).single();
        ramiLevy = db.sql("insert into stores (chain_id, store_code, name, city) values ('ramilevy', 7, 'צ''ק פוסט', 'חיפה') returning id")
                .query(Long.class).single();
        milk = db.sql("insert into products (code, is_barcode, name) values ('7290004131074', true, 'חלב תנובה 3%') returning id")
                .query(Long.class).single();
        bread = db.sql("insert into products (code, is_barcode, name) values ('7290000000017', true, 'לחם אחיד') returning id")
                .query(Long.class).single();

        price(shufersal, milk, "6.90");
        price(shufersal, bread, "8.00");
        price(ramiLevy, milk, "6.50");
    }

    private void price(long store, long product, String price) {
        db.sql("insert into prices (store_id, product_id, price, seen_at) values (?, ?, ?, now())")
                .params(store, product, new BigDecimal(price)).update();
    }

    private ResultActions basket(String json) throws Exception {
        return mvc.perform(post("/api/basket").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void theBasketInEachOfMyBranches() throws Exception {
        basket("""
                {"stores": [%d, %d], "items": [{"productId": %d, "quantity": 2}, {"productId": %d, "quantity": 1}]}
                """.formatted(ramiLevy, shufersal, milk, bread))
                .andExpect(status().isOk())
                // Shufersal has everything; Rami Levy is cheaper but has no bread, so it comes second.
                .andExpect(jsonPath("$.stores[*].storeId", contains((int) shufersal, (int) ramiLevy)))
                .andExpect(jsonPath("$.stores[0].chainName").value("שופרסל"))
                .andExpect(jsonPath("$.stores[0].total").value(21.80))
                .andExpect(jsonPath("$.stores[0].lines[0].name").value("חלב תנובה 3%"))
                .andExpect(jsonPath("$.stores[1].total").value(13.00))
                .andExpect(jsonPath("$.stores[1].missing", contains((int) bread)))
                // Milk at Rami Levy, bread at Shufersal.
                .andExpect(jsonPath("$.split.total").value(21.00))
                .andExpect(jsonPath("$.split.picks[*].storeId", contains((int) ramiLevy, (int) shufersal)));
    }

    @Test
    void theSameProductTwiceIsOneLine() throws Exception {
        basket("""
                {"stores": [%d], "items": [{"productId": %d, "quantity": 1}, {"productId": %d, "quantity": 2}]}
                """.formatted(shufersal, milk, milk))
                .andExpect(jsonPath("$.stores[0].lines[0].quantity").value(3))
                .andExpect(jsonPath("$.stores[0].total").value(20.70));
    }

    @Test
    void promotionsOnNow() throws Exception {
        long promo = db.sql("""
                        insert into promotions (store_id, chain_promotion_id, description, ends_at, min_qty, bundle_price)
                        values (?, 'p1', 'חלב 2 ב-12', now() + interval '1 day', 2, 12) returning id
                        """).params(shufersal).query(Long.class).single();
        db.sql("insert into promotion_products (promotion_id, product_id) values (?, ?)").params(promo, milk).update();
        // One that ended yesterday changes nothing.
        long old = db.sql("""
                        insert into promotions (store_id, chain_promotion_id, description, ends_at, min_qty, bundle_price)
                        values (?, 'p0', 'חלב 2 ב-5', now() - interval '1 day', 2, 5) returning id
                        """).params(shufersal).query(Long.class).single();
        db.sql("insert into promotion_products (promotion_id, product_id) values (?, ?)").params(old, milk).update();

        basket("""
                {"stores": [%d], "items": [{"productId": %d, "quantity": 2}]}
                """.formatted(shufersal, milk))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stores[0].total").value(12.00))
                .andExpect(jsonPath("$.stores[0].saving").value(1.80))
                .andExpect(jsonPath("$.stores[0].lines[0].promotion").value("חלב 2 ב-12"))
                .andExpect(jsonPath("$.stores[0].lines[0].regularTotal").value(13.80));
    }

    @Test
    void basketsThatMakeNoSense() throws Exception {
        String item = "{\"productId\": %d, \"quantity\": 1}".formatted(milk);
        basket("{\"stores\": [], \"items\": [" + item + "]}").andExpect(status().isBadRequest());
        basket("{\"stores\": [1,2,3,4,5,6,7,8,9,10,11], \"items\": [" + item + "]}").andExpect(status().isBadRequest());
        basket("{\"stores\": [%d], \"items\": []}".formatted(shufersal)).andExpect(status().isBadRequest());
        basket("{\"stores\": [999999], \"items\": [" + item + "]}").andExpect(status().isBadRequest());
        basket("{\"stores\": [%d], \"items\": [{\"productId\": 999999, \"quantity\": 1}]}".formatted(shufersal))
                .andExpect(status().isBadRequest());
        basket("{\"stores\": [%d], \"items\": [{\"productId\": %d, \"quantity\": 0}]}".formatted(shufersal, milk))
                .andExpect(status().isBadRequest());
        basket("{\"stores\": [%d], \"items\": [{\"productId\": %d, \"quantity\": 1000}]}".formatted(shufersal, milk))
                .andExpect(status().isBadRequest());
        basket("{\"stores\": [%d], \"items\": [{\"productId\": %d}]}".formatted(shufersal, milk))
                .andExpect(status().isBadRequest());
        basket("not json").andExpect(status().isBadRequest());
    }
}
