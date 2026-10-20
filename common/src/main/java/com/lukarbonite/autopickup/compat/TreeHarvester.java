package com.lukarbonite.autopickup.compat;

/** Values copied from TreeHarvester, shared by every loader's TreeHarvester compat code. */
public final class TreeHarvester {

    private TreeHarvester() {}

    /**
     * How long a felled tree's entry in TreeHarvester's {@code Variables.saplingPositions} stays
     * valid. Copied from TreeHarvester, which drops entries older than this itself; keep it in step
     * if TreeHarvester changes it.
     */
    public static final long SAPLING_POSITION_EXPIRY_MS = 2000L;
}
