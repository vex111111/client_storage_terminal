package cn.autoforged.client_storage_terminal_1797671065.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public class TerminalConfig {
    public int scanRadius = 2;
    public int verticalRadius = 1;
    public int readTimeoutTicks = 60;
    public boolean enabled = true;
    public boolean jeiCompat = true;

    private static TerminalConfig instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static TerminalConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("client_storage_terminal.json");
    }

    private static TerminalConfig load() {
        try {
            Path path = path();
            if (Files.exists(path)) {
                TerminalConfig config = GSON.fromJson(Files.readString(path), TerminalConfig.class);
                if (config != null) {
                    config.clamp();
                    return config;
                }
            }
        } catch (Exception ignored) {
        }
        TerminalConfig config = new TerminalConfig();
        config.save();
        return config;
    }

    public void save() {
        clamp();
        try {
            Path path = path();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this));
        } catch (IOException ignored) {
        }
    }

    public void reset() {
        scanRadius = 2;
        verticalRadius = 1;
        readTimeoutTicks = 60;
        enabled = true;
        jeiCompat = true;
        save();
    }

    private void clamp() {
        scanRadius = Math.max(1, Math.min(8, scanRadius));
        verticalRadius = Math.max(0, Math.min(4, verticalRadius));
        readTimeoutTicks = Math.max(5, Math.min(1200, readTimeoutTicks));
    }
}
