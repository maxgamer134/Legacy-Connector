package legacyconnector.v1_12_2.net.minecraftforge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.TimeValues;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Property;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.NoteBlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLOutboundHandler.OutboundTarget;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of Forge 1.12.2's own classes that the layer had otherwise, read from Forge's bytecode. */
class ForgeAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aSettingIsItsDefaultByWhatItSays() {
        Property number = new Property("p", "1.0", Property.Type.DOUBLE), flag = new Property("p", "TRUE", Property.Type.BOOLEAN);
        number.set("1");
        flag.set("true");
        assertTrue(number.isDefault());
        assertTrue(flag.isDefault());
        number.set("2");
        assertFalse(number.isDefault());
        number.set("none");
        assertFalse(number.isDefault());
        assertFalse(new Property("p", "NaN", Property.Type.DOUBLE).isDefault());
        Property list = new Property("p", new String[] {"1", "2"}, Property.Type.DOUBLE);
        list.set(new String[] {"1.0", "2.0"});
        assertTrue(list.isDefault());
        list.set(new String[] {"1.0"});
        assertFalse(list.isDefault());
    }

    @Test
    void limitsTheWrongWayRoundGiveTheDefault() {
        var config = new legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration();
        assertEquals(5F, config.getFloat("a", "c", 5F, 10F, 1F, ""));
        assertEquals(10F, config.getFloat("b", "c", 50F, 1F, 10F, ""));
    }

    @Test
    void aFluidHasItsNameOnlyWhenItIsTheRegisteredOne() {
        Fluid first = new Fluid("answers_named", null, null), second = new Fluid("answers_named", null, null);
        assertNull(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluidName(first));
        legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.registerFluid(first);
        assertEquals("answers_named", legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluidName(first));
        assertNull(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluidName(second));
    }

    @Test
    void whatIsNoIngredientIsNone() {
        assertNull(legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(null));
        assertNull(legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(5));
        assertNotNull(legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient("plankWood"));
        assertSame(legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient.EMPTY, legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.mcc$ingredient(null));
    }

    @Test
    void aDecorationKeepsThePlaceItWasMadeWith() {
        var random = new java.util.Random(1);
        var placed = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.DecorateBiomeEvent.Post(null, random, new BlockPos(-74, 15, 64));
        assertEquals(new BlockPos(-74, 15, 64), placed.getPos());
        assertEquals(new legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos(-5, 4), placed.getChunkPos());
        assertEquals(new BlockPos(-80, 0, 64), new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.DecorateBiomeEvent.Post(null, random,
                new legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos(-5, 4)).getPos());
    }

    @Test
    void aSettingKnowsItsNamesAndItsKind() {
        String[] values = {"a", "b"}, shown = {"A", "B"};
        assertArrayEquals(values, new Property("p", "a", Property.Type.STRING, values).getValidValuesDisplay());
        assertArrayEquals(new String[0], new Property("p", values, Property.Type.STRING).getValidValuesDisplay());
        Property named = new Property("p", "a", Property.Type.STRING, values, shown);
        assertArrayEquals(values, named.getValidValuesDisplay(), "the names given here were never kept");
        assertArrayEquals(shown, named.setValidValuesDisplay(shown).getValidValuesDisplay());
        assertEquals("p", named.getLanguageKey());
        assertEquals("key", new Property("p", "a", Property.Type.STRING, values, shown, "key").getLanguageKey());
        Property number = new Property("p", "1", Property.Type.INTEGER), numbers = new Property("p", new String[] {"1", "2"}, Property.Type.INTEGER);
        assertFalse(number.isIntList());
        assertTrue(numbers.isIntList());
        assertFalse(numbers.isDoubleList());
        assertFalse(new Property("p", new String[0], Property.Type.STRING).isBooleanList());
        assertTrue(new Property("p", new String[0], Property.Type.BOOLEAN).isBooleanList());
    }

    @Test
    void aTankShowsWhatItIsNow() {
        FluidTank tank = new FluidTank(1000) {
            @Override
            public boolean canFillFluidType(FluidStack fluid) {
                return false;
            }
        };
        var shown = tank.getTankProperties();
        assertSame(shown, tank.getTankProperties());
        assertFalse(shown[0].canFillFluidType(null));
        tank.setCapacity(50);
        tank.setCanDrain(false);
        assertEquals(50, shown[0].getCapacity());
        assertFalse(shown[0].canDrain());
    }

    /** By the material of its block: molten metals of a mod with a block of their own material sound as water does. */
    @Test
    void aFluidSoundsAsItsBlock() {
        ResourceLocation still = new ResourceLocation("a:b");
        Fluid hot = new Fluid("hot_answers", still, still).setTemperature(2000);
        assertSame(SoundEvents.ITEM_BUCKET_FILL, hot.getFillSound());
        assertSame(SoundEvents.ITEM_BUCKET_EMPTY, hot.getEmptySound());
        Fluid cold = new Fluid("cold_answers", still, still).setBlock(Blocks.LAVA);
        assertSame(SoundEvents.ITEM_BUCKET_FILL_LAVA, cold.getFillSound());
        assertSame(SoundEvents.ITEM_BUCKET_EMPTY_LAVA, cold.getEmptySound());
    }

    @Test
    void theOrderOfTheTargets() {
        assertEquals("NOWHERE DISPATCHER REPLY PLAYER ALL DIMENSION ALLAROUNDPOINT TRACKING_POINT TRACKING_ENTITY TOSERVER",
                Arrays.stream(OutboundTarget.values()).map(Enum::name).collect(Collectors.joining(" ")));
        assertEquals("NOWHERE DISPATCHER REPLY PLAYER ALL DIMENSION ALLAROUNDPOINT TOSERVER",
                Arrays.stream(legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler.OutboundTarget.values()).map(Enum::name).collect(Collectors.joining(" ")));
    }

    @Test
    void onlyTheLastNoteIsHigh() {
        for (int[] note : new int[][] {{0, 0}, {11, 0}, {12, 1}, {23, 1}, {24, 2}, {30, 1}}) {
            assertEquals(note[1], new NoteBlockEvent.Play(null, BlockPos.ORIGIN, null, note[0], 0).getOctave().ordinal(), "note " + note[0]);
            assertEquals(note[1], new legacyconnector.v1_7_10.net.minecraftforge.event.world.NoteBlockEvent.Play(null, 0, 0, 0, 0, note[0], 0).getOctave().ordinal(), "note " + note[0]);
        }
    }

    @Test
    void valuesOfAnAnimationAreEqualByNumber() {
        assertEquals(new TimeValues.ConstValue(2), new TimeValues.ConstValue(2));
        assertEquals(new TimeValues.VariableValue(2).hashCode(), new TimeValues.VariableValue(2).hashCode());
        assertNotEquals(new TimeValues.VariableValue(2), new TimeValues.VariableValue(3));
        assertNotEquals(new TimeValues.VariableValue(2), new TimeValues.ConstValue(2));
    }
}
