package io.github.barakes.basketcheck.ingest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The cities we cover: Haifa and the Krayot, and Ein HaMifratz next to them (Salach Dabach's big branch).
 * Chains write a city as a name, spelled in many ways ("קרית ים", "קריית-ים", "ק. ים"),
 * or as its number in the Central Bureau of Statistics list (Haifa is 4000).
 */
public final class Region {

    public static final List<String> CITIES =
            List.of("חיפה", "קריית אתא", "קריית ביאליק", "קריית מוצקין", "קריית ים", "טירת כרמל", "נשר", "עין המפרץ");

    private static final Map<Integer, String> BY_CODE = Map.of(
            4000, "חיפה",
            6800, "קריית אתא",
            9500, "קריית ביאליק",
            8200, "קריית מוצקין",
            9600, "קריית ים",
            2100, "טירת כרמל",
            2500, "נשר");

    private static final Map<String, String> BY_NAME = new HashMap<>();
    // A city's name as whole words inside longer text ("יוחננוף טירת כרמל"), not part of a word ("רחוב הנשר").
    private static final Map<Pattern, String> IN_TEXT = new HashMap<>();

    // Well-known places in the area that branches are named after, instead of their city.
    private static final Map<String, String> PLACES = Map.of(
            "חוצות המפרץ", "חיפה",
            "צ'ק פוסט", "חיפה",
            "צק פוסט", "חיפה");

    // Branches that sell prepared food, not groceries (Salach Dabach's restaurants and kitchens).
    private static final Pattern NOT_A_SUPERMARKET = Pattern.compile("מסעדה|קיטשן|קיטשיון");

    static {
        for (String city : CITIES) {
            BY_NAME.put(normalize(city), city);
            IN_TEXT.put(wholeWords(city.replace("קריית", "קרית")), city);
        }
        PLACES.forEach((place, city) -> IN_TEXT.put(wholeWords(place), city));
    }

    private static Pattern wholeWords(String name) {
        String words = String.join("[\\s\\-]*", name.split(" "));
        return Pattern.compile("(?<!\\p{L})" + words + "(?!\\p{L})");
    }

    /**
     * Our spelling of a branch's city, when it is one of ours.
     * Some chains leave the city empty or write 0 (Yochananof), so then it's looked for in the branch's name and address,
     * as a city ("יוחננוף טירת כרמל") or a known place in the area ("חוצות המפרץ").
     * Restaurants and kitchens that some chains list with their branches are left out.
     */
    public static Optional<String> cityOfBranch(StoreRow store) {
        if (store.name() != null && NOT_A_SUPERMARKET.matcher(store.name()).find()) {
            return Optional.empty();
        }
        Optional<String> city = cityOf(store.city());
        if (city.isPresent() || !unknown(store.city())) {
            return city;
        }
        return Optional.ofNullable(inText(store.name())).or(() -> Optional.ofNullable(inText(store.address())));
    }

    private static boolean unknown(String city) {
        return city == null || city.isBlank() || city.strip().matches("0+");
    }

    private static String inText(String text) {
        if (text == null) {
            return null;
        }
        String t = text.replace("קריית", "קרית").replaceAll("(?<!\\p{L})ק['.]\\s*", "קרית ");
        for (Map.Entry<Pattern, String> e : IN_TEXT.entrySet()) {
            if (e.getKey().matcher(t).find()) {
                return e.getValue();
            }
        }
        return null;
    }

    private Region() {
    }

    /** Our spelling of the city, when it is one of ours. */
    public static Optional<String> cityOf(String written) {
        if (written == null || written.isBlank()) {
            return Optional.empty();
        }
        String s = written.strip();
        if (s.chars().allMatch(Character::isDigit)) {
            return Optional.ofNullable(BY_CODE.get(Integer.parseInt(s)));
        }
        return Optional.ofNullable(BY_NAME.get(normalize(s)));
    }

    /** "קריית-ים", "קרית ים" and "ק. ים" all become "קריתים". */
    static String normalize(String name) {
        String s = name.strip();
        if (s.startsWith("ק.") || s.startsWith("ק'")) {
            s = "קרית" + s.substring(2);
        }
        s = s.replace("קריית", "קרית");
        return s.replaceAll("[\\s\\-'\"׳״.]", "");
    }
}
