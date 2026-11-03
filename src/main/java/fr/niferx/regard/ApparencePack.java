package fr.niferx.regard;

import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Serves the figure's resource pack on its own port and asks players to use it.
 * The client downloads it from the same host it used to join, unless public-url says otherwise.
 */
final class ApparencePack {

    static final UUID PACK_ID = UUID.fromString("6b1d8f3a-4c2e-4a91-9d77-0b6e5a1c4f20");

    private final JavaPlugin plugin;
    private byte[] zip = new byte[0];
    private String hash = "";
    private boolean enabled;
    private int port = 8167;
    private String publicUrl = "";
    private boolean required;
    private Component prompt;
    private HttpServer server;

    ApparencePack(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        try {
            zip = PackZip.build(plugin.getClass().getClassLoader());
            hash = PackZip.sha1(zip);
        } catch (IOException ex) {
            plugin.getLogger().severe("Le pack de l'observateur n'a pas pu être construit : " + ex.getMessage());
            return;
        }
        Path file = plugin.getDataFolder().toPath().resolve("regard.zip");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, zip);
        } catch (IOException ex) {
            plugin.getLogger().warning("Impossible d'écrire " + file + " : " + ex.getMessage());
        }
        readSettings();
        if (!enabled) {
            plugin.getLogger().info("Pack d'apparence désactivé. L'observateur restera illisible sans lui.");
            return;
        }
        if (!startServer()) {
            return;
        }
        if (server != null) {
            plugin.getLogger().info("Pack servi sur le port " + port + " (" + hash.substring(0, 8) + "…). Fichier : " + file);
        } else {
            plugin.getLogger().info("Pack proposé via " + publicUrl + " (" + hash.substring(0, 8) + "…).");
        }
        Bukkit.getScheduler().runTaskLater(plugin, this::offerOnline, 40L);
    }

    void reload() {
        stopServer();
        readSettings();
        if (!enabled || zip.length == 0) {
            return;
        }
        if (startServer()) {
            offerOnline();
        }
    }

    void stop() {
        stopServer();
    }

    /** @return the URL offered, or null when there is nothing to send */
    String offer(Player player) {
        if (!enabled || hash.isEmpty()) {
            return null;
        }
        String url = urlFor(player);
        if (url == null) {
            return null;
        }
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url), hash);
        Component shown = prompt == null
                ? Component.text("Accepte le pack pour le voir tel qu'il est.")
                : prompt;
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(required)
                .prompt(shown)
                .replace(true)
                .build());
        return url;
    }

    int offerOnline() {
        int sent = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (offer(player) != null) {
                sent++;
            }
        }
        return sent;
    }

    private void readSettings() {
        var config = plugin.getConfig();
        enabled = config.getBoolean("appearance.enabled", true);
        port = config.getInt("appearance.port", 8167);
        if (port < 1 || port > 65535) {
            plugin.getLogger().warning("appearance.port invalide, 8167 sera utilisé.");
            port = 8167;
        }
        String configured = config.getString("appearance.public-url", "");
        publicUrl = configured == null ? "" : configured.trim();
        if (!publicUrl.isEmpty() && !publicUrl.startsWith("http://") && !publicUrl.startsWith("https://")) {
            plugin.getLogger().warning("appearance.public-url doit commencer par http:// ou https://. Ignoré.");
            publicUrl = "";
        }
        required = config.getBoolean("appearance.required", false);
        String promptText = config.getString("appearance.prompt", "<dark_gray>Accepte le pack pour le voir tel qu'il est.");
        prompt = promptOf(promptText);
    }

    private Component promptOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(raw);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("appearance.prompt illisible, repris tel quel.");
            return Component.text(raw);
        }
    }

    private boolean startServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        } catch (IOException ex) {
            plugin.getLogger().severe("Le port " + port + " du pack est déjà pris. " +
                    "Change appearance.port, ou sers plugins/Regard/regard.zip toi-même et remplis appearance.public-url.");
            server = null;
            return publicUrl.isEmpty() ? false : true;
        }
        server.createContext("/regard.zip", exchange -> {
            try {
                String method = exchange.getRequestMethod();
                exchange.getResponseHeaders().set("Content-Type", "application/zip");
                if ("HEAD".equalsIgnoreCase(method)) {
                    exchange.sendResponseHeaders(200, -1);
                    return;
                }
                if (!"GET".equalsIgnoreCase(method)) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                exchange.sendResponseHeaders(200, zip.length);
                try (OutputStream body = exchange.getResponseBody()) {
                    body.write(zip);
                }
            } catch (IOException ignored) {
                exchange.close();
            } finally {
                exchange.close();
            }
        });
        server.setExecutor(command -> {
            Thread thread = new Thread(command, "regard-pack");
            thread.setDaemon(true);
            thread.start();
        });
        server.start();
        return true;
    }

    private void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private String urlFor(Player player) {
        if (!publicUrl.isEmpty()) {
            return publicUrl;
        }
        if (server == null) {
            return null;
        }
        InetSocketAddress virtual = player.getVirtualHost();
        if (virtual == null) {
            return null;
        }
        String host = virtual.getHostString();
        if (host == null || host.isBlank() || "0.0.0.0".equals(host)) {
            return null;
        }
        if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
            host = "[" + host + "]";
        }
        return "http://" + host + ":" + port + "/regard.zip";
    }
}
