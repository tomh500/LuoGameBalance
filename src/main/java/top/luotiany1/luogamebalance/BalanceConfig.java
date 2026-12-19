package top.luotiany1.luogamebalance;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.Material;

public final class BalanceConfig {
    private final LuoGameBalancePlugin plugin;
    public BalanceConfig(LuoGameBalancePlugin plugin) {
        this.plugin = plugin;
        String mode = c().getString("mode", "modern");
        if (!mode.equals("modern") && !mode.equals("legacy")) throw new IllegalArgumentException("mode must be modern or legacy");
        for (String key : java.util.List.of("minimum-levels", "maximum-levels", "operation-divisor", "history-cap")) {
            int value = c().getInt("modern.anvil." + key);
            if (value < 1 || value > 1000) throw new IllegalArgumentException("Invalid modern.anvil." + key);
        }
        if (modernInt("anvil.minimum-levels") > modernInt("anvil.maximum-levels"))
            throw new IllegalArgumentException("Anvil minimum must not exceed maximum");
        for (String key : java.util.List.of("smithing.upgrade-xp", "smithing.trim-xp", "extract.base-xp",
                "extract.per-enchantment-level-xp", "split.base-xp", "split.per-enchantment-level-xp", "history-xp")) {
            int value = c().getInt("modern." + key);
            if (value < 0 || value > 1000000) throw new IllegalArgumentException("Invalid modern." + key);
        }
        double ratio = c().getDouble("modern.death-xp-retain-ratio");
        if (!Double.isFinite(ratio) || ratio < 0 || ratio > 1) throw new IllegalArgumentException("Invalid death XP ratio");
    }
    private FileConfiguration c() { return plugin.getConfig(); }
    public boolean modern() { return c().getString("mode", "modern").equals("modern"); }
    public int modernInt(String path) { return c().getInt("modern." + path); }
    public boolean anvilOverlay() { return c().getBoolean("gui.anvil-overlay-default", true); }
    public boolean smithingOverlay() { return c().getBoolean("gui.smithing-overlay-default", true); }
    public boolean experimental(String feature) { return c().getBoolean("experimental." + feature + ".enabled", false); }
    static int price(int base, int units) {
        return (int) Math.clamp((long)base * Math.max(1,units), 0L, Integer.MAX_VALUE);
    }
    public int cost(String feature, int units) {
        int stable = switch (feature) {
            case "extract" -> c().getInt("stable.costs.extract", 7);
            case "split" -> c().getInt("stable.costs.split-per-enchantment", 7);
            case "merge" -> c().getInt("stable.costs.merge-per-enchantment", 7);
            default -> c().getInt("stable.costs." + feature, 35);
        };
        if (!experimental(feature)) return price(stable, feature.equals("merge") || feature.equals("split") ? units : 1);
        return price(c().getInt("experimental." + feature + ".base-xp", stable), units);
    }
    public double deathRatio() { return modern() ? c().getDouble("modern.death-xp-retain-ratio", .8) : Math.clamp(experimental("death") ? c().getDouble("experimental.death.retain-ratio", .5) : c().getDouble("stable.death-xp-retain-ratio", 1), 0, 1); }
    public Material upgradeTemplate() {
        String key = c().getString("experimental.upgrade.template", "NETHERITE_UPGRADE_SMITHING_TEMPLATE");
        try { return Material.valueOf(key); } catch (IllegalArgumentException e) { plugin.getLogger().warning("Invalid experimental upgrade template: " + key); return Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE; }
    }
}
