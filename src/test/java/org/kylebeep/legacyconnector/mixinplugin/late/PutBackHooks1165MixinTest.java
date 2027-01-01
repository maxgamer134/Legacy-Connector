package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins that put 1.16-1.18's hook points back, applied by the real Mixin to the game's own classes: every place is found. */
class PutBackHooks1165MixinTest {
    @Test
    void theBlockActionPacketsGoThroughThePutBack(@TempDir Path dir) throws Exception {
        ClassNode n = applied(dir, "SendBlockActionLegacy1182Mixin", "net.minecraft.client.multiplayer.MultiPlayerGameMode");
        for (String m : List.of("startPrediction", "startDestroyBlock", "stopDestroyBlock")) {
            assertTrue(method(n, m).stream().anyMatch(c -> c.contains("legacyconnector$send")), m + " " + method(n, m));
            assertTrue(method(n, m).stream().noneMatch("send"::equals), m + " still sends past it: " + method(n, m));
        }
        assertEquals(1, method(n, "sendBlockAction").stream().filter("send"::equals).count());
        MethodNode put = find(n, "sendBlockAction");
        assertTrue((put.access & Opcodes.ACC_PRIVATE) != 0);
    }

    @Test
    void theLevelsHaveUpdateChunkPos(@TempDir Path server, @TempDir Path client) throws Exception {
        for (ClassNode n : List.of(applied(server, "ServerLevelChunkPosLegacy1165Mixin", "net.minecraft.server.level.ServerLevel"),
                applied(client, "ClientLevelChunkPosLegacy1165Mixin", "net.minecraft.client.multiplayer.ClientLevel"))) {
            assertTrue((find(n, "updateChunkPos").access & Opcodes.ACC_PUBLIC) != 0);
            assertTrue(method(n, "legacyconnector$mayChangeSection").contains("updateChunkPos"));
            assertTrue(n.interfaces.contains("org/kylebeep/legacyconnector/v1_16_5/migrate/EntityChunkPos1165$Level"));
        }
    }

    @Test
    void anEntityLeavesThroughTheOldPlaces(@TempDir Path level, @TempDir Path callbacks) throws Exception {
        ClassNode n = applied(level, "ServerLevelEntityRemovedLegacy1165Mixin", "net.minecraft.server.level.ServerLevel");
        assertEquals(List.of("onEntityRemoved"), method(n, "lc$unloadEntity"));
        assertEquals("net/minecraft/server/level/ServerLevel", ((MethodInsnNode) java.util.Arrays.stream(find(n, "lc$unloadEntity").instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow()).owner);
        assertTrue((find(n, "onEntityRemoved").access & Opcodes.ACC_PUBLIC) != 0);
        // the wrapped method itself: Mixin does not know MixinExtras in this run, so only that the class still has the place
        ClassNode c = new ClassNode();
        new ClassReader("net.minecraft.server.level.ServerLevel$EntityCallbacks").accept(c, 0);
        assertTrue(c.methods.stream().anyMatch(m -> m.name.equals("onTrackingEnd") && m.desc.equals("(Lnet/minecraft/world/entity/Entity;)V")));
        assertTrue(c.fields.stream().anyMatch(f -> f.name.equals("this$0")));
    }

    @Test
    void bothSectionCallbacksAskFirst(@TempDir Path persistent, @TempDir Path transient_) throws Exception {
        for (ClassNode n : List.of(applied(persistent, "EntitySectionCallbackLegacy1165Mixin", "net.minecraft.world.level.entity.PersistentEntitySectionManager$Callback"),
                applied(transient_, "EntitySectionCallbackLegacy1165Mixin", "net.minecraft.world.level.entity.TransientEntitySectionManager$Callback"))) {
            List<String> calls = method(n, "onMove");
            int ask = -1;
            for (int i = 0; i < calls.size() && ask < 0; i++) if (calls.get(i).contains("staysInItsSection")) ask = i;
            assertTrue(ask >= 0 && ask < calls.indexOf("blockPosition"), calls.toString());
        }
    }

    @Test
    void theFrustumSearchAndTheLevelAskTheCameraWatch(@TempDir Path frustum, @TempDir Path level) throws Exception {
        ClassNode n = applied(frustum, "FrustumCameraWatchMixin", "net.minecraft.client.renderer.culling.Frustum");
        List<String> calls = method(n, "offsetToFullyIncludeCameraCube");
        assertTrue(calls.stream().anyMatch(c -> c.contains("legacyconnector$searchStarts")), calls.toString());
        assertTrue(calls.stream().anyMatch(c -> c.contains("legacyconnector$searchEnds")), calls.toString());
        ClassNode l = applied(level, "LevelRendererCameraWatchMixin", "net.minecraft.client.renderer.LevelRenderer");
        assertTrue(method(l, "renderLevel").stream().anyMatch(c -> c.contains("legacyconnector$cameraUsable")));
    }

    @Test
    void theAngleCallIsRememberedAndComesBeforeEveryMatrix(@TempDir Path dir) throws Exception {
        ClassNode n = applied(dir, "GameRendererFovCall1165Mixin", "net.minecraft.client.renderer.GameRenderer");
        assertTrue(method(n, "getFov").stream().anyMatch(c -> c.contains("legacyconnector$fovArguments")));
        for (MethodNode m : n.methods) {
            List<String> calls = calls(m);
            int matrix = calls.indexOf("getProjectionMatrix");
            if (matrix >= 0) assertTrue(calls.subList(0, matrix).contains("getFov"), m.name + " asks for a matrix without the angle: " + calls);
        }
    }

    @Test
    void aBlockHasForgesPlantQuestionAndItsStateAsksIt(@TempDir Path block, @TempDir Path state) throws Exception {
        ClassNode n = applied(block, "BlockSoilLegacy1201Mixin", "net.minecraft.world.level.block.Block");
        // one method of that name: mods' hooks name it without a descriptor
        assertEquals(1, n.methods.stream().filter(m -> m.name.equals("canSustainPlant")).count());
        MethodNode old = find(n, "canSustainPlant");
        assertTrue((old.access & Opcodes.ACC_PUBLIC) != 0 && old.desc.endsWith("IPlantable;)Z"), old.desc);
        assertTrue(n.interfaces.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/PlantSoil1201$Old"));
        // an override's super call runs this very method, with its hooks, not the override again
        assertEquals(List.of("lookup", "findSpecial", "invokeExact"), method(n, "legacyconnector$blockSoil").stream()
                .filter(List.of("lookup", "findSpecial", "invokeExact", "canSustainPlant", "body")::contains).toList());
        ClassNode s = applied(state, "BlockStateSoilLegacy1201Mixin", "net.minecraft.world.level.block.state.BlockState");
        assertEquals("(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
                + "Lnet/minecraft/world/level/block/state/BlockState;)Lnet/neoforged/neoforge/common/util/TriState;", find(s, "canSustainPlant").desc);
        assertTrue(method(s, "canSustainPlant").indexOf("canSustainPlant") < method(s, "canSustainPlant").indexOf("ask"));
    }

    @Test
    void theChunkMapHasBothDistances(@TempDir Path dir) throws Exception {
        ClassNode n = applied(dir, "ChunkMapExtraTrackingMixin", "net.minecraft.server.level.ChunkMap");
        assertEquals(java.util.Set.of("(Lnet/minecraft/world/level/ChunkPos;II)I", "(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/server/level/ServerPlayer;Z)I"),
                n.methods.stream().filter(m -> m.name.equals("checkerboardDistance") && (m.access & Opcodes.ACC_STATIC) != 0).map(m -> m.desc)
                        .collect(java.util.stream.Collectors.toSet()));
    }

    /** BiomeForest.getGrassColorAtPos darkened what the listeners of the grass colour event had answered; the other biomes asked them last. */
    @Test
    void theGrassColourIsAskedForBeforeARoofedForestDarkensItAndLastElsewhere(@TempDir Path dir) throws Exception {
        List<String> calls = method(applied(dir, "BiomeColorEventsMixin", "net.minecraft.world.level.biome.Biome"), "getGrassColor");
        int before = -1, last = -1;
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i).contains("legacyconnector$beforeDarkening")) before = i;
            if (calls.get(i).contains("legacyconnector$grassColor")) last = i;
        }
        int darkens = calls.indexOf("modifyColor");
        assertTrue(before >= 0 && before < darkens && darkens < last, calls.toString());
    }

    @Test
    void aCopyInAnotherDimensionIsToldOfItsOldSelfLast(@TempDir Path dir) throws Exception {
        List<String> calls = method(applied(dir, "EntityLegacyDataMixin", "net.minecraft.world.entity.Entity"), "restoreFrom");
        int told = -1;
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).contains("legacyconnector$copyPortal")) told = i;
        assertTrue(calls.contains("load") && told > calls.indexOf("load"), "after the stored data was read: " + calls);
        assertEquals(calls.size() - 1, told, calls.toString());
    }

    private static MethodNode find(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow(() -> new AssertionError("no " + name));
    }

    static List<String> method(ClassNode n, String name) {
        return calls(find(n, name));
    }

    static List<String> calls(MethodNode m) {
        List<String> out = new java.util.ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.name);
        return out;
    }

    /** The one check stands in front of everything the player's tick does. */
    @Test
    void anArrivingPlayerWaitsForItsChunk(@TempDir Path dir) throws Exception {
        List<String> tick = method(applied(dir, "LocalPlayerArrivalMixin", "net.minecraft.client.player.LocalPlayer"), "tick");
        int wait = tick.stream().filter(c -> c.contains("legacyconnector$waitForGround")).findFirst().map(tick::indexOf).orElse(-1);
        assertTrue(wait >= 0 && wait < tick.indexOf("hasChunkAt"), tick.toString());
    }

    /** The keys are copied where the game asks whether it looks from the player, and nothing else is asked there. */
    @Test
    void aRidersKeysAreAskedForWithTheCamera(@TempDir Path dir) throws Exception {
        List<String> step = method(applied(dir, "LocalPlayerRiderKeys1710Mixin", "net.minecraft.client.player.LocalPlayer"), "serverAiStep");
        int own = step.indexOf("isControlledCamera");
        assertTrue(own >= 0 && own + 1 < step.size() && step.get(own + 1).contains("legacyconnector$ridersKeys"), step.toString());
    }

    static ClassNode applied(Path dir, String mixin, String target) throws Exception {
        return applied(dir, List.of(mixin), target, null);
    }

    /** The layer's mixins, in the config's order, and then those of a mod's mixin class (null: no mod). */
    static ClassNode applied(Path dir, List<String> mixins, String target, Class<?> modsPackage, String... modMixins) throws Exception {
        Path root = dir.resolve("root"), out = dir.resolve("out.class"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("one.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"" + String.join("\",\"", mixins) + "\"],\"injectors\":{\"defaultRequire\":1}}");
        if (modsPackage != null) {
            Files.writeString(root.resolve("mod.json"), "{\"package\":\"" + modsPackage.getPackageName() + ".mixins\",\"compatibilityLevel\":\"JAVA_21\","
                    + "\"mixins\":[\"" + String.join("\",\"", modMixins) + "\"],\"injectors\":{\"defaultRequire\":1}}");
        }
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx256m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(),
                out.toString(), modsPackage == null ? "one.json" : "one.json,mod.json", target).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(out)).accept(node, 0);
        return node;
    }
}
