package com.lukarbonite.autopickup.core;

/**
 * The one home for every setting's default. The server config, the client's saved profile and the
 * client's view of the server before it has synced all start from these, so they cannot disagree.
 */
public final class Defaults {

    private Defaults() {}

    public static final boolean MASTER = true;
    public static final boolean BLOCKS = true;
    public static final boolean BLOCK_XP = true;
    public static final boolean MOB_LOOT = false;
    public static final boolean MOB_XP = false;
    public static final boolean SPLIT_MOB_LOOT = false;
    public static final boolean SPLIT_MOB_XP = false;

    /** Whether players may choose a setting themselves (the server's {@code allow_*} flags). */
    public static final boolean ALLOW = true;
}
