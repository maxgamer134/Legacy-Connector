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
class GuestTiles1122MixinTest {
    private static final Map<String, List<String>> TARGETS = Map.of(
            "GuestTilesState1122Mixin", List.of("net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase"),
            "GuestTileShown1122Mixin", List.of("net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo"),
            "GuestDispenserMixin", List.of("net.minecraft.world.level.block.DispenserBlock", "net.minecraft.world.level.block.DropperBlock"),
            "LeftHostRegionMixin", List.of("net.minecraft.server.level.WorldGenRegion"), "LeftHostChunkMixin", List.of("net.minecraft.world.level.chunk.LevelChunk"));

    @TempDir
    static Path dir;
    private static final Map<String, ClassNode> MADE = new java.util.HashMap<>();

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        for (var t : TARGETS.entrySet()) {
            Files.writeString(root.resolve(t.getKey() + ".json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                    + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"" + t.getKey() + "\"]}");
            for (String target : t.getValue()) {
                String name = t.getKey() + "-" + target.substring(target.lastIndexOf('.') + 1);
                Path made = dir.resolve(name + ".class");
                FakePlayers1201MixinTest.run(dir, "apply-" + name, root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                        made.toString(), t.getKey() + ".json", target, root.toString());
                ClassNode node = new ClassNode();
                new ClassReader(Files.readAllBytes(made)).accept(node, 0);
                MADE.put(name, node);
            }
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
                List.of("getAnalogOutputSignal", "guestSignal"))) asks("GuestTilesState1122Mixin-BlockBehaviour$BlockStateBase", place.get(0), place.get(1));
    }

    @Test
    void aChunkTellsOfTheGamesBlockEntity() {
        asks("GuestTileShown1122Mixin-ClientboundLevelChunkPacketData$BlockEntityInfo", "create", "guestShown1122");
    }

    @Test
    void dispenserAndDropperDispenseFromAGuest() {
        asks("GuestDispenserMixin-DispenserBlock", "dispenseFrom", "guestDispenser");
        asks("GuestDispenserMixin-DropperBlock", "dispenseFrom", "guestDispenser");
    }

    @Test
    void aChunkLetsNoHostOfTheOldBlockIntoAGamesBlock() {
        asks("LeftHostRegionMixin-WorldGenRegion", "setBlock", "leftHost");
        asks("LeftHostChunkMixin-LevelChunk", "setBlockEntity", "leftHost");
        asks("LeftHostChunkMixin-LevelChunk", "setBlockState", "leftHostInPlace");
    }
}
