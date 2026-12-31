package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** FML 1.7.10's client gave an {@code IThrowableEntity} its thrower with {@code setThrower} and an entity its watched values, both before {@code readSpawnData}. */
class ThrowerOfSpawnData1710Test {
    public static class Shooter extends EntityMob {
        public Shooter(World world) {
            super(world);
        }
    }

    public static class Bolt extends EntityArrow implements IThrowableEntity, IEntityAdditionalSpawnData {
        Entity thrower;
        List<String> calls = new ArrayList<>();

        public Bolt(World world) {
            super(world);
        }

        @Override
        public Entity getThrower() {
            return thrower;
        }

        @Override
        public void setThrower(Entity entity) {
            thrower = entity;
            calls.add(entity == null ? "nobody" : "thrower");
        }

        @Override
        public void writeSpawnData(ByteBuf buf) {
            buf.writeInt(12345);
        }

        @Override
        public void readSpawnData(ByteBuf buf) {
            calls.add("data " + buf.readInt());
        }
    }

    public static class PlainArrow extends EntityArrow {
        public PlainArrow(World world) {
            super(world);
        }
    }

    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withServer().withWorldData();
    }

    private static <T extends Entity> T bolt(Class<T> type) throws ReflectiveOperationException {
        return HostedMob1710.in(type, level);
    }

    private static void send(Entity from, Entity to) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            LegacySpawnData.write(HostedMob1710.host(from), from, buf);
            assertSame(to, LegacySpawnData.read(HostedMob1710.host(to), to, buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void theModIsToldItsThrowerBeforeItsOwnData() throws Exception {
        var shooter = HostedMob1710.in(Shooter.class, level);
        var sent = bolt(Bolt.class);
        sent.thrower = shooter;
        var got = bolt(Bolt.class);
        send(sent, got);
        assertEquals(List.of("thrower", "data 12345"), got.calls);
        assertSame(shooter, got.thrower);
    }

    /** An entity with a value of its own in the watcher, which it looks at while it reads its data. */
    public static class Beacon extends EntityMob implements IEntityAdditionalSpawnData {
        List<Integer> seen = new ArrayList<>();

        public Beacon(World world) {
            super(world);
        }

        @Override
        public void entityInit() {
            super.entityInit();
            getDataWatcher().addObject(20, 1);
        }

        @Override
        public void writeSpawnData(ByteBuf buf) {
            buf.writeInt(7);
        }

        @Override
        public void readSpawnData(ByteBuf buf) {
            seen.add(buf.readInt());
            seen.add(getDataWatcher().getWatchableObjectInt(20));
        }
    }

    @Test
    void theWatchedValuesAreThereBeforeTheModsOwnData() throws Exception {
        var sent = bolt(Beacon.class);
        sent.getDataWatcher().updateObject(20, 42);
        var got = bolt(Beacon.class);
        assertEquals(1, got.getDataWatcher().getWatchableObjectInt(20));
        send(sent, got);
        assertEquals(List.of(7, 42), got.seen);
    }

    @Test
    void nobodyIsToldToo() throws Exception {
        var got = bolt(Bolt.class);
        send(bolt(Bolt.class), got);
        assertEquals(List.of("nobody", "data 12345"), got.calls);
    }

    /** The vanilla packet's shooter of an arrow that is no {@code IThrowableEntity}. */
    @Test
    void aPlainArrowKeepsItsShooter() throws Exception {
        var shooter = HostedMob1710.in(Shooter.class, level);
        var sent = bolt(PlainArrow.class);
        EntityArrow.mcc$set$shootingEntity(sent, shooter);
        var got = bolt(PlainArrow.class);
        send(sent, got);
        assertSame(shooter, EntityArrow.mcc$get$shootingEntity(got));
        var none = bolt(PlainArrow.class);
        send(bolt(PlainArrow.class), none);
        assertNull(EntityArrow.mcc$get$shootingEntity(none));
    }

    @Test
    void anUnboundHostStillReadsEverything() throws Exception {
        var host = HostedMob1710.host(bolt(PlainArrow.class));
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            LegacySpawnData.write(host, null, buf);
            assertNull(LegacySpawnData.read(host, null, buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
