package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.7.10 configs whose mixins the mod's code lists at launch: what their mixins add to legacy API classes is there without asking that code. */
class CodeListedMixins1710Test implements Opcodes {
    private static final String M = "Lorg/spongepowered/asm/mixin/";
    private static final String SHIM = "legacyconnector/v1_7_10/net/minecraft/";
    private static final String TESSELLATOR = SHIM + "client/renderer/Tessellator", SKULL = SHIM + "tileentity/TileEntitySkull";

    private final Map<String, ClassNode> nodes = new LinkedHashMap<>();

    private ClassNode type(String name, int access) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC | access;
        n.name = name;
        n.superName = "java/lang/Object";
        nodes.put(name, n);
        return n;
    }

    /** A mixin that adds {@code duck} with its method and changes a method of the game. */
    private ClassNode mixin(String name, String target, String duck) {
        ClassNode n = type(name, ACC_ABSTRACT);
        AnnotationNode a = new AnnotationNode(M + "Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        if (duck != null) {
            type(duck, ACC_ABSTRACT | ACC_INTERFACE).methods.add(new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "lib$is", "()Z", null, null));
            n.interfaces = new ArrayList<>(List.of(duck));
            MethodNode is = new MethodNode(ACC_PUBLIC, "lib$is", "()Z", null, null);
            is.visitInsn(ICONST_1);
            is.visitInsn(IRETURN);
            n.methods.add(is);
        }
        MethodNode change = new MethodNode(ACC_PRIVATE, "change", "()V", null, null);
        change.visitInsn(RETURN);
        AnnotationNode inject = new AnnotationNode(M + "injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("draw"))));
        change.visibleAnnotations = new ArrayList<>(List.of(inject));
        n.methods.add(change);
        return n;
    }

    private MixinQueue.Decisions own;
    private String lists = "";

    private Map<String, JsonObject> applied(Set<String> dropped, String... configs) {
        Map<String, ClassInfo> shim = new HashMap<>();
        for (String c : List.of("java/lang/Object", TESSELLATOR, SKULL)) shim.put(c, new ClassInfo(c, c.startsWith("java") ? null : "java/lang/Object", List.of(), ACC_PUBLIC));
        shim.get(TESSELLATOR).methods.put("draw()I", ACC_PUBLIC);
        Hierarchy h = new Hierarchy(new ShimIndex(shim), getClass().getClassLoader(), Map.of(), LegacyVersion.V1_7_10);
        for (ClassNode n : nodes.values()) h.addLocal(ClassInfo.of(n));
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (String c : configs) files.put(c, ("{\"package\": \"lib.mixins\"" + lists + "}").getBytes(StandardCharsets.UTF_8));
        LegacyJar jar = new LegacyJar(Path.of("lib.jar"));
        jar.version = LegacyVersion.V1_7_10;
        LegacyMixinConfigs.apply(jar, files, nodes, h, dropped, n -> n, LegacyModSet.of(id -> false, List.of(), "1.7.10"), own, new HashSet<>());
        Map<String, JsonObject> out = new LinkedHashMap<>();
        for (String c : jar.mixinConfigResources) out.put(c, new Gson().fromJson(new String(files.get(c), StandardCharsets.UTF_8), JsonObject.class));
        return out;
    }

    @Test
    void theInterfacesOfMixinsOnTheGameAreAdded() {
        ClassNode draw = mixin("lib/mixins/MixinTessellator", TESSELLATOR, "lib/Compiling"), skull = mixin("lib/mixins/MixinSkull", SKULL, "lib/Rotating");
        ClassNode only = mixin("lib/mixins/MixinDraw", TESSELLATOR, null);
        Set<String> dropped = new HashSet<>();
        var configs = applied(dropped, "mixins.lib.early.json");
        assertEquals(1, configs.size());
        JsonObject config = configs.values().iterator().next();
        assertEquals("[\"MixinTessellator\"]", config.get("client").toString(), "a dedicated server does not apply it");
        assertEquals("[\"MixinSkull\"]", config.get("mixins").toString());
        for (ClassNode n : List.of(draw, skull)) {
            assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("lib$is")));
            assertFalse(n.methods.stream().anyMatch(m -> m.name.equals("change")), "the change to the game's code stays out");
        }
        assertTrue(dropped.contains(only.name.replace('/', '.')), "reported as not applied");
    }

    @Test
    void aMixinOnAModsClassIsTheModsOwnChoice() {
        type("other/Machine", 0);
        mixin("lib/mixins/MixinMachine", "other/Machine", "lib/Compiling");
        Set<String> dropped = new HashSet<>();
        assertTrue(applied(dropped, "mixins.lib.late.json").isEmpty());
        assertTrue(dropped.isEmpty());
    }

    /** What the mod's loader named is applied, and only that; a file that has the lists, but empty, says no more than one without them. */
    @Test
    void theMixinsTheModsLoaderNamesAreApplied() {
        type("other/Machine", 0);
        mixin("lib/mixins/MixinMachine", "other/Machine", null);
        mixin("lib/mixins/MixinOff", "other/Machine", null);
        mixin("lib/mixins/MixinSkull", SKULL, "lib/Rotating");
        own = new MixinQueue.Decisions(Set.of(), Map.of(), List.of(), Map.of("mixins.lib.late.json", Set.of("MixinMachine")), Set.of());
        for (String empty : List.of("", ", \"mixins\": [], \"client\": [], \"server\": []")) {
            lists = empty;
            var config = applied(new HashSet<>(), "mixins.lib.late.json").values().iterator().next();
            assertEquals("[\"MixinSkull\",\"MixinMachine\"]", config.get("mixins").toString());
        }
    }

    @Test
    void twoConfigsOfOnePackageListAMixinOnce() {
        mixin("lib/mixins/MixinSkull", SKULL, "lib/Rotating");
        assertEquals(1, applied(new HashSet<>(), "mixins.lib.early.json", "mixins.lib.late.json").size());
    }
}
