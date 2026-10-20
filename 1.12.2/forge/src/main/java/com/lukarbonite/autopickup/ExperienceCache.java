package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.XpCache;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Caches block XP per player and applies it a moment later (see {@link XpCache}), so that any
 * related durability damage is always processed before Mending repairs it.
 */
public final class ExperienceCache {

    private ExperienceCache() {}

    // The player behind each pending batch, so the XP can still be dropped where they were if they
    // leave before it is released. Server thread only; an entry goes away when its batch is released.
    private static final Map<UUID, EntityPlayer> pendingOwners = new HashMap<>();

    /**
     * Caches XP whose orb the caller has cancelled. The caller must have checked the player's master
     * and XP toggles already: the XP is given on release without checking again.
     */
    public static void add(EntityPlayer player, int experience) {
        pendingOwners.put(player.getUniqueID(), player);
        XpCache.add(player.getUniqueID(), experience);
    }

    /** Called at the end of every server tick. */
    public static void onServerTick(MinecraftServer server) {
        XpCache.tick((uuid, experience) -> {
            EntityPlayer owner = pendingOwners.remove(uuid);
            EntityPlayer player = server.getPlayerList().getPlayerByUUID(uuid);
            if (player != null) {
                // Not re-checking the toggles: one flipped during the delay must not lose XP whose
                // orb is already gone.
                AutoPickupApi.giveExperience(player, experience);
            } else if (owner != null) {
                // They left during the delay: drop the XP where they were rather than lose it.
                owner.world.spawnEntity(new EntityXPOrb(owner.world, owner.posX, owner.posY, owner.posZ, experience));
            }
        });
    }
}
