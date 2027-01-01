package legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.EntityRegistration;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.DataWatcher;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge;

/** FML 7.10's spawn message as mods build and read it: the bytes in the order of FML's own class (FMLMessage.EntitySpawnMessage.toBytes). */
class SpawnMessages1710Test {
    public static class Thrown extends Entity implements IThrowableEntity, IEntityAdditionalSpawnData {
        public Thrown() {
            super((World) null);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}

        @Override
        public Entity getThrower() {
            return null;
        }

        @Override
        public void setThrower(Entity entity) {}

        @Override
        public void writeSpawnData(ByteBuf buffer) {
            buffer.writeLong(99);
        }

        @Override
        public void readSpawnData(ByteBuf additionalData) {}
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static EntityRegistration registration() throws Exception {
        var made = EntityRegistration.class.getDeclaredConstructor(Class.class, String.class, int.class, Object.class, int.class, int.class, boolean.class);
        made.setAccessible(true);
        return made.newInstance(Thrown.class, "thrown", 5, null, 64, 3, true);
    }

    private static ModContainer mod(String id) {
        return (ModContainer) Proxy.newProxyInstance(ModContainer.class.getClassLoader(), new Class<?>[] {ModContainer.class}, (p, m, a) -> id);
    }

    private static Thrown thrown() {
        Thrown e = new Thrown();
        e.setEntityId(77);
        Entity.mcc$set$posX(e, 10.5);
        Entity.mcc$set$posY(e, 64.0);
        Entity.mcc$set$posZ(e, -3.01);
        Entity.mcc$set$rotationYaw(e, 90F);
        Entity.mcc$set$rotationPitch(e, -45F);
        Entity.mcc$set$motionX(e, 9.0);
        Entity.mcc$set$motionY(e, -0.25);
        Entity.mcc$set$motionZ(e, -9.0);
        return e;
    }

    private static byte[] sent(Thrown e) throws Exception {
        ByteBuf buf = Unpooled.buffer();
        buf.writeByte(2);
        new FMLRuntimeCodec().encodeInto(null, new FMLMessage.EntitySpawnMessage(registration(), e, mod("some")), buf);
        return ByteBufUtil.getBytes(buf);
    }

    @Test
    void theSpawnHasFmlsBytes() throws Exception {
        Thrown e = thrown();
        ByteBuf want = Unpooled.buffer();
        want.writeByte(2);
        want.writeInt(77);
        ByteBufUtils.writeUTF8String(want, "some");
        want.writeInt(5);
        want.writeInt(336);
        want.writeInt(2048);
        want.writeInt(-97);
        want.writeByte(64);
        want.writeByte(-32);
        want.writeByte(0);
        e.getDataWatcher().func_151509_a(new PacketBuffer(want));
        want.writeInt(77);
        want.writeInt(31200);
        want.writeInt(-2000);
        want.writeInt(-31200);
        want.writeLong(99);
        assertArrayEquals(ByteBufUtil.getBytes(want), sent(e));
    }

    @Test
    void theSpawnIsReadBack() throws Exception {
        ByteBuf data = Unpooled.wrappedBuffer(sent(thrown()));
        assertEquals(2, data.readByte());
        var msg = new FMLMessage.EntitySpawnMessage();
        new FMLRuntimeCodec().decodeInto(null, data, msg);
        assertEquals(77, msg.entityId);
        assertEquals("some", msg.modId);
        assertEquals(5, msg.modEntityTypeId);
        assertEquals(10.5, msg.scaledX);
        assertEquals(64.0, msg.scaledY);
        assertEquals(-97 / 32D, msg.scaledZ);
        assertEquals(90F, msg.scaledYaw);
        assertEquals(-45F, msg.scaledPitch);
        assertEquals(77, msg.throwerId);
        assertEquals(3.9, msg.speedScaledX);
        assertEquals(-0.25, msg.speedScaledY);
        assertEquals(99, msg.dataStream.readLong(), "what the mod added is left to read");
    }

    @Test
    void theEntityOfASpawnPacketIsKnownAndNothingElseIsTakenForOne() throws Exception {
        assertEquals(77, FmlChannelBridge.spawned("FML", sent(thrown())));
        assertNull(FmlChannelBridge.spawned("other", sent(thrown())));
        assertNull(FmlChannelBridge.spawned("FML", new byte[] {1, 0, 0, 0, 77}));
        assertNull(FmlChannelBridge.spawned("FML", new byte[] {2, 0}));
    }

    @Test
    void aRegistrationHasItsOwnSpawningOnlyWhenTheModGaveOne() throws Exception {
        EntityRegistration er = registration();
        assertFalse(er.usesVanillaSpawning());
        assertFalse(er.hasCustomSpawning());
        Thrown made = thrown();
        er.setCustomSpawning(m -> made, true);
        assertTrue(er.usesVanillaSpawning());
        assertTrue(er.hasCustomSpawning());
        assertSame(made, er.doCustomSpawning(new FMLMessage.EntitySpawnMessage()));
    }

    @Test
    void watchedValuesHaveTheGamesBytes() throws Exception {
        List<DataWatcher.WatchableObject> values = List.of(new DataWatcher.WatchableObject(0, 1, (byte) 3), new DataWatcher.WatchableObject(1, 2, (short) 300),
                new DataWatcher.WatchableObject(2, 18, 70000), new DataWatcher.WatchableObject(3, 6, 1.5F), new DataWatcher.WatchableObject(4, 10, "name"),
                new DataWatcher.WatchableObject(6, 31, new ChunkCoordinates(1, 2, 3)));
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        DataWatcher.writeWatchedListToPacketBuffer(values, buf);
        byte[] bytes = ByteBufUtil.getBytes(buf);
        assertEquals(1, bytes[0]);
        assertEquals((byte) (1 << 5 | 2), bytes[2]);
        assertEquals((byte) (2 << 5 | 18), bytes[5]);
        assertEquals(127, bytes[bytes.length - 1]);
        List<?> read = DataWatcher.readWatchedListFromPacketBuffer(buf);
        assertEquals(values.size(), read.size());
        for (int i = 0; i < values.size(); i++) {
            var a = values.get(i);
            var b = (DataWatcher.WatchableObject) read.get(i);
            assertEquals(a.getObjectType() + " " + a.getDataValueId() + " " + a.getObject(), b.getObjectType() + " " + b.getDataValueId() + " " + b.getObject());
        }
        PacketBuffer none = new PacketBuffer(Unpooled.buffer());
        DataWatcher.writeWatchedListToPacketBuffer(null, none);
        assertNull(DataWatcher.readWatchedListFromPacketBuffer(none));
    }
}
