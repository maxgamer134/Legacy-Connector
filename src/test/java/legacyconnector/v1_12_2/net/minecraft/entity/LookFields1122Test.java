package legacyconnector.v1_12_2.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityLookHelper;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** 1.12.2's look helper kept what a mob looks at in private fields, which mods read by reflection. */
class LookFields1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var field = ReflectionCompat.getDeclaredField(EntityLookHelper.class, name);
        ReflectionCompat.setAccessible(field, true);
        return field;
    }

    private static Object read(EntityLookHelper helper, String name) throws ReflectiveOperationException {
        return ReflectionCompat.get(field(name), helper);
    }

    @Test
    void theGamesOwnLooksShowInTheFields() throws ReflectiveOperationException {
        var cow = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
        var look = new EntityLiving(cow) {}.getLookHelper();
        assertEquals(false, read(look, "isLooking"));
        cow.getLookControl().setLookAt(3.0D, 70.0D, -4.0D, 12.0F, 34.0F);
        assertEquals(true, read(look, "isLooking"));
        assertEquals(3.0D, read(look, "posX"));
        assertEquals(70.0D, read(look, "posY"));
        assertEquals(-4.0D, read(look, "posZ"));
        assertEquals(12.0F, read(look, "deltaLookYaw"));
        assertEquals(34.0F, read(look, "deltaLookPitch"));
        ReflectionCompat.set(field("posX"), look, 8.0D);
        assertEquals(8.0D, cow.getLookControl().getWantedX());
        assertEquals(8.0D, look.getLookPosX());
    }

    @Test
    void aModsOwnHelperKeepsItsValues() throws ReflectiveOperationException {
        var cow = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
        var look = new EntityLookHelper(new EntityLiving(cow) {}) {};
        look.setLookPosition(1.0D, 2.0D, 3.0D, 4.0F, 5.0F);
        cow.getLookControl().setLookAt(9.0D, 9.0D, 9.0D, 9.0F, 9.0F);
        assertEquals(1.0D, read(look, "posX"));
        assertEquals(5.0F, read(look, "deltaLookPitch"));
        assertEquals(true, read(look, "isLooking"));
    }
}
