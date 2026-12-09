package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import org.springframework.stereotype.Component;

/** The real sites: Shufersal's own, and the shared portal for the rest. */
@Component
public class ChainSites implements ChainSource {

    private final ChainSource shufersal = new ShufersalSource();
    private final ChainSource portal = new CerberusSource();

    @Override
    public Session open(Chain chain) throws IOException {
        return chain.portalUser() == null ? shufersal.open(chain) : portal.open(chain);
    }
}
