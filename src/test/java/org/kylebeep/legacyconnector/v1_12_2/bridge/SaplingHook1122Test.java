package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.SaplingGrowTreeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** A sapling of the modern game asks Minecraft 1.12.2's {@code TerrainGen.saplingGrowTree} when a coremod put code into it, also when no mod listens to its event. */
class SaplingHook1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);
    private static final String KEY = "net/minecraftforge/event/terraingen/TerrainGen.saplingGrowTree(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;)Z#head";

    /** Counts the numbers drawn: the method takes a random made from one, and nothing else here draws any. */
    private static final class Counting extends SingleThreadedRandomSource {
        int drawn;

        Counting() {
            super(1);
        }

        @Override
        public long nextLong() {
            drawn++;
            return super.nextLong();
        }
    }

    public static final class Denies {
        int heard;

        @SubscribeEvent
        public void sapling(SaplingGrowTreeEvent event) {
            heard++;
            event.setResult(Event.Result.DENY);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int[] grow(net.neoforged.bus.api.IEventBus bus, net.minecraft.world.level.block.Block plant) throws Exception {
        var random = new Counting();
        var event = bus.post(new BlockGrowFeatureEvent(BlocksLevel.of(Map.of(AT, plant.defaultBlockState())).withServer(), random, AT, null));
        return new int[] {random.drawn, event.isCanceled() ? 1 : 0};
    }

    @SuppressWarnings("unchecked")
    @Test
    void theHookedMethodIsAskedWithoutAListener() throws Exception {
        var field = CoremodSites.class.getDeclaredField("LISTED");
        field.setAccessible(true);
        var listed = (Map<String, List<?>>) field.get(null);
        var plain = BusBuilder.builder().build();
        plain.start();
        GameEvents1122.saplings(plain);
        assertEquals(0, grow(plain, Blocks.OAK_SAPLING)[0], "no hook, nobody listens");
        var bus = BusBuilder.builder().build();
        bus.start();
        assertFalse(listed.containsKey(KEY));
        listed.put(KEY, List.of());
        try {
            GameEvents1122.saplings(bus);
        } finally {
            listed.remove(KEY);
        }
        assertEquals(List.of(1, 0), java.util.Arrays.stream(grow(bus, Blocks.OAK_SAPLING)).boxed().toList(), "asked, and the tree grows");
        assertEquals(0, grow(bus, Blocks.BROWN_MUSHROOM)[0], "a mushroom was no sapling");
        var denies = new Denies();
        MinecraftForge.TERRAIN_GEN_BUS.register(denies);
        try {
            assertEquals(1, grow(bus, Blocks.OAK_SAPLING)[1], "the method's answer stops the tree");
            assertEquals(1, denies.heard);
            assertTrue(grow(plain, Blocks.OAK_SAPLING)[1] == 1, "a listener that comes later is asked too");
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(denies);
        }
    }
}
