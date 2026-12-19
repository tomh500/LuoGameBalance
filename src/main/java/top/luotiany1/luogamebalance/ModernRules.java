package top.luotiany1.luogamebalance;

/** Pure pricing rules shared by previews and transactions. */
final class ModernRules {
    private ModernRules() {}

    static int anvilCost(int vanilla, long priorWork, int minimum, int maximum, int divisor, int historyCap) {
        long operation = Math.max(1, (long) vanilla - priorWork);
        long discounted = (operation + divisor - 1) / divisor;
        return (int) Math.clamp(discounted + Math.min(historyCap, priorWork), minimum, maximum);
    }

    static int serviceCost(int base, int weight, int enchantmentLevels, int historyPrice, int history) {
        return (int) Math.min(Integer.MAX_VALUE, (long) base + (long) weight * enchantmentLevels
                + (long) historyPrice * history);
    }

    static int nextHistory(int old, int cap) {
        return (int) Math.min(cap, (long) old + 1);
    }
}
