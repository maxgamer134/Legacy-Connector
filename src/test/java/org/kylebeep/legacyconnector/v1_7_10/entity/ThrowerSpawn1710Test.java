package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** FML's spawn handler gave the thrower to every {@code IThrowableEntity}, whatever it extends, and before the mod read its own spawn data. */
class ThrowerSpawn1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    /** Chocolate Quest's hook: a thrown item with an owner of its own, which it dies without. */
    public static class Hook extends EntityThrowable implements IThrowableEntity, IEntityAdditionalSpawnData {
        Entity owner;
        Entity atRead;

        public Hook(World world) {
            super(world);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase getThrower() {
            return (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) owner;
        }

        @Override
        public void setThrower(Entity entity) {
            owner = entity;
        }

        @Override
        public void onImpact(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition hit) {}

        @Override
        public void writeSpawnData(ByteBuf data) {
            data.writeInt(7);
        }

        @Override
        public void readSpawnData(ByteBuf data) {
            assertEquals(7, data.readInt());
            atRead = owner;
        }
    }

    public static class Dart extends EntityArrow implements IThrowableEntity {
        Entity owner;

        public Dart(World world) {
            super(world);
        }

        @Override
        public Entity getThrower() {
            return owner;
        }

        @Override
        public void setThrower(Entity entity) {
            owner = entity;
        }
    }

    private static <T extends Entity> T sent(T thrown, T arrived, BlocksLevel level) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            LegacySpawnData.write(HostedMob1710.host(thrown), thrown, buf);
            assertSame(arrived, LegacySpawnData.read(HostedMob1710.host(arrived), arrived, buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
        return arrived;
    }

    @Test
    void aModsOwnThrowerArrives() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var zombie = HostedMob1710.in(EntityZombie.class, level);
        var hook = HostedMob1710.in(Hook.class, level);
        hook.owner = zombie;
        var arrived = sent(hook, HostedMob1710.in(Hook.class, level), level);
        assertSame(zombie, arrived.owner);
        assertSame(zombie, arrived.atRead, "before the mod reads its own data");
        var dart = HostedMob1710.in(Dart.class, level);
        dart.owner = zombie;
        assertSame(zombie, sent(dart, HostedMob1710.in(Dart.class, level), level).owner);
    }
}
