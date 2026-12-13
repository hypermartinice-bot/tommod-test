package de.tommod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class CleanerHit {
    private static boolean enabled;

    private CleanerHit() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tommod-cleanerhit.txt");
    }

    static void load() {
        try {
            enabled = Boolean.parseBoolean(Files.readString(file()).trim());
        } catch (IOException ignored) {
            // bleibt aus
        }
    }

    static void toggle() {
        enabled = !enabled;
        try {
            Files.writeString(file(), Boolean.toString(enabled));
        } catch (IOException ignored) {
            // gilt dann nur bis zum Neustart
        }
    }
}
