package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's barrel with an item handler of its own, under the game's barrel type: hoppers and pipes get that handler, other barrels the game's. */
class BorrowedTypeTiles1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sorter extends BarrelBlockEntity implements ICapabilityProvider {
        final ItemStackHandler filtered = new ItemStackHandler(3);

        Sorter() {
            super(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            if (cap == (Object) ForgeCapabilities.ITEM_HANDLER && side == Direction.UP) return LazyOptional.of(() -> filtered).cast();
            return LazyOptional.empty();
        }
    }

    private static IItemHandler asked(BarrelBlockEntity be, Direction side) {
        return Capabilities.ItemHandler.BLOCK.getCapability(null, be.getBlockPos(), be.getBlockState(), be, side);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theModsOwnHandlerComesBeforeTheGames() throws ReflectiveOperationException {
        var field = BlockCapability.class.getDeclaredField("providers");
        field.setAccessible(true);
        Map<Block, List<?>> providers = (Map<Block, List<?>>) field.get(Capabilities.ItemHandler.BLOCK);
        List<?> before = providers.remove(Blocks.BARREL); // another test's
        try {
            RegisterCapabilitiesEvent event = Allocated.of(RegisterCapabilitiesEvent.class);
            BorrowedTypeTiles1201.provide(event, BlockEntityType.BARREL);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BlockEntityType.BARREL, (barrel, side) -> new InvWrapper(barrel));
            Sorter sorter = new Sorter();
            assertSame(sorter.filtered, asked(sorter, Direction.UP));
            assertInstanceOf(InvWrapper.class, asked(sorter, Direction.DOWN), "no answer of its own: the container, as Forge's hopper did");
            BarrelBlockEntity plain = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
            assertNull(BorrowedTypeTiles1201.own(plain));
            assertInstanceOf(InvWrapper.class, asked(plain, Direction.UP));
        } finally {
            if (before == null) providers.remove(Blocks.BARREL);
            else providers.put(Blocks.BARREL, before);
        }
    }
}
