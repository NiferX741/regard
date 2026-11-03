package fr.niferx.regard;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class RegardPlugin extends JavaPlugin {

    private ObservateurManager observateur;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        observateur = new ObservateurManager(this);
        getServer().getPluginManager().registerEvents(new RegardListener(observateur), this);
        observateur.sweepLoaded();

        PluginCommand command = getCommand("regard");
        if (command == null) {
            getLogger().severe("La commande /regard est absente de plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        RegardCommand executor = new RegardCommand(observateur);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        observateur.start();
        getLogger().info("Regard " + getPluginMeta().getVersion() + " est actif.");
    }

    @Override
    public void onDisable() {
        if (observateur != null) {
            observateur.shutdown();
        }
    }
}
