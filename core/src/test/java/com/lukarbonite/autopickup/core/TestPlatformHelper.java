package com.lukarbonite.autopickup.core;

import com.lukarbonite.autopickup.platform.PlatformHelper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Points the config classes at a scratch folder, so tests never touch a real config. */
public class TestPlatformHelper implements PlatformHelper {

    private final Path configDir = Paths.get(System.getProperty("java.io.tmpdir"), "autopickup-core-test");

    public TestPlatformHelper() {
        try {
            Files.createDirectories(configDir.resolve("AutoPickup"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Path getConfigDir() { return configDir; }

    @Override
    public boolean isModLoadedEarly(String modId) { return false; }
}
