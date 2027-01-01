package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockHardenedClay;
import legacyconnector.v1_12_2.net.minecraft.block.BlockNetherrack;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.NettyCompressionDecoder;
import legacyconnector.v1_12_2.net.minecraft.network.NettyCompressionEncoder;
import legacyconnector.v1_12_2.net.minecraft.network.NetworkManager;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.ServerStatusResponse;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketKeepAlive;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.S26PacketMapChunkBulk;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.S46PacketSetCompressionLevel;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityTeleport;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketKeepAlive;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWindowItems;
import legacyconnector.v1_12_2.net.minecraft.network.status.server.SPacketServerInfo;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.Vec4b;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.TracingPrintStream;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.patcher.ClassPatchManager;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameData;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.IncompatibleSubstitutionException;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.PersistentRegistryManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Common and server members of 1.8.9: packets, server status, events and registries. */
class CommonMembers189Test {
    private static final String TABLE = "loader/src/main/resources/legacyconnector/forward/1.8.9/member-manual.tsv";

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** The helpers of these classes the table names exist, public and static, with the table's descriptor. */
    @Test
    void whatTheTableNamesExists() throws Exception {
        List<String> missing = new ArrayList<>();
        int seen = 0;
        for (String line : Files.readAllLines(Path.of(TABLE))) {
            String[] p = line.strip().split("\t");
            int at = p[0].equals("S") ? 4 : p.length >= 8 && p[4].equals("static") ? 5 : -1;
            if (at < 0 || !p[at].matches(".*/(Packets|TaskList|Redirects)189")) continue;
            seen++;
            String desc = p[at + 2].replace("Lnet/minecraft", "Llegacyconnector/v1_12_2/net/minecraft");
            boolean found = false;
            for (var m : Class.forName(p[at].replace('/', '.'), false, getClass().getClassLoader()).getDeclaredMethods()) {
                found |= m.getName().equals(p[at + 1]) && Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                        && org.objectweb.asm.Type.getMethodDescriptor(m).equals(desc);
            }
            if (!found) missing.add(p[at] + "." + p[at + 1] + p[at + 2]);
        }
        assertEquals(List.of(), missing);
        assertTrue(seen > 20, "only " + seen);
    }

    @Test
    void positionsWereWholeNumbersAndEmptySlotsNull() {
        var moved = new SPacketEntityTeleport(7, 33, -1, 64, (byte) 1, (byte) 2, true);
        assertEquals(33, Packets189.teleportX(moved));
        assertEquals(-1, Packets189.teleportY(moved));
        assertEquals(64, Packets189.teleportZ(moved));
        assertEquals(2.0D, moved.getZ());
        assertEquals(12, Packets189.keepAliveId(new SPacketKeepAlive(12)));
        assertEquals(13, Packets189.keepAliveKey(new CPacketKeepAlive(13)));
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(new ItemStack(Items.APPLE));
        stacks.add(null);
        var window = new SPacketWindowItems(1, stacks);
        ItemStack[] back = Packets189.itemStacks(window);
        assertEquals(2, back.length);
        assertSame(Items.APPLE, back[0].getItem());
        assertNull(back[1]);
        back[1] = new ItemStack(Items.BREAD);
        back[0] = null;
        assertSame(back, Packets189.itemStacks(window), "the packet's own array");
        assertTrue(window.getItemStacks().get(0).isEmpty());
        assertSame(Items.BREAD, window.getItemStacks().get(1).getItem());
        var worn = new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityEquipment(7,
                legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD, new ItemStack(Items.APPLE));
        assertEquals(4, Packets189.equipmentSlot(worn));
    }

    @Test
    void aBulkOfChunksIsReadAndWrittenAsIn189() throws Exception {
        PacketBuffer in = new PacketBuffer(Unpooled.buffer());
        in.writeBoolean(true);
        in.writeVarInt(2);
        in.writeInt(3).writeInt(-4).writeShort(1);
        in.writeInt(5).writeInt(6).writeShort(0x8001);
        // two bytes a block, block light, sky light, biomes: 12544 for one section, 24832 for two
        byte[] bytes = new byte[12544 + 24832];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (i * 7);
        in.writeBytes(bytes);
        byte[] all = new byte[in.readableBytes()];
        in.getBytes(0, all);
        var packet = new S26PacketMapChunkBulk();
        packet.readPacketData(in);
        assertEquals(0, in.readableBytes());
        assertEquals(2, packet.getChunkCount());
        assertEquals(-4, packet.getChunkZ(0));
        assertEquals(5, packet.getChunkX(1));
        assertEquals(0x8001, packet.getChunkSize(1));
        assertEquals(12544, packet.getChunkBytes(0).length);
        assertEquals(24832, packet.getChunkBytes(1).length);
        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(out);
        byte[] again = new byte[out.readableBytes()];
        out.readBytes(again);
        assertArrayEquals(all, again);
        assertNull(packet.mcc$modern());
    }

    @Test
    void theThresholdPacketAndThePackers() throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(256);
        var level = new S46PacketSetCompressionLevel();
        level.readPacketData(buf);
        assertEquals(256, level.threshold);

        var pipe = new EmbeddedChannel(new NettyCompressionEncoder(64));
        var back = new EmbeddedChannel(new NettyCompressionDecoder(64));
        for (int size : new int[] {3, 64, 9000}) {
            byte[] data = new byte[size];
            for (int i = 0; i < size; i++) data[i] = (byte) (i / 5);
            pipe.writeOutbound(Unpooled.wrappedBuffer(data));
            ByteBuf packed = pipe.readOutbound();
            assertEquals(size < 64, packed.getByte(0) == 0);
            back.writeInbound(packed);
            ByteBuf got = back.readInbound();
            byte[] read = new byte[got.readableBytes()];
            got.readBytes(read);
            assertArrayEquals(data, read);
        }
        PacketBuffer small = new PacketBuffer(Unpooled.buffer());
        small.writeVarInt(5);
        small.writeBytes(new byte[] {1, 2, 3});
        var refused = assertThrows(DecoderException.class, () -> back.writeInbound(small));
        assertTrue(refused.toString().contains("size of 5 is below server threshold of 64"), refused.toString());
    }

    @Test
    void theClientsThreadsAreTheGames() {
        assertSame(net.minecraft.network.Connection.NETWORK_WORKER_GROUP.get(), NetworkManager.CLIENT_NIO_EVENTLOOP.getValue());
        assertSame(NetworkManager.CLIENT_NIO_EVENTLOOP.getValue(), NetworkManager.CLIENT_NIO_EVENTLOOP.getValue());
    }

    @Test
    void aServersStatus() throws Exception {
        var status = new ServerStatusResponse();
        status.setServerDescription(new TextComponentString("hi"));
        var players = new ServerStatusResponse.PlayerCountData(20, 1);
        players.setPlayers(new GameProfile[] {new GameProfile(new UUID(1, 2), "Bob")});
        status.setPlayers(players);
        assertSame(players, Packets189.players(status));
        String before = status.getJson();
        assertSame(before, status.getJson());
        status.setVersion(new ServerStatusResponse.MinecraftProtocolVersionIdentifier("1.8.9", 47));
        assertNotEquals(before, status.getJson());
        var json = com.google.gson.JsonParser.parseString(status.getJson()).getAsJsonObject();
        assertEquals("[description, players, version]", json.keySet().toString());
        assertEquals("{\"max\":20,\"online\":1,\"sample\":[{\"id\":\"00000000-0000-0001-0000-000000000002\",\"name\":\"Bob\"}]}", json.get("players").toString());
        assertEquals("{\"name\":\"1.8.9\",\"protocol\":47}", json.get("version").toString());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        new SPacketServerInfo(status).writePacketData(buf);
        var read = new SPacketServerInfo();
        read.readPacketData(buf);
        assertEquals(status.getJson(), read.getResponse().getJson());

        // what goes out, and a reply of the game read as the old class
        var modern = (net.minecraft.network.protocol.status.ServerStatus) new SPacketServerInfo(status).mcc$status();
        assertEquals("hi", modern.description().getString());
        assertEquals(1, modern.players().orElseThrow().online());
        var seen = SPacketServerInfo.mcc$of(modern).getResponse();
        assertEquals("Bob", seen.getPlayers().getPlayers()[0].getName());
        assertEquals(47, Packets189.version(seen).getProtocol());
        assertEquals("hi", seen.getServerDescription().getUnformattedText());
    }

    @Test
    void theOneInteractEventOf189() {
        var event = new PlayerInteractEvent(null, PlayerInteractEvent.Action.RIGHT_CLICK_AIR, BlockPos.ORIGIN, null, null);
        assertEquals(PlayerInteractEvent.Action.RIGHT_CLICK_AIR, Redirects189.interactAction(event));
        assertEquals(Event.Result.DENY, Redirects189.useBlock(event));
        assertEquals(Event.Result.DEFAULT, Redirects189.useItem(event));
        Redirects189.setUseBlock(event, Event.Result.ALLOW);
        assertTrue(event.isCancelable());
        event.setCanceled(true);
        assertEquals(Event.Result.DENY, Redirects189.useBlock(event));
        assertEquals(Event.Result.DENY, Redirects189.useItem(event));
        event.setCanceled(false);
        assertEquals(Event.Result.DEFAULT, Redirects189.useBlock(event));
        assertEquals(Event.Result.DEFAULT, Redirects189.useItem(event));
    }

    @Test
    void registriesAnswerTheirDefault() {
        assertSame(Blocks.AIR, GameData.getBlockRegistry().getDefaultValue());
        assertSame(Blocks.AIR, GameData.getBlockRegistry().getObjectById(1_000_000));
        // the numbers are the registry's own, not 1.8's
        int stone = GameData.getBlockRegistry().getIDForObject(Blocks.STONE);
        assertSame(Blocks.STONE, GameData.getBlockRegistry().getObjectById(stone));
        assertNull(GameData.getItemRegistry().getDefaultValue());
        assertNull(GameData.getItemRegistry().getObjectById(1_000_000));
        assertNull(GameData.getPotionRegistry().getObjectById(1_000_000));
        var entry = new PersistentRegistryManager.GameDataSnapshot.Entry(GameData.getBlockRegistry());
        assertEquals(stone, entry.ids.get(new ResourceLocation("stone")));
        assertTrue(new PersistentRegistryManager.GameDataSnapshot().entries.isEmpty());
    }

    @Test
    void aSubstituteIsCheckedFirst() {
        assertThrows(NullPointerException.class, () -> GameRegistry.addSubstitutionAlias("nobody:nothing", GameRegistry.Type.BLOCK, new BlockNetherrack()));
        assertThrows(IncompatibleSubstitutionException.class, () -> GameRegistry.addSubstitutionAlias("minecraft:apple", GameRegistry.Type.ITEM, new Item()));
    }

    @Test
    void fluidsByNumber() {
        var ids = FluidRegistry.mcc$get$fluidIDs();
        var names = FluidRegistry.mcc$get$fluidNames();
        assertEquals("water", names.get(ids.get(FluidRegistry.WATER)));
        assertSame(FluidRegistry.LAVA, ids.inverse().get(names.inverse().get("lava")));
    }

    /** Values of the original's {@code PotionHelper.applyIngredient}, run on 1.8.9's own class. */
    @Test
    void whatAnIngredientDoesToAPotionsNumber() {
        String[] texts = {"+4", "-0+1-2-3&4-4+13", "-0-1+2-3&4&4+13", "+0-1+2-3&4&4+13", "-0+3-4+13", "-5+6-7", "+5-6-7", "+14&13-13", "!0!3&4", "+0+1-2-3&4&4+13", "12&3+7"};
        int[] numbers = {0, 16, 8194, 8197, 8192, 32767, 8200};
        int[] expected = {16, 16, 8210, 8213, 8208, 32767, 8216, 8192, 8194, 8192, 8192, 8192, 32738, 8192, 8192, 8212, 8192, 8192, 8192, 32756, 8192, 8192, 8213, 8192, 8192,
                8192, 32757, 8192, 8200, 8200, 8202, 8204, 8200, 32750, 8200, 64, 80, 8258, 8261, 8256, 32607, 8264, 32, 48, 8226, 8229, 8224, 32575, 8232, 0, 0, 16386, 16389,
                16384, 24575, 16392, 0, 25, 0, 0, 0, 32758, 0, 8192, 8211, 8192, 8192, 8192, 32755, 8192, 128, 128, 128, 128, 128, 32767, 12424};
        int at = 0;
        for (String text : texts) {
            for (int number : numbers) assertEquals(expected[at++], Brewing189.applyIngredient(number, text), number + " " + text);
        }
    }

    @Test
    void blocksAndBooks() {
        assertEquals(16777215, Blocks.STONE.getBlockColor());
        assertNotNull(new BlockHardenedClay());
        List<ItemStack> books = new ArrayList<>();
        Enchantment sharpness = Enchantment.getEnchantmentByLocation("sharpness");
        ((ItemEnchantedBook) Items.ENCHANTED_BOOK).getAll(sharpness, books);
        assertEquals(5, books.size());
        // 1.8.9 read the enchantments that work (ItemStack.getEnchantmentTagList), not what a book stores
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.addEnchantment(sharpness, 3);
        assertEquals(3, EnchantmentHelper.getMaxEnchantmentLevel(Enchantment.getEnchantmentID(sharpness), new ItemStack[] {null, sword, books.get(4)}));
        assertEquals(0, EnchantmentHelper.getMaxEnchantmentLevel(Enchantment.getEnchantmentID(sharpness), new ItemStack[] {null, books.get(1), books.get(4)}));
    }

    @Test
    void smallOnes() throws Exception {
        assertNull(new ClickEvent(ClickEvent.Action.TWITCH_USER_INFO, "somebody").mcc$modern());
        assertSame(ClickEvent.Action.TWITCH_USER_INFO, ClickEvent.Action.getValueByCanonicalName("twitch_user_info"));
        assertTrue(EnumParticleTypes.BLOCK_CRACK.hasArguments());
        assertFalse(EnumParticleTypes.FLAME.hasArguments());
        var icon = new Vec4b((byte) 1, (byte) 2, (byte) 3, (byte) 4);
        assertEquals(icon, new Vec4b(icon));
        assertEquals(((31 + 2) * 31 + 3) * 31 + 4, icon.hashCode());
        assertArrayEquals(new byte[] {1, 2}, ClassPatchManager.INSTANCE.applyPatch("a", "b", new byte[] {1, 2}));
    }

    @Test
    void aPrintedLineNamesItsCaller() {
        List<Object> lines = new ArrayList<>();
        var logger = (org.apache.logging.log4j.Logger) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {org.apache.logging.log4j.Logger.class}, (p, m, a) -> {
            if (m.getName().equals("info")) lines.add(a[0]);
            return null;
        });
        new TracingPrintStream(logger, new PrintStream(OutputStream.nullOutputStream())).println("hello");
        assertEquals(1, lines.size());
        String line = String.valueOf(lines.get(0));
        assertTrue(line.startsWith("[" + getClass().getName() + ":aPrintedLineNamesItsCaller:") && line.endsWith("]: hello"), line);
    }

    @Test
    void theLinesOfASignPacketAreItsOwn() {
        var line = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("a");
        var packet = new legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketUpdateSign(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 2, 3),
                new legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent[] {line, line, line, line});
        var lines = Packets189.signLines(packet);
        assertSame(lines, Packets189.signLines(packet));
        lines[2] = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("changed");
        assertEquals("changed", packet.getLines()[2]);
        var sent = (net.minecraft.network.protocol.game.ServerboundSignUpdatePacket) packet.mcc$modern();
        assertEquals(java.util.List.of("a", "a", "changed", "a"), java.util.List.of(sent.getLines()));
    }
}
