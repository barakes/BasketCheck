package io.github.barakes.basketcheck.ingest;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Saves what the import read. Plain SQL: thousands of rows at a time, with ON CONFLICT. */
@Repository
public class IngestRepository {

    private static final String SAVE_PRODUCT = """
            insert into products (code, is_barcode, name, manufacturer, quantity, unit, is_weighted)
            values (?, ?, ?, ?, ?, ?, ?)
            on conflict (code) do update set
                -- some chains cut names at 20 letters, so the longest name wins
                name         = case when length(excluded.name) > length(products.name)
                                    then excluded.name else products.name end,
                manufacturer = coalesce(products.manufacturer, excluded.manufacturer),
                quantity     = coalesce(products.quantity, excluded.quantity),
                unit         = coalesce(products.unit, excluded.unit)
            """;
    private static final int[] PRODUCT_TYPES =
            {Types.VARCHAR, Types.BOOLEAN, Types.VARCHAR, Types.VARCHAR, Types.NUMERIC, Types.VARCHAR, Types.BOOLEAN};

    // The trigger on prices writes price_changes when the price is new or different.
    private static final String SAVE_PRICE = """
            insert into prices (store_id, product_id, price, seen_at)
            values (?, ?, ?, now())
            on conflict (store_id, product_id) do update set
                price   = excluded.price,
                seen_at = excluded.seen_at
            """;
    private static final int[] PRICE_TYPES = {Types.BIGINT, Types.BIGINT, Types.NUMERIC};

    private final JdbcClient db;
    private final JdbcTemplate jdbc;

    public IngestRepository(JdbcClient db, JdbcTemplate jdbc) {
        this.db = db;
        this.jdbc = jdbc;
    }

    /** Adds or updates a branch; returns its id. */
    public long saveStore(Chain chain, StoreRow store, String city) {
        return db.sql("""
                        insert into stores (chain_id, store_code, name, address, city)
                        values (:chain, :code, :name, :address, :city)
                        on conflict (chain_id, store_code) do update set
                            name = excluded.name, address = excluded.address, city = excluded.city
                        returning id
                        """)
                .param("chain", chain.id())
                .param("code", store.code())
                .param("name", store.name() == null ? "סניף " + store.code() : store.name())
                .param("address", store.address())
                .param("city", city)
                .query(Long.class)
                .single();
    }

    /** The database's clock, so "older than the start of this import" never depends on our computer's clock. */
    public OffsetDateTime now() {
        return db.sql("select now()").query(OffsetDateTime.class).single();
    }

    /** Saves one batch of products and their prices in one branch. */
    @Transactional
    public void savePrices(long storeId, List<PriceRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        // The same product can appear twice in one file; the last one wins.
        Map<String, PriceRow> byCode = new HashMap<>();
        for (PriceRow r : rows) {
            byCode.put(r.code(), r);
        }

        jdbc.batchUpdate(SAVE_PRODUCT, byCode.values().stream()
                .map(r -> new Object[]{r.code(), r.barcode(), r.name(), r.manufacturer(), r.quantity(), r.unit(), r.weighted()})
                .toList(), PRODUCT_TYPES);

        Map<String, Long> ids = new HashMap<>();
        String[] codes = byCode.keySet().toArray(String[]::new);
        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement("select id, code from products where code = any(?)");
            ps.setArray(1, con.createArrayOf("text", codes));
            return ps;
        }, (RowCallbackHandler) rs -> ids.put(rs.getString("code"), rs.getLong("id")));

        jdbc.batchUpdate(SAVE_PRICE, byCode.values().stream()
                .map(r -> new Object[]{storeId, ids.get(r.code()), r.price()})
                .toList(), PRICE_TYPES);
    }

    /** Products the branch no longer sells: not in this import, which started at since. */
    public int dropUnseen(long storeId, OffsetDateTime since) {
        return db.sql("delete from prices where store_id = :store and seen_at < :since")
                .param("store", storeId)
                .param("since", since)
                .update();
    }
}
