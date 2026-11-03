package fr.niferx.regard;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

final class RegardListener implements Listener {

    private final JavaPlugin plugin;
    private final ObservateurManager observateur;
    private final ApparencePack apparence;

    RegardListener(JavaPlugin plugin, ObservateurManager observateur, ApparencePack apparence) {
        this.plugin = plugin;
        this.observateur = observateur;
        this.apparence = apparence;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (plugin.isEnabled() && event.getPlayer().isOnline()) {
                apparence.offer(event.getPlayer());
            }
        }, 40L);
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent event) {
        if (event.getID() == null || !ApparencePack.PACK_ID.equals(event.getID())) {
            return;
        }
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        String name = event.getPlayer().getName();
        switch (status) {
            case SUCCESSFULLY_LOADED -> plugin.getLogger().info(name + " voit l'observateur.");
            case DECLINED -> plugin.getLogger().warning(name + " a refusé le pack : l'observateur sera illisible.");
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> plugin.getLogger().warning(
                    name + " n'a pas reçu le pack (" + status + "). Vérifie le port ou appearance.public-url."
            );
            default -> {
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (observateur.isObservateur(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (observateur.isObservateur(event.getDamager())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onTarget(EntityTargetEvent event) {
        Entity target = event.getTarget();
        if (observateur.isObservateur(event.getEntity()) || (target != null && observateur.isObservateur(target))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onTeleport(EntityTeleportEvent event) {
        if (observateur.isPluginTeleport()) {
            return;
        }
        if (observateur.isObservateur(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        if (observateur.isObservateur(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPickup(EntityPickupItemEvent event) {
        if (observateur.isObservateur(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onCombust(EntityCombustEvent event) {
        if (observateur.isObservateur(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        if (!observateur.isObservateur(event.getEntity())) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        observateur.forget(event.getEntity().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onVehicle(VehicleEnterEvent event) {
        if (observateur.isObservateur(event.getEntered())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        observateur.sweep(event.getEntities());
    }
}
