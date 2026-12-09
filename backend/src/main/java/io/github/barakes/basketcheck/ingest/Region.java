package io.github.barakes.basketcheck.ingest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The cities we cover: Haifa and the Krayot.
 * Chains write a city as a name, spelled in many ways ("קרית ים", "קריית-ים", "ק. ים"),
 * or as its number in the Central Bureau of Statistics list (Haifa is 4000).
 */
public final class Region {

    public static final List<String> CITIES =
            List.of("חיפה", "קריית אתא", "קריית ביאליק", "קריית מוצקין", "קריית ים", "טירת כרמל", "נשר");

    private static final Map<Integer, String> BY_CODE = Map.of(
            4000, "חיפה",
            6800, "קריית אתא",
            9500, "קריית ביאליק",
            8200, "קריית מוצקין",
            9600, "קריית ים",
            2100, "טירת כרמל",
            2500, "נשר");

    private static final Map<String, String> BY_NAME = new HashMap<>();

    static {
        for (String city : CITIES) {
            BY_NAME.put(normalize(city), city);
        }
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
