package legacyconnector.v1_7_10.net.minecraft.network;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A stack or tag in a mod's own message: the original's bytes, whichever of FML's helper and the game's buffer wrote them, and nothing of a newer stack lost. */
class SentStacks1710Test {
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

    private static final Writer[] WRITERS = {ByteBufUtils::writeItemStack, (to, stack) -> new PacketBuffer(to).writeItemStackToBuffer(stack)};
    private static final Reader[] READERS = {ByteBufUtils::readItemStack, from -> new PacketBuffer(from).readItemStackFromBuffer()};

    /** Every writer with every reader. */
    private static void crosses(net.minecraft.world.item.ItemStack modern) throws Exception {
        for (int w = 0; w < 2; w++) for (int r = 0; r < 2; r++) {
            ByteBuf buffer = Unpooled.buffer();
            WRITERS[w].write(buffer, ItemStack.mcc$wrap(modern.copy()));
            buffer.writeInt(77);
            ItemStack back = READERS[r].read(buffer);
            assertTrue(net.minecraft.world.item.ItemStack.matches(modern, ItemStack.mcc$toModern(back)), w + " " + r + ": " + modern + " " + modern.getComponentsPatch() + " / "
                    + ItemStack.mcc$toModern(back) + " " + ItemStack.mcc$toModern(back).getComponentsPatch());
            assertEquals(77, buffer.readInt(), "nothing left over");
        }
    }

    @Test
    void theBytesAreTheOriginals() throws Exception {
        ItemStack stack = new ItemStack(Items.dye, 3, 4);
        stack.setTagCompound(tag());
        byte[] packed = CompressedStreamTools.compress(tag());
        ByteBuf expected = Unpooled.buffer();
        expected.writeShort(Item.getIdFromItem(Items.dye)).writeByte(3).writeShort(4).writeShort(packed.length).writeBytes(packed);
        for (Writer writer : WRITERS) {
            ByteBuf out = Unpooled.buffer();
            writer.write(out, stack);
            assertEquals(expected, out);
        }
        for (Reader reader : READERS) {
            ItemStack back = reader.read(expected.duplicate());
            assertSame(Items.dye, back.getItem());
            assertEquals(3, back.mcc$count());
            assertEquals(4, back.getItemDamage());
            assertEquals(tag(), back.getTagCompound());
        }
        ByteBuf none = Unpooled.buffer();
        ByteBufUtils.writeItemStack(none, null);
        assertEquals(2, none.readableBytes());
        assertNull(new PacketBuffer(none).readItemStackFromBuffer());
    }

    @Test
    void anUnpackedTagIsReadToo() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.write(tag().mcc$modern(), new java.io.DataOutputStream(bytes));
        ByteBuf old = Unpooled.buffer().writeShort(bytes.size()).writeBytes(bytes.toByteArray());
        assertEquals(tag(), ByteBufUtils.readTag(old.duplicate()));
        assertEquals(tag(), new PacketBuffer(old.duplicate()).readNBTTagCompoundFromBuffer());
        ByteBuf now = Unpooled.buffer();
        ByteBufUtils.writeTag(now, tag());
        assertEquals(tag(), new PacketBuffer(now).readNBTTagCompoundFromBuffer());
        new PacketBuffer(now.clear()).writeNBTTagCompoundToBuffer(tag());
        assertEquals(tag(), ByteBufUtils.readTag(now));
    }

    @Test
    void nothingOfANewerStackIsLost() throws Exception {
        var shard = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ECHO_SHARD, 7);
        crosses(shard);
        shard.set(DataComponents.CUSTOM_NAME, Component.literal("Red").withStyle(net.minecraft.ChatFormatting.RED));
        crosses(shard);
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DEEPSLATE_IRON_ORE, 2));
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_STAIRS, 2));
        crosses(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE_STAIRS, 2));
        crosses(net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.LUCK));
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
        ByteBufUtils.writeItemStack(buffer, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 200)));
        assertNull(ByteBufUtils.readItemStack(buffer).getTagCompound(), "the mod sees no tag of ours");
    }

    /** What the reader of a mod sees in the tag is what was in it. */
    @Test
    void theExtraKeyIsTakenOutAgain() throws Exception {
        ItemStack ore = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DEEPSLATE_IRON_ORE));
        ByteBuf buffer = Unpooled.buffer();
        ByteBufUtils.writeItemStack(buffer, ore);
        assertNull(ByteBufUtils.readItemStack(buffer).getTagCompound());
        ore.setTagCompound(tag());
        ByteBufUtils.writeItemStack(buffer.clear(), ore);
        assertEquals(tag(), ByteBufUtils.readItemStack(buffer).getTagCompound());
        assertEquals(tag(), ore.getTagCompound(), "the sender's own is left alone");
    }
}
