package com.lukarbonite.autopickup.platform;

import java.nio.file.Path;
import java.util.ServiceLoader;

/**
 * SPI abstraction for platform-specific (Fabric / NeoForge) services.
 *
 * <p>Each platform module provides exactly one implementation and registers it via
 * {@code META-INF/services/com.lukarbonite.autopickup.platform.PlatformHelper}.
 *
 * <p>{@link #get()} resolves the implementation on first call using {@link ServiceLoader},
 * which means it is safe to call from {@code IMixinConfigPlugin.onLoad()} — before the
 * mod entry point has executed.
 */
public interface PlatformHelper {

    /** Returns the loader's config directory (e.g. {@code .minecraft/config}). */
    Path getConfigDir();

    /**
     * A safe version of isModLoaded to be used during the Mixin stage.
     */
    boolean isModLoadedEarly(String modId);

    // --- Singleton accessor (lazy-loaded via ServiceLoader) ---

    /**
     * The platform implementation. Resolved when this interface is first initialized (the first
     * {@link #get()} call), which the JVM does once and thread-safely. Same idiom as VersionHelper.
     */
    PlatformHelper INSTANCE = Discovery.load();

    /** Returns the platform implementation. */
    static PlatformHelper get() {
        return INSTANCE;
    }

    /**
     * Not API: finds the implementation for {@link #INSTANCE}. Not named Loader like VersionHelper's,
     * because implementations inherit this name and 1.12.2's would lose FML's {@code Loader}.
     */
    final class Discovery {
        private Discovery() {}

        static PlatformHelper load() {
            java.util.Iterator<PlatformHelper> it = ServiceLoader.load(PlatformHelper.class).iterator();
            if (!it.hasNext()) {
                throw new IllegalStateException(
                        "No PlatformHelper implementation found on the classpath. " +
                        "Ensure the platform JAR provides META-INF/services/" +
                        "com.lukarbonite.autopickup.platform.PlatformHelper");
            }
            return it.next();
        }
    }
}
