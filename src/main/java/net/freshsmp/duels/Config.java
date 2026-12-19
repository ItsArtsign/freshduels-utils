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
    public boolean notifyDeath = true;
    public boolean notifyExtract = true;
    public boolean notifyUpdates = true;
    /** Lets the registry post your logins and extractions to the team's Discord log. Teammates still get them in game. */
    public boolean shareActivity = true;

    // HUD positions as a fraction of the free screen space (see Hud). Set in the HUD editor.
    public float extractX = 0.5f;
    public float extractY = 0.1f;
    public float alertsX = 1f;
    public float alertsY = 0f;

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
