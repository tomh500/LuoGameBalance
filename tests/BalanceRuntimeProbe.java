import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.plugin.Plugin;

/** Real Bukkit items/recipes, detached inventories and a fake player; no live state is changed. */
public final class BalanceRuntimeProbe {
    static Plugin plugin;
    static int assertions;
    static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
    static Class<?> type(String name) throws Exception {
        return Class.forName("top.luotiany1.luogamebalance." + name, true, plugin.getClass().getClassLoader());
    }
    static Object instance(String name) throws Exception {
        Constructor<?> constructor = type(name).getDeclaredConstructor(plugin.getClass());
        constructor.setAccessible(true);
        return constructor.newInstance(plugin);
    }
    static Object call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(target, args);
    }
    public static void run(String report) {
        plugin = Bukkit.getPluginManager().getPlugin("LuoGameBalance");
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                verify();
                Files.writeString(Path.of(report), "PASS " + assertions
                        + " assertions: native recipe validation, template reuse, XP, inventory rollback, curses, extraction, split, native anvil and rename\n");
            } catch (Throwable error) {
                try { Files.writeString(Path.of(report), "FAIL " + error + "\n" + Arrays.toString(error.getStackTrace())); }
                catch (Exception ignored) { error.printStackTrace(); }
            }
        });
    }
    static final class Actor {
        final Inventory bag = Bukkit.createInventory(null, 36);
        final List<String> messages = new ArrayList<>();
        int level = 40, total;
        float exp;
        ItemStack cursor = new ItemStack(Material.AIR);
        final PlayerInventory inventory = (PlayerInventory) Proxy.newProxyInstance(PlayerInventory.class.getClassLoader(),
                new Class<?>[]{PlayerInventory.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getStorageContents" -> bag.getContents();
                    case "setStorageContents" -> { bag.setContents((ItemStack[]) args[0]); yield null; }
                    default -> Inventory.class.getMethod(method.getName(), method.getParameterTypes()).invoke(bag, args);
                });
        final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getInventory" -> inventory;
                    case "getLevel" -> level;
                    case "getExp" -> exp;
                    case "setLevel" -> { level = (int) args[0]; yield null; }
                    case "setExp" -> { exp = (float) args[0]; yield null; }
                    case "setTotalExperience" -> { total = (int) args[0]; yield null; }
                    case "getGameMode" -> GameMode.SURVIVAL;
                    case "getItemOnCursor" -> cursor;
                    case "setItemOnCursor" -> { cursor = (ItemStack) args[0]; yield null; }
                    case "sendMessage" -> { messages.add(String.valueOf(args[0])); yield null; }
                    case "getLocation" -> new Location(null, 0, 0, 0);
                    case "playSound", "updateInventory" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        int xp() throws Exception { return (int) type("Xp").getMethod("total", Player.class).invoke(null, player); }
    }
    static ItemStack enchanted(Material material, Enchantment enchantment, int level) {
        ItemStack item = new ItemStack(material);
        if (material == Material.ENCHANTED_BOOK) {
            EnchantmentStorageMeta meta = (EnchantmentStorageMeta) item.getItemMeta();
            meta.addStoredEnchant(enchantment, level, true);
            item.setItemMeta(meta);
        } else item.addUnsafeEnchantment(enchantment, level);
        return item;
    }
    static Map<Enchantment, Integer> enchants(ItemStack item) {
        return item.getItemMeta() instanceof EnchantmentStorageMeta meta ? meta.getStoredEnchants() : item.getEnchantments();
    }
    static void process(Object service, Actor actor, Inventory station, boolean split) throws Exception {
        call(service, "process", new Class<?>[]{Player.class, Inventory.class, boolean.class}, actor.player, station, split);
    }
    static void verify() throws Exception {
        check(plugin.isEnabled(), "plugin enabled");
        check(plugin.getConfig().getString("mode", "modern").equals("modern"), "modern default");
        Object service = instance("ModernService");
        Inventory station = Bukkit.createInventory(null, 9);
        ItemStack sword = enchanted(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 5);
        sword.addUnsafeEnchantment(Enchantment.VANISHING_CURSE, 1);
        var damage = (Damageable) sword.getItemMeta();
        damage.setDamage(500);
        sword.setItemMeta(damage);
        Actor actor = new Actor();
        actor.bag.setItem(0, new ItemStack(Material.BOOK));
        station.setItem(0, sword.clone());
        int before = actor.xp();
        int price = (int) call(service, "price", new Class<?>[]{ItemStack.class, boolean.class}, sword, false);
        check(price == 80, "curse not billed");
        process(service, actor, station, false);
        check(actor.xp() == before - price, "exact extraction charge");
        check(station.getItem(0).getEnchantmentLevel(Enchantment.SHARPNESS) == 0, "sharpness removed");
        check(station.getItem(0).getEnchantmentLevel(Enchantment.VANISHING_CURSE) == 1, "curse retained");
        check(((Damageable) station.getItem(0).getItemMeta()).getDamage() == 500, "damage preserved");
        ItemStack output = Arrays.stream(actor.bag.getContents()).filter(Objects::nonNull)
                .filter(i -> i.getType() == Material.ENCHANTED_BOOK).findFirst().orElseThrow();
        check(enchants(output).get(Enchantment.SHARPNESS) == 5, "extraction keeps level");
        check(!enchants(output).containsKey(Enchantment.VANISHING_CURSE), "no curse transfer");
        check(((Repairable) output.getItemMeta()).getRepairCost() == 1, "book prior work");
        check(((Repairable) station.getItem(0).getItemMeta()).getRepairCost() == 1, "tool prior work");

        for (String failure : List.of("no-xp", "full", "no-book", "stack")) {
            actor = new Actor();
            actor.bag.setItem(0, new ItemStack(Material.BOOK, 2));
            if (failure.equals("no-xp")) actor.level = 0;
            if (failure.equals("full")) for (int i = 1; i < 36; i++) actor.bag.setItem(i, new ItemStack(Material.STONE, 64));
            if (failure.equals("no-book")) actor.bag.clear();
            ItemStack input = sword.clone();
            if (failure.equals("stack")) input.setAmount(2);
            station.setItem(0, input);
            ItemStack[] bagBefore = actor.bag.getContents();
            int xpBefore = actor.xp();
            process(service, actor, station, false);
            check(Arrays.equals(bagBefore, actor.bag.getContents()), failure + " storage rollback");
            check(station.getItem(0).equals(input), failure + " input rollback");
            check(actor.xp() == xpBefore, failure + " XP rollback");
        }
        actor = new Actor();
        ItemStack multi = enchanted(Material.ENCHANTED_BOOK, Enchantment.SHARPNESS, 5);
        var meta = (EnchantmentStorageMeta) multi.getItemMeta();
        meta.addStoredEnchant(Enchantment.UNBREAKING, 3, true);
        ((Repairable) meta).setRepairCost(3);
        multi.setItemMeta(meta);
        station.setItem(0, multi);
        actor.bag.setItem(0, new ItemStack(Material.BOOK));
        process(service, actor, station, true);
        check(station.getItem(0) == null, "split consumes one input");
        List<ItemStack> outputs = Arrays.stream(actor.bag.getContents()).filter(Objects::nonNull).toList();
        check(outputs.size() == 2 && outputs.stream().allMatch(i -> i.getType() == Material.ENCHANTED_BOOK), "exactly two split books");
        check(outputs.stream().allMatch(i -> ((Repairable) i.getItemMeta()).getRepairCost() == 2), "split bounds history");
        check(outputs.stream().mapToInt(i -> enchants(i).values().iterator().next()).sum() == 8, "split preserves levels");
        verifySmithing(false);
        verifySmithing(true);
        verifyAnvil();
    }

    static void verifySmithing(boolean trim) throws Exception {
        Object listener = instance("ModernListener");
        Recipe recipe = Bukkit.getRecipe(NamespacedKey.minecraft(trim ? "coast_armor_trim_smithing_template_smithing_trim" : "netherite_sword_smithing"));
        Material outputType = trim ? Material.DIAMOND_CHESTPLATE : Material.NETHERITE_SWORD;
        check(recipe != null, "native smithing recipe exists, trim=" + trim);
        for (String mode : List.of("cursor", "shift", "full", "no-xp", "wrong-template", "cursor-full")) {
            Inventory contents = Bukkit.createInventory(null, 9);
            contents.setItem(0, new ItemStack(mode.equals("wrong-template") ? Material.PAPER : trim ? Material.COAST_ARMOR_TRIM_SMITHING_TEMPLATE : Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2));
            contents.setItem(1, new ItemStack(trim ? Material.DIAMOND_CHESTPLATE : Material.DIAMOND_SWORD));
            contents.setItem(2, new ItemStack(Material.NETHERITE_INGOT, 2));
            contents.setItem(3, new ItemStack(outputType));
            SmithingInventory smith = (SmithingInventory) Proxy.newProxyInstance(SmithingInventory.class.getClassLoader(),
                    new Class<?>[]{SmithingInventory.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getRecipe" -> recipe;
                        case "getResult" -> contents.getItem(3);
                        case "setResult" -> { contents.setItem(3, (ItemStack) args[0]); yield null; }
                        default -> Inventory.class.getMethod(method.getName(), method.getParameterTypes()).invoke(contents, args);
                    });
            Actor actor = new Actor();
            if (mode.equals("no-xp")) actor.level = 0;
            if (mode.equals("cursor-full")) actor.cursor = new ItemStack(Material.STONE);
            if (mode.equals("full")) for (int i = 0; i < 36; i++) actor.bag.setItem(i, new ItemStack(Material.STONE, 64));
            ItemStack[] before = contents.getContents();
            int xp = actor.xp();
            boolean shift = mode.equals("shift") || mode.equals("full");
            call(listener, "completeSmith", new Class<?>[]{Player.class, SmithingInventory.class, boolean.class}, actor.player, smith, shift);
            if (mode.equals("cursor") || mode.equals("shift")) {
                check(contents.getItem(0).equals(before[0]), mode + " template unchanged");
                check(contents.getItem(1) == null && contents.getItem(2).getAmount() == 1, mode + " exact ingredients");
                check(actor.xp() == xp - (trim ? 8 : 40), mode + " exact XP");
                check(shift ? actor.bag.contains(outputType) : actor.cursor.getType() == outputType,
                        mode + " output delivered once");
            } else {
                check(Arrays.equals(before, contents.getContents()), mode + " smith rollback");
                check(actor.xp() == xp, mode + " smith XP rollback");
            }
        }
    }
    static void verifyAnvil() throws Exception {
        Object listener = instance("ModernListener");
        Inventory contents = Bukkit.createInventory(null, 9);
        contents.setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        contents.setItem(1, enchanted(Material.ENCHANTED_BOOK, Enchantment.SHARPNESS, 5));
        AnvilInventory inventory = (AnvilInventory) Proxy.newProxyInstance(AnvilInventory.class.getClassLoader(),
                new Class<?>[]{AnvilInventory.class}, (proxy, method, args) ->
                        Inventory.class.getMethod(method.getName(), method.getParameterTypes()).invoke(contents, args));
        int[] cost = {5}, max = {40};
        org.bukkit.inventory.view.AnvilView view = (org.bukkit.inventory.view.AnvilView) Proxy.newProxyInstance(
                InventoryView.class.getClassLoader(), new Class<?>[]{org.bukkit.inventory.view.AnvilView.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getTopInventory" -> inventory;
                    case "getRepairCost" -> cost[0];
                    case "setRepairCost" -> { cost[0] = (int) args[0]; yield null; }
                    case "setMaximumRepairCost" -> { max[0] = (int) args[0]; yield null; }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        call(listener, "prepare", new Class<?>[]{PrepareAnvilEvent.class},
                new PrepareAnvilEvent(view, enchanted(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 5)));
        check(cost[0] == 3, "native 5-level recipe becomes 3 levels");
        check(max[0] == Integer.MAX_VALUE, "no arbitrary too-expensive cutoff");
        contents.setItem(1, null);
        cost[0] = 64;
        call(listener, "prepare", new Class<?>[]{PrepareAnvilEvent.class},
                new PrepareAnvilEvent(view, new ItemStack(Material.DIAMOND_SWORD)));
        check(cost[0] == 1, "rename costs one");
    }
}
