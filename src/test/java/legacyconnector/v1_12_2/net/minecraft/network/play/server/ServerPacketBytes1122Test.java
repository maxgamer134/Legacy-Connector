package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.network.EnumConnectionState;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.handshake.client.C00Handshake;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The bytes of the server's packets as 1.12.2's own classes read and write them (each one's func_148837_a and func_148840_b). The bytes are put down here one by
 * one; the packet has to read them to the end and to write the same again.
 */
class ServerPacketBytes1122Test {
    private static final UUID ID = new UUID(0x1122334455667788L, 0x99AABBCCDDEEFF00L);
    private static final BlockPos POS = new BlockPos(-5, 64, 300);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T extends Packet<?>> T read(T packet, Consumer<PacketBuffer> bytes) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        bytes.accept(buf);
        byte[] sent = ByteBufUtil.getBytes(buf);
        packet.readPacketData(buf);
        assertEquals(0, buf.readableBytes(), "read to the end");
        assertArrayEquals(sent, written(packet), "the same bytes again");
        return packet;
    }

    private static byte[] written(Packet<?> packet) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(buf);
        return ByteBufUtil.getBytes(buf);
    }

    private static byte[] bytes(Consumer<PacketBuffer> bytes) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        bytes.accept(buf);
        return ByteBufUtil.getBytes(buf);
    }

    @Test
    void blocks() throws Exception {
        var action = read(new SPacketBlockAction(), b -> {
            b.writeBlockPos(POS);
            b.writeByte(200);
            b.writeByte(3);
            b.writeVarInt(Block.getIdFromBlock(Blocks.CHEST));
        });
        assertEquals(POS, action.getBlockPosition());
        assertEquals(200, action.getData1());
        assertEquals(3, action.getData2());
        assertSame(Blocks.CHEST, action.getBlockType());

        var crack = read(new SPacketBlockBreakAnim(), b -> {
            b.writeVarInt(300);
            b.writeBlockPos(POS);
            b.writeByte(255);
        });
        assertEquals(300, crack.getBreakerId());
        assertEquals(POS, crack.getPosition());
        assertEquals(255, crack.getProgress());

        IBlockState stone = Blocks.STONE.getDefaultState();
        int number = Block.BLOCK_STATE_IDS.get(stone);
        var change = read(new SPacketBlockChange(), b -> {
            b.writeBlockPos(POS);
            b.writeVarInt(number);
        });
        assertEquals(POS, change.getBlockPosition());
        assertSame(stone, change.getBlockState());

        var changes = read(new SPacketMultiBlockChange(), b -> {
            b.writeInt(-2);
            b.writeInt(7);
            b.writeVarInt(1);
            b.writeShort(0x3540);
            b.writeVarInt(number);
        });
        assertEquals(1, changes.getChangedBlocks().length);
        assertEquals(new BlockPos(-32 + 3, 64, 112 + 5), changes.getChangedBlocks()[0].getPos());
        assertSame(stone, changes.getChangedBlocks()[0].getBlockState());
    }

    @Test
    void anExplosion() throws Exception {
        var packet = read(new SPacketExplosion(), b -> {
            b.writeFloat(10.5F).writeFloat(64F).writeFloat(-3.5F).writeFloat(4F);
            b.writeInt(1);
            b.writeByte(-2).writeByte(1).writeByte(3);
            b.writeFloat(0.25F).writeFloat(0.5F).writeFloat(-1F);
        });
        assertEquals(10.5, packet.getX());
        assertEquals(4F, packet.getStrength());
        assertEquals(List.of(new BlockPos(8, 65, 0)), packet.getAffectedBlockPositions());
        assertEquals(-1F, packet.getMotionZ());
        assertArrayEquals(written(packet), written(new SPacketExplosion(10.5, 64, -3.5, 4F, List.of(new BlockPos(8, 65, 0)), new Vec3d(0.25, 0.5, -1))));
    }

    @Test
    void theWorldAndThePlayer() throws Exception {
        var join = read(new SPacketJoinGame(), b -> {
            b.writeInt(77);
            b.writeByte(1 | 8);
            b.writeInt(-1);
            b.writeByte(3);
            b.writeByte(20);
            b.writeString("flat");
            b.writeBoolean(true);
        });
        assertEquals(77, join.getPlayerId());
        assertTrue(join.isHardcoreMode());
        assertSame(GameType.CREATIVE, join.getGameType());
        assertEquals(-1, join.getDimension());
        assertSame(EnumDifficulty.HARD, join.getDifficulty());
        assertEquals(20, join.getMaxPlayers());
        assertSame(WorldType.FLAT, join.getWorldType());
        assertTrue(join.isReducedDebugInfo());

        var respawn = read(new SPacketRespawn(), b -> {
            b.writeInt(7);
            b.writeByte(1);
            b.writeByte(2);
            b.writeString("amplified");
        });
        assertEquals(7, respawn.getDimensionID());
        assertSame(EnumDifficulty.EASY, respawn.getDifficulty());
        assertSame(GameType.ADVENTURE, respawn.getGameType());
        assertSame(WorldType.AMPLIFIED, respawn.getWorldType());

        var state = read(new SPacketChangeGameState(), b -> b.writeByte(7).writeFloat(0.5F));
        assertEquals(7, state.getGameState());
        assertEquals(0.5F, state.getValue());

        var health = read(new SPacketUpdateHealth(), b -> {
            b.writeFloat(13.5F);
            b.writeVarInt(18);
            b.writeFloat(2F);
        });
        assertEquals(13.5F, health.getHealth());
        assertEquals(18, health.getFoodLevel());
        assertEquals(2F, health.getSaturationLevel());

        assertEquals(POS, read(new SPacketSpawnPosition(), b -> b.writeBlockPos(POS)).getSpawnPos());
        var gone = read(new SPacketUnloadChunk(), b -> b.writeInt(-9).writeInt(12));
        assertEquals(-9, gone.getX());
        assertEquals(12, gone.getZ());

        var look = read(new SPacketPlayerPosLook(), b -> {
            b.writeDouble(1.5).writeDouble(70).writeDouble(-8).writeFloat(90F).writeFloat(-10F);
            b.writeByte(1 | 16);
            b.writeVarInt(500);
        });
        assertEquals(1.5, look.getX());
        assertEquals(-10F, look.getPitch());
        assertEquals(Set.of(SPacketPlayerPosLook.EnumFlags.X, SPacketPlayerPosLook.EnumFlags.X_ROT), look.getFlags());
        assertEquals(500, look.getTeleportId());
    }

    /** The sign of the day time says whether it moves. */
    @Test
    void theTime() throws Exception {
        assertEquals(6000, read(new SPacketTimeUpdate(), b -> b.writeLong(99).writeLong(6000)).getWorldTime());
        var still = read(new SPacketTimeUpdate(), b -> b.writeLong(99).writeLong(-6000));
        assertEquals(99, still.getTotalWorldTime());
        assertEquals(-6000, still.getWorldTime());
        assertArrayEquals(bytes(b -> b.writeLong(5).writeLong(-1)), written(new SPacketTimeUpdate(5, 0, false)));
        assertArrayEquals(bytes(b -> b.writeLong(5).writeLong(0)), written(new SPacketTimeUpdate(5, 0, true)));
    }

    @Test
    void entities() throws Exception {
        assertNotNull(read(new SPacketEntity(), b -> b.writeVarInt(200)));
        var moved = read(new SPacketEntity.S15PacketEntityRelMove(), b -> {
            b.writeVarInt(200);
            b.writeShort(-4096).writeShort(5).writeShort(6).writeBoolean(true);
        });
        assertEquals(-4096, moved.getX(), 0.001);
        assertTrue(moved.getOnGround());
        var turned = read(new SPacketEntity.S16PacketEntityLook(), b -> {
            b.writeVarInt(200);
            b.writeByte(-7).writeByte(8).writeBoolean(true);
        });
        assertEquals(-7, turned.getYaw());
        assertEquals(8, turned.getPitch());
        assertTrue(turned.isRotating());
        var both = read(new SPacketEntity.S17PacketEntityLookMove(), b -> {
            b.writeVarInt(200);
            b.writeShort(1).writeShort(2).writeShort(3).writeByte(4).writeByte(5).writeBoolean(false);
        });
        assertEquals(3, both.getZ(), 0.001);
        assertEquals(5, both.getPitch());

        var taken = read(new SPacketCollectItem(), b -> {
            b.writeVarInt(1000);
            b.writeVarInt(2);
            b.writeVarInt(64);
        });
        assertEquals(1000, taken.getCollectedItemEntityID());
        assertEquals(2, taken.getEntityID());
        assertEquals(64, taken.getAmount());

        var object = read(new SPacketSpawnObject(), b -> {
            b.writeVarInt(300);
            b.writeUniqueId(ID);
            b.writeByte(60);
            b.writeDouble(1).writeDouble(2).writeDouble(3).writeByte(-64).writeByte(32).writeInt(9).writeShort(8000).writeShort(-31200).writeShort(1);
        });
        assertEquals(300, object.getEntityID());
        assertEquals(ID, object.getUniqueId());
        assertEquals(60, object.getType());
        assertEquals(2.0, object.getY());
        assertEquals(-64, object.getPitch());
        assertEquals(32, object.getYaw());
        assertEquals(9, object.getData());
        assertEquals(8000, object.getSpeedX());
        assertEquals(-31200, object.getSpeedY());

        var player = read(new SPacketSpawnPlayer(), b -> {
            b.writeVarInt(300);
            b.writeUniqueId(ID);
            b.writeDouble(1).writeDouble(2).writeDouble(3).writeByte(64).writeByte(-1);
            b.writeByte(0).writeByte(0).writeByte(2); // entry 0, the serializer of bytes, sneaking
            b.writeByte(255);
        });
        assertEquals(ID, player.getUniqueId());
        assertEquals(64, player.getYaw());
        assertEquals(1, player.getDataManagerEntries().size());
        var modern = (net.minecraft.network.protocol.game.ClientboundAddEntityPacket) player.mcc$modern();
        assertEquals(300, modern.getId());
        assertEquals(net.minecraft.world.entity.EntityType.PLAYER, modern.getType());

        var camera = read(new SPacketCamera(), b -> b.writeVarInt(300));
        assertNotNull(camera.mcc$modern());
    }

    @Test
    void particles() throws Exception {
        var plain = read(new SPacketParticles(), b -> {
            b.writeInt(EnumParticleTypes.FLAME.getParticleID());
            b.writeBoolean(true);
            b.writeFloat(1).writeFloat(2).writeFloat(3).writeFloat(0.1F).writeFloat(0.2F).writeFloat(0.3F).writeFloat(0.5F).writeInt(12);
        });
        assertSame(EnumParticleTypes.FLAME, plain.getParticleType());
        assertTrue(plain.isLongDistance());
        assertEquals(3, plain.getZCoordinate());
        assertEquals(0.5F, plain.getParticleSpeed());
        assertEquals(12, plain.getParticleCount());
        var dust = read(new SPacketParticles(), b -> {
            b.writeInt(EnumParticleTypes.BLOCK_CRACK.getParticleID());
            b.writeBoolean(false);
            b.writeFloat(1).writeFloat(2).writeFloat(3).writeFloat(0).writeFloat(0).writeFloat(0).writeFloat(0).writeInt(1);
            b.writeVarInt(300);
        });
        assertArrayEquals(new int[] {300}, dust.getParticleArgs());
    }

    @Test
    void theListOfPlayers() throws Exception {
        var added = read(new SPacketPlayerListItem(), b -> {
            b.writeVarInt(0);
            b.writeVarInt(1);
            b.writeUniqueId(ID);
            b.writeString("Alex");
            b.writeVarInt(1);
            b.writeString("textures");
            b.writeString("skin");
            b.writeBoolean(true);
            b.writeString("signed");
            b.writeVarInt(1);
            b.writeVarInt(250);
            b.writeBoolean(true);
            b.writeTextComponent(new TextComponentString("The Alex"));
        });
        var alex = added.getEntries().get(0);
        assertEquals("Alex", alex.getProfile().getName());
        assertEquals("signed", alex.getProfile().getProperties().get("textures").iterator().next().signature());
        assertSame(GameType.CREATIVE, alex.getGameMode());
        assertEquals(250, alex.getPing());
        assertEquals("The Alex", alex.getDisplayName().getUnformattedText());

        var mode = read(new SPacketPlayerListItem(), b -> {
            b.writeVarInt(1);
            b.writeVarInt(1);
            b.writeUniqueId(ID);
            b.writeVarInt(3);
        });
        assertSame(GameType.SPECTATOR, mode.getEntries().get(0).getGameMode());
        var ping = read(new SPacketPlayerListItem(), b -> {
            b.writeVarInt(2);
            b.writeVarInt(1);
            b.writeUniqueId(ID);
            b.writeVarInt(300);
        });
        assertEquals(300, ping.getEntries().get(0).getPing());
        var name = read(new SPacketPlayerListItem(), b -> {
            b.writeVarInt(3);
            b.writeVarInt(1);
            b.writeUniqueId(ID);
            b.writeBoolean(false);
        });
        assertNull(name.getEntries().get(0).getDisplayName());
        var gone = read(new SPacketPlayerListItem(), b -> {
            b.writeVarInt(4);
            b.writeVarInt(1);
            b.writeUniqueId(ID);
        });
        assertSame(SPacketPlayerListItem.Action.REMOVE_PLAYER, gone.getAction());
        assertEquals(ID, gone.getEntries().get(0).getProfile().getId());
    }

    @Test
    void theBorder() throws Exception {
        var whole = read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(3);
            b.writeDouble(100).writeDouble(-50).writeDouble(400).writeDouble(400);
            b.writeVarLong(0);
            b.writeVarInt(29999984);
            b.writeVarInt(7);
            b.writeVarInt(21);
        });
        var border = new WorldBorder();
        whole.apply(border);
        assertEquals(100, border.getCenterX());
        assertEquals(-50, border.getCenterZ());
        assertEquals(400, border.getDiameter());
        assertEquals(7, border.getWarningDistance());
        assertEquals(21, border.getWarningTime());
        assertNotNull(whole.mcc$modern());

        read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(0);
            b.writeDouble(60);
        }).apply(border);
        assertEquals(60, border.getDiameter());
        read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(2);
            b.writeDouble(1).writeDouble(2);
        }).apply(border);
        assertEquals(1, border.getCenterX());
        read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(4);
            b.writeVarInt(300);
        }).apply(border);
        assertEquals(300, border.getWarningTime());
        read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(5);
            b.writeVarInt(3);
        }).apply(border);
        assertEquals(3, border.getWarningDistance());
        read(new SPacketWorldBorder(), b -> {
            b.writeVarInt(1);
            b.writeDouble(60).writeDouble(30);
            b.writeVarLong(5000000000L);
        }).apply(border);
        assertEquals(30, border.getTargetSize());
    }

    @Test
    void wordsAndRecipes() throws Exception {
        var pack = read(new SPacketResourcePackSend(), b -> {
            b.writeString("http://example.com/pack.zip");
            b.writeString("0123456789abcdef0123456789abcdef01234567");
        });
        assertEquals("http://example.com/pack.zip", pack.getURL());
        assertEquals(40, pack.getHash().length());
        var words = read(new SPacketTabComplete(), b -> {
            b.writeVarInt(2);
            b.writeString("/give");
            b.writeString("/gamemode");
        });
        assertArrayEquals(new String[] {"/give", "/gamemode"}, words.getMatches());
        var book = read(new SPacketRecipeBook(), b -> {
            b.writeVarInt(0);
            b.writeBoolean(true);
            b.writeBoolean(false);
            b.writeVarInt(0);
            b.writeVarInt(0);
        });
        assertSame(SPacketRecipeBook.State.INIT, book.getState());
        assertTrue(book.isGuiOpen());
        assertEquals(List.of(), book.getDisplayedRecipes());
        read(new SPacketRecipeBook(), b -> {
            b.writeVarInt(1);
            b.writeBoolean(true);
            b.writeBoolean(true);
            b.writeVarInt(0);
        });
    }

    /** Forge's mark stands behind the address and is taken off again. */
    @Test
    void theHandshake() throws Exception {
        var packet = read(new C00Handshake(), b -> {
            b.writeVarInt(340);
            b.writeString("play.example.com\0FML\0");
            b.writeShort(45000);
            b.writeVarInt(2);
        });
        assertEquals(340, packet.getProtocolVersion());
        assertSame(EnumConnectionState.LOGIN, packet.getRequestedState());
        assertTrue(packet.hasFMLMarker());
    }
}
