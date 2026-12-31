package org.kylebeep.legacyconnector.compat.twilightforest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** An add-on compares the config's dimension id with the one an event names. */
class TwilightForestNumber1122Test {
    private static final ResourceKey<Level> FOREST = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("twilightforest:twilight_forest"));
    private static final ResourceLocation ALPHA = ResourceLocation.parse("aaa:alpha");
    private final Supplier<Set<ResourceLocation>> levels = DimensionManager.mcc$levels;
    private final Config config = new Config();

    /** The library's {@code TFConfig.Dimension}. */
    public static final class Config {
        public int dimensionID = 7;
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() {
        DimensionManager.mcc$levels = () -> null;
        WorldStateReset.serverStopped();
        TwilightForestNative1122.config(config);
    }

    @AfterEach
    void end() {
        DimensionManager.mcc$levels = levels;
        WorldStateReset.serverStopped();
    }

    private static void open(ResourceLocation... dimensions) {
        DimensionManager.mcc$levels = () -> Set.of(dimensions);
        DimensionManager.mcc$modernNumbers(Map.of()); // what the world remembers: nothing yet
    }

    private void leave() {
        DimensionManager.mcc$levels = () -> null;
        WorldStateReset.serverStopped();
        WorldStateReset.clientLoggedOut();
        assertEquals(WorldBridge1122.formerId(FOREST), config.dimensionID, "outside a world");
    }

    private void anAddOnRecognisesTheForest() {
        assertEquals(EventBridge1122.dimensionId(FOREST), config.dimensionID);
        assertNotEquals(WorldBridge1122.formerId(FOREST), config.dimensionID);
    }

    @Test
    void inEachWorldItIsTheNumberEventsName() {
        assertEquals(WorldBridge1122.formerId(FOREST), config.dimensionID, "at startup");
        open(FOREST.location());
        anAddOnRecognisesTheForest();
        int first = config.dimensionID;
        leave();
        open(ALPHA, FOREST.location());
        anAddOnRecognisesTheForest();
        assertNotEquals(first, config.dimensionID);
        leave();
        open(ALPHA);
        assertEquals(WorldBridge1122.formerId(FOREST), config.dimensionID, "a world without the forest");
    }

    /** NeoForge posts the stop before it forgets the server, so the closed world's dimensions are still listed while the numbers are cleared. */
    @Test
    void theNextWorldStartsWithoutTheClosedWorldsNumbers() {
        open(FOREST.location());
        int first = config.dimensionID;
        WorldStateReset.serverStopped();
        assertEquals(WorldBridge1122.formerId(FOREST), config.dimensionID, "outside a world");
        open(ALPHA, FOREST.location());
        assertEquals(first, DimensionManager.mcc$idOf(ResourceKey.create(Registries.DIMENSION, ALPHA)), "the first free number, as in a fresh session");
        assertNotEquals(first, DimensionManager.mcc$modernNumbers().get(FOREST.location().toString()), "saved with the new world");
        anAddOnRecognisesTheForest();
    }

    @Test
    void itFollowsWhenAModTakesTheNumber() {
        open(FOREST.location());
        int taken = config.dimensionID;
        DimensionManager.registerDimension(taken, DimensionType.NETHER);
        try {
            assertNotEquals(taken, config.dimensionID);
            anAddOnRecognisesTheForest();
        } finally {
            DimensionManager.unregisterDimension(taken);
        }
    }

    @Test
    void onAServerItIsTheServersNumber() {
        DimensionManager.mcc$serversNumbers(Map.of(FOREST.location().toString(), 57));
        assertEquals(57, config.dimensionID);
        anAddOnRecognisesTheForest();
        leave();
    }
}
