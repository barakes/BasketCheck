package io.github.barakes.basketcheck.ingest;

/**
 * The chains we read. id matches the chains table.
 * portalUser is the chain's user name on the shared "Cerberus" portal (url.publishedprices.co.il);
 * null means the chain publishes on its own site. Most portal users have an empty password;
 * a few chains set one, and publish it with the user name for everyone (it's not a secret).
 */
public enum Chain {
    SHUFERSAL("shufersal", null, ""),
    RAMI_LEVY("ramilevy", "RamiLevi", ""),
    OSHER_AD("osherad", "osherad", ""),
    YOCHANANOF("yochananof", "yohananof", ""),
    SALACH_DABACH("salachdabach", "SalachD", "12345");

    private final String id;
    private final String portalUser;
    private final String portalPassword;

    Chain(String id, String portalUser, String portalPassword) {
        this.id = id;
        this.portalUser = portalUser;
        this.portalPassword = portalPassword;
    }

    public String id() {
        return id;
    }

    public String portalUser() {
        return portalUser;
    }

    public String portalPassword() {
        return portalPassword;
    }
}
