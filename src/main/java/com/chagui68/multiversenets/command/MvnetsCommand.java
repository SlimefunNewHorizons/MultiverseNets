package com.chagui68.multiversenets.command;

import com.chagui68.multiversenets.MultiverseNets;
import com.chagui68.multiversenets.item.DeviceType;
import com.chagui68.multiversenets.item.Items;
import com.chagui68.multiversenets.net.Network;
import com.chagui68.multiversenets.net.NetworkStorage;
import com.chagui68.multiversenets.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Root command executor and tab completer for /mvnets administration and diagnostics.
 *
 * Ejecutor de comando principal y autocompletado para administración y diagnóstico de /mvnets.
 */
public class MvnetsCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            List.of("help", "info", "guide", "reload", "give", "devices", "doctor", "stats", "inspect", "repair",
                    "recipes", "save");

    private final MultiverseNets plugin;

    public MvnetsCommand(MultiverseNets plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender,
                             @NotNull Command command,
                             @NotNull String label,
                             String @NotNull [] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> sendHelp(sender);
            // info y devices: los subcomandos de DrakesMultiverse, que los jugadores de 26.x ya usan.
            case "info" -> sender.sendMessage(Text.msg("MultiverseNets v" + plugin.getPluginMeta().getVersion()
                    + " by Chagui68. Standalone digital logistics networks.", NamedTextColor.AQUA));
            case "devices" -> sender.sendMessage(Text.msg(String.join(", ",
                    java.util.Arrays.stream(DeviceType.values()).map(DeviceType::id).toList()), NamedTextColor.AQUA));
            case "guide" -> guide(sender, args);
            case "reload" -> reload(sender);
            case "give" -> give(sender, args);
            case "doctor" -> doctor(sender);
            case "stats" -> stats(sender);
            case "inspect" -> inspect(sender);
            case "repair" -> repair(sender);
            case "recipes" -> recipes(sender);
            case "save" -> save(sender);
            default -> sender.sendMessage(Text.msg("Unknown subcommand. Use /" + label + " help.", NamedTextColor.RED));
        }
        return true;
    }

    private boolean requireAdmin(CommandSender sender) {
        if (!sender.hasPermission("multiversenets.admin")) {
            sender.sendMessage(Text.msg("You don't have permission.", NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Component.text("=== MultiverseNets ===", NamedTextColor.AQUA));
        sender.sendMessage(Component.text("/mvnets guide [en|es]", NamedTextColor.YELLOW)
                .append(Component.text(" - Open the guide: every device, its recipe and how it works.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets give <id> [n]", NamedTextColor.YELLOW)
                .append(Component.text(" - Get a device (Tab completes the ids).", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets devices", NamedTextColor.YELLOW)
                .append(Component.text(" - List every device id.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets doctor", NamedTextColor.YELLOW)
                .append(Component.text(" - Network diagnostics.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets stats", NamedTextColor.YELLOW)
                .append(Component.text(" - Global statistics.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets inspect", NamedTextColor.YELLOW)
                .append(Component.text(" - Inspect the block you are looking at.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets repair", NamedTextColor.YELLOW)
                .append(Component.text(" - Force rescan of the network you are looking at.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets reload", NamedTextColor.YELLOW)
                .append(Component.text(" - Reload configuration and crafting recipes.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets recipes", NamedTextColor.YELLOW)
                .append(Component.text(" - Synchronize and inspect all crafting recipes.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/mvnets save", NamedTextColor.YELLOW)
                .append(Component.text(" - Save network data now (it also autosaves).", NamedTextColor.GRAY)));
    }

    /**
     * EN: Opens the guide menu (it replaced the written book). Language: the argument, or the
     * player's client language when there is none; the menu itself can switch at any time.
     *
     * ES: Abre el menú de la guía (sustituyó al libro escrito). Idioma: el argumento, o el idioma
     * del cliente si no hay; el propio menú puede cambiarlo en cualquier momento.
     */
    private void guide(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.msg("Only players can open the guide.", NamedTextColor.RED));
            return;
        }
        boolean spanish;
        if (args.length >= 2) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("es") || sub.equals("spanish") || sub.equals("español") || sub.equals("espanol")) {
                spanish = true;
            } else if (sub.equals("en") || sub.equals("english") || sub.equals("inglés") || sub.equals("ingles")) {
                spanish = false;
            } else {
                sender.sendMessage(Text.msg("Unknown language. Use: /mvnets guide [en|es]", NamedTextColor.RED));
                return;
            }
        } else {
            java.util.Locale loc = player.locale();
            spanish = loc != null && loc.getLanguage().equalsIgnoreCase("es");
        }
        new com.chagui68.multiversenets.gui.GuideMenu(plugin, player, spanish).openMenu();
        player.playSound(player.getLocation(), org.bukkit.Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
    }

    private void reload(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        plugin.reloadConfig();
        com.chagui68.multiversenets.util.Settings.refresh(plugin);
        // Re-resolves the providers and re-reads the whitelist, so a /mvnets reload is enough
        // after editing protection.exempt-locations.
        com.chagui68.multiversenets.compat.ProtectionBridge.init(plugin.getLogger());
        Items.registerRecipes(plugin);
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            Items.discoverRecipes(p);
        }
        sender.sendMessage(Text.msg("Configuration and " + Items.recipeCount() + " recipes reloaded.", NamedTextColor.GREEN));
        sender.sendMessage(Text.msg("Protection: " + com.chagui68.multiversenets.compat.ProtectionBridge.providerSummary()
                + ".", NamedTextColor.GRAY));
    }

    private void recipes(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        Items.registerRecipes(plugin);
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            Items.discoverRecipes(p);
        }
        int active = 0;
        for (var key : Items.recipeKeys()) {
            if (org.bukkit.Bukkit.getRecipe(key) != null) {
                active++;
            }
        }
        sender.sendMessage(Text.msg("Recipes synchronized: " + active + "/" + Items.recipeCount() + " active in Bukkit.", NamedTextColor.GREEN));
    }

    private void give(CommandSender sender, String[] args) {
        if (!requireAdmin(sender) || !(sender instanceof Player player)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Text.msg("Usage: /mvnets give <id> [amount]", NamedTextColor.YELLOW));
            return;
        }
        DeviceType type = DeviceType.parse(args[1]);
        if (type == null && args[1].equalsIgnoreCase("wireless")) {
            type = DeviceType.MVN_WIRELESS_TERMINAL;
        }
        if (type == null) {
            sender.sendMessage(Text.msg("Unknown device. Press Tab after /mvnets give to see the ids.", NamedTextColor.RED));
            return;
        }
        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack stack = type == DeviceType.MVN_RAKE ? Items.rake() : Items.create(type);
        stack.setAmount(type == DeviceType.MVN_WIRELESS_TERMINAL ? 1 : amount);
        player.getInventory().addItem(stack);
        player.sendMessage(Text.msg("Received: " + type.display(), NamedTextColor.GREEN));
    }

    private void doctor(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        var manager = plugin.networks();
        manager.rescanAll();

        boolean sf = com.chagui68.multiversenets.compat.SlimefunBridge.isAvailable();
        sender.sendMessage(Text.msg("Slimefun: " + (sf ? "connected (grabbers & pushers "
                + "can interact with machines)" : "not available (vanilla containers only)"),
                sf ? NamedTextColor.GREEN : NamedTextColor.YELLOW));

        sender.sendMessage(Text.msg("Diagnosing " + manager.all().size() + " network(s):", NamedTextColor.AQUA));
        for (Network net : manager.all()) {
            long cells = net.nodes().values().stream().filter(DeviceType::isCell).count();
            String status = net.error == null || net.error.isBlank() ? "OK" : net.error;
            sender.sendMessage(Component.text("[MVN] ", NamedTextColor.AQUA)
                    .append(Component.text("@" + coord(net) + " | nodes: " + net.size()
                            + " | cells: " + cells + " | " + status, NamedTextColor.GRAY)));
        }
        int activeRecipes = 0;
        for (var key : Items.recipeKeys()) {
            if (org.bukkit.Bukkit.getRecipe(key) != null) {
                activeRecipes++;
            }
        }
        if (activeRecipes < Items.recipeCount()) {
            Items.registerRecipes(plugin);
            sender.sendMessage(Text.msg("Recipes: Restored (" + activeRecipes + " -> " + Items.recipeCount() + " active in Bukkit)", NamedTextColor.YELLOW));
        } else {
            sender.sendMessage(Text.msg("Recipes: " + activeRecipes + "/" + Items.recipeCount() + " active in Bukkit", NamedTextColor.GREEN));
        }
    }

    private void stats(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        var manager = plugin.networks();
        long items = 0;
        for (Network net : manager.all()) {
            items += net.storage().view().stream().mapToLong(NetworkStorage.View::amount).sum();
        }
        sender.sendMessage(Text.msg("Networks: " + manager.all().size()
                + " | Nodes: " + manager.totalNodes()
                + " | Stored items: " + Items.formatAmount(items), NamedTextColor.AQUA));
        var storage = com.chagui68.multiversenets.persist.NodeStore.stats();
        sender.sendMessage(Text.msg("Storage: " + storage.loadedRegions() + " region(s) in memory ("
                + storage.loadedNodes() + " nodes), " + storage.regionsOnDisk() + " on disk, "
                + storage.unsavedRegions() + " waiting to be saved.", NamedTextColor.GRAY));
    }

    /**
     * EN: Saves the node region files now instead of waiting for the next autosave.
     * ES: Guarda ya los archivos de región de nodos en vez de esperar al siguiente autoguardado.
     */
    private void save(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        int unsaved = com.chagui68.multiversenets.persist.NodeStore.stats().unsavedRegions();
        com.chagui68.multiversenets.persist.NodeStore.flushAll(false);
        sender.sendMessage(Text.msg("Saving " + unsaved + " node region(s) in the background.", NamedTextColor.GREEN));
    }

    private String coord(Network net) {
        return com.chagui68.multiversenets.util.PosUtil.unpackX(net.controllerPos()) + ","
                + com.chagui68.multiversenets.util.PosUtil.unpackY(net.controllerPos()) + ","
                + com.chagui68.multiversenets.util.PosUtil.unpackZ(net.controllerPos());
    }

    /**
     * /mvnets inspect: como el 'inspect' de NetworksV6, cuenta lo que tiene delante (tipo,
     * red, contenido si es celda/greedy).
     */
    private void inspect(CommandSender sender) {
        if (!requireAdmin(sender) || !(sender instanceof Player player)) {
            return;
        }
        org.bukkit.block.Block target = player.getTargetBlockExact(8);
        if (target == null) {
            sender.sendMessage(Text.msg("Look at a block within 8 blocks.", NamedTextColor.RED));
            return;
        }
        var blob = com.chagui68.multiversenets.persist.NodeStore.get(target);
        if (blob == null) {
            sender.sendMessage(Text.msg("That block is not a network device.", NamedTextColor.GRAY));
            return;
        }
        DeviceType type = DeviceType.parse(blob.typeName);
        sender.sendMessage(Text.msg("Device: " + (type == null ? blob.typeName : type.display()),
                NamedTextColor.AQUA));
        Network net = plugin.networks().networkAt(target);
        sender.sendMessage(Text.msg(net == null
                        ? "Network: none (check cables to a controller)"
                        : "Network: " + net.size() + " nodes, controller at " + coord(net),
                net == null ? NamedTextColor.RED : NamedTextColor.GRAY));
        if (blob.cellSample != null && blob.cellAmount > 0) {
            sender.sendMessage(Text.msg("Stored: " + Items.formatAmount(blob.cellAmount)
                    + " x " + blob.cellSample.getType().name(), NamedTextColor.GRAY));
        }
        if (!blob.filterMaterials.isEmpty()) {
            sender.sendMessage(Text.msg("Filter (" + (blob.filterBlacklist ? "blacklist" : "whitelist")
                    + "): " + String.join(", ", blob.filterMaterials), NamedTextColor.GRAY));
        }
    }

    /**
     * /mvnets repair: fuerza el reescaneo de la red del bloque mirado (el "repair" de
     * NetworksV6 que reconstruye la topologia de un controlador).
     */
    private void repair(CommandSender sender) {
        if (!requireAdmin(sender) || !(sender instanceof Player player)) {
            return;
        }
        org.bukkit.block.Block target = player.getTargetBlockExact(8);
        if (target == null) {
            sender.sendMessage(Text.msg("Look at a network block within 8 blocks.", NamedTextColor.RED));
            return;
        }
        Network net = plugin.networks().networkAt(target);
        if (net == null) {
            sender.sendMessage(Text.msg("That block does not belong to any network.", NamedTextColor.RED));
            return;
        }
        net.scan();
        sender.sendMessage(Text.msg("Network rescanned: " + net.size() + " node(s).", NamedTextColor.GREEN));
        if (net.error != null && !net.error.isBlank()) {
            sender.sendMessage(Text.msg("Warning: " + net.error, NamedTextColor.YELLOW));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender,
                                      @NotNull Command command,
                                      @NotNull String alias,
                                      String @NotNull [] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(sub);
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            List<String> out = new ArrayList<>();
            for (DeviceType type : DeviceType.values()) {
                if (type.id().startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(type.id());
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("guide")) {
            List<String> list = List.of("en", "es");
            List<String> out = new ArrayList<>();
            for (String s : list) {
                if (s.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
            return out;
        }
        return List.of();
    }
}
