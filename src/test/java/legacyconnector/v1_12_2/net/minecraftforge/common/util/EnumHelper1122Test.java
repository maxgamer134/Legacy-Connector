package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.EnumSet;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.Util;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraftforge.client.EnumHelperClient;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.EnhancedRuntimeException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2's EnumHelper and EnumHelperClient members, the private ones reached by reflection the way mods do. */
class EnumHelper1122Test {
    enum Made { A, B }

    enum Grown { A }

    enum Accessed { A }

    enum WithValue {
        A(1);

        final int value;

        WithValue(int value) {
            this.value = value;
        }
    }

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
    void valuesRewrittenThroughThePrivateHelpersAreSeen() throws Exception {
        assertSame(Grown.A, Grown.valueOf("A")); // fills Class's constant cache
        Grown b = (Grown) makeEnum().invoke(null, Grown.class, "B", 1, new Class<?>[0], new Object[0]);
        Field values = Grown.class.getDeclaredField("$VALUES");
        values.setAccessible(true);
        EnumHelper.setFailsafeFieldValue(values, null, new Grown[] {Grown.A, b});
        Method clean = EnumHelper.class.getDeclaredMethod("cleanEnumCache", Class.class);
        clean.setAccessible(true);
        clean.invoke(null, Grown.class);
        assertSame(b, Grown.valueOf("B"));
        assertTrue(EnumSet.allOf(Grown.class).contains(b));
    }

    @Test
    void privateMembersHaveForgesSignatures() throws Exception {
        for (String name : new String[] {"reflectionFactory", "newConstructorAccessor", "newInstance", "newFieldAccessor", "fieldAccessorSet",
                "isSetup", "commonTypes"}) {
            assertNotNull(EnumHelper.class.getDeclaredField(name), name);
        }
        assertEquals(Class[][].class, EnumHelper.class.getDeclaredField("commonTypes").getType());
        assertNotNull(EnumHelper.class.getDeclaredMethod("setup"));
        assertNotNull(EnumHelper.class.getDeclaredMethod("blankField", Class.class, String.class));
        assertNotNull(EnumHelper.class.getDeclaredMethod("addEnum", boolean.class, Class.class, String.class, Class[].class, Object[].class));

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

    @Test
    void newAddMethodsExtendTheShimEnums() {
        EnumSkyBlock sky = EnumHelper.addSkyBlock("TEST_SKY_1122", 7);
        assertNotNull(sky);
        assertEquals(7, sky.defaultLightValue);
        assertSame(sky, EnumSkyBlock.valueOf("TEST_SKY_1122"));
        assertSame(sky, EnumHelper.addSkyBlock("TEST_SKY_1122", 7));
        assertFalse(sky.mcc$stored());
        assertTrue(EnumSkyBlock.SKY.mcc$stored() && EnumSkyBlock.BLOCK.mcc$stored());

        RayTraceResult.Type hit = EnumHelper.addMovingObjectType("TEST_HIT_1122");
        assertSame(hit, RayTraceResult.Type.valueOf("TEST_HIT_1122"));
        EntityPlayer.SleepResult sleep = EnumHelper.addStatus("TEST_SLEEP_1122");
        assertSame(sleep, EntityPlayer.SleepResult.valueOf("TEST_SLEEP_1122"));
    }

    @Test
    void testEnumAcceptsMatchingConstructorsAndThrowsOtherwise() {
        assertDoesNotThrow(() -> EnumHelper.testEnum(WithValue.class, new Class<?>[] {int.class}));
        assertThrows(EnhancedRuntimeException.class, () -> EnumHelper.testEnum(WithValue.class, new Class<?>[] {String.class}));
        assertDoesNotThrow(() -> EnumHelper.testEnum(Made.class, new Class<?>[0]));
    }

    @Test
    void privateTestModeOnlyChecks() throws Exception {
        Method add = EnumHelper.class.getDeclaredMethod("addEnum", boolean.class, Class.class, String.class, Class[].class, Object[].class);
        add.setAccessible(true);
        assertNull(add.invoke(null, true, WithValue.class, null, new Class<?>[] {int.class}, null));
        assertEquals(1, WithValue.values().length);
        Object added = add.invoke(null, false, WithValue.class, "B", new Class<?>[] {int.class}, new Object[] {2});
        assertEquals(2, ((WithValue) added).value);
        assertSame(added, WithValue.valueOf("B"));
    }

    @Test
    void clientHelpersAddConstants() {
        GameType mode = EnumHelperClient.addGameType("TEST_MODE_1122", 77, "testmode", "tm");
        assertSame(mode, GameType.valueOf("TEST_MODE_1122"));
        GameSettings.Options toggle = EnumHelperClient.addOptions("TEST_TOGGLE_1122", "options.test", false, true);
        assertSame(toggle, GameSettings.Options.valueOf("TEST_TOGGLE_1122"));
        GameSettings.Options slider = EnumHelperClient.addOptions("TEST_SLIDER_1122", "options.slider", true, false, 0.0F, 10.0F, 1.0F);
        assertSame(slider, GameSettings.Options.valueOf("TEST_SLIDER_1122"));
        Util.EnumOS os = EnumHelperClient.addOS2("TEST_OS_1122");
        assertSame(os, Util.EnumOS.valueOf("TEST_OS_1122"));
    }
}
