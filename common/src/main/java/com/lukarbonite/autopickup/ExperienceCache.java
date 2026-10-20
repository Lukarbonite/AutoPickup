package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.XpCache;
import com.lukarbonite.autopickup.platform.VersionHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Caches block XP per player and applies it a short delay later on a server tick (see
 * {@link XpCache}), so that any related durability damage is always processed before the Mending
 * enchantment is triggered.
 */
public final class ExperienceCache {

    private ExperienceCache() {}

    // The player behind each pending batch, so the XP can still be dropped where they were if they
    // leave before it is released. Server thread only; an entry goes away when its batch is released.
    private static final Map<UUID, Player> pendingOwners = new HashMap<>();

    /**
     * Caches XP whose orb the caller has cancelled. The caller must have checked the player's master
     * and XP toggles already: the XP is given on release without checking again.
     */
    public static void add(Player player, int experience) {
        pendingOwners.put(player.getUUID(), player);
        XpCache.add(player.getUUID(), experience);
    }

    /** A global tick handler called by ServerTickMixin to process finalized sessions. */
    public static void onServerTick(MinecraftServer server) {
        XpCache.tick((uuid, experience) -> {
            Player owner = pendingOwners.remove(uuid);
            Player player = server.getPlayerList().getPlayer(uuid);
            if (player != null) {
                // Apply all the collected experience at once for mending. Not re-checking the toggles:
                // one flipped during the delay must not lose XP whose orb is already gone.
                AutoPickupApi.giveExperience(player, experience);
            } else if (owner != null) {
                // They left during the delay: drop the XP where they were rather than lose it.
                Level level = VersionHelper.INSTANCE.getLevel(owner);
                level.addFreshEntity(new ExperienceOrb(level, owner.getX(), owner.getY(), owner.getZ(), experience));
            }
        });
    }
}
