package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** FML told every {@code IThrowableEntity} its thrower on the client, also one below a thrown entity that keeps a thrower of its own (a grappling hook). */
class Throwers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    public static final class Hook extends EntityThrowable implements IThrowableEntity, IEntityAdditionalSpawnData {
        Entity owner;
        boolean told;
        boolean toldBeforeRead;
        int payload;

        public Hook(World world) {
            super(world);
        }

        @Override
        public void onImpact(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition hit) {}

        @Override
        public legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase getThrower() {
            return (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) owner;
        }

        @Override
        public void setThrower(Entity entity) {
            told = true;
            owner = entity;
        }

        @Override
        public void writeSpawnData(ByteBuf buf) {
            buf.writeInt(12345);
        }

        @Override
        public void readSpawnData(ByteBuf buf) {
            toldBeforeRead = told;
            payload = buf.readInt();
        }
    }

    private static LegacyProjectileHost host() throws ReflectiveOperationException {
        var host = Allocated.of(LegacyProjectileHost.class);
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "type", net.minecraft.world.entity.EntityType.SNOWBALL);
        return host;
    }

    @Test
    void aHookWithItsOwnThrowerIsToldBeforeItReadsItsData() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        Entity thrower = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(org.kylebeep.legacyconnector.AServerPlayer.source(level));
        var source = new Hook(null);
        assertEquals(-2, LegacySpawnData.throwerId(source));
        source.owner = thrower;
        assertEquals(thrower.getEntityId(), LegacySpawnData.throwerId(source));

        var target = new Hook(null);
        target.owner = thrower;
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            LegacySpawnData.write(host(), source, buf);
            assertSame(target, LegacySpawnData.read(host(), target, buf));
            // FML resolved the id in the client world and told the entity what it found (here no world: null)
            assertTrue(target.told);
            assertTrue(target.toldBeforeRead);
            assertNull(target.owner);
            assertEquals(12345, target.payload);
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
