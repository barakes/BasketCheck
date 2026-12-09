package io.github.barakes.basketcheck.ingest;

/**
 * The chains we read. id matches the chains table.
 * portalUser is the public user name on the shared "Cerberus" portal (url.publishedprices.co.il);
 * null means the chain publishes on its own site.
 */
public enum Chain {
    SHUFERSAL("shufersal", null),
    RAMI_LEVY("ramilevy", "RamiLevi"),
    OSHER_AD("osherad", "osherad"),
    YOCHANANOF("yochananof", "yohananof");

    private final String id;
    private final String portalUser;

    Chain(String id, String portalUser) {
        this.id = id;
        this.portalUser = portalUser;
    }

    public String id() {
        return id;
    }

    public String portalUser() {
        return portalUser;
    }
}
