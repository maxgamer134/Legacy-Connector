package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.EnumSet;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureStrongholdPieces;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.7.10's private EnumHelper members, reached by reflection the way mods do. */
class EnumHelperReflectionTest {
    enum Made { A, B }

    enum Grown { A }

    enum Accessed { A }

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Method makeEnum() throws Exception {
        Method m = EnumHelper.class.getDeclaredMethod("makeEnum", Class.class, String.class, int.class, Class[].class, Object[].class);
        m.setAccessible(true);
        return m;
    }

    @Test
    void makeEnumBuildsAConstantWithoutAddingIt() throws Exception {
        Object made = makeEnum().invoke(null, Made.class, "C", 2, new Class<?>[0], new Object[0]);
        assertTrue(made instanceof Made);
        assertEquals("C", ((Made) made).name());
        assertEquals(2, ((Made) made).ordinal());
        assertEquals(2, Made.values().length);
        assertThrows(IllegalArgumentException.class, () -> Made.valueOf("C"));
    }

    @Test
    void replacedValuesArrayIsSeenByValuesAndValueOf() throws Exception {
        assertSame(Grown.A, Grown.valueOf("A")); // fills Class's constant cache
        Grown b = (Grown) makeEnum().invoke(null, Grown.class, "B", 1, new Class<?>[0], new Object[0]);
        Field values = Grown.class.getDeclaredField("$VALUES");
        values.setAccessible(true);
        EnumHelper.setFailsafeFieldValue(values, null, new Grown[] {Grown.A, b});
        Method clean = EnumHelper.class.getDeclaredMethod("cleanEnumCache", Class.class);
        clean.setAccessible(true);
        clean.invoke(null, Grown.class);
        assertEquals(2, Grown.values().length);
        assertSame(b, Grown.values()[1]);
        assertSame(b, Grown.valueOf("B"));
        assertTrue(EnumSet.allOf(Grown.class).contains(b));
    }

    @Test
    void addMethodsExtendShimEnums() {
        EnumSkyBlock sky = EnumHelper.addSkyBlock("TEST_SKY", 7);
        assertNotNull(sky);
        assertEquals(7, sky.defaultLightValue);
        assertSame(sky, EnumSkyBlock.valueOf("TEST_SKY"));
        assertSame(sky, EnumSkyBlock.values()[sky.ordinal()]);
        assertSame(sky, EnumHelper.addSkyBlock("TEST_SKY", 7));

        StructureStrongholdPieces.Stronghold.Door door = EnumHelper.addDoor("TEST_DOOR");
        assertNotNull(door);
        assertSame(door, StructureStrongholdPieces.Stronghold.Door.valueOf("TEST_DOOR"));
    }

    @Test
    void privateMembersAreThereWithForgesSignatures() throws Exception {
        assertNotNull(makeEnum());
        for (String name : new String[] {"reflectionFactory", "newConstructorAccessor", "newInstance", "newFieldAccessor", "fieldAccessorSet",
                "isSetup", "commonTypes"}) {
            assertNotNull(EnumHelper.class.getDeclaredField(name), name);
        }
        assertEquals(Class[][].class, EnumHelper.class.getDeclaredField("commonTypes").getType());
        assertNotNull(EnumHelper.class.getDeclaredMethod("setup"));
        assertNotNull(EnumHelper.class.getDeclaredMethod("blankField", Class.class, String.class));

        // Forge's own chain: newInstance.invoke(getConstructorAccessor(type, types), new Object[] {args})
        Method accessor = EnumHelper.class.getDeclaredMethod("getConstructorAccessor", Class.class, Class[].class);
        accessor.setAccessible(true);
        Field newInstance = EnumHelper.class.getDeclaredField("newInstance");
        newInstance.setAccessible(true);
        Object made = ((Method) newInstance.get(null)).invoke(accessor.invoke(null, Accessed.class, new Class<?>[0]),
                new Object[] {new Object[] {"Z", 5}});
        assertEquals("Z", ((Accessed) made).name());
        assertEquals(5, ((Accessed) made).ordinal());
        assertEquals(1, Accessed.values().length);
    }
}
