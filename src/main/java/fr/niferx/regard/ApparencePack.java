package fr.niferx.regard;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

/**
 * The figure no longer needs a resource pack. This only drops the pack a previous
 * version asked the client to download, which otherwise sticks on the red screen.
 */
final class ApparencePack {

    static final UUID PACK_ID = UUID.fromString("6b1d8f3a-4c2e-4a91-9d77-0b6e5a1c4f20");

    private final JavaPlugin plugin;

    ApparencePack(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getScheduler().runTask(plugin, this::withdrawOnline);
    }

    void reload() {
        withdrawOnline();
    }

    void stop() {
    }

    void withdraw(Player player) {
        player.removeResourcePack(PACK_ID);
    }

    int withdrawOnline() {
        int count = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            withdraw(player);
            count++;
        }
        return count;
    }
}
