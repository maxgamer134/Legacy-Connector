package legacyconnector.v1_7_10.net.minecraft.enchantment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The vanilla enchantments answer 1.7.10's own numbers. */
class VanillaEnchantmentsTest {
    /** Read from the 1.7.10 game's own objects: weight, type, levels, costs, and the ids {@code canApplyTogether} refuses. */
    private static final String GAME = """
            0 enchantment.protect.all w10 armor min1 max4 | 1-21 12-32 23-43 34-54 | [1, 3, 4]
            1 enchantment.protect.fire w5 armor min1 max4 | 10-22 18-30 26-38 34-46 | [0, 3, 4]
            2 enchantment.protect.fall w5 armor_feet min1 max4 | 5-15 11-21 17-27 23-33 | []
            3 enchantment.protect.explosion w2 armor min1 max4 | 5-17 13-25 21-33 29-41 | [0, 1, 4]
            4 enchantment.protect.projectile w5 armor min1 max4 | 3-18 9-24 15-30 21-36 | [0, 1, 3]
            5 enchantment.oxygen w2 armor_head min1 max3 | 10-40 20-50 30-60 | []
            6 enchantment.waterWorker w2 armor_head min1 max1 | 1-41 | []
            7 enchantment.thorns w1 armor_torso min1 max3 | 10-61 30-71 50-81 | []
            16 enchantment.damage.all w10 weapon min1 max5 | 1-21 12-32 23-43 34-54 45-65 | [17, 18]
            17 enchantment.damage.undead w5 weapon min1 max5 | 5-25 13-33 21-41 29-49 37-57 | [16, 18]
            18 enchantment.damage.arthropods w5 weapon min1 max5 | 5-25 13-33 21-41 29-49 37-57 | [16, 17]
            19 enchantment.knockback w5 weapon min1 max2 | 5-61 25-71 | []
            20 enchantment.fire w2 weapon min1 max2 | 10-61 30-71 | []
            21 enchantment.lootBonus w2 weapon min1 max3 | 15-61 24-71 33-81 | [33]
            32 enchantment.digging w10 digger min1 max5 | 1-61 11-71 21-81 31-91 41-101 | []
            33 enchantment.untouching w1 digger min1 max1 | 15-61 | [35]
            34 enchantment.durability w5 breakable min1 max3 | 5-61 13-71 21-81 | []
            35 enchantment.lootBonusDigger w2 digger min1 max3 | 15-61 24-71 33-81 | [33]
            48 enchantment.arrowDamage w10 bow min1 max5 | 1-16 11-26 21-36 31-46 41-56 | []
            49 enchantment.arrowKnockback w2 bow min1 max2 | 12-37 32-57 | []
            50 enchantment.arrowFire w2 bow min1 max1 | 20-50 | []
            51 enchantment.arrowInfinite w1 bow min1 max1 | 20-50 | []
            61 enchantment.lootBonusFishing w2 fishing_rod min1 max3 | 15-61 24-71 33-81 | [33]
            62 enchantment.fishingSpeed w2 fishing_rod min1 max3 | 15-61 24-71 33-81 | []
            """;

    @Test
    void repeatedBookRegistrationDoesNotAccumulateReferences() throws ReflectiveOperationException {
        var field = Enchantment.class.getDeclaredField("BOOK_LIST");
        assertEquals(List.class, field.getType());
        field.setAccessible(true);
        var compatibilityList = (List<?>) field.get(null);
        var before = new ArrayList<>(compatibilityList);
        var books = Enchantment.enchantmentsBookList.clone();
        Enchantment.addToBookList(Enchantment.sharpness);
        Enchantment.addToBookList(Enchantment.sharpness);
        org.junit.jupiter.api.Assertions.assertArrayEquals(books, Enchantment.enchantmentsBookList);
        assertEquals(before, field.get(null));
    }

    @Test
    void allAnswerWhatTheGameDid() {
        try (var own = new org.kylebeep.legacyconnector.EmptiedForTest().from(Enchantment.enchantmentsList, 63)) {
            theyAnswer();
        }
    }

    private static void theyAnswer() {
        for (String line : GAME.lines().toList()) {
            int id = Integer.parseInt(line.substring(0, line.indexOf(' ')));
            Enchantment e = Enchantment.enchantmentsList[id];
            var costs = new java.util.StringJoiner(" ");
            for (int l = 1; l <= e.getMaxLevel(); l++) costs.add(e.getMinEnchantability(l) + "-" + e.getMaxEnchantability(l));
            List<Integer> refused = new ArrayList<>();
            for (Enchantment o : Enchantment.enchantmentsList) if (o != null && o != e && !e.canApplyTogether(o)) refused.add(o.effectId);
            assertEquals(line, id + " " + e.getName() + " w" + e.getWeight() + " " + e.type + " min" + e.getMinLevel() + " max" + e.getMaxLevel() + " | " + costs + " | " + refused);
        }
    }
}
