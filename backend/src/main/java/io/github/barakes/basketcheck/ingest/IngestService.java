package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * One import: for every chain, its branches in our area, then each branch's full price list.
 * A chain that fails doesn't stop the others; the summary says what happened to each.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);
    private static final int BATCH = 1000;

    /** What happened to one chain. error is null when it went well. */
    public record ChainResult(Chain chain, int stores, int prices, int promotions, String error) {
    }

    private record BranchResult(int prices, int promotions) {
    }

    private final ChainSource source;
    private final IngestRepository repo;

    public IngestService(ChainSource source, IngestRepository repo) {
        this.source = source;
        this.repo = repo;
    }

    public List<ChainResult> run(List<Chain> chains) {
        List<ChainResult> results = new ArrayList<>();
        for (Chain chain : chains) {
            try {
                results.add(ingest(chain));
            } catch (IOException | RuntimeException e) {
                log.error("{}: failed", chain.id(), e);
                results.add(new ChainResult(chain, 0, 0, 0, e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }
        return results;
    }

    private ChainResult ingest(Chain chain) throws IOException {
        try (ChainSource.Session site = source.open(chain)) {
            List<StoreRow> all = read(site, site.storesFile(), StoreRow::readAll);
            int stores = 0;
            int prices = 0;
            int promotions = 0;
            for (StoreRow store : all) {
                Optional<String> city = Region.cityOfBranch(store);
                if (city.isEmpty()) {
                    continue;
                }
                stores++;
                long id = repo.saveStore(chain, store, city.get());
                BranchResult branch = ingestBranch(chain, site, store, id);
                prices += branch.prices();
                promotions += branch.promotions();
            }
            if (stores == 0) {
                // Probably a new way of writing the city: show what the file had, to fix Region.
                TreeMap<String, Integer> cities = new TreeMap<>();
                all.forEach(s -> cities.merge(String.valueOf(s.city()), 1, Integer::sum));
                log.warn("{}: none of its {} branches is in our area. Cities in the file: {}", chain.id(), all.size(), cities);
                // And every branch as the file describes it, to see where the city hides.
                all.forEach(s -> log.warn("{}:   branch {} | name: {} | address: {} | city: {}",
                        chain.id(), s.code(), s.name(), s.address(), s.city()));
            }
            log.info("{}: {} branches, {} prices, {} promotions", chain.id(), stores, prices, promotions);
            return new ChainResult(chain, stores, prices, promotions, null);
        }
    }

    private BranchResult ingestBranch(Chain chain, ChainSource.Session site, StoreRow store, long storeId)
            throws IOException {
        Optional<String> file = site.priceFull(store.code());
        if (file.isEmpty()) {
            log.warn("{}: no PriceFull file for branch {} ({})", chain.id(), store.code(), store.name());
            return new BranchResult(0, 0);
        }
        OffsetDateTime started = repo.now();
        List<PriceRow> batch = new ArrayList<>(BATCH);
        int count = read(site, file.get(), reader -> PriceRow.readAll(reader, chain, row -> {
            batch.add(row);
            if (batch.size() == BATCH) {
                repo.savePrices(storeId, batch);
                batch.clear();
            }
        }));
        repo.savePrices(storeId, batch);

        // An empty or broken file must not empty the branch's shelf.
        if (count > 0) {
            int gone = repo.dropUnseen(storeId, started);
            if (gone > 0) {
                log.info("{}: branch {} stopped selling {} products", chain.id(), store.code(), gone);
            }
        }
        return new BranchResult(count, ingestPromotions(chain, site, store, storeId));
    }

    /**
     * The branch's promotions, after its prices (they're kept only for products it sells).
     * A broken promotions file keeps yesterday's promotions and doesn't stop the import.
     */
    private int ingestPromotions(Chain chain, ChainSource.Session site, StoreRow store, long storeId) {
        try {
            Optional<String> file = site.promoFull(store.code());
            if (file.isEmpty()) {
                return 0;
            }
            Instant now = Instant.now();
            List<PromotionRow> rows = new ArrayList<>();
            read(site, file.get(), reader -> PromotionRow.readAll(reader, chain, now, rows::add));
            return repo.replacePromotions(storeId, rows);
        } catch (IOException | RuntimeException e) {
            log.warn("{}: promotions of branch {} not read: {}", chain.id(), store.code(), e.toString());
            return 0;
        }
    }

    private interface FileReader<T> {
        T read(Reader reader) throws IOException;
    }

    /** Downloads a file, reads it, and always deletes the temporary copy. */
    private static <T> T read(ChainSource.Session site, String file, FileReader<T> reader) throws IOException {
        Path local = site.download(file);
        try (Reader r = ChainFiles.open(local)) {
            return reader.read(r);
        } finally {
            Files.deleteIfExists(local);
        }
    }
}
