package io.github.barakes.basketcheck.ingest;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/** Where a chain's files come from. The tests use a fake one with files on disk. */
public interface ChainSource {

    Session open(Chain chain) throws IOException;

    /** One visit to a chain's site (signed in, when it needs that). */
    interface Session extends Closeable {

        /** The newest Stores file. */
        String storesFile() throws IOException;

        /** The newest PriceFull file of a branch, if the chain published one. */
        Optional<String> priceFull(int branch) throws IOException;

        /** The newest PromoFull file of a branch, if the chain published one. */
        default Optional<String> promoFull(int branch) throws IOException {
            return Optional.empty();
        }

        /** Downloads a file to a temporary file, which the caller deletes. */
        Path download(String file) throws IOException;

        @Override
        default void close() {
        }
    }
}
