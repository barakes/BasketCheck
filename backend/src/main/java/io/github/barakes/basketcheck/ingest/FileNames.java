package io.github.barakes.basketcheck.ingest;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a chain file's name tells: e.g. PriceFull7290058140886-001-202412090010.gz
 * is the full price list of branch 1, from 2024-12-09 00:10; PromoFull... is the same for promotions.
 * The time is written either way: 202412090010, or 20241209-010 (Shufersal's Stores file).
 */
public final class FileNames {

    // chain-branch-time, or chain-subchain-branch-time: the branch is always the number right before the time,
    // and the time starts with the date (20YYMMDD), then the hour, with or without a dash between them.
    private static final Pattern PRICE_FULL = fullFile("pricefull");
    private static final Pattern PROMO_FULL = fullFile("promofull");
    private static final Pattern STORES = Pattern.compile("(?i)^stores.*?-(20\\d{6})-?(\\d{0,6})\\.");

    private FileNames() {
    }

    private static Pattern fullFile(String kind) {
        return Pattern.compile("(?i)" + kind + "\\d+(?:-\\d+)*?-(\\d+)-(20\\d{6})-?(\\d{0,6})");
    }

    /** The last part of a link, without its query (?sv=...). */
    public static String nameOf(String link) {
        String path = link.split("[?#]", 2)[0];
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The branch number of a PriceFull file. */
    public static Optional<Integer> branchOf(String name) {
        Matcher m = PRICE_FULL.matcher(nameOf(name));
        return m.find() ? Optional.of(Integer.parseInt(m.group(1))) : Optional.empty();
    }

    /** The newest PriceFull of every branch, by the time in its name. */
    public static Map<Integer, String> newestPerBranch(Collection<String> links) {
        return newest(links, PRICE_FULL);
    }

    /** The newest PromoFull of every branch. */
    public static Map<Integer, String> newestPromosPerBranch(Collection<String> links) {
        return newest(links, PROMO_FULL);
    }

    private static Map<Integer, String> newest(Collection<String> links, Pattern kind) {
        Map<Integer, String> newest = new HashMap<>();
        Map<Integer, String> times = new HashMap<>();
        for (String link : links) {
            Matcher m = kind.matcher(nameOf(link));
            if (!m.find()) {
                continue;
            }
            int branch = Integer.parseInt(m.group(1));
            String time = m.group(2) + m.group(3);
            if (time.compareTo(times.getOrDefault(branch, "")) > 0) {
                times.put(branch, time);
                newest.put(branch, link);
            }
        }
        return newest;
    }

    /** The newest Stores file. */
    public static Optional<String> newestStores(Collection<String> links) {
        String best = null;
        String bestTime = "";
        for (String link : links) {
            Matcher m = STORES.matcher(nameOf(link));
            if (m.find() && (m.group(1) + m.group(2)).compareTo(bestTime) > 0) {
                bestTime = m.group(1) + m.group(2);
                best = link;
            }
        }
        return Optional.ofNullable(best);
    }
}
