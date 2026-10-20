package com.lukarbonite.autopickup.core;

import java.util.Map;
import java.util.UUID;

/**
 * Where players' own preferences are kept between sessions: the ones they set by command and the
 * ones the mod's client synced. Only the settings a player actually set are stored.
 */
public interface PreferenceStore {

    /** The player's stored preferences; empty (never null) if there are none. */
    Map<Toggle, Boolean> load(UUID player);

    /** Replaces the player's stored preferences; an empty map removes them. */
    void save(UUID player, Map<Toggle, Boolean> preferences);
}
