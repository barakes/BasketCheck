package io.github.barakes.basketcheck.basket;

import io.github.barakes.basketcheck.catalog.Catalog;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BasketRepository {

    private final JdbcClient db;

    public BasketRepository(JdbcClient db) {
        this.db = db;
    }

    public List<Catalog.Store> stores(Collection<Long> ids) {
        return db.sql("""
                        select s.id, s.chain_id, c.name as chain_name, s.name, s.address, s.city
                        from stores s join chains c on c.id = s.chain_id
                        where s.id in (:ids)
                        """)
                .param("ids", ids)
                .query(Catalog.Store.class)
                .list();
    }

    /** The names of the products that exist, by id. */
    public Map<Long, String> names(Collection<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        db.sql("select id, name from products where id in (:ids)")
                .param("ids", ids)
                .query((rs, n) -> names.put(rs.getLong("id"), rs.getString("name")))
                .list();
        return names;
    }

    /** One product of one promotion, as the query returns it. */
    record PromotionProduct(long id, long storeId, String description, int minQty, BigDecimal bundlePrice,
                            long productId) {
    }

    /** The promotions on in these branches right now that include any of these products. */
    public List<Basket.Promotion> promotions(Collection<Long> stores, Collection<Long> products) {
        List<PromotionProduct> rows = db.sql("""
                        select p.id, p.store_id, p.description, p.min_qty, p.bundle_price, pp.product_id
                        from promotions p
                        join promotion_products pp on pp.promotion_id = p.id
                        where p.store_id in (:stores) and pp.product_id in (:products)
                          and (p.starts_at is null or p.starts_at <= now()) and p.ends_at > now()
                        order by p.id, pp.product_id
                        """)
                .param("stores", stores)
                .param("products", products)
                .query(PromotionProduct.class)
                .list();
        Map<Long, Basket.Promotion> byId = new LinkedHashMap<>();
        for (PromotionProduct r : rows) {
            Basket.Promotion p = byId.computeIfAbsent(r.id(), id ->
                    new Basket.Promotion(r.id(), r.storeId(), r.description(), r.minQty(), r.bundlePrice(), new ArrayList<>()));
            p.productIds().add(r.productId());
        }
        return List.copyOf(byId.values());
    }

    public List<Basket.Price> prices(Collection<Long> stores, Collection<Long> products) {
        return db.sql("""
                        select store_id, product_id, price from prices
                        where store_id in (:stores) and product_id in (:products)
                        """)
                .param("stores", stores)
                .param("products", products)
                .query(Basket.Price.class)
                .list();
    }
}
