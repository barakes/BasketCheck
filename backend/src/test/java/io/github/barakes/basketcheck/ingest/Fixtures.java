package io.github.barakes.basketcheck.ingest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Small chain files, written the way the real ones are. */
final class Fixtures {

    private Fixtures() {
    }

    /** Shufersal's Stores: capital letters, inside SAP's asx envelope. */
    static String shufersalStores(String... stores) {
        StringBuilder s = new StringBuilder("""
                <?xml version="1.0" encoding="utf-8"?>
                <asx:abap xmlns:asx="http://www.sap.com/abapxml" version="1.0"><asx:values>
                <CHAINID>7290027600007</CHAINID><STORES>
                """);
        for (String store : stores) {
            s.append(store);
        }
        return s.append("</STORES></asx:values></asx:abap>").toString();
    }

    static String shufersalStore(int id, String name, String city) {
        return "<STORE><STOREID>%d</STOREID><STORENAME>%s</STORENAME><ADDRESS>רחוב %d</ADDRESS><CITY>%s</CITY></STORE>"
                .formatted(id, name, id, city);
    }

    /** The portal's Stores: normal case, city sometimes as a number. */
    static String portalStores(String... stores) {
        StringBuilder s = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <Root><ChainId>7290058140886</ChainId><SubChains><SubChain><SubChainId>1</SubChainId><Stores>
                """);
        for (String store : stores) {
            s.append(store);
        }
        return s.append("</Stores></SubChain></SubChains></Root>").toString();
    }

    static String portalStore(int id, String name, String city) {
        return "<Store><StoreId>%03d</StoreId><StoreName>%s</StoreName><Address/><City>%s</City></Store>"
                .formatted(id, name, city);
    }

    /** A PriceFull file with the given items. */
    static String prices(int store, String... items) {
        StringBuilder s = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <Root><ChainId>7290058140886</ChainId><StoreId>%d</StoreId><Items Count="%d">
                """.formatted(store, items.length));
        for (String item : items) {
            s.append(item);
        }
        return s.append("</Items></Root>").toString();
    }

    /** One product; nameTag is ItemName in most chains and ItemNm in Rami Levy's. */
    static String item(String code, String nameTag, String name, String price) {
        return """
                <Item><PriceUpdateDate>2026-12-09 05:00</PriceUpdateDate><ItemCode>%s</ItemCode><ItemType>1</ItemType>
                <%s>%s</%s><ManufacturerName>תנובה</ManufacturerName><UnitQty>ליטר</UnitQty><Quantity>1.00</Quantity>
                <bIsWeighted>0</bIsWeighted><ItemPrice>%s</ItemPrice></Item>
                """.formatted(code, nameTag, name, nameTag, price);
    }

    /** A PromoFull file with the given promotions. */
    static String promotions(String... promotions) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Root><ChainId>1</ChainId><StoreId>7</StoreId><Promotions>"
                + String.join("", promotions) + "</Promotions></Root>";
    }

    /** Rami Levy's way: quantity and price on the promotion, then the products. Ends next year. */
    static String ramiLevyPromotion(String id, String description, String minQty, String price, String... codes) {
        StringBuilder items = new StringBuilder();
        for (String code : codes) {
            items.append("<Item><ItemCode>").append(code).append("</ItemCode><IsGiftItem>0</IsGiftItem><ItemType>1</ItemType></Item>");
        }
        int nextYear = java.time.Year.now().getValue() + 1;
        return """
                <Promotion><PromotionId>%s</PromotionId><PromotionDescription>%s</PromotionDescription>
                <PromotionStartDate>2026-01-01</PromotionStartDate><PromotionStartHour>00:00:00</PromotionStartHour>
                <PromotionEndDate>%d-12-31</PromotionEndDate><PromotionEndHour>23:59:00</PromotionEndHour>
                <RewardType>1</RewardType><MinQty>%s</MinQty><DiscountedPrice>%s</DiscountedPrice>
                <AdditionalRestrictions><AdditionalIsCoupon>0</AdditionalIsCoupon><Clubs><ClubId>0</ClubId></Clubs>
                <AdditionalIsTotal>0</AdditionalIsTotal></AdditionalRestrictions>
                <PromotionItems>%s</PromotionItems></Promotion>
                """.formatted(id, description, nextYear, minQty, price, items);
    }

    /** The others' way (Shufersal, Osher Ad...): quantity and price on each product, inside groups. */
    static String groupedPromotion(String id, String description, String club, String coupon, String minQty,
                                   String price, String weighted, String end, String... codes) {
        StringBuilder items = new StringBuilder();
        for (String code : codes) {
            items.append("""
                    <PromotionItem><ItemCode>%s</ItemCode><ItemType>1</ItemType><RewardType>1</RewardType>
                    <MinQty>%s</MinQty><MaxQty/><DiscountRate>10</DiscountRate><DiscountedPrice>%s</DiscountedPrice>
                    <bIsWeighted>%s</bIsWeighted></PromotionItem>""".formatted(code, minQty, price, weighted));
        }
        return """
                <Promotion><PromotionUpdateTime>2026-12-01T00:00:00.000</PromotionUpdateTime>
                <PromotionID>%s</PromotionID><PromotionDescription>%s</PromotionDescription>
                <PromotionStartDateTime>2026-01-01T00:00:00.000</PromotionStartDateTime>
                <PromotionEndDateTime>%s</PromotionEndDateTime><PromotionStartHour /><PromotionEndHour />
                <ClubID>%s</ClubID><AdditionalIsCoupon>%s</AdditionalIsCoupon><AdditionalRestrictions /><Remarks />
                <Groups><Group><GroupID>1</GroupID><MinPurchaseAmount></MinPurchaseAmount><PromotionItems>%s</PromotionItems>
                </Group></Groups></Promotion>
                """.formatted(id, description, end, club, coupon, items);
    }

    static Reader reader(String xml) {
        return new StringReader(xml);
    }

    static byte[] gzip(String xml) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(xml.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    static byte[] zip(String xml) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("PriceFull.xml"));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
