package legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.border.IBorderListener;
import legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Members of the 1.12.2 worklist (shim gaps by number of mods) that run without a world. */
class ShimGaps1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aScriptLiquidGoesToAFluidStackAndBack() {
        Fluid fluid = new Fluid("shimgaps_oil", null, null);
        ILiquidStack liquid = CraftTweakerMC.getILiquidStack(new FluidStack(fluid, 250));
        assertEquals("shimgaps_oil", liquid.getName());
        assertEquals(250, liquid.getAmount());
        FluidStack back = CraftTweakerMC.getLiquidStack(liquid);
        assertSame(fluid, back.getFluid());
        assertEquals(250, back.amount);
        assertEquals(40, CraftTweakerMC.getLiquidStack(liquid.withAmount(40)).amount);
        assertEquals(250, liquid.getAmount(), "the first liquid keeps its amount");
        assertNull(CraftTweakerMC.getLiquidStack(null));
        assertNull(CraftTweakerMC.getILiquidStack(null));
    }

    @Test
    void anIngredientWithoutItemsIsNotTheEmptySlot() {
        assertSame(Ingredient.EMPTY, CraftTweakerMC.getIngredient(null));
        Ingredient none = CraftTweakerMC.getIngredient(CraftTweakerMC.getILiquidStack(new FluidStack(new Fluid("shimgaps_gas", null, null), 1)));
        assertFalse(none.apply(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY));
    }

    @Test
    void borderListenersHearTheModernBorder() {
        var modern = new net.minecraft.world.level.border.WorldBorder();
        WorldBorder border = WorldBorder.mcc$of(modern);
        List<String> heard = new ArrayList<>();
        IBorderListener listener = new IBorderListener() {
            @Override public void onSizeChanged(WorldBorder b, double size) { heard.add("size " + size); }
            @Override public void onTransitionStarted(WorldBorder b, double from, double to, long time) { heard.add("move " + from + " " + to + " " + time); }
            @Override public void onCenterChanged(WorldBorder b, double x, double z) { heard.add("center " + x + " " + z); }
            @Override public void onWarningTimeChanged(WorldBorder b, int time) { heard.add("time " + time); }
            @Override public void onWarningDistanceChanged(WorldBorder b, int distance) { heard.add("distance " + distance); }
            @Override public void onDamageAmountChanged(WorldBorder b, double amount) { heard.add("damage " + amount); }
            @Override public void onDamageBufferChanged(WorldBorder b, double size) { heard.add("buffer " + size); }
        };
        border.addListener(listener);
        border.addListener(listener);
        assertEquals(List.of(listener), border.getListeners());
        modern.setSize(100);
        modern.lerpSizeBetween(100, 50, 1000);
        border.setCenter(3, 4);
        border.setWarningTime(7);
        border.setWarningDistance(8);
        border.setDamageAmount(0.5);
        border.setDamageBuffer(2);
        assertEquals(List.of("size 100.0", "move 100.0 50.0 1000", "center 3.0 4.0", "time 7", "distance 8", "damage 0.5", "buffer 2.0"), heard);
        border.removeListener(listener);
        modern.setSize(10);
        assertEquals(7, heard.size());
        assertTrue(border.getListeners().isEmpty());
    }

    @Test
    void aWorldInfoWithoutALevelKeepsItsBorder() {
        WorldInfo info = new WorldInfo(new NBTTagCompound());
        assertEquals(6.0E7D, info.getBorderSize());
        info.setBorderSize(500);
        assertEquals(0, info.getBorderLerpTarget(), "1.12.2: a field of its own, 0 until a move is set");
        info.getBorderCenterX(12.0D);
        info.getBorderCenterZ(-8.0D);
        info.setBorderLerpTarget(80);
        info.setBorderLerpTime(4000L);
        info.setBorderSafeZone(1);
        info.setBorderDamagePerBlock(0.4);
        info.setBorderWarningDistance(9);
        info.setBorderWarningTime(11);
        for (WorldInfo other : List.of(new WorldInfo(info), new WorldInfo(info.cloneNBTCompound(null)))) {
            assertEquals(500, other.getBorderSize());
            assertEquals(12, other.getBorderCenterX());
            assertEquals(-8, other.getBorderCenterZ());
            assertEquals(80, other.getBorderLerpTarget());
            assertEquals(4000L, other.getBorderLerpTime());
            assertEquals(1, other.getBorderSafeZone());
            assertEquals(0.4, other.getBorderDamagePerBlock());
            assertEquals(9, other.getBorderWarningDistance());
            assertEquals(11, other.getBorderWarningTime());
        }
    }

    @Test
    void aCopiedWorldInfoIsItsOwn() {
        WorldInfo info = new WorldInfo(new NBTTagCompound());
        info.setMapFeaturesEnabled(false);
        info.setAllowCommands(true);
        info.setServerInitialized(true);
        info.setSaveVersion(7);
        info.setCleanWeatherTime(40);
        info.setDifficultyLocked(true);
        WorldInfo copy = new WorldInfo(info);
        assertFalse(copy.isMapFeaturesEnabled());
        assertTrue(copy.areCommandsAllowed());
        assertTrue(copy.isInitialized());
        assertEquals(7, copy.getSaveVersion());
        assertEquals(0, copy.getCleanWeatherTime(), "1.12.2's copy constructor leaves it out");
        assertTrue(copy.isDifficultyLocked());
        assertSame(info.getGameRulesInstance(), copy.getGameRulesInstance());
        copy.setWorldTime(500L);
        assertEquals(0L, info.getWorldTime());
    }
}
