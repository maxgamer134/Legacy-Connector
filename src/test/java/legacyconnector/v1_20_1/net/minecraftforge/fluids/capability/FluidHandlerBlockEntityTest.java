package legacyconnector.v1_20_1.net.minecraftforge.fluids.capability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@link FluidHandlerBlockEntity}: the tank is saved, offered on every side, and may be replaced by a subclass. */
class FluidHandlerBlockEntityTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Altar extends FluidHandlerBlockEntity {
        Altar() {
            super(BlockEntityType.CHEST);
            tank = new FluidTank(5000);
        }
    }

    @Test
    void aSubclassTankIsSavedAndOffered() {
        Altar altar = new Altar();
        assertEquals(BlockPos.ZERO, altar.getBlockPos());
        assertEquals(Blocks.CHEST, altar.getBlockState().getBlock());
        IFluidHandler handler = altar.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).resolve().orElseThrow();
        assertSame(altar.tank, handler);
        assertEquals(3000, handler.fill(new FluidStack(Fluids.WATER, 3000), IFluidHandler.FluidAction.EXECUTE));
        var tag = altar.saveWithoutMetadata(RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
        assertEquals("minecraft:water", tag.getStringOr("FluidName", ""), "Forge's keys, in the block entity's own tag");
        Altar read = new Altar();
        read.loadWithComponents(tag, RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
        assertEquals(3000, read.tank.getFluidAmount());
        // what earlier builds of the layer saved
        var earlier = new net.minecraft.nbt.CompoundTag();
        altar.tank.writeToNBT(RegistryAccess.EMPTY, earlier);
        Altar old = new Altar();
        old.loadWithComponents(earlier, RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
        assertEquals(3000, old.tank.getFluidAmount());
    }
}
