package fr.niferx.regard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

final class RegardConfig {

    final boolean enabled;
    final int maxActive;
    final int checkIntervalSeconds;
    final double spawnChanceNight;
    final double spawnChanceDay;
    final boolean nightOnly;
    final double distanceMin;
    final double distanceMax;
    final double vanishDistance;
    final double forgetDistance;
    final double lookConeDegrees;
    final int lookHoldTicks;
    final int screamTicks;
    final int lifetimeSecondsMin;
    final int lifetimeSecondsMax;
    final double scale;
    final boolean heartbeat;
    final int playerCooldownSeconds;
    final Component spawnActionBar;
    final Component seenActionBar;
    final boolean logSpawns;
    final Set<String> worlds;

    private RegardConfig(
            boolean enabled,
            int maxActive,
            int checkIntervalSeconds,
            double spawnChanceNight,
            double spawnChanceDay,
            boolean nightOnly,
            double distanceMin,
            double distanceMax,
            double vanishDistance,
            double forgetDistance,
            double lookConeDegrees,
            int lookHoldTicks,
            int screamTicks,
            int lifetimeSecondsMin,
            int lifetimeSecondsMax,
            double scale,
            boolean heartbeat,
            int playerCooldownSeconds,
            Component spawnActionBar,
            Component seenActionBar,
            boolean logSpawns,
            Set<String> worlds
    ) {
        this.enabled = enabled;
        this.maxActive = maxActive;
        this.checkIntervalSeconds = checkIntervalSeconds;
        this.spawnChanceNight = spawnChanceNight;
        this.spawnChanceDay = spawnChanceDay;
        this.nightOnly = nightOnly;
        this.distanceMin = distanceMin;
        this.distanceMax = distanceMax;
        this.vanishDistance = vanishDistance;
        this.forgetDistance = forgetDistance;
        this.lookConeDegrees = lookConeDegrees;
        this.lookHoldTicks = lookHoldTicks;
        this.screamTicks = screamTicks;
        this.lifetimeSecondsMin = lifetimeSecondsMin;
        this.lifetimeSecondsMax = lifetimeSecondsMax;
        this.scale = scale;
        this.heartbeat = heartbeat;
        this.playerCooldownSeconds = playerCooldownSeconds;
        this.spawnActionBar = spawnActionBar;
        this.seenActionBar = seenActionBar;
        this.logSpawns = logSpawns;
        this.worlds = worlds;
    }

    static RegardConfig load(JavaPlugin plugin) {
        FileConfiguration config = plugin.getConfig();
        Logger logger = plugin.getLogger();

        double distanceMin = positive(config.getDouble("distance-min", 28.0), 28.0);
        double distanceMax = positive(config.getDouble("distance-max", 52.0), 52.0);
        if (distanceMin < 8.0) {
            logger.warning("distance-min trop court, ramené à 8.");
            distanceMin = 8.0;
        }
        if (distanceMax < distanceMin + 4.0) {
            distanceMax = distanceMin + 4.0;
            logger.warning("distance-max relevé à " + distanceMax + " pour rester au-dessus du minimum.");
        }

        double vanish = positive(config.getDouble("vanish-distance", 14.0), 14.0);
        if (vanish < 4.0) {
            vanish = 4.0;
        }
        if (vanish > distanceMin - 4.0) {
            vanish = Math.max(4.0, distanceMin - 8.0);
            logger.warning("vanish-distance ramené à " + vanish + " pour qu'il n'apparaisse pas déjà trop près.");
        }

        double forget = positive(config.getDouble("forget-distance", 78.0), 78.0);
        if (forget < distanceMax + 8.0) {
            forget = distanceMax + 16.0;
            logger.warning("forget-distance relevé à " + forget + ".");
        }

        int lifeMin = Math.max(5, config.getInt("lifetime-seconds-min", 18));
        int lifeMax = Math.max(lifeMin, config.getInt("lifetime-seconds-max", 45));

        Set<String> worlds = new HashSet<>();
        for (String world : config.getStringList("worlds")) {
            if (world != null && !world.isBlank()) {
                worlds.add(world.toLowerCase(Locale.ROOT));
            }
        }

        return new RegardConfig(
                config.getBoolean("enabled", true),
                Math.max(1, Math.min(20, config.getInt("max-active", 1))),
                Math.max(1, config.getInt("check-interval-seconds", 45)),
                clamp01(config.getDouble("spawn-chance-night", 0.18)),
                clamp01(config.getDouble("spawn-chance-day", 0.04)),
                config.getBoolean("night-only", false),
                distanceMin,
                distanceMax,
                vanish,
                forget,
                Math.max(1.0, config.getDouble("look-cone-degrees", 8.0)),
                Math.max(1, config.getInt("look-hold-ticks", 18)),
                Math.max(0, config.getInt("scream-ticks", 10)),
                lifeMin,
                lifeMax,
                Math.max(0.5, Math.min(4.0, config.getDouble("scale", 1.15))),
                config.getBoolean("heartbeat", true),
                Math.max(0, config.getInt("player-cooldown-seconds", 180)),
                text(plugin, config.getString("spawn-actionbar", "")),
                text(plugin, config.getString("seen-actionbar", "<dark_red>Il vous a vu.")),
                config.getBoolean("log-spawns", true),
                Set.copyOf(worlds)
        );
    }

    boolean allows(World world) {
        return worlds.isEmpty() || worlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    /** Night, a thunderstorm, or a dimension that has no day. */
    static boolean ominous(World world) {
        World.Environment environment = world.getEnvironment();
        if (environment == World.Environment.NETHER || environment == World.Environment.THE_END) {
            return true;
        }
        if (world.isThundering()) {
            return true;
        }
        long time = world.getTime() % 24000L;
        if (time < 0L) {
            time += 24000L;
        }
        return time >= 13000L && time <= 23000L;
    }

    private static Component text(JavaPlugin plugin, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return MiniMessage.miniMessage().deserialize(raw);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Texte MiniMessage illisible, repris tel quel : " + raw);
            return Component.text(raw);
        }
    }

    private static double positive(double value, double fallback) {
        if (!Double.isFinite(value) || value <= 0.0) {
            return fallback;
        }
        return value;
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
