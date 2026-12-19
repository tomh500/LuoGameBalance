package top.luotiany1.luogamebalance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.*;
import top.luotiany1.mcqq.crossplay.GalMenu;
import top.luotiany1.mcqq.crossplay.SpigotMaster;

final class ModernListener implements Listener {
    private final LuoGameBalancePlugin plugin;
    private final ModernService service;
    private final SpigotMaster master;
    private final Map<UUID, UUID> menus = new HashMap<>();
    private final java.util.Set<UUID> smithingPending = new java.util.HashSet<>();

    ModernListener(LuoGameBalancePlugin plugin) {
        this.plugin = plugin;
        service = new ModernService(plugin);
        master = (SpigotMaster) Bukkit.getPluginManager().getPlugin("SpigotMaster");
    }

    private boolean valid(Player player, Location location, boolean smithing) {
        if (!plugin.isEnabled() || !plugin.config().modern() || !player.isOnline() || player.isDead()
                || !player.getWorld().equals(location.getWorld())
                || player.getLocation().distanceSquared(location.clone().add(.5, .5, .5)) > 64) return false;
        Material type = location.getBlock().getType();
        return smithing ? type == Material.SMITHING_TABLE : anvil(type);
    }

    static boolean anvil(Material type) {
        return type == Material.ANVIL || type == Material.CHIPPED_ANVIL || type == Material.DAMAGED_ANVIL;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        if (!plugin.config().modern() || event.getHand() != EquipmentSlot.HAND
                || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getPlayer().isSneaking()) return;
        Block block = event.getClickedBlock();
        if (block == null || (!anvil(block.getType()) && block.getType() != Material.SMITHING_TABLE)) return;
        boolean smithing = block.getType() == Material.SMITHING_TABLE;
        if (smithing ? !plugin.config().smithingOverlay() : !plugin.config().anvilOverlay()) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        Location location = block.getLocation();
        Bukkit.getScheduler().runTask(plugin, () -> menu(player, location, smithing));
    }

    private void nativeInventory(Player player, Location location, boolean smithing) {
        if (!valid(player, location, smithing)) return;
        var builder = smithing ? MenuType.SMITHING.builder() : MenuType.ANVIL.builder();
        String title = plugin.plainMessage(smithing ? "gui.smithing-name" : "gui.anvil-name");
        player.openInventory(builder.location(location).checkReachable(true).title(title).build(player));
    }

    private void menu(Player player, Location location, boolean smithing) {
        if (!valid(player, location, smithing)) return;
        UUID token = UUID.randomUUID();
        menus.put(player.getUniqueId(), token);
        GalMenu menu = new GalMenu(plugin.plainMessage(smithing ? "gui.smithing-title" : "gui.anvil-title"),
                smithing ? plugin.plainMessage("modern.smithing-rules",
                        plugin.config().modernInt("smithing.upgrade-xp"), plugin.config().modernInt("smithing.trim-xp")) : anvilRules(),
                smithing ? List.of(new GalMenu.Button(plugin.plainMessage("modern.open-smithing")))
                        : List.of(new GalMenu.Button(plugin.plainMessage("modern.open-native")),
                                new GalMenu.Button(plugin.plainMessage("modern.enchantment-workshop"))));
        master.showMenu(player, menu, choice -> {
            if (!menus.remove(player.getUniqueId(), token) || !valid(player, location, smithing)) return;
            if (choice == 0 || choice == GalMenu.UNAVAILABLE) nativeInventory(player, location, smithing);
            else if (!smithing && choice == 1) workshop(player, location);
        }, () -> {
            if (!menus.remove(player.getUniqueId(), token) || !valid(player, location, smithing)) return;
            if (smithing) {
                plugin.tell(player, "modern.smithing-rules", plugin.config().modernInt("smithing.upgrade-xp"),
                        plugin.config().modernInt("smithing.trim-xp"));
                nativeInventory(player, location, true);
            }
            else workshop(player, location);
        });
    }

    private record Workshop(Location location) implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }
    static boolean isWorkshop(Inventory inventory) { return inventory.getHolder() instanceof Workshop; }

    private void workshop(Player player, Location location) {
        if (!valid(player, location, false)) return;
        Inventory inventory = Bukkit.createInventory(new Workshop(location.clone()), 9, plugin.plainMessage("gui.anvil-title"));
        refresh(player, inventory);
        player.openInventory(inventory);
    }

    private void button(Inventory inventory, int slot, Material type, String key, List<String> lore) {
        ItemStack item = new ItemStack(type);
        var meta = item.getItemMeta();
        meta.setDisplayName(plugin.plainMessage(key));
        meta.setLore(lore);
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    private String anvilRules() {
        return plugin.plainMessage("modern.anvil-rules", plugin.config().modernInt("anvil.operation-divisor"),
                plugin.config().modernInt("anvil.history-cap"), plugin.config().modernInt("anvil.maximum-levels"));
    }

    private void refresh(Player player, Inventory inventory) {
        button(inventory, 2, Material.ANVIL, "modern.open-native", List.of(anvilRules()));
        button(inventory, 5, Material.ENCHANTED_BOOK, "gui.extract",
                List.of(plugin.plainMessage("modern.extract-rules"),
                        plugin.plainMessage("modern.price", service.price(inventory.getItem(0), false), Xp.total(player))));
        button(inventory, 6, Material.BOOK, "gui.split",
                List.of(plugin.plainMessage("modern.split-rules"),
                        plugin.plainMessage("modern.price", service.price(inventory.getItem(0), true), Xp.total(player))));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        Inventory inventory = event.getView().getTopInventory();
        if (!(inventory.getHolder() instanceof Workshop holder)) return;
        Player player = (Player) event.getWhoClicked();
        int raw = event.getRawSlot();
        if (!valid(player, holder.location(), false)) { event.setCancelled(true); player.closeInventory(); return; }
        boolean normal = event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT;
        if (normal && (raw == 0 || raw >= inventory.getSize())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.getOpenInventory().getTopInventory() == inventory) refresh(player, inventory);
            });
            return;
        }
        event.setCancelled(true);
        if (!normal) return;
        if (raw == 2) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.getOpenInventory().getTopInventory() == inventory) nativeInventory(player, holder.location(), false);
            });
        } else if (raw == 5 || raw == 6) {
            service.process(player, inventory, raw == 6);
            refresh(player, inventory);
        }
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Workshop
                && event.getRawSlots().stream().anyMatch(slot -> slot < 9 && slot != 0)) event.setCancelled(true);
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        menus.remove(event.getPlayer().getUniqueId());
        if (!(event.getInventory().getHolder() instanceof Workshop)) return;
        ItemStack item = event.getInventory().getItem(0);
        event.getInventory().setItem(0, null);
        if (item != null) {
            Player player = (Player) event.getPlayer();
            player.getInventory().addItem(item).values().forEach(left ->
                    player.getWorld().dropItemNaturally(player.getLocation(), left));
        }
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        menus.remove(event.getPlayer().getUniqueId());
        smithingPending.remove(event.getPlayer().getUniqueId());
    }
    @EventHandler public void world(PlayerChangedWorldEvent event) { menus.remove(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void opened(InventoryOpenEvent event) {
        menus.remove(event.getPlayer().getUniqueId());
        if (plugin.config().modern() && event.getView() instanceof org.bukkit.inventory.view.AnvilView view)
            view.setMaximumRepairCost(Integer.MAX_VALUE);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(PrepareAnvilEvent event) {
        if (!plugin.config().modern()) return;
        var view = event.getView();
        view.setMaximumRepairCost(Integer.MAX_VALUE);
        ItemStack result = event.getResult(), second = event.getInventory().getItem(1);
        if (result == null || result.getType().isAir() || view.getRepairCost() <= 0) return;
        if (second == null || second.getType().isAir()) {
            view.setRepairCost(1);
            return;
        }
        long priorWork = (long) ModernService.history(event.getInventory().getItem(0)) + ModernService.history(second);
        int cap = plugin.config().modernInt("anvil.history-cap");
        view.setRepairCost(ModernRules.anvilCost(Math.max(0, view.getRepairCost()), priorWork,
                plugin.config().modernInt("anvil.minimum-levels"), plugin.config().modernInt("anvil.maximum-levels"),
                plugin.config().modernInt("anvil.operation-divisor"), cap));
        ItemStack balanced = result.clone();
        ModernService.history(balanced, Math.min(cap, ModernService.history(balanced)));
        event.setResult(balanced);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void smith(SmithItemEvent event) {
        if (!plugin.config().modern()) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT
                && event.getClick() != ClickType.SHIFT_LEFT && event.getClick() != ClickType.SHIFT_RIGHT) return;
        if (!smithingPending.add(player.getUniqueId())) return;
        InventoryView view = event.getView();
        ItemStack[] snapshot = java.util.Arrays.stream(event.getInventory().getContents())
                .map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        boolean shift = event.isShiftClick();
        Bukkit.getScheduler().runTask(plugin, () -> {
            smithingPending.remove(player.getUniqueId());
            if (!plugin.config().modern() || !player.isOnline() || player.isDead() || player.getOpenInventory() != view
                    || !java.util.Arrays.equals(snapshot, view.getTopInventory().getContents())) return;
            completeSmith(player, (SmithingInventory) view.getTopInventory(), shift);
        });
    }

    private void completeSmith(Player player, SmithingInventory inventory, boolean shift) {
        ItemStack template = inventory.getItem(0), base = inventory.getItem(1), addition = inventory.getItem(2);
        ItemStack result = inventory.getResult();
        Recipe recipe = inventory.getRecipe();
        if (template == null || base == null || addition == null || result == null || result.getAmount() != 1) return;
        RecipeChoice templateChoice;
        if (recipe instanceof SmithingTransformRecipe transform) templateChoice = transform.getTemplate();
        else if (recipe instanceof SmithingTrimRecipe trim) templateChoice = trim.getTemplate();
        else return;
        SmithingRecipe smithing = (SmithingRecipe) recipe;
        if (!templateChoice.test(template) || !smithing.getBase().test(base) || !smithing.getAddition().test(addition)) return;
        ItemStack output = result.clone();
        Inventory staged = Bukkit.createInventory(null, 36);
        if (shift) {
            ItemStack[] storage = player.getInventory().getStorageContents();
            for (int i = 0; i < storage.length; i++) staged.setItem(i, storage[i] == null ? null : storage[i].clone());
            if (!staged.addItem(output).isEmpty()) { plugin.tell(player, "inventory-full"); return; }
        } else if (!player.getItemOnCursor().getType().isAir()) { plugin.tell(player, "empty-cursor"); return; }
        int cost = plugin.config().modernInt(recipe instanceof SmithingTrimRecipe ? "smithing.trim-xp" : "smithing.upgrade-xp");
        if (!Xp.canPay(player, cost)) { plugin.tell(player, "not-enough-xp", cost, Xp.total(player)); return; }
        if (!Xp.take(player, cost)) return;
        // Commit one recipe; leave the exact template stack untouched.
        inventory.setItem(1, reduced(base));
        inventory.setItem(2, reduced(addition));
        inventory.setResult(null);
        if (shift) player.getInventory().setStorageContents(staged.getContents());
        else player.setItemOnCursor(output);
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_SMITHING_TABLE_USE, 1, 1);
        player.updateInventory();
        plugin.tell(player, "success", cost);
    }

    private ItemStack reduced(ItemStack item) {
        if (item.getAmount() == 1) return null;
        ItemStack result = item.clone();
        result.setAmount(result.getAmount() - 1);
        return result;
    }
}
