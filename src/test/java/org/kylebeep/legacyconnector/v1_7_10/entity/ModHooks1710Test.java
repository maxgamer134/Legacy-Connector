package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.DiggingState;
import testmod1710.OwnHooks1710;

/** Hooks of 1.7.10 mods the modern game asks through the hosts, and private fields mods read by reflection (what runs without a world). */
class ModHooks1710Test {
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
        for (Class<?> hostClass : List.of(LegacyEntityHost.class, LegacyProjectileHost.class, LegacyItemHost.class, LegacyMobHost.class)) {
            var host = (Entity) unsafe.allocateInstance(hostClass);
            var legacy = new OwnHooks1710.FireProof(host);
            put(host, hostClass, "legacy", legacy);
            assertFalse(host.hurtOrSimulate(new DamageSource(types.getOrThrow(DamageTypes.IN_FIRE)), 1.0F));
            assertEquals(1, legacy.fire);
            assertEquals(0, legacy.hits, "the fire is no hit unless the mod makes it one");
            host.lavaHurt();
            assertEquals(1, legacy.lava);
        }
    }

    @Test
    void theWorldAsksItsProviderWhichMobsSpawn() throws ReflectiveOperationException {
        var world = (World) unsafe.allocateInstance(World.class);
        var provider = new OwnHooks1710.DryProvider();
        provider.worldObj = world;
        put(world, World.class, "mcc$provider", provider);
        world.setAllowedSpawnTypes(false, true);
        assertEquals("false,true;", provider.asked);
    }

    @Test
    void theDiggingStateIsTheModernGameModes() throws ReflectiveOperationException {
        var mode = (ServerPlayerGameMode) unsafe.allocateInstance(ServerPlayerGameMode.class);
        var modern = (ServerPlayer) unsafe.allocateInstance(ServerPlayer.class);
        put(modern, ServerPlayer.class, "gameMode", mode);
        DiggingState.write(modern, DiggingState.POS, BlockPos.ZERO);
        DiggingState.write(modern, DiggingState.FINISHED_POS, BlockPos.ZERO);
        assertEquals(-1, ItemInWorldManager.mcc$get$durabilityRemainingOnBlock(new ItemInWorldManager(null)), "nothing is dug without a player");
        var manager = new ItemInWorldManager(null, modern);
        ItemInWorldManager.mcc$set$durabilityRemainingOnBlock(manager, 7);
        ItemInWorldManager.mcc$set$isDestroyingBlock(manager, true);
        ItemInWorldManager.mcc$set$partiallyDestroyedBlockX(manager, 1);
        ItemInWorldManager.mcc$set$partiallyDestroyedBlockY(manager, 2);
        ItemInWorldManager.mcc$set$partiallyDestroyedBlockZ(manager, 3);
        ItemInWorldManager.mcc$set$posY(manager, 5);
        assertEquals(7, ItemInWorldManager.mcc$get$durabilityRemainingOnBlock(manager));
        assertTrue(ItemInWorldManager.mcc$get$isDestroyingBlock(manager));
        assertFalse(ItemInWorldManager.mcc$get$receivedFinishDiggingPacket(manager));
        assertEquals(new BlockPos(1, 2, 3), DiggingState.read(modern, DiggingState.POS, null));
        assertEquals(new BlockPos(0, 5, 0), DiggingState.read(modern, DiggingState.FINISHED_POS, null));
    }
}
