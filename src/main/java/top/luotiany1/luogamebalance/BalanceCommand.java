package top.luotiany1.luogamebalance;

import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class BalanceCommand implements CommandExecutor, TabCompleter {
    private final LuoGameBalancePlugin plugin;
    public BalanceCommand(LuoGameBalancePlugin plugin) { this.plugin = plugin; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { if (sender instanceof Player p && !p.hasPermission("luogamebalance.admin.*")) plugin.tell(p, "use-workstation"); else sender.sendMessage(plugin.message("usage")); return true; }
        String sub = args[0].toLowerCase();
        if (!sender.hasPermission("luogamebalance.admin.*")) { if (sender instanceof Player p) plugin.tell(p, "use-workstation"); else sender.sendMessage(plugin.message("no-permission")); return true; }
        if (sub.equals("reload")) {
            plugin.closeWorkstations();
            try { plugin.reloadAll(); sender.sendMessage(plugin.message("reloaded")); }
            catch (RuntimeException invalid) { sender.sendMessage("Invalid configuration; previous rules retained: " + invalid.getMessage()); }
            return true;
        }
        if (sub.equals("mode") && args.length == 2 && List.of("modern", "legacy").contains(args[1])) {
            plugin.closeWorkstations();
            plugin.getConfig().set("mode", args[1]);
            plugin.saveConfig();
            plugin.reloadAll();
            sender.sendMessage("LuoGameBalance mode: " + args[1]);
            return true;
        }
        if (sub.equals("status") || sub.equals("experimental")) {
            sender.sendMessage("LuoGameBalance " + plugin.getDescription().getVersion() + " mode="
                    + (plugin.config().modern() ? "modern" : "legacy") + " death-retain=" + plugin.config().deathRatio());
            return true;
        }
        sender.sendMessage(plugin.message("usage"));
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("luogamebalance.admin.*")) return List.of();
        if (args.length == 2 && args[0].equalsIgnoreCase("mode"))
            return List.of("modern", "legacy").stream().filter(x -> x.startsWith(args[1].toLowerCase())).toList();
        return args.length == 1 ? List.of("status", "reload", "mode").stream()
                .filter(x -> x.startsWith(args[0].toLowerCase())).toList() : List.of();
    }
}
