package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The shared "Cerberus" portal (url.publishedprices.co.il) that Rami Levy, Osher Ad, Yochananof, Salach Dabach
 * and others use.
 * Signing in takes the chain's public user name, its public password (usually empty) and the page's CSRF token;
 * after that the cookie lets us list and download files.
 */
final class CerberusSource implements ChainSource {

    private static final String BASE = "https://url.publishedprices.co.il";
    private static final Pattern CSRF = Pattern.compile(
            "name=\"csrftoken\"\\s+(?:content|value)=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern FILE_NAME = Pattern.compile("\"fname\"\\s*:\\s*\"([^\"]+)\"");

    @Override
    public Session open(Chain chain) throws IOException {
        Web web = new Web();
        String token = csrf(web.get(BASE + "/login"))
                .orElseThrow(() -> new IOException("no CSRF token on the portal's sign-in page"));
        web.postForm(BASE + "/login/user",
                Map.of("username", chain.portalUser(), "password", chain.portalPassword(), "csrftoken", token));
        // The file page has a fresh token for the listing call; no token there means the sign-in failed.
        String listToken = csrf(web.get(BASE + "/file"))
                .orElseThrow(() -> new IOException("could not sign in to the portal as " + chain.portalUser()));

        return new Session() {
            private Map<Integer, String> priceFiles;
            private Map<Integer, String> promoFiles;

            @Override
            public String storesFile() throws IOException {
                return FileNames.newestStores(list(web, listToken, "Stores"))
                        .orElseThrow(() -> new IOException("no Stores file on the portal"));
            }

            @Override
            public Optional<String> priceFull(int branch) throws IOException {
                if (priceFiles == null) {
                    priceFiles = FileNames.newestPerBranch(list(web, listToken, "PriceFull")); // one listing for all branches
                }
                return Optional.ofNullable(priceFiles.get(branch));
            }

            @Override
            public Optional<String> promoFull(int branch) throws IOException {
                if (promoFiles == null) {
                    promoFiles = FileNames.newestPromosPerBranch(list(web, listToken, "PromoFull"));
                }
                return Optional.ofNullable(promoFiles.get(branch));
            }

            @Override
            public Path download(String file) throws IOException {
                return web.download(BASE + "/file/d/" + file);
            }
        };
    }

    static Optional<String> csrf(String html) {
        Matcher m = CSRF.matcher(html);
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }

    /** The names in the portal's file list (a JSON answer for a table on the page). */
    static List<String> fileNames(String json) {
        List<String> names = new ArrayList<>();
        Matcher m = FILE_NAME.matcher(json);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    private static List<String> list(Web web, String token, String search) throws IOException {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("sEcho", "1");
        form.put("iColumns", "5");
        form.put("iDisplayStart", "0");
        form.put("iDisplayLength", "100000");
        form.put("sSearch", search);
        form.put("mDataProp_0", "fname");
        form.put("cd", "/");
        form.put("csrftoken", token);
        return fileNames(web.postForm(BASE + "/file/json/dir", form));
    }
}
