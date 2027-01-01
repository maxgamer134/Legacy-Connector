package legacyconnector.v1_12_2.net.minecraftforge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockProperties;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.IStringSerializable;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.TimeValues;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.EmptyHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The members and names mods find on a few of Forge 1.12.2's types. */
class OldShapes1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** Set by the manager as a mod's {@code @CapabilityInject} field is. */
    public static Capability<ITimeValue> injected;

    @Test
    void aStatesPropertiesCanAllBeAsked() {
        Set<String> has = Arrays.stream(IBlockProperties.class.getDeclaredMethods()).map(java.lang.reflect.Method::getName).collect(Collectors.toSet());
        for (String name : ("addCollisionBoxToList collisionRayTrace doesSideBlockChestOpening getAmbientOcclusionLightValue getBlockFaceShape getBoundingBox getCollisionBoundingBox getMapColor "
                + "getOffset getPackedLightmapCoords getRenderType getSelectedBoundingBox hasComparatorInputOverride isTopSolid isTranslucent shouldSideBeRendered withMirror withRotation").split(" "))
            assertTrue(has.contains(name), name);
    }

    @Test
    void anEmptyHandlerTakesNothing() {
        assertFalse(EmptyHandler.INSTANCE.isItemValid(0, new ItemStack(Items.STICK)));
    }

    @Test
    void aCapabilityHasTheNameItsModKnows() throws Exception {
        CapabilityManager.INSTANCE.mcc$addInjection(ITimeValue.class.getName(), OldShapes1122Test.class.getField("injected"));
        CapabilityManager.INSTANCE.register(ITimeValue.class, null, () -> null);
        Capability<ITimeValue> made = CapabilityManager.INSTANCE.mcc$capability(ITimeValue.class);
        assertSame("net.minecraftforge.common.animation.ITimeValue", made.getName(), "interned, as Forge's");
        assertSame(made, injected);
    }

    @Test
    void aParameterValueHasAName() {
        assertEquals("speed", ((IStringSerializable) (Object) new TimeValues.ParameterValue("speed", name -> null)).getName());
    }
}
