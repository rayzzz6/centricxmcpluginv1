package com.centricxmc.ultimate.spawn;

import com.centricxmc.ultimate.config.ConfigManager;
import com.centricxmc.ultimate.config.ValidationReport;
import java.io.IOException;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Server spawn: loads the spawn world, remembers the spawn point, teleports players there. */
public final class SpawnManager {
    private final Logger logger;
    private volatile SpawnSettings settings;

    public SpawnManager(Logger logger) {
        this.logger = logger;
    }

    /** Validates spawn.yml. Returns null (and records errors) if unusable. */
    public static SpawnSettings parse(YamlConfiguration y, ValidationReport r) {
        String f = "spawn.yml";
        String world = y.getString("world", "");
        if (!world.matches("[A-Za-z0-9_.-]{1,64}") || world.contains("..")) {
            r.error(f, "world", "must be a plain folder name (letters, digits, _ . -)");
            return null;
        }
        double x = y.getDouble("x"), yy = y.getDouble("y"), z = y.getDouble("z");
        if (!finite(x) || !finite(yy) || !finite(z) || Math.abs(x) > 3.0e7 || Math.abs(z) > 3.0e7 || yy < -2048 || yy > 4096) {
            r.error(f, "x/y/z", "invalid coordinates");
            return null;
        }
        return new SpawnSettings(world, x, yy, z, (float) y.getDouble("yaw", 0), (float) y.getDouble("pitch", 0),
                y.getBoolean("teleport.first-join", true), y.getBoolean("teleport.every-join", false),
                y.getBoolean("teleport.on-respawn", true), y.getBoolean("protection.enabled", true),
                y.getBoolean("world-settings.peaceful", true));
    }

    private static boolean finite(double d) {
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }

    public SpawnSettings settings() {
        return settings;
    }

    /** Applies new settings and makes sure the world is loaded (main thread). */
    public void apply(SpawnSettings s) {
        this.settings = s;
        if (s == null) {
            return;
        }
        World w = world();
        if (w == null) {
            logger.warning("Spawn world '" + s.world() + "' could not be loaded. Check that the folder exists in the server root.");
            return;
        }
        w.setSpawnLocation((int) Math.floor(s.x()), (int) Math.floor(s.y()), (int) Math.floor(s.z()));
        if (s.peaceful()) {
            w.setDifficulty(Difficulty.PEACEFUL);
        }
    }

    /** The spawn world, loading it from disk if necessary. Null if it does not exist. */
    public World world() {
        SpawnSettings s = settings;
        if (s == null) {
            return null;
        }
        World w = Bukkit.getWorld(s.world());
        if (w != null) {
            return w;
        }
        if (!new java.io.File(Bukkit.getWorldContainer(), s.world()).isDirectory()) {
            return null;
        }
        logger.info("Loading spawn world '" + s.world() + "' ...");
        return new WorldCreator(s.world()).createWorld();
    }

    public Location location() {
        SpawnSettings s = settings;
        World w = world();
        if (s == null || w == null) {
            return null;
        }
        return new Location(w, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
    }

    public boolean isSpawnWorld(World w) {
        SpawnSettings s = settings;
        return s != null && w != null && w.getName().equals(s.world());
    }

    /** @return false if no spawn is available. */
    public boolean teleport(Player p) {
        Location l = location();
        if (l == null) {
            return false;
        }
        p.teleportAsync(l);
        return true;
    }

    /** Saves the given location as the spawn (writes spawn.yml). */
    public void set(ConfigManager configs, Location l) throws IOException {
        YamlConfiguration y = configs.get("spawn.yml");
        y.set("world", l.getWorld().getName());
        y.set("x", Math.round(l.getX() * 100) / 100.0);
        y.set("y", Math.round(l.getY() * 100) / 100.0);
        y.set("z", Math.round(l.getZ() * 100) / 100.0);
        y.set("yaw", Math.round(l.getYaw() * 10) / 10.0);
        y.set("pitch", Math.round(l.getPitch() * 10) / 10.0);
        configs.save("spawn.yml");
        ValidationReport r = new ValidationReport();
        apply(parse(y, r));
    }
}
