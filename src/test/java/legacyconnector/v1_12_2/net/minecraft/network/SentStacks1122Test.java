package legacyconnector.v1_12_2.net.minecraft.network;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** A stack in a mod's own message: the original's bytes, whichever of FML's helper and the game's buffer wrote them, and nothing of a newer stack lost. */
class SentStacks1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static NBTTagCompound tag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", "v");
        return tag;
    }

    private interface Writer {
        void write(ByteBuf to, ItemStack stack) throws Exception;
    }

    private interface Reader {
        ItemStack read(ByteBuf from) throws Exception;
    }

    private static final Writer[] WRITERS = {ByteBufUtils::writeItemStack, (to, stack) -> new PacketBuffer(to).writeItemStack(stack)};
    private static final Reader[] READERS = {ByteBufUtils::readItemStack, from -> new PacketBuffer(from).readItemStack()};

    private static void crosses(net.minecraft.world.item.ItemStack modern) throws Exception {
        for (int w = 0; w < 2; w++) for (int r = 0; r < 2; r++) {
            ByteBuf buffer = Unpooled.buffer();
            WRITERS[w].write(buffer, Stacks1122.fromModern(modern.copy()));
            buffer.writeInt(77);
            var back = Stacks1122.toModern(READERS[r].read(buffer));
            assertTrue(net.minecraft.world.item.ItemStack.matches(modern, back), w + " " + r + ": " + modern + " " + modern.getComponentsPatch() + " / " + back + " " + back.getComponentsPatch());
            assertEquals(77, buffer.readInt(), "nothing left over");
        }
    }

    @Test
    void theBytesAreTheOriginals() throws Exception {
        ItemStack stack = new ItemStack(Items.STICK, 3, 4);
        stack.setTagCompound(tag());
        ByteBuf expected = Unpooled.buffer();
        expected.writeShort(Item.getIdFromItem(Items.STICK)).writeByte(3).writeShort(4);
        net.minecraft.nbt.NbtIo.write(tag().mcc$modern(), new ByteBufOutputStream(expected));
        for (Writer writer : WRITERS) {
            ByteBuf out = Unpooled.buffer();
            writer.write(out, stack);
            assertEquals(expected, out);
        }
        for (Reader reader : READERS) {
            ItemStack back = reader.read(expected.duplicate());
            assertSame(Items.STICK, back.getItem());
            assertEquals(3, back.getCount());
            assertEquals(4, back.getItemDamage());
            assertEquals(tag(), back.getTagCompound());
        }
    }

    @Test
    void nothingOfANewerStackIsLost() throws Exception {
        var shard = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ECHO_SHARD, 7);
        crosses(shard);
        shard.set(DataComponents.CUSTOM_NAME, Component.literal("Red").withStyle(net.minecraft.ChatFormatting.RED));
        shard.set(DataComponents.MAX_STACK_SIZE, 16);
        crosses(shard);
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DEEPSLATE_IRON_ORE, 2));
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_STAIRS, 2));
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE_STAIRS, 2));
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD);
        sword.setDamageValue(40);
        crosses(sword);
    }

    /** Slots of mods hold more than a byte counts: 200 came back as -56, and 256 as nothing. */
    @Test
    void aCountOverAByteArrives() throws Exception {
        for (int count : new int[] {1, 127, 128, 200, 256, 100000}) {
            crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, count));
            crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ECHO_SHARD, count));
        }
        ByteBuf buffer = Unpooled.buffer();
        ByteBufUtils.writeItemStack(buffer, Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 200)));
        assertNull(ByteBufUtils.readItemStack(buffer).getTagCompound(), "the mod sees no tag of ours");
    }

    @Test
    void theExtraKeyIsTakenOutAgain() throws Exception {
        ItemStack ore = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DEEPSLATE_IRON_ORE));
        ByteBuf buffer = Unpooled.buffer();
        ByteBufUtils.writeItemStack(buffer, ore);
        assertNull(ByteBufUtils.readItemStack(buffer).getTagCompound());
        ore.setTagCompound(tag());
        ByteBufUtils.writeItemStack(buffer.clear(), ore);
        assertEquals(tag(), ByteBufUtils.readItemStack(buffer).getTagCompound());
        assertEquals(tag(), ore.getTagCompound(), "the sender's own is left alone");
    }

    /** What an item hides of its tag stays hidden. */
    @Test
    void aHiddenTagIsNotSent() {
        Item item = new Item() {
            @Override
            public NBTTagCompound getNBTShareTag(ItemStack stack) {
                return null;
            }
        };
        ItemStack stack = new ItemStack(item);
        NBTTagCompound secret = tag();
        secret.setTag("display", new NBTTagCompound());
        secret.getCompoundTag("display").setString("Name", "Secret");
        stack.setTagCompound(secret);
        ByteBuf buffer = Unpooled.buffer();
        new PacketBuffer(buffer).writeItemStack(stack);
        assertFalse(buffer.toString(java.nio.charset.StandardCharsets.UTF_8).contains("Secret"));
        assertFalse(buffer.toString(java.nio.charset.StandardCharsets.UTF_8).contains("components"));
    }
}
