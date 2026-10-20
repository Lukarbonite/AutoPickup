package com.lukarbonite.autopickup.core;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A {@link PreferenceStore} in memory, counting reads and writes so tests can check the caching. */
public class InMemoryPreferenceStore implements PreferenceStore {

    public final Map<UUID, Map<Toggle, Boolean>> stored = new HashMap<>();
    public int loads = 0;
    public int saves = 0;

    @Override
    public Map<Toggle, Boolean> load(UUID player) {
        loads++;
        Map<Toggle, Boolean> prefs = stored.get(player);
        return prefs == null ? new EnumMap<Toggle, Boolean>(Toggle.class) : new EnumMap<>(prefs);
    }

    @Override
    public void save(UUID player, Map<Toggle, Boolean> preferences) {
        saves++;
        if (preferences.isEmpty()) stored.remove(player);
        else stored.put(player, new EnumMap<>(preferences));
    }
}
