package pl.firestar.swiatecznaskrzynka;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /swiatecznaskrzynka (aliasy: /skrzynkaswiateczna, /sskrzynka). */
public final class SkrzynkaCommand implements TabExecutor {

    private static final String ADMIN = "swiatecznaskrzynka.admin";

    private final SwiatecznaSkrzynka plugin;

    public SkrzynkaCommand(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender, label);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "pomoc", "help" -> help(sender, label);
            case "podglad" -> podglad(sender);
            case "otworz" -> otworz(sender, args);
            case "klucz" -> klucz(sender, label, args);
            case "dajpodglad" -> dajPodglad(sender, args);
            case "ustaw" -> ustaw(sender);
            case "usun" -> usun(sender);
            case "edytuj" -> edytuj(sender);
            case "dodaj" -> dodaj(sender, args);
            case "lista" -> lista(sender, label);
            case "waga" -> waga(sender, label, args);
            case "usunitem" -> usunItem(sender, label, args);
            case "wyczysc" -> wyczysc(sender, label, args);
            case "skala" -> skala(sender, label, args);
            case "pack" -> pack(sender, label, args);
            case "reload" -> reload(sender);
            default -> plugin.send(sender, "unknown", "{label}", label);
        }
        return true;
    }

    // ---------------------------------------------------------------- pomoc

    private void help(CommandSender sender, String label) {
        sender.sendMessage(plugin.component("&b&m      &r &b&lŚwiąteczna Skrzynka &b&m      "));
        line(sender, "/" + label + " podglad", "pokazuje nagrody w skrzynce");
        line(sender, "/" + label + " otworz", "otwiera skrzynkę (zabiera klucz)");
        if (sender.hasPermission(ADMIN)) {
            line(sender, "/" + label + " otworz <gracz>", "otwiera skrzynkę graczowi bez klucza");
            line(sender, "/" + label + " klucz <gracz> [ilość]", "daje klucze");
            line(sender, "/" + label + " dajpodglad [gracz]", "daje skrzynkę podglądową do postawienia");
            line(sender, "/" + label + " ustaw", "stawia skrzynkę podglądową w miejscu, na które patrzysz");
            line(sender, "/" + label + " usun", "usuwa najbliższą skrzynkę podglądową");
            line(sender, "/" + label + " edytuj", "edytor nagród (wkładasz itemy jak do skrzyni)");
            line(sender, "/" + label + " dodaj [waga]", "dodaje item z ręki");
            line(sender, "/" + label + " lista", "lista nagród z szansami");
            line(sender, "/" + label + " waga <slot> <waga>", "zmienia szansę (wagę) itemu");
            line(sender, "/" + label + " usunitem <slot>", "usuwa item ze skrzynki");
            line(sender, "/" + label + " wyczysc potwierdz", "usuwa wszystkie nagrody");
            line(sender, "/" + label + " skala <liczba>", "rozmiar skrzynki w świecie (domyślnie 1.15)");
            line(sender, "/" + label + " pack [gracz]", "wysyła paczkę z teksturami (do testu)");
            line(sender, "/" + label + " reload", "przeładowuje config i nagrody");
        }
    }

    private void line(CommandSender sender, String command, String description) {
        sender.sendMessage(plugin.component("&e" + command + " &8- &7" + description));
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) {
            return true;
        }
        plugin.send(sender, "no-permission");
        return false;
    }

    private Player playerOnly(CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        plugin.send(sender, "player-only");
        return null;
    }

    // ---------------------------------------------------------------- dla graczy

    private void podglad(CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("swiatecznaskrzynka.podglad") && !player.hasPermission(ADMIN)) {
            plugin.send(player, "no-permission");
            return;
        }
        plugin.gui().openPreview(player);
    }

    private void otworz(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            if (!admin(sender)) {
                return;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                plugin.send(sender, "player-not-found", "{player}", args[1]);
                return;
            }
            if (plugin.animation().open(target, false)) {
                plugin.send(sender, "opened-for", "{player}", target.getName());
            }
            return;
        }
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("swiatecznaskrzynka.otworz") && !player.hasPermission(ADMIN)) {
            plugin.send(player, "no-permission");
            return;
        }
        plugin.animation().open(player, true);
    }

    // ---------------------------------------------------------------- administracja

    private void klucz(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 2) {
            plugin.send(sender, "usage", "{usage}", "/" + label + " klucz <gracz> [ilość]");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.send(sender, "player-not-found", "{player}", args[1]);
            return;
        }
        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException ex) {
                plugin.send(sender, "invalid-number");
                return;
            }
        }
        if (amount < 1 || amount > 2304) {
            plugin.send(sender, "invalid-number");
            return;
        }
        give(target, plugin.chests().createKey(amount));
        plugin.send(sender, "key-given", "{amount}", amount, "{player}", target.getName());
        plugin.send(target, "key-received", "{amount}", amount);
    }

    private void dajPodglad(CommandSender sender, String[] args) {
        if (!admin(sender)) {
            return;
        }
        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                plugin.send(sender, "player-not-found", "{player}", args[1]);
                return;
            }
        } else {
            target = playerOnly(sender);
            if (target == null) {
                return;
            }
        }
        give(target, plugin.chests().createPreviewItem());
        plugin.send(target, "preview-item-given");
    }

    private void ustaw(CommandSender sender) {
        if (!admin(sender)) {
            return;
        }
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        Block target = player.getTargetBlockExact(6);
        Location base = target != null
                ? target.getRelative(BlockFace.UP).getLocation()
                : player.getLocation().getBlock().getLocation();
        plugin.chests().spawnPreview(base, plugin.chests().snapYaw(player));
        plugin.send(player, "preview-placed");
    }

    private void usun(CommandSender sender) {
        if (!admin(sender)) {
            return;
        }
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        if (plugin.chests().removeNearest(player, 6.0)) {
            plugin.send(player, "preview-removed");
        } else {
            plugin.send(player, "preview-none-near");
        }
    }

    private void edytuj(CommandSender sender) {
        if (!admin(sender)) {
            return;
        }
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        plugin.gui().openEditor(player);
    }

    private void dodaj(CommandSender sender, String[] args) {
        if (!admin(sender)) {
            return;
        }
        Player player = playerOnly(sender);
        if (player == null) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.send(player, "hold-item");
            return;
        }
        double weight = 1.0;
        if (args.length >= 2) {
            Double parsed = parseWeight(args[1]);
            if (parsed == null) {
                plugin.send(player, "invalid-number");
                return;
            }
            weight = parsed;
        }
        int slot = plugin.rewards().add(hand, weight);
        if (slot < 0) {
            plugin.send(player, "chest-full");
            return;
        }
        plugin.send(player, "item-added", "{slot}", slot + 1, "{weight}", SwiatecznaSkrzynka.fmt(weight));
    }

    private void lista(CommandSender sender, String label) {
        if (!admin(sender)) {
            return;
        }
        List<Reward> rewards = plugin.rewards().all();
        if (rewards.isEmpty()) {
            plugin.send(sender, "list-empty", "{label}", label);
            return;
        }
        sender.sendMessage(plugin.component(plugin.raw("list-header")));
        for (Reward reward : rewards) {
            sender.sendMessage(plugin.format(plugin.raw("list-line"),
                    "{slot}", reward.slot + 1,
                    "{item}", plugin.itemName(reward.item),
                    "{weight}", SwiatecznaSkrzynka.fmt(reward.weight),
                    "{chance}", SwiatecznaSkrzynka.fmt(plugin.rewards().chancePercent(reward))));
        }
    }

    private void waga(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 3) {
            plugin.send(sender, "usage", "{usage}", "/" + label + " waga <slot 1-54> <waga>");
            return;
        }
        Integer slot = parseSlot(args[1]);
        Double weight = parseWeight(args[2]);
        if (weight == null) {
            plugin.send(sender, "invalid-number");
            return;
        }
        if (slot == null || !plugin.rewards().setWeight(slot, weight)) {
            plugin.send(sender, "invalid-slot");
            return;
        }
        plugin.send(sender, "weight-set", "{slot}", slot + 1, "{weight}", SwiatecznaSkrzynka.fmt(weight));
    }

    private void usunItem(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 2) {
            plugin.send(sender, "usage", "{usage}", "/" + label + " usunitem <slot 1-54>");
            return;
        }
        Integer slot = parseSlot(args[1]);
        if (slot == null || !plugin.rewards().remove(slot)) {
            plugin.send(sender, "invalid-slot");
            return;
        }
        plugin.send(sender, "item-removed", "{slot}", slot + 1);
    }

    private void wyczysc(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("potwierdz")) {
            plugin.send(sender, "clear-confirm", "{label}", label);
            return;
        }
        plugin.rewards().clear();
        plugin.send(sender, "cleared");
    }

    private void skala(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 2) {
            plugin.send(sender, "usage", "{usage}", "/" + label + " skala <0.3-4>");
            return;
        }
        double value;
        try {
            value = Double.parseDouble(args[1].replace(',', '.'));
        } catch (NumberFormatException ex) {
            plugin.send(sender, "invalid-number");
            return;
        }
        if (value < 0.3 || value > 4.0) {
            plugin.send(sender, "invalid-number");
            return;
        }
        plugin.getConfig().set("chest.scale", value);
        plugin.saveConfig();
        plugin.chests().updateScale();
        plugin.send(sender, "scale-set", "{scale}", SwiatecznaSkrzynka.fmt(value));
    }

    private void pack(CommandSender sender, String label, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (!plugin.packs().hasUrl()) {
            plugin.send(sender, "pack-no-url", "{label}", label);
            return;
        }
        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                plugin.send(sender, "player-not-found", "{player}", args[1]);
                return;
            }
        } else {
            target = playerOnly(sender);
            if (target == null) {
                return;
            }
        }
        plugin.packs().send(target);
        plugin.send(sender, "pack-sent", "{player}", target.getName());
    }

    private void reload(CommandSender sender) {
        if (!admin(sender)) {
            return;
        }
        plugin.reloadAll();
        plugin.send(sender, "reloaded");
    }

    // ---------------------------------------------------------------- pomocnicze

    private void give(Player player, ItemStack item) {
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack rest : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
        }
    }

    private Integer parseSlot(String text) {
        try {
            int value = Integer.parseInt(text);
            if (value < 1 || value > RewardManager.SLOTS) {
                return null;
            }
            return value - 1;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Double parseWeight(String text) {
        try {
            double value = Double.parseDouble(text.replace(',', '.'));
            if (value <= 0 || Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }
            return value;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // ---------------------------------------------------------------- tab

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("pomoc", "podglad", "otworz"));
            if (admin) {
                subs.addAll(List.of("klucz", "dajpodglad", "ustaw", "usun", "edytuj", "dodaj", "lista",
                        "waga", "usunitem", "wyczysc", "skala", "pack", "reload"));
            }
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
            return out;
        }
        if (!admin) {
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            switch (sub) {
                case "klucz", "otworz", "dajpodglad", "pack" -> {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                            out.add(p.getName());
                        }
                    }
                }
                case "waga", "usunitem" -> {
                    for (Reward reward : plugin.rewards().all()) {
                        out.add(String.valueOf(reward.slot + 1));
                    }
                }
                case "wyczysc" -> out.add("potwierdz");
                case "dodaj" -> out.addAll(List.of("1", "5", "10", "25"));
                case "skala" -> out.addAll(List.of("1.0", "1.15", "1.5", "2.0"));
                default -> {
                }
            }
        } else if (args.length == 3 && sub.equals("klucz")) {
            out.addAll(List.of("1", "5", "10"));
        }
        return out;
    }
}
