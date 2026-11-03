package fr.niferx.regard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class RegardCommand implements CommandExecutor, TabCompleter {

    private static final List<String> VERBS = List.of("spawn", "clear", "status", "toggle", "reload", "pack");

    private final ObservateurManager observateur;
    private final ApparencePack apparence;

    RegardCommand(ObservateurManager observateur, ApparencePack apparence) {
        this.observateur = observateur;
        this.apparence = apparence;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("regard.admin")) {
            sender.sendMessage(line("Vous ne pouvez pas faire ça.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0 || args[0].isBlank()) {
            usage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "spawn" -> spawn(sender, args);
            case "clear" -> clear(sender);
            case "status" -> status(sender);
            case "toggle" -> toggle(sender);
            case "reload" -> {
                observateur.reload();
                apparence.reload();
                sender.sendMessage(line("Configuration rechargée.", NamedTextColor.GREEN));
            }
            case "pack" -> pack(sender);
            default -> usage(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("regard.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return startingWith(VERBS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("spawn")) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return startingWith(names, args[1]);
        }
        return List.of();
    }

    private void pack(CommandSender sender) {
        if (sender instanceof Player player) {
            String url = apparence.offer(player);
            if (url == null) {
                sender.sendMessage(line("Le pack n'est pas proposé. Regarde appearance dans la config.", NamedTextColor.RED));
                return;
            }
            sender.sendMessage(line("Pack proposé.", NamedTextColor.GREEN));
            return;
        }
        int sent = apparence.offerOnline();
        sender.sendMessage(line("Pack proposé à " + sent + " joueur(s).", NamedTextColor.GREEN));
    }

    private void spawn(CommandSender sender, String[] args) {
        Player target;
        if (args.length >= 2) {
            target = find(args[1]);
            if (target == null) {
                sender.sendMessage(line("Ce joueur n'est pas en ligne.", NamedTextColor.RED));
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(line("Depuis la console, nommez quelqu'un : /regard spawn <joueur>", NamedTextColor.RED));
            return;
        }

        String failure = observateur.forceSpawn(target);
        if (failure != null) {
            sender.sendMessage(line(failure, NamedTextColor.RED));
            return;
        }

        ObservateurManager.Watch watch = watchFor(target);
        if (watch == null) {
            sender.sendMessage(line("Il fixe " + target.getName() + ".", NamedTextColor.GREEN));
            return;
        }
        boolean secondPerson = sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId());
        String place = Gaze.relativeFrench(
                watch.targetYaw(),
                watch.targetX(),
                watch.targetZ(),
                watch.mobX(),
                watch.mobZ(),
                secondPerson,
                target.getName()
        );
        String text = "Il fixe " + target.getName() + " à " + watch.distance() + " blocs, " + place + ".";
        if (!secondPerson) {
            text += " (" + watch.worldName() + " " + watch.blockX() + " " + watch.blockY() + " " + watch.blockZ() + ")";
        }
        sender.sendMessage(line(text, NamedTextColor.GREEN));
    }

    private void clear(CommandSender sender) {
        int removed = observateur.clear();
        if (removed == 0) {
            sender.sendMessage(line("Personne n'est observé.", NamedTextColor.GRAY));
        } else if (removed == 1) {
            sender.sendMessage(line("L'observateur a été renvoyé.", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(line(removed + " observateurs ont été renvoyés.", NamedTextColor.GREEN));
        }
    }

    private void status(CommandSender sender) {
        if (!observateur.enabled()) {
            sender.sendMessage(line("Les apparitions sont en pause.", NamedTextColor.GRAY));
        }
        List<ObservateurManager.Watch> watches = observateur.watches();
        if (watches.isEmpty()) {
            sender.sendMessage(line("Personne n'est observé.", NamedTextColor.GRAY));
            return;
        }
        for (ObservateurManager.Watch watch : watches) {
            if (!watch.loaded() || watch.distance() < 0) {
                sender.sendMessage(line("L'observateur de " + watch.targetName() + " est dans un chunk gelé.", NamedTextColor.GRAY));
                continue;
            }
            sender.sendMessage(line(
                    "Il fixe " + watch.targetName()
                            + " à " + watch.distance() + " blocs ("
                            + watch.worldName() + " " + watch.blockX() + " " + watch.blockY() + " " + watch.blockZ()
                            + ") depuis " + watch.seconds() + " s.",
                    NamedTextColor.GRAY
            ));
        }
    }

    private void toggle(CommandSender sender) {
        if (observateur.toggle()) {
            sender.sendMessage(line("Les apparitions ont repris.", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(line("Les apparitions sont en pause, jusqu'au prochain /regard reload.", NamedTextColor.GRAY));
        }
    }

    private ObservateurManager.Watch watchFor(Player target) {
        for (ObservateurManager.Watch watch : observateur.watches()) {
            if (watch.targetId().equals(target.getUniqueId()) && watch.loaded()) {
                return watch;
            }
        }
        return null;
    }

    private static Player find(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) {
            return exact;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().equalsIgnoreCase(name)) {
                return player;
            }
        }
        return null;
    }

    private static void usage(CommandSender sender) {
        sender.sendMessage(line("/regard spawn [joueur] · clear · status · toggle · reload · pack", NamedTextColor.GRAY));
    }

    private static Component line(String message, NamedTextColor color) {
        return Component.text("Regard", NamedTextColor.DARK_GRAY)
                .append(Component.text(" · ", NamedTextColor.DARK_GRAY))
                .append(Component.text(message, color));
    }

    private static List<String> startingWith(List<String> options, String prefix) {
        String needle = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(needle)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
