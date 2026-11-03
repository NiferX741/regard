package fr.niferx.regard;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * One still figure per encounter. He does not walk, attack, or teleport.
 * He turns to keep a random player in his eyes, and leaves if that stare is returned or someone gets close.
 */
final class ObservateurManager {

    private static final EulerAngle COCKED_HEAD = new EulerAngle(0, 0, Math.toRadians(-18));
    private static final EulerAngle LEFT_ARM = new EulerAngle(Math.toRadians(-8), 0, Math.toRadians(-28));
    private static final EulerAngle RIGHT_ARM = new EulerAngle(Math.toRadians(-22), 0, Math.toRadians(12));
    private static final EulerAngle BODY = new EulerAngle(Math.toRadians(4), Math.toRadians(8), 0);
    private static final Color LEATHER = Color.fromRGB(24, 6, 8);

    private static final String OLD_TEAM = "regard_hide";

    private final JavaPlugin plugin;
    private final NamespacedKey markKey;
    private final Random random = new Random();
    private final List<Haunt> haunts = new ArrayList<>();
    private final Set<UUID> tracked = new HashSet<>();
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();

    private RegardConfig config;
    private boolean enabled;
    private boolean pluginTeleport;
    private BukkitTask tickTask;
    private BukkitTask spawnTask;

    ObservateurManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.markKey = new NamespacedKey(plugin, "observateur");
        this.config = RegardConfig.load(plugin);
        this.enabled = config.enabled;
    }

    void start() {
        retireOldTeam();
        restartTasks();
        plugin.getLogger().info(
                "Apparitions toutes les " + config.checkIntervalSeconds
                        + " s, nuit " + percent(config.spawnChanceNight)
                        + ", jour " + percent(config.spawnChanceDay)
                        + ", entre " + Math.round(config.distanceMin)
                        + " et " + Math.round(config.distanceMax) + " blocs."
        );
    }

    void shutdown() {
        cancelTasks();
        for (Haunt haunt : List.copyOf(haunts)) {
            removeParts(haunt);
        }
        haunts.clear();
    }

    void reload() {
        plugin.reloadConfig();
        this.config = RegardConfig.load(plugin);
        this.enabled = config.enabled;
        restartTasks();
    }

    boolean enabled() {
        return enabled;
    }

    boolean toggle() {
        enabled = !enabled;
        return enabled;
    }

    boolean isPluginTeleport() {
        return pluginTeleport;
    }

    boolean isObservateur(Entity entity) {
        if (tracked.contains(entity.getUniqueId())) {
            return true;
        }
        Byte mark = entity.getPersistentDataContainer().get(markKey, PersistentDataType.BYTE);
        return mark != null && mark == (byte) 1;
    }

    void forget(UUID entityId) {
        for (Haunt haunt : List.copyOf(haunts)) {
            if (haunt.entityId.equals(entityId) || haunt.parts.contains(entityId)) {
                removeParts(haunt);
                haunts.remove(haunt);
            }
        }
    }

    void sweepLoaded() {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (sweepOne(entity)) {
                    removed++;
                }
            }
        }
        logOrphans(removed);
    }

    void sweep(Iterable<Entity> entities) {
        int removed = 0;
        for (Entity entity : entities) {
            if (sweepOne(entity)) {
                removed++;
            }
        }
        logOrphans(removed);
    }

    int clear() {
        int count = haunts.size();
        for (Haunt haunt : List.copyOf(haunts)) {
            removeParts(haunt);
        }
        haunts.clear();
        return count;
    }

    List<Watch> watches() {
        List<Watch> watches = new ArrayList<>();
        for (Haunt haunt : haunts) {
            Entity entity = Bukkit.getEntity(haunt.entityId);
            Player target = Bukkit.getPlayer(haunt.targetId);
            boolean loaded = entity != null && entity.isValid();
            double mobX = loaded ? entity.getX() : haunt.anchorX;
            double mobY = loaded ? entity.getY() : 0.0;
            double mobZ = loaded ? entity.getZ() : haunt.anchorZ;
            String worldName = entity != null ? entity.getWorld().getName() : "?";
            int distance = -1;
            float yaw = 0.0f;
            double targetX = 0.0;
            double targetZ = 0.0;
            if (target != null && loaded) {
                distance = (int) Math.round(target.getLocation().distance(entity.getLocation()));
                yaw = target.getLocation().getYaw();
                targetX = target.getX();
                targetZ = target.getZ();
                worldName = entity.getWorld().getName();
            }
            watches.add(new Watch(
                    haunt.targetName,
                    haunt.targetId,
                    loaded,
                    worldName,
                    (int) Math.floor(mobX),
                    (int) Math.floor(mobY),
                    (int) Math.floor(mobZ),
                    distance,
                    yaw,
                    targetX,
                    targetZ,
                    mobX,
                    mobZ,
                    haunt.age / 20
            ));
        }
        return List.copyOf(watches);
    }

    /** @return null when a spot was found and he is watching, otherwise a reason in French */
    String forceSpawn(Player target) {
        if (watching(target)) {
            return "Il fixe déjà " + target.getName() + ".";
        }
        Location spot = SpawnFinder.find(target, config, random);
        if (spot == null) {
            return "Aucun endroit dégagé d'où il puisse le fixer.";
        }
        if (!spawnAt(target, spot, true)) {
            return "Il n'a pas pu prendre place.";
        }
        return null;
    }

    private void restartTasks() {
        cancelTasks();
        try {
            tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
            long interval = config.checkIntervalSeconds * 20L;
            spawnTask = Bukkit.getScheduler().runTaskTimer(plugin, this::trySpawn, interval, interval);
        } catch (UnsupportedOperationException ex) {
            plugin.getLogger().severe("Le planificateur Bukkit est indisponible. Regard ne tourne pas sur Folia.");
            cancelTasks();
        }
    }

    private void cancelTasks() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (spawnTask != null) {
            spawnTask.cancel();
            spawnTask = null;
        }
    }

    private void trySpawn() {
        if (!enabled || haunts.size() >= config.maxActive) {
            return;
        }
        long now = System.currentTimeMillis();
        cooldownUntil.values().removeIf(until -> until <= now);

        List<Player> pool = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (eligible(player) && !watching(player)) {
                pool.add(player);
            }
        }
        if (config.nightOnly) {
            pool.removeIf(player -> !RegardConfig.ominous(player.getWorld()));
        }
        if (pool.isEmpty()) {
            return;
        }

        Player target = pool.get(random.nextInt(pool.size()));
        double chance = RegardConfig.ominous(target.getWorld()) ? config.spawnChanceNight : config.spawnChanceDay;
        if (random.nextDouble() > chance) {
            return;
        }

        Location spot = SpawnFinder.find(target, config, random);
        if (spot == null) {
            pool.remove(target);
            if (pool.isEmpty()) {
                return;
            }
            target = pool.get(random.nextInt(pool.size()));
            spot = SpawnFinder.find(target, config, random);
        }
        if (spot == null) {
            return;
        }
        spawnAt(target, spot, false);
    }

    private boolean spawnAt(Player target, Location spot, boolean forced) {
        World world = spot.getWorld();
        if (world == null) {
            return false;
        }
        float yaw = (float) Gaze.yawDegrees(target.getX() - spot.getX(), target.getZ() - spot.getZ());
        ArmorStand figure;
        try {
            figure = world.spawn(spot, ArmorStand.class, stand -> dress(stand, yaw));
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Échec de l'apparition de l'observateur.", ex);
            return false;
        }
        if (!figure.isValid()) {
            return false;
        }

        int span = config.lifetimeSecondsMax - config.lifetimeSecondsMin;
        int lifetime = (config.lifetimeSecondsMin + (span > 0 ? random.nextInt(span + 1) : 0)) * 20;
        mark(figure);
        tracked.add(figure.getUniqueId());
        Haunt haunt = new Haunt(
                figure.getUniqueId(),
                target.getUniqueId(),
                target.getName(),
                figure.getX(),
                figure.getZ(),
                lifetime,
                forced,
                List.of(figure.getUniqueId())
        );
        haunts.add(haunt);

        if (config.logSpawns) {
            plugin.getLogger().info(
                    "L'observateur fixe " + target.getName()
                            + " à " + Math.round(target.getLocation().distance(figure.getLocation()))
                            + " blocs (" + world.getName()
                            + " " + figure.getLocation().getBlockX()
                            + " " + figure.getLocation().getBlockY()
                            + " " + figure.getLocation().getBlockZ() + ")."
            );
        }
        Component whisper = config.spawnActionBar;
        if (whisper != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player still = Bukkit.getPlayer(target.getUniqueId());
                if (still != null && still.isOnline() && watching(still)) {
                    still.sendActionBar(whisper);
                }
            }, 40L);
        }
        return true;
    }

    private void tick() {
        if (haunts.isEmpty()) {
            return;
        }
        for (Haunt haunt : List.copyOf(haunts)) {
            if (!haunts.contains(haunt)) {
                continue;
            }
            try {
                if (!tickOne(haunt)) {
                    haunts.remove(haunt);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Un observateur a planté.", ex);
                removeParts(haunt);
                haunts.remove(haunt);
            }
        }
    }

    private boolean tickOne(Haunt haunt) {
        Entity raw = Bukkit.getEntity(haunt.entityId);
        if (!(raw instanceof ArmorStand enderman) || !enderman.isValid()) {
            haunt.age++;
            if (haunt.age > haunt.lifetimeTicks + 100) {
                removeParts(haunt);
                remember(haunt.targetId);
                return false;
            }
            return true;
        }

        Player target = Bukkit.getPlayer(haunt.targetId);
        if (target == null || !target.isOnline() || target.isDead()) {
            return dismiss(haunt, enderman, "cible partie");
        }
        if (!target.getWorld().getUID().equals(enderman.getWorld().getUID())) {
            return dismiss(haunt, enderman, "cible partie");
        }
        if (!haunt.forced && !stillWorthWatching(target)) {
            return dismiss(haunt, enderman, "cible intouchable");
        }

        haunt.age++;
        double space = target.getLocation().distance(enderman.getLocation());
        face(enderman, target, haunt);
        hold(enderman, haunt);

        if (haunt.screamLeft > 0) {
            agitate(enderman);
            haunt.screamLeft--;
            if (haunt.screamLeft <= 0) {
                scare(haunt, enderman, target, haunt.scareReason);
                return false;
            }
            return true;
        }

        if (space < config.vanishDistance) {
            return startScream(haunt, enderman, target, false);
        }
        if (space > config.forgetDistance) {
            return dismiss(haunt, enderman, "trop loin");
        }

        boolean looking = lookingAt(target, enderman);
        if (haunt.age > haunt.lifetimeTicks) {
            if (looking) {
                return startScream(haunt, enderman, target, true);
            }
            puff(enderman);
            return dismiss(haunt, enderman, "temps écoulé");
        }

        if (looking) {
            haunt.lookTicks++;
            if (!haunt.starePlayed && haunt.lookTicks >= 4) {
                haunt.starePlayed = true;
                play(enderman, target, Sound.ENTITY_ENDERMAN_STARE, 0.75f);
            }
            if (haunt.lookTicks >= config.lookHoldTicks) {
                return startScream(haunt, enderman, target, true);
            }
        } else {
            haunt.lookTicks = 0;
        }

        if (config.heartbeat && (haunt.age == 15 || haunt.age % 50 == 15)) {
            play(enderman, target, Sound.ENTITY_WARDEN_HEARTBEAT, 0.55f);
        }
        if (haunt.age % 40 == 0) {
            enderman.getWorld().spawnParticle(Particle.SOUL, enderman.getLocation().add(0.0, 0.2, 0.0), 1, 0.1, 0.05, 0.1, 0.0);
        }
        return true;
    }

    private boolean startScream(Haunt haunt, ArmorStand enderman, Player target, boolean fromGaze) {
        enderman.setLeftArmPose(new EulerAngle(Math.toRadians(-140), 0, Math.toRadians(-24)));
        enderman.setRightArmPose(new EulerAngle(Math.toRadians(-125), 0, Math.toRadians(36)));
        play(enderman, target, Sound.ENTITY_ENDERMAN_SCREAM, 0.9f);
        agitate(enderman);
        if (fromGaze && config.seenActionBar != null) {
            target.sendActionBar(config.seenActionBar);
        }
        haunt.scareReason = fromGaze ? "il a été vu" : "trop près";
        if (config.screamTicks <= 0) {
            scare(haunt, enderman, target, haunt.scareReason);
            return false;
        }
        haunt.screamLeft = config.screamTicks;
        return true;
    }

    private void scare(Haunt haunt, ArmorStand enderman, Player target, String reason) {
        Location eye = eyesOf(enderman);
        World world = enderman.getWorld();
        world.spawnParticle(Particle.REVERSE_PORTAL, eye, 28, 0.35, 0.55, 0.35, 0.08);
        world.spawnParticle(Particle.LARGE_SMOKE, eye, 18, 0.3, 0.5, 0.3, 0.02);
        world.spawnParticle(Particle.SOUL, eye, 12, 0.3, 0.4, 0.3, 0.02);
        play(enderman, target, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f);
        target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 50, 0, false, false, false));
        removeQuiet(haunt, enderman, reason);
    }

    private boolean dismiss(Haunt haunt, ArmorStand enderman, String reason) {
        removeQuiet(haunt, enderman, reason);
        return false;
    }

    private void removeQuiet(Haunt haunt, ArmorStand enderman, String reason) {
        remember(haunt.targetId);
        removeParts(haunt);
        if (config.logSpawns) {
            plugin.getLogger().info("L'observateur lâche " + haunt.targetName + " (" + reason + ").");
        }
    }

    private void face(ArmorStand enderman, Player target, Haunt haunt) {
        float yaw = (float) Gaze.yawDegrees(target.getX() - enderman.getX(), target.getZ() - enderman.getZ());
        if (haunt.screamLeft > 0) {
            yaw += (float) Math.sin(haunt.age * 1.7) * 8.0f;
        }
        enderman.setRotation(yaw, 0.0f);
        enderman.setBodyYaw(yaw);
        double pitch = lookPitch(enderman, target);
        double roll = COCKED_HEAD.getZ();
        if (haunt.screamLeft > 0) {
            pitch += 0.55;
            roll = Math.toRadians(-34);
        }
        enderman.setHeadPose(new EulerAngle(pitch, 0, roll));
    }

    private void dress(ArmorStand stand, float yaw) {
        mark(stand);
        stand.setInvisible(true);
        stand.setArms(true);
        stand.setBasePlate(false);
        stand.setSmall(false);
        stand.setMarker(true);
        stand.setGravity(false);
        stand.setAI(false);
        stand.setSilent(true);
        stand.setInvulnerable(true);
        stand.setCollidable(false);
        stand.setPersistent(true);
        stand.setRemoveWhenFarAway(false);
        stand.setCustomNameVisible(false);
        stand.setCanPickupItems(false);
        stand.setBodyPose(BODY);
        stand.setLeftArmPose(LEFT_ARM);
        stand.setRightArmPose(RIGHT_ARM);
        stand.setHeadPose(COCKED_HEAD);
        stand.setRotation(yaw, 0.0f);
        stand.setBodyYaw(yaw);
        stand.addDisabledSlots(
                EquipmentSlot.HEAD,
                EquipmentSlot.CHEST,
                EquipmentSlot.LEGS,
                EquipmentSlot.FEET,
                EquipmentSlot.HAND,
                EquipmentSlot.OFF_HAND
        );

        EntityEquipment equipment = stand.getEquipment();
        equipment.setHelmet(ItemStack.of(Material.WITHER_SKELETON_SKULL));
        equipment.setChestplate(leather(Material.LEATHER_CHESTPLATE));
        equipment.setLeggings(leather(Material.LEATHER_LEGGINGS));
        equipment.setBoots(leather(Material.LEATHER_BOOTS));
        for (EquipmentSlot slot : List.of(
                EquipmentSlot.HEAD,
                EquipmentSlot.CHEST,
                EquipmentSlot.LEGS,
                EquipmentSlot.FEET,
                EquipmentSlot.HAND,
                EquipmentSlot.OFF_HAND
        )) {
            equipment.setDropChance(slot, 0.0f);
        }

        AttributeInstance scale = stand.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.setBaseValue(config.scale);
        }
    }

    private static ItemStack leather(Material material) {
        ItemStack item = ItemStack.of(material);
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(LEATHER));
        return item;
    }

    private static double lookPitch(ArmorStand stand, Player target) {
        Location from = stand.getEyeLocation();
        Location to = target.getEyeLocation();
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return -Math.atan2(dy, Math.max(0.001, horizontal));
    }

    private void hold(ArmorStand enderman, Haunt haunt) {
        double dx = enderman.getX() - haunt.anchorX;
        double dz = enderman.getZ() - haunt.anchorZ;
        if (dx * dx + dz * dz <= 0.04) {
            return;
        }
        for (UUID id : haunt.parts) {
            Entity entity = Bukkit.getEntity(id);
            if (entity == null) {
                continue;
            }
            Location back = entity.getLocation();
            back.setX(haunt.anchorX);
            back.setZ(haunt.anchorZ);
            back.setYaw(entity.getYaw());
            back.setPitch(0.0f);
            pluginTeleport = true;
            try {
                entity.teleport(back);
            } finally {
                pluginTeleport = false;
            }
        }
    }

    private void agitate(ArmorStand enderman) {
        Location eye = eyesOf(enderman);
        enderman.getWorld().spawnParticle(Particle.SOUL, eye, 4, 0.25, 0.35, 0.25, 0.01);
        enderman.getWorld().spawnParticle(Particle.LARGE_SMOKE, eye, 3, 0.2, 0.3, 0.2, 0.01);
    }

    private void puff(ArmorStand enderman) {
        enderman.getWorld().spawnParticle(Particle.LARGE_SMOKE, eyesOf(enderman), 8, 0.2, 0.4, 0.2, 0.01);
    }

    private void play(ArmorStand enderman, Player target, Sound sound, float pitch) {
        Location at = eyesOf(enderman);
        double distance = at.distance(target.getLocation());
        float volume = (float) Math.max(0.8, Math.min(4.0, distance / 14.0));
        enderman.getWorld().playSound(at, sound, SoundCategory.HOSTILE, volume, pitch);
    }

    private boolean lookingAt(Player player, ArmorStand enderman) {
        Location eyes = player.getEyeLocation();
        Vector look = eyes.getDirection();
        Location mobEyes = eyesOf(enderman);
        return Gaze.isLookingAt(
                look.getX(), look.getY(), look.getZ(),
                eyes.getX(), eyes.getY(), eyes.getZ(),
                mobEyes.getX(), mobEyes.getY(), mobEyes.getZ(),
                config.lookConeDegrees
        );
    }

    private Location eyesOf(ArmorStand figure) {
        return figure.getEyeLocation();
    }

    private boolean eligible(Player player) {
        if (!player.isOnline() || player.isDead() || player.isSleeping()) {
            return false;
        }
        GameMode mode = player.getGameMode();
        if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) {
            return false;
        }
        if (player.hasPermission("regard.exempt") || vanished(player)) {
            return false;
        }
        if (!config.allows(player.getWorld())) {
            return false;
        }
        Long until = cooldownUntil.get(player.getUniqueId());
        return until == null || until <= System.currentTimeMillis();
    }

    private boolean stillWorthWatching(Player player) {
        GameMode mode = player.getGameMode();
        return (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE)
                && !player.hasPermission("regard.exempt")
                && !vanished(player);
    }

    @SuppressWarnings("deprecation") // SuperVanish and Essentials still flag vanished staff through this map.
    private boolean vanished(Player player) {
        for (MetadataValue value : player.getMetadata("vanished")) {
            if (value.asBoolean()) {
                return true;
            }
        }
        return false;
    }

    private boolean watching(Player player) {
        for (Haunt haunt : haunts) {
            if (haunt.targetId.equals(player.getUniqueId())) {
                return true;
            }
        }
        return false;
    }

    private void remember(UUID playerId) {
        if (config.playerCooldownSeconds <= 0) {
            return;
        }
        cooldownUntil.put(playerId, System.currentTimeMillis() + config.playerCooldownSeconds * 1000L);
    }

    private boolean sweepOne(Entity entity) {
        if (tracked.contains(entity.getUniqueId()) || !isMarked(entity)) {
            return false;
        }
        entity.remove();
        return true;
    }

    private void mark(Entity entity) {
        entity.getPersistentDataContainer().set(markKey, PersistentDataType.BYTE, (byte) 1);
    }

    private void removeParts(Haunt haunt) {
        for (UUID id : haunt.parts) {
            tracked.remove(id);
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
    }

    private void retireOldTeam() {
        if (Bukkit.getScoreboardManager() == null) {
            return;
        }
        Team team = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(OLD_TEAM);
        if (team != null) {
            team.unregister();
        }
    }

    private boolean isMarked(Entity entity) {
        Byte mark = entity.getPersistentDataContainer().get(markKey, PersistentDataType.BYTE);
        return mark != null && mark == (byte) 1;
    }

    private void logOrphans(int removed) {
        if (removed <= 0) {
            return;
        }
        if (removed == 1) {
            plugin.getLogger().info("Un observateur orphelin a été retiré.");
        } else {
            plugin.getLogger().info(removed + " observateurs orphelins ont été retirés.");
        }
    }

    private static String percent(double chance) {
        return Math.round(chance * 100.0) + " %";
    }

    record Watch(
            String targetName,
            UUID targetId,
            boolean loaded,
            String worldName,
            int blockX,
            int blockY,
            int blockZ,
            int distance,
            float targetYaw,
            double targetX,
            double targetZ,
            double mobX,
            double mobZ,
            int seconds
    ) {
    }

    private static final class Haunt {
        final UUID entityId;
        final UUID targetId;
        final String targetName;
        final double anchorX;
        final double anchorZ;
        final int lifetimeTicks;
        final boolean forced;
        final List<UUID> parts;
        int age;
        int lookTicks;
        boolean starePlayed;
        int screamLeft;
        String scareReason = "il a été vu";

        Haunt(
                UUID entityId,
                UUID targetId,
                String targetName,
                double anchorX,
                double anchorZ,
                int lifetimeTicks,
                boolean forced,
                List<UUID> parts
        ) {
            this.entityId = entityId;
            this.targetId = targetId;
            this.targetName = targetName;
            this.anchorX = anchorX;
            this.anchorZ = anchorZ;
            this.lifetimeTicks = lifetimeTicks;
            this.forced = forced;
            this.parts = parts;
        }
    }
}
