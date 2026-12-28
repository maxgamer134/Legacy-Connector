package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Forge 1.20.1's share tag through the network form of a stack: what the server's item writes is what the client's item reads. The item keeps
 * a value outside the stack's NBT, as a capability does (here a component with no 1.20.1 tag key), and hides one key from clients.
 */
class ShareTags1201Test {
    private static QuiverLike item;

    public static class QuiverLike extends Item {
        static int read = -1;

        QuiverLike() {
            super(new Properties().durability(10));
        }

        public CompoundTag getShareTag(ItemStack stack) {
            CompoundTag tag = ItemStackNbt.getTag(stack);
            tag = tag == null ? new CompoundTag() : tag.copy();
            tag.putInt("Ammo", stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 0));
            tag.remove("Secret");
            return tag;
        }

        public void readShareTag(ItemStack stack, CompoundTag tag) {
            ItemStackNbt.setTag(stack, tag);
            read = tag == null ? -1 : tag.getIntOr("Ammo", 0);
        }
    }

    /** The registries the codec writes ids of are marked as synced by the loader's registry setup, which a unit test does not run. */
    private static void synced(Registry<?> registry) throws ReflectiveOperationException {
        var field = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("sync");
        field.setAccessible(true);
        field.set(registry, true);
    }

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        if (BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        // without a game the current registries would be asked of the client
        MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(BuiltInRegistries.ITEM,
                BuiltInRegistries.DATA_COMPONENT_TYPE)));
        synced(BuiltInRegistries.ITEM);
        synced(BuiltInRegistries.DATA_COMPONENT_TYPE);
        ShareTags1201.hosted = c -> c == QuiverLike.class;
        item = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("sharetags", "quiver"), new QuiverLike());
    }

    @Test
    void theClientGetsWhatTheItemShares() {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        CompoundTag own = new CompoundTag();
        own.putString("Secret", "server only");
        own.putString("Colour", "red");
        ItemStackNbt.setTag(stack, own);
        ItemStack before = stack.copy();

        ItemStack sent = new ItemStack(stack.typeHolder(), 1, ShareTags1201.shared(stack, stack.getComponentsPatch()));
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), ConnectionType.OTHER);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, sent);
        ItemStack client = ShareTags1201.read(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));

        assertEquals(1, QuiverLike.read);
        CompoundTag tag = ItemStackNbt.getTag(client);
        assertEquals(1, tag.getIntOr("Ammo", 0));
        assertEquals("red", tag.getStringOr("Colour", ""));
        assertFalse(tag.contains("Secret"), "a key the item keeps off clients");
        assertEquals(before.getComponentsPatch(), stack.getComponentsPatch(), "the server's stack is not touched by sending it");
    }

    /** A mod's own packet: Forge's writeItem and readItem went through the same two methods. */
    @Test
    void aModsOwnPacketCarriesTheSharedTag() {
        ItemStack stack = new ItemStack(item);
        CompoundTag own = new CompoundTag();
        own.putString("Secret", "server only");
        own.putString("Colour", "red");
        ItemStackNbt.setTag(stack, own);

        var buf = new net.minecraft.network.FriendlyByteBuf(Unpooled.buffer());
        CompoundTag tag = ItemStackNbt.getTag(MiscCompat.readItem(MiscCompat.writeItem(buf, stack)));
        assertEquals("red", tag.getStringOr("Colour", ""));
        assertFalse(tag.contains("Secret"));

        ApiCompat.writeItemStack(buf, stack, false);
        CompoundTag whole = ItemStackNbt.getTag(MiscCompat.readItem(buf));
        assertEquals("server only", whole.getStringOr("Secret", ""));
    }

    @Test
    void otherItemsAreNotAsked() {
        ItemStack stack = new ItemStack(net.minecraft.world.item.Items.STICK);
        var patch = stack.getComponentsPatch();
        assertSame(patch, ShareTags1201.shared(stack, patch));
        assertSame(stack, ShareTags1201.read(stack));
    }
}
