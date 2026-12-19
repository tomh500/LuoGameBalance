package top.luotiany1.luogamebalance;

import org.bukkit.entity.Player;
import org.bukkit.GameMode;

public final class Xp {
    private Xp() {}

    public static int total(Player p) {
        return (int) Math.min(Integer.MAX_VALUE, (long) atLevel(p.getLevel()) + Math.round(p.getExp() * toNext(p.getLevel())));
    }

    public static int atLevel(int level) {
        if (level <= 16) return level * level + 6 * level;
        if (level <= 31) return (int) (2.5 * level * level - 40.5 * level + 360);
        return (int) (4.5 * level * level - 162.5 * level + 2220);
    }

    public static int toNext(int level) {
        if (level <= 15) return 2 * level + 7;
        if (level <= 30) return 5 * level - 38;
        return (int) Math.min(Integer.MAX_VALUE, 9L * level - 158);
    }

    public static boolean take(Player p, int amount) {
        if (!canPay(p, amount)) return false;
        if (p.getGameMode() == GameMode.CREATIVE) return true;
        set(p, total(p) - amount);
        return true;
    }

    public static boolean canPay(Player p, int amount) {
        return amount >= 0 && (p.getGameMode() == GameMode.CREATIVE || total(p) >= amount);
    }

    public static void set(Player p, int amount) {
        amount = Math.max(0, amount);
        int level = levelFor(amount);
        p.setLevel(level);
        p.setExp((float) (amount - atLevel(level)) / toNext(level));
        p.setTotalExperience(amount);
    }

    static int levelFor(int amount) {
        int low = 0, high = 30000;
        while (low < high) {
            int middle = (low + high + 1) / 2;
            double points = middle <= 16 ? (double) middle * middle + 6 * middle
                    : middle <= 31 ? 2.5 * middle * middle - 40.5 * middle + 360
                    : 4.5 * middle * middle - 162.5 * middle + 2220;
            if (points <= amount) low = middle;
            else high = middle - 1;
        }
        return low;
    }
}
