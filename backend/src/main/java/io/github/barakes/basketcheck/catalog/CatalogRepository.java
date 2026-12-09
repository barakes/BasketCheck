package io.github.barakes.basketcheck.catalog;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reading branches, products and prices. The SQL is built from fixed pieces; every value goes in as a parameter. */
@Repository
public class CatalogRepository {

    private static final String PRODUCT_COLUMNS = """
            select p.id, p.code, p.is_barcode as barcode, p.name, p.manufacturer, p.quantity, p.unit,
                   p.is_weighted as weighted,
                   min(pr.price) as min_price, max(pr.price) as max_price, count(*) as store_count
            from products p
            join prices pr on pr.product_id = p.id
            """;

    private final JdbcClient db;

    public CatalogRepository(JdbcClient db) {
        this.db = db;
    }

    public List<Catalog.Store> stores() {
        return db.sql("""
                        select s.id, s.chain_id, c.name as chain_name, s.name, s.address, s.city
                        from stores s join chains c on c.id = s.chain_id
                        order by s.city, c.name, s.name
                        """)
                .query(Catalog.Store.class)
                .list();
    }

    /** Products whose name has every one of the words (anywhere, in any order). */
    public List<Catalog.Product> withAllWords(List<String> words, List<Long> stores, int limit) {
        StringBuilder sql = new StringBuilder(PRODUCT_COLUMNS);
        sql.append(onlyIn(stores)).append(" where true");
        for (int i = 0; i < words.size(); i++) {
            sql.append(" and p.name ilike :w").append(i);
        }
        // Names that start with the first word first ("חלב ..." before "שוקו בטעם חלב"), then what most branches sell.
        sql.append("""
                 group by p.id
                 order by (p.name ilike :start) desc, count(*) desc, length(p.name), p.id
                 limit :limit
                """);

        JdbcClient.StatementSpec query = db.sql(sql.toString())
                .param("start", escape(words.getFirst()) + "%")
                .param("limit", limit);
        for (int i = 0; i < words.size(); i++) {
            query = query.param("w" + i, "%" + escape(words.get(i)) + "%");
        }
        if (!stores.isEmpty()) {
            query = query.param("stores", stores);
        }
        return query.query(Catalog.Product.class).list();
    }

    /** Names close to the search, for typos ("במבה אסם" finds "במבה אוסם"): PostgreSQL's pg_trgm. */
    public List<Catalog.Product> similar(String search, List<Long> stores, int limit) {
        String sql = PRODUCT_COLUMNS + onlyIn(stores) + """
                 where :search <% p.name
                 group by p.id
                 order by word_similarity(:search, p.name) desc, count(*) desc, p.id
                 limit :limit
                """;
        JdbcClient.StatementSpec query = db.sql(sql).param("search", search).param("limit", limit);
        if (!stores.isEmpty()) {
            query = query.param("stores", stores);
        }
        return query.query(Catalog.Product.class).list();
    }

    /** A product by its barcode (what a phone's scanner reads). */
    public List<Catalog.Product> withCode(String code, List<Long> stores) {
        JdbcClient.StatementSpec query = db.sql(PRODUCT_COLUMNS + onlyIn(stores) + " where p.code = :code group by p.id")
                .param("code", code);
        if (!stores.isEmpty()) {
            query = query.param("stores", stores);
        }
        return query.query(Catalog.Product.class).list();
    }

    public boolean productExists(long id) {
        return db.sql("select exists (select 1 from products where id = :id)").param("id", id)
                .query(Boolean.class).single();
    }

    /** A product's price in each branch that sells it, cheapest first. */
    public List<Catalog.StorePrice> prices(long productId, List<Long> stores) {
        String sql = """
                select s.id as store_id, s.chain_id, c.name as chain_name, s.name as store_name, s.city, pr.price
                from prices pr
                join stores s on s.id = pr.store_id
                join chains c on c.id = s.chain_id
                where pr.product_id = :id
                """ + (stores.isEmpty() ? "" : " and s.id in (:stores)") + """
                 order by pr.price, c.name, s.name
                """;
        JdbcClient.StatementSpec query = db.sql(sql).param("id", productId);
        if (!stores.isEmpty()) {
            query = query.param("stores", stores);
        }
        return query.query(Catalog.StorePrice.class).list();
    }

    private static String onlyIn(List<Long> stores) {
        return stores.isEmpty() ? "" : " and pr.store_id in (:stores)\n";
    }

    /** % and _ are wildcards in ILIKE; a search for "50%" means the characters themselves. */
    static String escape(String word) {
        return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
