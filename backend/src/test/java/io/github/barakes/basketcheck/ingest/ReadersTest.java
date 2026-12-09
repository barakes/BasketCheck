package io.github.barakes.basketcheck.ingest;

import static io.github.barakes.basketcheck.ingest.Fixtures.item;
import static io.github.barakes.basketcheck.ingest.Fixtures.portalStore;
import static io.github.barakes.basketcheck.ingest.Fixtures.portalStores;
import static io.github.barakes.basketcheck.ingest.Fixtures.prices;
import static io.github.barakes.basketcheck.ingest.Fixtures.reader;
import static io.github.barakes.basketcheck.ingest.Fixtures.shufersalStore;
import static io.github.barakes.basketcheck.ingest.Fixtures.shufersalStores;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Reading the chains' files, with no database and no network. */
class ReadersTest {

    // ---- the area ----

    @Test
    void citiesInEverySpelling() {
        assertEquals(Optional.of("קריית ים"), Region.cityOf("קרית ים"));
        assertEquals(Optional.of("קריית ים"), Region.cityOf("קריית-ים"));
        assertEquals(Optional.of("קריית ים"), Region.cityOf("ק. ים"));
        assertEquals(Optional.of("קריית ביאליק"), Region.cityOf(" קרית  ביאליק "));
        assertEquals(Optional.of("טירת כרמל"), Region.cityOf("טירת-כרמל"));
        assertEquals(Optional.of("חיפה"), Region.cityOf("4000"));
        assertEquals(Optional.of("נשר"), Region.cityOf("2500"));
    }

    @Test
    void citiesOutsideTheArea() {
        assertEquals(Optional.empty(), Region.cityOf("תל אביב"));
        assertEquals(Optional.empty(), Region.cityOf("קריית שמונה"));
        assertEquals(Optional.empty(), Region.cityOf("5000"));
        assertEquals(Optional.empty(), Region.cityOf(""));
        assertEquals(Optional.empty(), Region.cityOf(null));
    }

    @Test
    void cityFromTheNameWhenTheFileHasNone() {
        assertEquals(Optional.of("טירת כרמל"), Region.cityOfBranch(new StoreRow(1, "יוחננוף טירת כרמל", null, "0")));
        assertEquals(Optional.of("קריית ביאליק"), Region.cityOfBranch(new StoreRow(2, "יוחננוף ק. ביאליק", null, "0")));
        assertEquals(Optional.of("קריית מוצקין"), Region.cityOfBranch(new StoreRow(3, "סניף צור שלום", "דרך עכו 1 קרית-מוצקין", "")));
        assertEquals(Optional.of("חיפה"), Region.cityOfBranch(new StoreRow(4, "יוחננוף חיפה", null, null)));
        // Yochananof's real branch: no city anywhere, only the shopping area's name.
        assertEquals(Optional.of("חיפה"), Region.cityOfBranch(new StoreRow(13, "חוצות המפרץ", "החרושת 10 חוצות המפרץ", "0")));
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(39, "קרית שמונה", "שדרות תל חי 93", "0")));
        // Salach Dabach's real branches.
        assertEquals(Optional.of("חיפה"), Region.cityOfBranch(new StoreRow(19, "צק פוסט", null, "0")));
        assertEquals(Optional.of("עין המפרץ"), Region.cityOfBranch(new StoreRow(7, "עין המפרץ", "עין המפרץ", "0")));
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(13, "באר שבע", "הירדן 1", "0")));
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(5, "יוחננוף ראשון לציון", "רחוב הנשר 5", "0")));
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(6, "יוחננוף רמת השרון", null, "0")));
    }

    @Test
    void restaurantsAndKitchensAreNotBranches() {
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(24, "מסעדה עין המפרץ", null, "0")));
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(106, "קיטשיון עין המפרץ", null, "0")));
    }

    @Test
    void aWrittenCityIsTrustedOverTheName() {
        // A branch called "Haifa Road" in Tel Aviv stays in Tel Aviv.
        assertEquals(Optional.empty(), Region.cityOfBranch(new StoreRow(1, "דרך חיפה", null, "תל אביב")));
    }

    // ---- stores ----

    @Test
    void shufersalStoresInCapitalLetters() throws IOException {
        List<StoreRow> rows = StoreRow.readAll(reader(shufersalStores(
                shufersalStore(1, "שלי - חיפה", "חיפה"),
                shufersalStore(2, "דיל תל אביב", "תל אביב"))));
        assertEquals(2, rows.size());
        assertEquals(new StoreRow(1, "שלי - חיפה", "רחוב 1", "חיפה"), rows.get(0));
    }

    @Test
    void portalStoresWithCityNumbers() throws IOException {
        List<StoreRow> rows = StoreRow.readAll(reader(portalStores(
                portalStore(7, "רמי לוי צ'ק פוסט", "4000"),
                portalStore(39, "רמי לוי ירושלים", "3000"))));
        assertEquals(2, rows.size());
        assertEquals(7, rows.get(0).code());
        assertNull(rows.get(0).address()); // <Address/> is empty
        assertEquals(Optional.of("חיפה"), Region.cityOf(rows.get(0).city()));
    }

    // ---- prices ----

    private static List<PriceRow> read(String xml, Chain chain) throws IOException {
        List<PriceRow> rows = new ArrayList<>();
        PriceRow.readAll(reader(xml), chain, rows::add);
        return rows;
    }

    @Test
    void pricesWithEitherNameTag() throws IOException {
        List<PriceRow> rows = read(prices(1,
                item("7290004131074", "ItemName", "חלב תנובה 3%", "6.90"),
                item("7290000042442", "ItemNm", "קוטג' 5%", "5.9")), Chain.RAMI_LEVY);

        assertEquals(2, rows.size());
        PriceRow milk = rows.get(0);
        assertEquals("7290004131074", milk.code());
        assertTrue(milk.barcode());
        assertEquals("חלב תנובה 3%", milk.name());
        assertEquals("תנובה", milk.manufacturer());
        assertEquals(new BigDecimal("6.90"), milk.price());
        assertEquals(new BigDecimal("1.000"), milk.quantity());
        assertEquals("ליטר", milk.unit());
        assertFalse(milk.weighted());
        assertEquals("קוטג' 5%", rows.get(1).name());
        assertEquals(new BigDecimal("5.90"), rows.get(1).price());
    }

    @Test
    void internalCodesBelongToTheirChain() {
        PriceRow tomato = PriceRow.from(Map.of("itemcode", "1234", "itemtype", "0", "itemname", "עגבניות",
                "itemprice", "7.90", "bisweighted", "1"), Chain.SHUFERSAL).orElseThrow();
        assertEquals("shufersal:1234", tomato.code());
        assertFalse(tomato.barcode());
        assertTrue(tomato.weighted());

        // A long code that the chain marks as its own is still its own.
        PriceRow own = PriceRow.from(Map.of("itemcode", "7290000000017", "itemtype", "0", "itemname", "לחם",
                "itemprice", "8"), Chain.OSHER_AD).orElseThrow();
        assertEquals("osherad:7290000000017", own.code());
    }

    @Test
    void leadingZerosDontMakeADifferentProduct() {
        PriceRow row = PriceRow.from(Map.of("itemcode", "0007290004131074", "itemname", "חלב",
                "itemprice", "6.9"), Chain.YOCHANANOF).orElseThrow();
        assertEquals("7290004131074", row.code());
        assertTrue(row.barcode());
    }

    @Test
    void brokenItemsAreSkipped() throws IOException {
        List<PriceRow> rows = read(prices(1,
                item("7290004131074", "ItemName", "חלב", "0"),       // no price
                item("7290004131074", "ItemName", "", "6.90"),       // no name
                item("abc", "ItemName", "משהו", "6.90"),             // not a code
                item("7290004131074", "ItemName", "חלב", "6.90")), Chain.SHUFERSAL);
        assertEquals(1, rows.size());
    }

    // ---- opening files ----

    private static String readAll(Reader r) throws IOException {
        try (r) {
            StringBuilder s = new StringBuilder();
            char[] buf = new char[4096];
            for (int n; (n = r.read(buf)) > 0; ) {
                s.append(buf, 0, n);
            }
            return s.toString();
        }
    }

    @Test
    void opensGzipZipAndPlainFiles() throws IOException {
        String xml = prices(1, item("7290004131074", "ItemName", "חלב", "6.90"));
        assertEquals(xml, readAll(ChainFiles.open(new ByteArrayInputStream(Fixtures.gzip(xml)))));
        assertEquals(xml, readAll(ChainFiles.open(new ByteArrayInputStream(Fixtures.zip(xml)))));
        assertEquals(xml, readAll(ChainFiles.open(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))));
    }

    @Test
    void readsUtf16EvenWhenTheHeaderSaysUtf8() throws IOException {
        String xml = shufersalStores(shufersalStore(5, "חיפה", "חיפה"));
        byte[] body = xml.getBytes(StandardCharsets.UTF_16LE);
        byte[] withMark = new byte[body.length + 2];
        withMark[0] = (byte) 0xff;
        withMark[1] = (byte) 0xfe;
        System.arraycopy(body, 0, withMark, 2, body.length);

        List<StoreRow> rows = StoreRow.readAll(ChainFiles.open(new ByteArrayInputStream(withMark)));
        assertEquals("חיפה", rows.get(0).city());

        rows = StoreRow.readAll(ChainFiles.open(new ByteArrayInputStream(body))); // no mark at all
        assertEquals("חיפה", rows.get(0).city());
    }

    @Test
    void readsUtf8WithItsMark() throws IOException {
        byte[] body = shufersalStores(shufersalStore(5, "חיפה", "חיפה")).getBytes(StandardCharsets.UTF_8);
        byte[] withMark = new byte[body.length + 3];
        withMark[0] = (byte) 0xef;
        withMark[1] = (byte) 0xbb;
        withMark[2] = (byte) 0xbf;
        System.arraycopy(body, 0, withMark, 3, body.length);
        assertEquals(1, StoreRow.readAll(ChainFiles.open(new ByteArrayInputStream(withMark))).size());
    }

    @Test
    void refusesOutsideEntities() {
        String evil = """
                <?xml version="1.0"?>
                <!DOCTYPE r [<!ENTITY x SYSTEM "file:///etc/passwd">]>
                <Root><Stores><Store><StoreId>1</StoreId><StoreName>&x;</StoreName><City>חיפה</City></Store></Stores></Root>
                """;
        assertThrows(IOException.class, () -> StoreRow.readAll(reader(evil)));
    }

    // ---- file names ----

    @Test
    void newestPriceFileOfEachBranch() {
        Map<Integer, String> newest = FileNames.newestPerBranch(List.of(
                "PriceFull7290058140886-001-202612080010.gz",
                "PriceFull7290058140886-001-202612090010.gz",
                "PriceFull7290058140886-039-202612090010.gz",
                "Price7290058140886-001-202612091000.gz",          // a partial update, not a full list
                "https://pricesprodpublic.blob.core.windows.net/pricefull/PriceFull7290027600007-202-202612090300.gz?sv=2014&sig=a%2Fb"));
        assertEquals("PriceFull7290058140886-001-202612090010.gz", newest.get(1));
        assertEquals("PriceFull7290058140886-039-202612090010.gz", newest.get(39));
        assertTrue(newest.get(202).startsWith("https://"));
        assertEquals(3, newest.size());
    }

    @Test
    void branchIsTheNumberBeforeTheTime() {
        assertEquals(Optional.of(39), FileNames.branchOf("PriceFull7290058140886-001-039-202612090010.gz"));
        assertEquals(Optional.of(1), FileNames.branchOf("PriceFull7290058140886-001-202612090010.gz"));
    }

    @Test
    void newestStoresFile() {
        assertEquals(Optional.of("Stores7290058140886-202612090500.xml"), FileNames.newestStores(List.of(
                "Stores7290058140886-202612080500.xml",
                "Stores7290058140886-202612090500.xml",
                "PriceFull7290058140886-001-202612100010.gz")));
    }

    @Test
    void shufersalStoresFileWithADashInItsTime() {
        String link = "https://pricesprodpublic.blob.core.windows.net/stores/Stores7290027600007-000-20261209-020.gz?sv=2014-02-14&sr=b&sig=x";
        assertEquals(Optional.of(link), FileNames.newestStores(List.of(
                "https://pricesprodpublic.blob.core.windows.net/stores/Stores7290027600007-000-20261208-020.gz?sv=1",
                link)));
    }

    @Test
    void priceFileWithADashInItsTime() {
        Map<Integer, String> newest = FileNames.newestPerBranch(List.of(
                "PriceFull7290027600007-001-20261209-020.gz",
                "PriceFull7290027600007-001-20261208-230.gz"));
        assertEquals("PriceFull7290027600007-001-20261209-020.gz", newest.get(1));
    }

    // ---- the sites' pages ----

    @Test
    void shufersalLinks() {
        String page = """
                <a href="/FileObject/UpdateCategory?catID=2&amp;page=2">2</a>
                <a href="https://pricesprodpublic.blob.core.windows.net/pricefull/PriceFull7290027600007-001-202612090300.gz?sv=2014-02-14&amp;sr=b&amp;sig=x%2By">הורד</a>
                """;
        assertEquals(List.of(
                        "https://pricesprodpublic.blob.core.windows.net/pricefull/PriceFull7290027600007-001-202612090300.gz?sv=2014-02-14&sr=b&sig=x%2By"),
                ShufersalSource.links(page, "https://prices.shufersal.co.il/FileObject/UpdateCategory?catID=2"));
    }

    @Test
    void portalTokenAndFileNames() {
        assertEquals(Optional.of("abc123"),
                CerberusSource.csrf("<meta name=\"csrftoken\" content=\"abc123\"/>"));
        assertEquals(Optional.empty(), CerberusSource.csrf("<html></html>"));
        assertEquals(List.of("Stores1-202612090500.xml", "PriceFull1-001-202612090010.gz"),
                CerberusSource.fileNames("""
                        {"sEcho":1,"aaData":[{"fname":"Stores1-202612090500.xml","size":100},
                        {"fname" : "PriceFull1-001-202612090010.gz"}]}"""));
    }
}
