package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge's {@code BaseContainerBlockEntity.getCapability} answered items with an unsided wrapper; {@code BlockEntity.getCapability} below it did not. A
 * super call naming {@code BlockEntity} (a mixin that gives a mod's container its own faces) must not get the wrapper, every other lookup does.
 */
class CapsContainerDefaultTest {
    private static BlockEntityType<Box> boxType;
    private static BlockEntityType<ModChest> chestType;

    static class Box extends BaseContainerBlockEntity {
        private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);

        Box(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
            super(boxType, pos, state);
        }

        @Override
        protected Component getDefaultName() {
            return Component.literal("box");
        }

        @Override
        protected NonNullList<ItemStack> getItems() {
            return items;
        }

        @Override
        protected void setItems(NonNullList<ItemStack> items) {
            this.items = items;
        }

        @Override
        protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
            return null;
        }

        @Override
        public int getContainerSize() {
            return items.size();
        }
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        // the type stays in the registry for the tests after this one: on a block none of them asks about
        boxType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("capsdefaulttest", "box"),
                BlockEntityType.Builder.of(Box::new, Blocks.STRUCTURE_VOID).build(null));
        chestType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("capsdefaulttest", "chest"),
                BlockEntityType.Builder.of(ModChest::new, Blocks.STRUCTURE_VOID, Blocks.CHEST).build(null));
    }

    @Test
    void onlyASuperCallNamingBlockEntitySkipsTheUnsidedWrapper() {
        Box box = new Box(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        Class<?> wrapper = net.neoforged.neoforge.items.wrapper.InvWrapper.class;
        assertInstanceOf(wrapper, Caps1201.superGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null));
        assertInstanceOf(wrapper, Caps1201.blockEntityGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null));
        assertFalse(Caps1201.superBlockEntityGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).isPresent());
    }

    /** Forge's container kept one handle and ended it in {@code invalidateCaps()}: a pipe that keeps it hears that the container is gone. */
    @Test
    void theHandleOfAContainerEndsWithIt() {
        Box box = new Box(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        var handle = Caps1201.getCapability(box, ForgeCapabilities.ITEM_HANDLER, null);
        org.junit.jupiter.api.Assertions.assertSame(handle, Caps1201.getCapability(box, ForgeCapabilities.ITEM_HANDLER, null));
        boolean[] told = {false};
        handle.addListener(h -> told[0] = true);
        Caps1201.invalidate(box);
        org.junit.jupiter.api.Assertions.assertTrue(told[0]);
        assertFalse(handle.isPresent());
        org.junit.jupiter.api.Assertions.assertTrue(Caps1201.getCapability(box, ForgeCapabilities.ITEM_HANDLER, null).isPresent());
    }

    @Test
    void theHandlesOfTheGamesOwnContainersEndToo() {
        var barrel = new net.minecraft.world.level.block.entity.BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        java.util.function.Supplier<Object> asked = () -> new net.neoforged.neoforge.items.wrapper.InvWrapper(barrel);
        var handle = Caps1201.handed(barrel, ForgeCapabilities.ITEM_HANDLER, null, true, asked);
        org.junit.jupiter.api.Assertions.assertSame(handle, Caps1201.handed(barrel, ForgeCapabilities.ITEM_HANDLER, null, true, asked));
        Object[] next = {null};
        handle.addListener(h -> next[0] = Caps1201.handed(barrel, ForgeCapabilities.ITEM_HANDLER, null, true, () -> null));
        Caps1201.invalidate(barrel);
        assertFalse(handle.isPresent());
        org.junit.jupiter.api.Assertions.assertSame(legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional.empty(), next[0], "its listener asks again");
    }

    /** A chest that becomes half of a double one hands out another inventory; a client's level is not told, so the block's state says it. */
    @Test
    void aChestsHandleEndsWhenItBecomesADouble() {
        var single = Blocks.CHEST.defaultBlockState();
        var chest = new net.minecraft.world.level.block.entity.ChestBlockEntity(BlockPos.ZERO, single);
        var handle = Caps1201.handed(chest, ForgeCapabilities.ITEM_HANDLER, null, true, Object::new);
        chest.setBlockState(single.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        var now = Caps1201.handed(chest, ForgeCapabilities.ITEM_HANDLER, null, true, Object::new);
        org.junit.jupiter.api.Assertions.assertNotSame(handle, now);
        assertFalse(handle.isPresent());
        org.junit.jupiter.api.Assertions.assertTrue(now.isPresent());
    }

    /** A mod's own chest. */
    static class ModChest extends net.minecraft.world.level.block.entity.ChestBlockEntity {
        ModChest(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
            super(chestType, pos, state);
        }
    }

    /** The handle a pipe keeps is good as long as the chest has the same other half, and ends when that comes or goes. */
    @Test
    void aModsChestAnswersForBothHalvesAndKeepsItsHandle() throws Exception {
        var type = net.minecraft.world.level.block.ChestBlock.TYPE;
        var single = Blocks.CHEST.defaultBlockState();
        var left = single.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.LEFT);
        var right = single.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
        BlockPos at = new BlockPos(3, 64, 3), beside = at.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left));
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, single));
        ModChest chest = new ModChest(at, single), other = new ModChest(beside, right);
        chest.setLevel(level);
        other.setLevel(level);
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder",
                new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        level.writes = true; // its block entities are asked
        level.tiles.put(at, chest);
        var field = net.minecraft.world.level.block.AbstractChestBlock.class.getDeclaredField("blockEntityType");
        field.setAccessible(true);
        Object was = field.get(Blocks.CHEST);
        java.util.function.Supplier<Object> ours = () -> chestType;
        org.kylebeep.legacyconnector.Allocated.set(Blocks.CHEST, net.minecraft.world.level.block.AbstractChestBlock.class, "blockEntityType", ours);
        try {
            var alone = Caps1201.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null);
            org.junit.jupiter.api.Assertions.assertEquals(27, slots(alone));
            org.junit.jupiter.api.Assertions.assertSame(alone, Caps1201.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null));

            level.put(at, left);
            level.put(beside, right);
            level.tiles.put(beside, other);
            chest.setBlockState(left);
            var both = Caps1201.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null);
            org.junit.jupiter.api.Assertions.assertEquals(54, slots(both));
            assertFalse(alone.isPresent());
            org.junit.jupiter.api.Assertions.assertSame(both, Caps1201.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null));

            level.put(at, single);
            level.put(beside, Blocks.AIR.defaultBlockState());
            level.tiles.remove(beside);
            chest.setBlockState(single);
            org.junit.jupiter.api.Assertions.assertEquals(27, slots(Caps1201.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null)));
            assertFalse(both.isPresent());
        } finally {
            org.kylebeep.legacyconnector.Allocated.set(Blocks.CHEST, net.minecraft.world.level.block.AbstractChestBlock.class, "blockEntityType", was);
        }
    }

    private static int slots(legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<?> handle) {
        return ((net.neoforged.neoforge.items.IItemHandler) handle.resolve().orElseThrow()).getSlots();
    }

    /** Another mod's block may answer with a new wrapper each time: every handle stays good until the block goes. */
    @Test
    void theHandlesOfAnotherModsBlockAllEndWithIt() {
        Box box = new Box(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        var first = Caps1201.handed(box, ForgeCapabilities.ENERGY, null, false, Object::new);
        var second = Caps1201.handed(box, ForgeCapabilities.ENERGY, null, false, Object::new);
        org.junit.jupiter.api.Assertions.assertNotSame(first, second);
        org.junit.jupiter.api.Assertions.assertTrue(first.isPresent() && second.isPresent());
        Caps1201.invalidate(box);
        assertFalse(first.isPresent() || second.isPresent());
        assertFalse(Caps1201.handed(box, ForgeCapabilities.ENERGY, null, false, () -> null).isPresent());
    }

    /** A block entity as the layer's mixin makes it: it carries its record itself. */
    static class HeldBox extends Box implements Caps1201.Holder1201 {
        private Object caps;

        HeldBox() {
            super(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        }

        @Override
        public Object legacyconnector$caps() {
            return caps;
        }

        @Override
        public void legacyconnector$caps(Object caps) {
            this.caps = caps;
        }
    }

    /** A container that keeps its items in the handler it makes, and nowhere else. */
    static class Crate extends HeldBox {
        int made;

        protected net.neoforged.neoforge.items.IItemHandler createUnSidedHandler() {
            made++;
            return new net.neoforged.neoforge.items.ItemStackHandler(3);
        }
    }

    @Test
    void aContainersOwnHandlerIsTheOneAskedAndKept() {
        Crate crate = new Crate();
        Object first = Caps1201.getCapability(crate, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        assertInstanceOf(net.neoforged.neoforge.items.ItemStackHandler.class, first);
        org.junit.jupiter.api.Assertions.assertSame(first, Caps1201.getCapability(crate, ForgeCapabilities.ITEM_HANDLER, net.minecraft.core.Direction.UP).orElse(null));
        org.junit.jupiter.api.Assertions.assertEquals(1, crate.made);
        assertInstanceOf(net.neoforged.neoforge.items.wrapper.InvWrapper.class, Caps1201.defaultUnSidedHandler(crate));
    }

    private static boolean freed(java.lang.ref.WeakReference<?> gone) throws InterruptedException {
        for (int i = 0; i < 50 && gone.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        return gone.get() == null;
    }

    private static java.lang.ref.WeakReference<?> askedAndDropped() {
        HeldBox box = new HeldBox();
        Object handler = Caps1201.getCapability(box, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        assertInstanceOf(net.neoforged.neoforge.items.wrapper.InvWrapper.class, handler);
        org.junit.jupiter.api.Assertions.assertSame(handler, Caps1201.getCapability(box, ForgeCapabilities.ITEM_HANDLER, null).orElse(null));
        return new java.lang.ref.WeakReference<>(box);
    }

    /** The wrapper refers to its container: a map of wrappers kept every container that was ever asked, with its level. */
    @Test
    void aContainerIsFreedAfterItWasAskedForItems() throws Exception {
        org.junit.jupiter.api.Assertions.assertTrue(freed(askedAndDropped()));
    }

    private static Object asking; // not captured by the listener, which the bus may hold on to

    private static java.lang.ref.WeakReference<?> gatheredAndDropped() {
        Object[] own = new Object[2]; // an object of a mod's own, which keeps its dispatcher as on Forge
        java.util.function.Consumer<legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent> attach = e -> {
            if (e.getObject() == asking) e.addCapability(ResourceLocation.fromNamespaceAndPath("capsdefaulttest", "own"), new Refers(asking));
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.start();
        asking = own;
        bus.addListener(legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent.class, attach);
        try {
            own[0] = Caps1201.gather(own, null);
            org.junit.jupiter.api.Assertions.assertNotNull(own[0]);
        } finally {
            bus.unregister(attach);
            asking = null;
        }
        return new java.lang.ref.WeakReference<>(own);
    }

    private record Refers(Object owner) implements legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider {
        @Override
        public <T> legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional<T> getCapability(
                legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability<T> cap, net.minecraft.core.Direction side) {
            return legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional.empty();
        }
    }

    @Test
    void anObjectOfAModIsFreedThoughItsProviderRefersToIt() throws Exception {
        org.junit.jupiter.api.Assertions.assertTrue(freed(gatheredAndDropped()));
    }
}
