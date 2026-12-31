package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** 1.12.2's armour durability table is a field of {@code ItemArmor}, which mods change by reflection. */
class ArmorTable1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theTableOfItemArmorDecidesDurability() throws ReflectiveOperationException {
        var field = ReflectionCompat.getDeclaredField(ItemArmor.class, "MAX_DAMAGE_ARRAY");
        ReflectionCompat.setAccessible(field, true);
        int[] table = (int[]) ReflectionCompat.get(field, null);
        assertArrayEquals(new int[] {13, 15, 16, 11}, table);
        var iron = ItemArmor.ArmorMaterial.IRON;
        assertEquals(165, iron.getDurability(EntityEquipmentSlot.HEAD));
        int head = table[3];
        try {
            table[3] = 100;
            assertEquals(1500, iron.getDurability(EntityEquipmentSlot.HEAD));
        } finally {
            table[3] = head;
        }
    }
}
