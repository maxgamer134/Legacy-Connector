package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1122.OwnHooks;

/** Hooks of 1.12.2 mods the modern game asks through the hosts, and private fields mods read by reflection (what runs without a world). */
class ModHooks1122Test {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);
    }

    private static void put(Object target, Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        unsafe.putObject(target, unsafe.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    @Test
    void fireAndLavaGoThroughTheModsHooks() throws ReflectiveOperationException {
        var types = VanillaRegistries.createLookup().lookupOrThrow(Registries.DAMAGE_TYPE);
        for (Class<?> hostClass : List.of(EntityHost1122.class, ProjectileHost1122.class, ItemHost1122.class, MobHost1122.class)) {
            var host = (Entity) unsafe.allocateInstance(hostClass);
            var legacy = new OwnHooks.FireProof(host);
            put(host, hostClass, "legacy", legacy);
            assertFalse(host.hurtOrSimulate(new DamageSource(types.getOrThrow(DamageTypes.IN_FIRE)), 1.0F));
            assertEquals(1, legacy.fire);
            assertEquals(0, legacy.hits, "the fire is no hit unless the mod makes it one");
            host.hurtOrSimulate(new DamageSource(types.getOrThrow(DamageTypes.ON_FIRE)), 1.0F);
            assertEquals(1, legacy.fire);
            assertEquals(1, legacy.hits);
            host.lavaHurt();
            assertEquals(1, legacy.lava);
        }
    }

    @Test
    void aMobLandsWithItsOwnSound() throws ReflectiveOperationException {
        var host = (MobHost1122) unsafe.allocateInstance(MobHost1122.class);
        put(host, MobHost1122.class, "legacy", unsafe.allocateInstance(OwnHooks.SoftMob.class));
        assertSame(net.minecraft.sounds.SoundEvents.EMPTY, host.getFallSounds().small());
        assertEquals("entity.generic.explode", host.getFallSounds().big().location().getPath());
    }

    @Test
    void aMobDecidesItsOwnDespawning() throws ReflectiveOperationException {
        var host = (MobHost1122) unsafe.allocateInstance(MobHost1122.class);
        var mob = (OwnHooks.SoftMob) unsafe.allocateInstance(OwnHooks.SoftMob.class);
        put(host, MobHost1122.class, "legacy", mob);
        put(host, Entity.class, "level", unsafe.allocateInstance(ServerLevel.class));
        put(host, Entity.class, "removalReason", Entity.RemovalReason.DISCARDED); // the rule for Peaceful after it needs a real level
        host.checkDespawn();
        assertEquals(1, mob.despawnChecks);
        mob.setNoAI(true);
        host.checkDespawn();
        assertEquals(1, mob.despawnChecks, "a mob without AI is not asked");
    }

    @Test
    void theWorldAsksItsProviderWhichMobsSpawn() throws ReflectiveOperationException {
        var worldClass = legacyconnector.v1_12_2.net.minecraft.world.World.class;
        var world = (legacyconnector.v1_12_2.net.minecraft.world.World) unsafe.allocateInstance(legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class);
        var provider = new OwnHooks.DryProvider();
        put(world, worldClass, "mcc$provider", provider);
        world.setAllowedSpawnTypes(false, true);
        assertEquals("false,true;", provider.asked);
    }

    @Test
    void theDiggingStateIsTheModernGameModes() throws ReflectiveOperationException {
        var mode = (ServerPlayerGameMode) unsafe.allocateInstance(ServerPlayerGameMode.class);
        var modern = (ServerPlayer) unsafe.allocateInstance(ServerPlayer.class);
        put(modern, ServerPlayer.class, "gameMode", mode);
        var player = (EntityPlayerMP) unsafe.allocateInstance(EntityPlayerMP.class);
        player.mcc$entity = modern;
        var manager = new PlayerInteractionManager((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        assertEquals(-1, PlayerInteractionManager.mcc$get$durabilityRemainingOnBlock(manager), "nothing is dug without a player");
        assertFalse(PlayerInteractionManager.mcc$get$isDestroyingBlock(manager));
        manager.player = player;

        ReflectionHelper.setPrivateValue(PlayerInteractionManager.class, manager, 7, "durabilityRemainingOnBlock");
        assertEquals(7, (int) ReflectionHelper.<Integer, PlayerInteractionManager>getPrivateValue(PlayerInteractionManager.class, manager, "durabilityRemainingOnBlock"));
        PlayerInteractionManager.mcc$set$isDestroyingBlock(manager, true);
        assertTrue(ReflectionHelper.<Boolean, PlayerInteractionManager>getPrivateValue(PlayerInteractionManager.class, manager, "isDestroyingBlock"));
        assertFalse(PlayerInteractionManager.mcc$get$receivedFinishDiggingPacket(manager));
        PlayerInteractionManager.mcc$set$receivedFinishDiggingPacket(manager, true);
        assertTrue(PlayerInteractionManager.mcc$get$receivedFinishDiggingPacket(manager));
        PlayerInteractionManager.mcc$set$initialDamage(manager, 3);
        PlayerInteractionManager.mcc$set$curblockDamage(manager, 4);
        PlayerInteractionManager.mcc$set$initialBlockDamage(manager, 5);
        assertEquals(3, PlayerInteractionManager.mcc$get$initialDamage(manager));
        assertEquals(4, PlayerInteractionManager.mcc$get$curblockDamage(manager));
        assertEquals(5, PlayerInteractionManager.mcc$get$initialBlockDamage(manager));
        PlayerInteractionManager.mcc$set$destroyPos(manager, new BlockPos(1, 2, 3));
        PlayerInteractionManager.mcc$set$delayedDestroyPos(manager, new BlockPos(4, 5, 6));
        assertEquals(new BlockPos(1, 2, 3), PlayerInteractionManager.mcc$get$destroyPos(manager));
        assertEquals(new BlockPos(4, 5, 6), PlayerInteractionManager.mcc$get$delayedDestroyPos(manager));
    }

    /** The mixins that ask the provider are optional: a renamed method would switch them off without an error. */
    @Test
    void theHookedMethodsExist() throws ReflectiveOperationException {
        net.minecraft.server.MinecraftServer.class.getDeclaredMethod("updateMobSpawningFlags");
        ServerLevel.class.getDeclaredMethod("tickPrecipitation", net.minecraft.core.BlockPos.class);
        ServerLevel.class.getDeclaredMethod("tickChunk", net.minecraft.world.level.chunk.LevelChunk.class, int.class);
    }
}
