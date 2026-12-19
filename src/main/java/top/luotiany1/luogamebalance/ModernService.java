package top.luotiany1.luogamebalance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

final class ModernService {
    private final LuoGameBalancePlugin plugin;
    ModernService(LuoGameBalancePlugin plugin) { this.plugin = plugin; }

    static Map<Enchantment, Integer> enchantments(ItemStack item) {
        if (item == null || item.getType().isAir()) return Map.of();
        return item.getItemMeta() instanceof EnchantmentStorageMeta book
                ? book.getStoredEnchants() : item.getEnchantments();
    }

    static int history(ItemStack item) {
        return item != null && item.getItemMeta() instanceof Repairable r ? Math.max(0, r.getRepairCost()) : 0;
    }

    static void history(ItemStack item, int value) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Repairable r) { r.setRepairCost(value); item.setItemMeta(meta); }
    }

    int price(ItemStack item, boolean split) {
        long levels = 0;
        for (var entry : enchantments(item).entrySet()) {
            if (!split && entry.getKey().isCursed()) continue;
            levels = Math.min(Integer.MAX_VALUE, levels + Math.max(0, entry.getValue()));
        }
        String path = split ? "split" : "extract";
        return ModernRules.serviceCost(plugin.config().modernInt(path + ".base-xp"),
                plugin.config().modernInt(path + ".per-enchantment-level-xp"), (int) levels,
                plugin.config().modernInt("history-xp"), Math.min(history(item), plugin.config().modernInt("anvil.history-cap")));
    }

    static ItemStack book(Map<Enchantment, Integer> enchants, int history) {
        ItemStack result = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) result.getItemMeta();
        enchants.forEach((e, level) -> meta.addStoredEnchant(e, level, true));
        result.setItemMeta(meta);
        history(result, history);
        return result;
    }

    void process(Player player, Inventory workstation, boolean split) {
        ItemStack input = workstation.getItem(0);
        if (input == null || input.getAmount() != 1) { plugin.tell(player, "invalid-item"); return; }
        Map<Enchantment, Integer> enchants = enchantments(input);
        if (split ? input.getType() != Material.ENCHANTED_BOOK || enchants.size() < 2
                : input.getType() == Material.ENCHANTED_BOOK || enchants.isEmpty()) {
            plugin.tell(player, "invalid-item"); return;
        }
        Map<Enchantment, Integer> transferable = new HashMap<>(enchants);
        if (!split) transferable.keySet().removeIf(Enchantment::isCursed);
        if (transferable.isEmpty()) {
            plugin.tell(player, "curse-retained"); return;
        }
        int nextHistory = ModernRules.nextHistory(history(input), plugin.config().modernInt("anvil.history-cap"));
        List<ItemStack> outputs = new ArrayList<>();
        ItemStack remaining = input.clone();
        if (split) {
            transferable.forEach((e, level) -> outputs.add(book(Map.of(e, level), nextHistory)));
        } else {
            ItemMeta meta = remaining.getItemMeta();
            transferable.keySet().forEach(meta::removeEnchant);
            remaining.setItemMeta(meta);
            history(remaining, nextHistory);
            outputs.add(book(transferable, nextHistory));
        }
        int booksNeeded = split ? outputs.size() - 1 : 1;
        // Simulate the entire storage transaction before charging XP or touching either inventory.
        Inventory staged = org.bukkit.Bukkit.createInventory(null, 36);
        ItemStack[] storage = player.getInventory().getStorageContents();
        for (int i = 0; i < storage.length; i++) staged.setItem(i, storage[i] == null ? null : storage[i].clone());
        int books = booksNeeded;
        for (int i = 0; i < staged.getSize() && books > 0; i++) {
            ItemStack blank = staged.getItem(i);
            if (blank == null || !blank.isSimilar(new ItemStack(Material.BOOK))) continue;
            int used = Math.min(books, blank.getAmount());
            blank.setAmount(blank.getAmount() - used);
            books -= used;
        }
        if (books > 0) { plugin.tell(player, "need-more-books", booksNeeded, booksNeeded - books); return; }
        for (ItemStack output : outputs) if (!staged.addItem(output).isEmpty()) {
            plugin.tell(player, "inventory-full"); return;
        }
        int cost = price(input, split);
        if (!Xp.canPay(player, cost)) { plugin.tell(player, "not-enough-xp", cost, Xp.total(player)); return; }
        if (!Xp.take(player, cost)) return;
        player.getInventory().setStorageContents(staged.getContents());
        workstation.setItem(0, split ? null : remaining);
        plugin.tell(player, "success", cost);
    }
}
