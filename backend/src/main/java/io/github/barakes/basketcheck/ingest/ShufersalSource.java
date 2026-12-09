package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shufersal lists its files on its own site, as plain links, by category:
 * 2 is PriceFull, 4 is PromoFull, 5 is Stores. storeId narrows the list to one branch.
 */
final class ShufersalSource implements ChainSource {

    private static final String LIST = "https://prices.shufersal.co.il/FileObject/UpdateCategory?catID=%d&storeId=%d&page=1";
    private static final Pattern LINK = Pattern.compile("href=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    @Override
    public Session open(Chain chain) {
        Web web = new Web();
        return new Session() {
            @Override
            public String storesFile() throws IOException {
                return FileNames.newestStores(links(web, 5, 0))
                        .orElseThrow(() -> new IOException("no Stores file on Shufersal's list"));
            }

            @Override
            public Optional<String> priceFull(int branch) throws IOException {
                return Optional.ofNullable(FileNames.newestPerBranch(links(web, 2, branch)).get(branch));
            }

            @Override
            public Optional<String> promoFull(int branch) throws IOException {
                return Optional.ofNullable(FileNames.newestPromosPerBranch(links(web, 4, branch)).get(branch));
            }

            @Override
            public Path download(String file) throws IOException {
                return web.download(file);
            }
        };
    }

    /** The file links on one list page (.gz or .xml, sometimes with ?sv=... after the name). */
    static List<String> links(String html, String page) {
        List<String> found = new ArrayList<>();
        Matcher m = LINK.matcher(html);
        while (m.find()) {
            String href = m.group(1).replace("&amp;", "&");
            String name = FileNames.nameOf(href).toLowerCase();
            if (name.endsWith(".gz") || name.endsWith(".xml") || name.endsWith(".zip")) {
                try {
                    found.add(URI.create(page).resolve(href).toString());
                } catch (IllegalArgumentException e) {
                    // a broken link; skip it
                }
            }
        }
        return found;
    }

    private static List<String> links(Web web, int category, int branch) throws IOException {
        String page = LIST.formatted(category, branch);
        return links(web.get(page), page);
    }
}
