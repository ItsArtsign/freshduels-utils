package net.freshsmp.duels;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Player settings, saved to config/freshsmpduels.json. */
public final class Config {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(DuelsClient.MOD_ID + ".json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean protection = true;
    public boolean glow = true;
    public boolean notifyPing = true;
    public boolean notifyJoin = true;
    public boolean notifyLeave = true;

    public static Config load() {
        try {
            if (Files.exists(FILE)) {
                Config config = GSON.fromJson(Files.readString(FILE), Config.class);
                if (config != null) return config;
            }
        } catch (Exception e) {
            DuelsClient.LOGGER.warn("Couldn't read {}, using defaults", FILE, e);
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (Exception e) {
            DuelsClient.LOGGER.warn("Couldn't save {}", FILE, e);
        }
    }
}
