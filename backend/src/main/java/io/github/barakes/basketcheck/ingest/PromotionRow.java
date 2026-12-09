package io.github.barakes.basketcheck.ingest;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * One promotion in one branch, from a PromoFull file: "buy minQty of these products for bundlePrice together"
 * ("3 ב-18": minQty 3, bundlePrice 18). A product's own price stays in prices; the basket decides when a promotion
 * makes it cheaper.
 *
 * Two formats exist. Shufersal, Osher Ad, Yochananof and Salach Dabach: Promotion, then Groups, Group, PromotionItems,
 * PromotionItem, each product with its own MinQty and DiscountedPrice. Rami Levy: MinQty and DiscountedPrice on the
 * Promotion itself, and a list of Item. Both are read here into the same shape.
 *
 * Only what any shopper gets is kept: no coupons, no club-only prices, nothing that needs a whole-basket total,
 * nothing sold by weight (its quantities are in kilos, a different calculation), and no gifts.
 *
 * @param codes our product codes (see {@link Codes}), without gift products
 */
public record PromotionRow(String chainPromotionId, String description, Instant startsAt, Instant endsAt,
                           BigDecimal minQty, BigDecimal bundlePrice, List<String> codes) {

    static final ZoneId ISRAEL = ZoneId.of("Asia/Jerusalem");
    private static final BigDecimal MAX_QTY = new BigDecimal("99");
    private static final XMLInputFactory FACTORY = XMLInputFactory.newFactory();

    static {
        FACTORY.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        FACTORY.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        FACTORY.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
    }

    /** What was read inside one Promotion element: its own values, and each product's. */
    private static final class Read {
        final Map<String, String> values = new HashMap<>();
        final List<Map<String, String>> items = new ArrayList<>();
        Map<String, String> item;
    }

    private static final class Frame {
        final StringBuilder text = new StringBuilder();
        boolean hasChildren;
    }

    /** Hands over every promotion worth keeping that is on at some point after now; returns how many. */
    public static int readAll(Reader file, Chain chain, Instant now, Consumer<PromotionRow> out) throws IOException {
        int count = 0;
        try (file) {
            XMLStreamReader xml = FACTORY.createXMLStreamReader(file);
            Deque<Frame> open = new ArrayDeque<>();
            Read promo = null;
            while (xml.hasNext()) {
                switch (xml.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        if (!open.isEmpty()) {
                            open.peek().hasChildren = true;
                        }
                        open.push(new Frame());
                        String name = xml.getLocalName().toLowerCase(Locale.ROOT);
                        if (name.equals("promotion")) {
                            promo = new Read();
                        } else if (promo != null && (name.equals("promotionitem") || name.equals("item"))) {
                            promo.item = new HashMap<>();
                        }
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (!open.isEmpty()) {
                            open.peek().text.append(xml.getText());
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        Frame done = open.pop();
                        String name = xml.getLocalName().toLowerCase(Locale.ROOT);
                        if (promo == null) {
                            continue;
                        }
                        if (!done.hasChildren) {
                            Map<String, String> into = promo.item != null ? promo.item : promo.values;
                            into.putIfAbsent(name, done.text.toString().strip());
                        } else if (promo.item != null && (name.equals("promotionitem") || name.equals("item"))) {
                            promo.items.add(promo.item);
                            promo.item = null;
                        } else if (name.equals("promotion")) {
                            Optional<PromotionRow> row = from(promo, chain, now);
                            if (row.isPresent()) {
                                out.accept(row.get());
                                count++;
                            }
                            promo = null;
                        }
                    }
                    default -> {
                    }
                }
            }
            xml.close();
        } catch (XMLStreamException e) {
            throw new IOException("not readable XML: " + e.getMessage(), e);
        }
        return count;
    }

    private static Optional<PromotionRow> from(Read promo, Chain chain, Instant now) {
        Map<String, String> v = promo.values;
        String id = Text.clean(v.get("promotionid"));
        String description = Text.first(v.get("promotiondescription"), v.get("remarks"));
        if (id == null || description == null || promo.items.isEmpty()) {
            return Optional.empty();
        }
        // "0 - כלל הלקוחות", or 0: everyone. Any other club is for its members only.
        String club = Text.clean(v.get("clubid"));
        if (club != null && !club.matches("0(\\D.*)?")) {
            return Optional.empty();
        }
        if ("1".equals(Text.clean(v.get("additionaliscoupon"))) || "1".equals(Text.clean(v.get("additionalistotal")))) {
            return Optional.empty();
        }
        BigDecimal minPurchase = Text.number(v.get("minpurchaseamount"));
        if (minPurchase != null && minPurchase.signum() > 0) {
            return Optional.empty();
        }

        // Quantity and price: on the promotion (Rami Levy), or on each product (the others), where they must agree.
        BigDecimal minQty = Text.number(v.get("minqty"));
        BigDecimal price = Text.number(v.get("discountedprice"));
        Set<String> codes = new LinkedHashSet<>();
        for (Map<String, String> item : promo.items) {
            if ("1".equals(Text.clean(item.get("bisweighted")))) {
                return Optional.empty();
            }
            if ("1".equals(Text.clean(item.get("isgiftitem")))) {
                continue;
            }
            BigDecimal itemQty = Text.number(item.get("minqty"));
            BigDecimal itemPrice = Text.number(item.get("discountedprice"));
            if (itemQty != null || itemPrice != null) {
                if (minQty == null && price == null && codes.isEmpty()) {
                    minQty = itemQty;
                    price = itemPrice;
                } else if (!same(minQty, itemQty) || !same(price, itemPrice)) {
                    return Optional.empty(); // products with different deals in one promotion: not one simple bundle
                }
            }
            Codes.of(item.get("itemcode"), item.get("itemtype"), chain).ifPresent(c -> codes.add(c.code()));
        }
        if (codes.isEmpty() || minQty == null || price == null || price.signum() <= 0
                || minQty.compareTo(BigDecimal.ONE) < 0 || minQty.compareTo(MAX_QTY) > 0
                || minQty.stripTrailingZeros().scale() > 0) {
            return Optional.empty(); // "1.5 units" or no price: not a deal we can count
        }

        Instant ends = when(v, "promotionenddatetime", "promotionenddate", "promotionendhour", LocalTime.of(23, 59));
        Instant starts = when(v, "promotionstartdatetime", "promotionstartdate", "promotionstarthour", LocalTime.MIDNIGHT);
        if (ends == null || !ends.isAfter(now)) {
            return Optional.empty();
        }
        return Optional.of(new PromotionRow(id, description, starts, ends,
                minQty.setScale(0, RoundingMode.UNNECESSARY), price.setScale(2, RoundingMode.HALF_UP),
                List.copyOf(codes)));
    }

    private static boolean same(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    /**
     * "2026-12-31T23:59:00.000" in one field, or "2026-12-31" and "23:59:00" in two (Rami Levy). Israel's clock.
     * Null when there's no readable date.
     */
    static Instant when(Map<String, String> v, String dateTimeField, String dateField, String hourField,
                        LocalTime fallback) {
        String dateTime = Text.clean(v.get(dateTimeField));
        String date = dateTime != null ? dateTime : Text.clean(v.get(dateField));
        if (date == null || date.length() < 10) {
            return null;
        }
        try {
            LocalDate day = LocalDate.parse(date.substring(0, 10));
            String hour = dateTime != null && dateTime.length() >= 16 ? dateTime.substring(11) : Text.clean(v.get(hourField));
            LocalTime time = fallback;
            if (hour != null && hour.matches("\\d{2}:\\d{2}.*")) {
                time = LocalTime.of(Integer.parseInt(hour.substring(0, 2)) % 24, Integer.parseInt(hour.substring(3, 5)));
            }
            return day.atTime(time).atZone(ISRAEL).toInstant();
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }
}
