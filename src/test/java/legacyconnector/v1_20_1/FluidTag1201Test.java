package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A fluid a legacy mod saves into its block entity's own tag survives the id the game writes there, and has the keys Forge gave it. */
class FluidTag1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static FluidStack lava() {
        FluidStack lava = new FluidStack(Fluids.LAVA, 1234);
        CompoundTag data = new CompoundTag();
        data.putString("k", "v");
        lava.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return lava;
    }

    private static void same(FluidStack expected, FluidStack actual) {
        assertTrue(FluidStack.matches(expected, actual), expected + " " + expected.getComponentsPatch() + " / " + actual + " " + actual.getComponentsPatch());
    }

    @Test
    void theFluidSurvivesTheBlockEntitysOwnId() {
        CompoundTag tag = new CompoundTag();
        ForgeApi1201.fluidWriteToNBT(lava(), tag);
        assertEquals("minecraft:lava", tag.getStringOr("FluidName", ""));
        assertEquals(1234, tag.getIntOr("Amount", 0));
        assertEquals("v", tag.getCompoundOrEmpty("Tag").getStringOr("k", ""));
        assertFalse(tag.contains("id"));
        tag.putString("id", "m:tank");
        same(lava(), ForgeApi1201.fluidLoad(tag));
    }

    @Test
    void anEmptyStackClearsWhatTheTagSaid() {
        CompoundTag tag = ForgeApi1201.fluidWriteToNBT(lava(), new CompoundTag());
        ForgeApi1201.fluidWriteToNBT(FluidStack.EMPTY, tag);
        assertEquals("minecraft:empty", tag.getStringOr("FluidName", ""));
        assertEquals(0, tag.getIntOr("Amount", 0));
        assertTrue(ForgeApi1201.fluidLoad(tag).isEmpty());
        assertTrue(ForgeApi1201.fluidLoad(null).isEmpty());
        tag = new CompoundTag();
        tag.putString("id", "m:tank");
        tag.putInt("amount", 5);
        assertTrue(ForgeApi1201.fluidLoad(tag).isEmpty(), "the id of a block entity");
    }

    @Test
    void otherComponentsAndTheEarlierFormAreKept() {
        FluidStack named = lava();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("n"));
        same(named, ForgeApi1201.fluidLoad(ForgeApi1201.fluidWriteToNBT(named, new CompoundTag())));
        same(named, ForgeApi1201.fluidLoad((CompoundTag) named.save(RegistryAccess.EMPTY)));
    }

    @Test
    void aPlainTankWritesTheStackIntoTheTagItself() {
        FluidTank tank = new FluidTank(4000), back = new FluidTank(4000);
        tank.setFluid(lava());
        CompoundTag tag = ForgeApi1201.tankWrite(tank, new CompoundTag());
        assertEquals("minecraft:lava", tag.getStringOr("FluidName", ""));
        same(lava(), ForgeApi1201.tankRead(back, tag).getFluid());
        back.setFluid(FluidStack.EMPTY);
        same(lava(), ForgeApi1201.tankRead(back, tank.writeToNBT(RegistryAccess.EMPTY, new CompoundTag())).getFluid());
        assertTrue(ForgeApi1201.tankRead(back, new CompoundTag()).getFluid().isEmpty());
    }

    @Test
    void aTankWithItsOwnMethodIsAsked() {
        FluidTank own = new FluidTank(4000) {
            @Override
            public CompoundTag writeToNBT(HolderLookup.Provider registries, CompoundTag nbt) {
                nbt.putBoolean("own", true);
                return nbt;
            }
        };
        assertTrue(ForgeApi1201.tankWrite(own, new CompoundTag()).getBooleanOr("own", false));
    }

    /** Read and write are separate: a tank with only its own reading writes Forge's form and is still asked when it is read. */
    @Test
    void aTankWithOnlyItsOwnReadingIsAsked() {
        boolean[] asked = new boolean[1];
        FluidTank own = new FluidTank(4000) {
            @Override
            public FluidTank readFromNBT(HolderLookup.Provider registries, CompoundTag nbt) {
                asked[0] = true;
                return this;
            }
        };
        own.setFluid(lava());
        CompoundTag tag = ForgeApi1201.tankWrite(own, new CompoundTag());
        assertEquals("minecraft:lava", tag.getStringOr("FluidName", ""));
        ForgeApi1201.tankRead(own, tag);
        assertTrue(asked[0]);
    }

    /** Forge wrote the tank's field: a tank that shows another fluid than it holds saves the one it holds. */
    @Test
    void aTankSavesWhatItHoldsNotWhatItShows() {
        FluidTank shown = new FluidTank(4000) {
            @Override
            public FluidStack getFluid() {
                return new FluidStack(Fluids.WATER, 1);
            }
        };
        shown.setFluid(lava());
        assertEquals("minecraft:lava", ForgeApi1201.tankWrite(shown, new CompoundTag()).getStringOr("FluidName", ""));
        assertEquals(1234, ForgeApi1201.superTankWrite(shown, new CompoundTag()).getIntOr("Amount", 0));
    }

    @Test
    void aLaterStackDoesNotKeepTheComponentsOfAnEarlierOne() {
        FluidStack named = lava();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("n"));
        CompoundTag tag = ForgeApi1201.fluidWriteToNBT(named, new CompoundTag());
        ForgeApi1201.fluidWriteToNBT(lava(), tag);
        same(lava(), ForgeApi1201.fluidLoad(tag));
    }
}
