package io.github.barakes.basketcheck.ingest;

import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The import mode: the server starts with the "ingest" profile, imports, and closes.
 * GitHub Actions runs it every night. It ends with exit code 1 when no chain at all succeeded,
 * so a broken night shows up as a failed run.
 *
 * To import only some chains: --ingest.chains=shufersal,ramilevy
 */
@Component
@Profile("ingest")
class IngestRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IngestRunner.class);

    private final IngestService ingest;
    private final ConfigurableApplicationContext context;
    private final String only;

    IngestRunner(IngestService ingest, ConfigurableApplicationContext context,
                 @Value("${ingest.chains:}") String only) {
        this.ingest = ingest;
        this.context = context;
        this.only = only;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<IngestService.ChainResult> results = ingest.run(chains());
        boolean anyGood = false;
        log.info("Import summary:");
        for (IngestService.ChainResult r : results) {
            if (r.error() == null) {
                anyGood = true;
                log.info("  {}: {} branches, {} prices, {} promotions", r.chain().id(), r.stores(), r.prices(), r.promotions());
            } else {
                log.info("  {}: failed - {}", r.chain().id(), r.error());
            }
        }
        int code = anyGood ? 0 : 1;
        System.exit(SpringApplication.exit(context, () -> code));
    }

    private List<Chain> chains() {
        if (only.isBlank()) {
            return List.of(Chain.values());
        }
        List<String> wanted = Arrays.stream(only.split(",")).map(String::strip).toList();
        List<Chain> chosen = Arrays.stream(Chain.values()).filter(c -> wanted.contains(c.id())).toList();
        if (chosen.size() != wanted.size()) {
            throw new IllegalArgumentException("unknown chain in ingest.chains: " + only);
        }
        return chosen;
    }
}
