package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A polite browser for the chains' sites: keeps cookies (for signing in),
 * looks like a normal browser, and waits a little between requests so we never load their servers.
 */
final class Web {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
    private static final Duration PAUSE = Duration.ofMillis(700);

    private final HttpClient client = HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    String get(String url) throws IOException {
        return text(send(request(url).GET().build(), HttpResponse.BodyHandlers.ofString()), url);
    }

    String postForm(String url, Map<String, String> form) throws IOException {
        String body = form.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest req = request(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return text(send(req, HttpResponse.BodyHandlers.ofString()), url);
    }

    Path download(String url) throws IOException {
        Path file = Files.createTempFile("basketcheck-", ".download");
        HttpResponse<Path> res = send(request(url).GET().build(),
                HttpResponse.BodyHandlers.ofFile(file, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING));
        if (res.statusCode() >= 400) {
            Files.deleteIfExists(file);
            throw new IOException("download answered " + res.statusCode() + ": " + FileNames.nameOf(url));
        }
        return file;
    }

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", USER_AGENT);
    }

    private <T> HttpResponse<T> send(HttpRequest req, HttpResponse.BodyHandler<T> body) throws IOException {
        try {
            Thread.sleep(PAUSE);
            return client.send(req, body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("stopped", e);
        }
    }

    private static String text(HttpResponse<String> res, String url) throws IOException {
        if (res.statusCode() >= 400) {
            throw new IOException(url + " answered " + res.statusCode());
        }
        return res.body();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
