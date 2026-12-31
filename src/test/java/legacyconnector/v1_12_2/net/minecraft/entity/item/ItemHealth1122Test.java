package legacyconnector.v1_12_2.net.minecraft.entity.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** 1.12.2's item health is a private field, which mods reach by reflection. */
class ItemHealth1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void theFieldIsTheItemsHealth() throws ReflectiveOperationException {
        var modern = new ItemEntity(EntityType.ITEM, BlocksLevel.of(Map.of()));
        var view = new EntityItem(modern);
        var field = ReflectionCompat.getDeclaredField(EntityItem.class, "health");
        ReflectionCompat.setAccessible(field, true);
        var own = ItemEntity.class.getDeclaredField("health");
        own.setAccessible(true);
        assertEquals(5, ReflectionCompat.getInt(field, view));
        own.setInt(modern, 3);
        assertEquals(3, ReflectionCompat.getInt(field, view));
        ReflectionCompat.setInt(field, view, 1);
        assertEquals(1, own.getInt(modern));
        var tag = new NBTTagCompound();
        view.writeEntityToNBT(tag);
        assertEquals(1, tag.getShort("Health"));
    }
}
