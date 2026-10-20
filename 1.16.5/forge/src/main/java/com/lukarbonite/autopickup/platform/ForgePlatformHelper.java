package com.lukarbonite.autopickup.platform;

import com.lukarbonite.autopickup.platform.PlatformHelper;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;

/**
 * Forge implementation of {@link PlatformHelper}.
 * Registered as a service provider via
 * {@code META-INF/services/com.lukarbonite.autopickup.platform.PlatformHelper}.
 */
public final class ForgePlatformHelper implements PlatformHelper {

    @Override
    public Path getConfigDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoadedEarly(String modId) {
        // During Mixin stage, we must use the LoadingModList
        // or check the ModFile discovery directly.
        try {
            return FMLLoader.getLoadingModList() != null &&
                    FMLLoader.getLoadingModList().getModFileById(modId) != null;
        } catch (Exception e) {
            return false;
        }
    }
}
