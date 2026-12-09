package io.github.barakes.basketcheck.basket;

import io.github.barakes.basketcheck.catalog.Catalog;
import java.util.Collection;
import java.util.HashMap;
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
