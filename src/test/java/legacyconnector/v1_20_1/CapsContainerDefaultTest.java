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
    }

    @Test
    void onlyASuperCallNamingBlockEntitySkipsTheUnsidedWrapper() {
        Box box = new Box(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        Class<?> wrapper = net.neoforged.neoforge.items.wrapper.InvWrapper.class;
        assertInstanceOf(wrapper, Caps1201.superGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null));
        assertInstanceOf(wrapper, Caps1201.blockEntityGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null));
        assertFalse(Caps1201.superBlockEntityGetCapability(box, ForgeCapabilities.ITEM_HANDLER, null).isPresent());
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
