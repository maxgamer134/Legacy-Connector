package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat;

/** The helpers of the rows InstanceTargets1165Test (loader) checks give the old handlers what 1.16.5 passed. */
class ReshapedTargets1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The box moves as in vanilla's own method, which is private and static now. */
    @Test
    void aPistonMovesABoxAsVanillaDoes() throws Exception {
        var vanilla = PistonMovingBlockEntity.class.getDeclaredMethod("moveByPositionAndProgress", BlockPos.class, AABB.class, PistonMovingBlockEntity.class);
        vanilla.setAccessible(true);
        var progress = PistonMovingBlockEntity.class.getDeclaredField("progress");
        progress.setAccessible(true);
        BlockPos pos = new BlockPos(3, 70, -9);
        AABB box = new AABB(0.1, 0.2, 0.3, 0.7, 0.8, 0.9);
        for (Direction facing : Direction.values()) {
            for (boolean extending : new boolean[] {true, false}) {
                for (float p : new float[] {0.0F, 0.5F, 1.0F}) {
                    PistonMovingBlockEntity be = new PistonMovingBlockEntity(pos, Blocks.MOVING_PISTON.defaultBlockState(), Blocks.STONE.defaultBlockState(), facing, extending, false);
                    progress.setFloat(be, p);
                    assertEquals(vanilla.invoke(null, pos, box, be), BlockEntity1165.moveByPositionAndProgress(be, box), facing + " " + extending + " " + p);
                }
            }
        }
    }

    @Test
    void theConnectionsPlayerIsPassed() throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
        ServerPlayer player = (ServerPlayer) unsafe.allocateInstance(ServerPlayer.class);
        ServerGamePacketListenerImpl connection = (ServerGamePacketListenerImpl) unsafe.allocateInstance(ServerGamePacketListenerImpl.class);
        connection.player = player;
        assertSame(player, MixinTargetCompat.connectionPlayer(connection));
        assertEquals(2, MixinTargetCompat.noChunkPackets().length);
    }

    @Test
    void dataPacksGoToTheHandlerAndBackWithTheFeaturesOfTheWorld() {
        DataPackConfig packs = new DataPackConfig(List.of("vanilla"), List.of("other")), changed = new DataPackConfig(List.of("vanilla", "mod"), List.of());
        WorldDataConfiguration world = new WorldDataConfiguration(packs, FeatureFlags.REGISTRY.allFlags());
        assertSame(packs, MixinTargetCompat.dataPacksOf(world));
        assertSame(packs, MixinTargetCompat.dataPacksOfResult(world));
        assertNull(MixinTargetCompat.dataPacksOfResult(null));
        assertEquals(new WorldDataConfiguration(changed, FeatureFlags.REGISTRY.allFlags()), MixinTargetCompat.dataPacksResult(changed, world));
        assertEquals(new WorldDataConfiguration(changed, WorldDataConfiguration.DEFAULT.enabledFeatures()), MixinTargetCompat.dataPacksResult(changed, null));
    }

    @Test
    void theCamerasBlockIsTheOneAroundIt() {
        assertEquals(new BlockPos(-1, 64, 2), MixinTargetCompat.blockAt(new Vec3(-0.25, 64.9, 2.0)));
    }

    /** NeoForge's language manager selects the language in its constructor, before the game holds it: no language yet, and no stop. */
    @Test
    void noLanguageWhileTheGameHasNoLanguageManager() {
        var client = net.minecraft.client.Minecraft.getInstance();
        org.junit.jupiter.api.Assumptions.assumeTrue(client == null || client.getLanguageManager() == null);
        org.junit.jupiter.api.Assertions.assertNull(MixinTargets1165.languageOf("en_us"));
    }
}
