package org.kylebeep.legacyconnector.mixinplugin.late;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The places in the game's classes where the layer asks for a mod's tile entity in a block of the game. */
class GuestTiles1710MixinTest {
    private static final Map<String, String> TARGETS = Map.of("GuestTilesState1710Mixin", "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase",
            "GuestTileShown1710Mixin", "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo",
            "LeftHostRegionMixin", "net.minecraft.server.level.WorldGenRegion", "LeftHostChunkMixin", "net.minecraft.world.level.chunk.LevelChunk",
            "GuestDispenserMixin", "net.minecraft.world.level.block.DispenserBlock", "LiquidBlockPlacedStill1710Mixin", "net.minecraft.world.level.block.LiquidBlock");

    @TempDir
    static Path dir;
    private static final Map<String, ClassNode> MADE = new java.util.HashMap<>();

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        for (var t : TARGETS.entrySet()) {
            Files.writeString(root.resolve(t.getKey() + ".json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                    + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"" + t.getKey() + "\"]}");
            Path made = dir.resolve(t.getKey() + ".class");
            FakePlayers1201MixinTest.run(dir, "apply-" + t.getKey(), root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    made.toString(), t.getKey() + ".json", t.getValue(), root.toString());
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(made)).accept(node, 0);
            MADE.put(t.getKey(), node);
        }
    }

    private static void asks(String mixin, String method, String part) {
        for (var m : MADE.get(mixin).methods) {
            if (!m.name.equals(method)) continue;
            for (var in : m.instructions) if (in instanceof MethodInsnNode call && call.name.contains(part)) return;
        }
        throw new AssertionError(method + " does not ask " + part);
    }

    @Test
    void aBlockWithAGuestTicksOpensSpillsAndSignals() {
        for (var place : List.of(List.of("getTicker", "guestTicks"), List.of("useWithoutItem", "guestOpens"), List.of("onRemove", "guestSpills"),
                List.of("getAnalogOutputSignal", "guestSignal"))) asks("GuestTilesState1710Mixin", place.get(0), place.get(1));
    }

    @Test
    void aChunkTellsOfTheGamesBlockEntity() {
        asks("GuestTileShown1710Mixin", "create", "guestShown1710");
    }

    @Test
    void theGamesDispenserAsksForAGuest() {
        asks("GuestDispenserMixin", "dispenseFrom", "guestDispenser");
    }

    @Test
    void aNewLiquidAsksWhetherItIsStill() {
        asks("LiquidBlockPlacedStill1710Mixin", "onPlace", "staysStill1710");
    }

    @Test
    void aChunkLetsNoHostOfTheOldBlockIntoAGamesBlock() {
        asks("LeftHostRegionMixin", "setBlock", "leftHost");
        asks("LeftHostChunkMixin", "setBlockEntity", "leftHost");
        asks("LeftHostChunkMixin", "setBlockState", "leftHostInPlace");
    }
}
