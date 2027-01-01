package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.HostedBeds;
import testmod1122.HostHooks1122;

/** Forge's bed methods of a 1.12.2 block, asked through its modern block. */
class BedHooks1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockState hosted(Block legacy, String name) {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("bedhooks", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    @Test
    void aModsBedIsABed() {
        var bag = new HostHooks1122.SleepingBag();
        var state = hosted(bag, "bag");
        assertTrue(state.getBlock() instanceof HostedBeds.Host);
        assertTrue(state.isBed(EmptyBlockGetter.INSTANCE, AT, null));
        assertEquals(Direction.EAST, state.getBedDirection(null, AT));
        state.setBedOccupied(null, AT, null, true);
        assertEquals(true, bag.occupied);
        var spot = state.getRespawnPosition(null, null, AT, 0).orElseThrow().position();
        assertEquals(3.5, spot.x);
        assertEquals(64.1, spot.y, 1e-6);
        assertEquals(2.5, spot.z);
    }

    /** A mod that wakes a sleeper says whether the bed becomes the spawn point; the game's own calls did when they did not wake at once. */
    @Test
    void theCallerSaysWhetherTheBedBecomesTheSpawnPoint() {
        assertTrue(HostedBeds.setsSpawn(false, false));
        assertFalse(HostedBeds.setsSpawn(false, true));
        HostedBeds.waking(false, () -> {
            assertFalse(HostedBeds.setsSpawn(false, false));
            HostedBeds.waking(true, () -> assertTrue(HostedBeds.setsSpawn(false, true)));
            assertFalse(HostedBeds.setsSpawn(false, false));
        });
        assertTrue(HostedBeds.setsSpawn(false, false));
    }

    /** The client's packet handler woke with {@code wakeUpPlayer(false, false, false)}. */
    @Test
    void onTheClientWakingUpSetsNoSpawnPoint() {
        assertFalse(HostedBeds.setsSpawn(true, false));
        assertFalse(HostedBeds.setsSpawn(true, true));
        HostedBeds.waking(true, () -> assertTrue(HostedBeds.setsSpawn(true, false), "a mod that says so itself"));
    }

    @Test
    void anotherBlockIsNone() {
        var state = hosted(new Block(Material.ROCK), "rock");
        assertFalse(state.isBed(EmptyBlockGetter.INSTANCE, AT, null));
        assertTrue(state.getRespawnPosition(null, null, AT, 0).isEmpty());
    }
}
