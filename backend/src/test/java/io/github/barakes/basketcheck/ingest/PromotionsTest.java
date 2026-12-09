package io.github.barakes.basketcheck.ingest;

import static io.github.barakes.basketcheck.ingest.Fixtures.groupedPromotion;
import static io.github.barakes.basketcheck.ingest.Fixtures.promotions;
import static io.github.barakes.basketcheck.ingest.Fixtures.ramiLevyPromotion;
import static io.github.barakes.basketcheck.ingest.Fixtures.reader;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Reading promotions in both formats, with no database and no network. */
class PromotionsTest {

    static final Instant NOW = ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, PromotionRow.ISRAEL).toInstant();
    static final String NEXT_YEAR = "2027-12-31T23:59:00.000";

    private static List<PromotionRow> read(String xml, Chain chain) throws IOException {
        List<PromotionRow> rows = new ArrayList<>();
        PromotionRow.readAll(reader(xml), chain, NOW, rows::add);
        return rows;
    }

    @Test
    void ramiLevyFormat() throws IOException {
        List<PromotionRow> rows = read(promotions(
                ramiLevyPromotion("910371462", "נודלס רמי לוי 4 יח' ב-10 ש\"ח", "4", "10",
                        "7290119670772", "7290119670789")), Chain.RAMI_LEVY);

        assertEquals(1, rows.size());
        PromotionRow p = rows.get(0);
        assertEquals("910371462", p.chainPromotionId());
        assertEquals("נודלס רמי לוי 4 יח' ב-10 ש\"ח", p.description());
        assertEquals(new BigDecimal("4"), p.minQty());
        assertEquals(new BigDecimal("10.00"), p.bundlePrice());
        assertEquals(List.of("7290119670772", "7290119670789"), p.codes());
    }

    @Test
    void groupedFormat() throws IOException {
        List<PromotionRow> rows = read(promotions(
                groupedPromotion("0001100061", "שימורי ירקות יבנה 3 ב 18", "0", "0", "3", "18.00", "0", NEXT_YEAR,
                        "7290012313851", "7290012313868")), Chain.OSHER_AD);

        assertEquals(1, rows.size());
        assertEquals(new BigDecimal("3"), rows.get(0).minQty());
        assertEquals(new BigDecimal("18.00"), rows.get(0).bundlePrice());
        assertEquals(List.of("7290012313851", "7290012313868"), rows.get(0).codes());
    }

    @Test
    void forEveryoneEvenWhenTheClubIsWrittenInWords() throws IOException {
        assertEquals(1, read(promotions(groupedPromotion("1", "x", "0 - כלל הלקוחות", "0", "2", "12", "0", NEXT_YEAR,
                "7290006805881")), Chain.YOCHANANOF).size());
    }

    @Test
    void onlyWhatAnyShopperGets() throws IOException {
        List<PromotionRow> rows = read(promotions(
                groupedPromotion("1", "חברי מועדון", "3 - מועדון", "0", "2", "12", "0", NEXT_YEAR, "7290006805881"),
                groupedPromotion("2", "קופון מתנה", "0", "1", "1", "1", "0", NEXT_YEAR, "7296073173045"),
                groupedPromotion("3", "שישליק 2 קג", "0", "0", "2", "65", "1", NEXT_YEAR, "400433"),
                groupedPromotion("4", "נגמר", "0", "0", "2", "12", "0", "2026-12-01T23:59:00.000", "7290006805881"),
                groupedPromotion("5", "בלי מחיר", "0", "0", "2", "0.00", "0", NEXT_YEAR, "7290006805881"),
                groupedPromotion("6", "כן", "0", "0", "2", "12", "0", NEXT_YEAR, "7290006805881")), Chain.SHUFERSAL);

        assertEquals(List.of("6"), rows.stream().map(PromotionRow::chainPromotionId).toList());
    }

    @Test
    void giftsAreNotPartOfTheDeal() throws IOException {
        String withGift = ramiLevyPromotion("1", "x", "2", "10", "7290000000017")
                .replace("</PromotionItems>",
                        "<Item><ItemCode>7290000000024</ItemCode><IsGiftItem>1</IsGiftItem><ItemType>1</ItemType></Item></PromotionItems>");
        assertEquals(List.of("7290000000017"), read(promotions(withGift), Chain.RAMI_LEVY).get(0).codes());
    }

    @Test
    void theChainsOwnCodesBecomeOurs() throws IOException {
        PromotionRow p = read(promotions(groupedPromotion("1", "x", "0", "0", "2", "10", "0", NEXT_YEAR, "1234")),
                Chain.SALACH_DABACH).get(0);
        assertEquals(List.of("salachdabach:1234"), p.codes());
    }

    @Test
    void datesInEitherForm() {
        Instant oneField = PromotionRow.when(Map.of("end", "2026-12-31T23:59:00.000"), "end", "d", "h", LocalTime.MIDNIGHT);
        Instant twoFields = PromotionRow.when(Map.of("d", "2026-12-31", "h", "23:59:00"), "end", "d", "h", LocalTime.MIDNIGHT);
        assertEquals(oneField, twoFields);
        assertEquals(ZonedDateTime.of(2026, 12, 31, 23, 59, 0, 0, PromotionRow.ISRAEL).toInstant(), oneField);
        assertNull(PromotionRow.when(Map.of(), "end", "d", "h", LocalTime.MIDNIGHT));
    }

    @Test
    void promotionFileNames() {
        Map<Integer, String> newest = FileNames.newestPromosPerBranch(List.of(
                "PromoFull7290058140886-039-202612090010.gz",
                "PromoFull7290058140886-039-202612080010.gz",
                "PriceFull7290058140886-039-202612100010.gz"));
        assertEquals(Map.of(39, "PromoFull7290058140886-039-202612090010.gz"), newest);
    }
}
