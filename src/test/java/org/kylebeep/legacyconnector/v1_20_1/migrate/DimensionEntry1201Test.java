package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.util.BlockUtil;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 47's entry point for a level a {@code changeDimension} handler answered (row flag rewrapSelf0 of mixin-targets.tsv, helper
 * {@code MixinTargetCompat.withDestinationLevel}): which branch each departure and destination takes, and where each branch puts the entity.
 */
class DimensionEntry1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final ResourceKey<Level> MOD = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("example", "mining"));

    @Test
    void eachDepartureTakesForgesBranch() {
        // leaving the End for the overworld: the win screen for a player, the world spawn for anything else
        assertEquals(MixinTargetCompat.EntryKind.CREDITS, MixinTargetCompat.entryKind(Level.END, Level.OVERWORLD, true));
        assertEquals(MixinTargetCompat.EntryKind.WORLD_SPAWN, MixinTargetCompat.entryKind(Level.END, Level.OVERWORLD, false));
        // into the End from anywhere: the platform
        for (ResourceKey<Level> from : java.util.List.of(Level.OVERWORLD, Level.NETHER, MOD)) {
            assertEquals(MixinTargetCompat.EntryKind.END_PLATFORM, MixinTargetCompat.entryKind(from, Level.END, true), from.identifier().toString());
            assertEquals(MixinTargetCompat.EntryKind.END_PLATFORM, MixinTargetCompat.entryKind(from, Level.END, false), from.identifier().toString());
        }
        // a portal only into or out of the Nether (the End to the Nether too: only the End-to-overworld pair is special)
        assertEquals(MixinTargetCompat.EntryKind.PORTAL, MixinTargetCompat.entryKind(Level.OVERWORLD, Level.NETHER, true));
        assertEquals(MixinTargetCompat.EntryKind.PORTAL, MixinTargetCompat.entryKind(Level.NETHER, Level.OVERWORLD, false));
        assertEquals(MixinTargetCompat.EntryKind.PORTAL, MixinTargetCompat.entryKind(Level.NETHER, MOD, false));
        assertEquals(MixinTargetCompat.EntryKind.PORTAL, MixinTargetCompat.entryKind(Level.END, Level.NETHER, true));
        // anything else had no entry point: the entity stayed
        assertEquals(MixinTargetCompat.EntryKind.NONE, MixinTargetCompat.entryKind(Level.OVERWORLD, MOD, true));
        assertEquals(MixinTargetCompat.EntryKind.NONE, MixinTargetCompat.entryKind(Level.END, MOD, false));
        assertEquals(MixinTargetCompat.EntryKind.NONE, MixinTargetCompat.entryKind(MOD, Level.OVERWORLD, false));
    }

    @Test
    void theEndArrivalAndPlatformFollowForge() {
        // END_SPAWN_POINT is (100, 50, 0)
        Vec3 player = MixinTargetCompat.endArrival(true, true);
        assertEquals(new Vec3(100.5, 49, 0.5), player, "a player from the overworld stands one lower");
        assertEquals(new BlockPos(100, 49, 0), MixinTargetCompat.endPlatformCenter(player, true), "obsidian under the player's feet");
        Vec3 fromNether = MixinTargetCompat.endArrival(true, false);
        assertEquals(new Vec3(100.5, 50, 0.5), fromNether);
        assertEquals(new BlockPos(100, 50, 0), MixinTargetCompat.endPlatformCenter(fromNether, true));
        Vec3 mob = MixinTargetCompat.endArrival(false, true);
        assertEquals(new Vec3(100.5, 50, 0.5), mob);
        assertEquals(new BlockPos(100, 49, 0), MixinTargetCompat.endPlatformCenter(mob, false), "makeObsidianPlatform's place");
    }

    @Test
    void thePortalArrivalKeepsThePlaceInThePortal() {
        BlockUtil.FoundRectangle exit = new BlockUtil.FoundRectangle(new BlockPos(10, 64, 20), 2, 3);
        // the middle of a 2-wide portal, standing on its floor, a player-sized entity
        assertEquals(new Vec3(11.0, 64, 20.5), MixinTargetCompat.portalArrival(exit, Direction.Axis.X, new Vec3(0.5, 0, 0), 0.6f, 1.8f));
        assertEquals(new Vec3(10.5, 64, 21.0), MixinTargetCompat.portalArrival(exit, Direction.Axis.Z, new Vec3(0.5, 0, 0), 0.6f, 1.8f));
        // at the top of the opening: the room left above the entity
        Vec3 top = MixinTargetCompat.portalArrival(exit, Direction.Axis.X, new Vec3(0, 1, 0.25), 0.6f, 1.8f);
        assertEquals(10.3, top.x, 1e-6);
        assertEquals(65.2, top.y, 1e-6);
        assertEquals(20.75, top.z, 1e-6);
        // the motion turns a quarter when the exit portal lies on the other axis
        Vec3 motion = new Vec3(1, 2, 3);
        assertSame(motion, MixinTargetCompat.portalMotion(motion, true));
        assertEquals(new Vec3(3, 2, -1), MixinTargetCompat.portalMotion(motion, false));
    }

    @Test
    void anUnchangedOrMissingLevelKeepsTheTransition() {
        DimensionTransition t = new DimensionTransition(null, Vec3.ZERO, Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING);
        assertSame(t, MixinTargetCompat.withDestinationLevel(new Object(), t, null), "no answer");
        assertSame(t, MixinTargetCompat.withDestinationLevel(new Object(), t, t.newLevel()), "the same level");
    }
}
