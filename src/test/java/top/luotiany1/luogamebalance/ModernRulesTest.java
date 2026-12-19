package top.luotiany1.luogamebalance;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ModernRulesTest {
    @Test void costsStayWithinVanillaAndHaveABoundedHistory() {
        assertEquals(3, ModernRules.anvilCost(5, 0, 1, 15, 2, 2));
        assertEquals(5, ModernRules.anvilCost(68, 63, 1, 15, 2, 2));
        assertEquals(15, ModernRules.anvilCost(100, 8, 1, 15, 2, 2));
        for (int vanilla = 1; vanilla <= 256; vanilla++)
            for (int history = 0; history < vanilla; history++)
                assertTrue(ModernRules.anvilCost(vanilla, history, 1, 15, 2, 2) <= Math.min(15, vanilla));
    }
    @Test void servicesAndHistoryAreBounded() {
        assertEquals(80, ModernRules.serviceCost(40, 8, 5, 4, 0));
        assertEquals(68, ModernRules.serviceCost(20, 6, 8, 4, 0));
        assertEquals(Integer.MAX_VALUE, ModernRules.serviceCost(40, 8, Integer.MAX_VALUE, 4, Integer.MAX_VALUE));
        assertEquals(1, ModernRules.nextHistory(0, 2));
        assertEquals(2, ModernRules.nextHistory(Integer.MAX_VALUE, 2));
    }
    @Test void xpRoundTripsBoundariesAndLargeBalances() {
        for (int points : new int[]{0, 6, 7, 351, 352, 393, 394, 1506, 1507, 1628, 1000000, Integer.MAX_VALUE - 1}) {
            int level = Xp.levelFor(points);
            assertTrue(Xp.atLevel(level) <= points);
            assertTrue((long) Xp.atLevel(level) + Xp.toNext(level) > points);
        }
    }
}
