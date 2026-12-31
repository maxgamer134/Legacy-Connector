package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.synth.SynthDemand;
import org.kylebeep.legacyconnector.loader.synth.SynthJarBuilder;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The members of unfinished API in the audit file: under the keys the generated classes count their calls by. */
class UnfinishedMembersTest implements Opcodes {
    private static final LegacyVersion V = LegacyVersion.V1_7_10;
    private static final String SYNTH = V.synthPrefix() + "net/legacy/Gone";
    private static final String SHIM = V.shimPrefix() + "net/legacy/Here";

    private static TreeSet<String> list(JsonObject o, String name) {
        TreeSet<String> out = new TreeSet<>();
        o.getAsJsonArray(name).forEach(e -> out.add(e.getAsString()));
        return out;
    }

    /** What every generated method gives to {@code Synth.stub}. */
    private static TreeSet<String> stubKeys(Map<String, byte[]> classes) {
        TreeSet<String> out = new TreeSet<>();
        for (byte[] b : classes.values()) {
            ClassNode n = new ClassNode();
            new ClassReader(b).accept(n, 0);
            for (MethodNode m : n.methods) {
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode call && call.name.equals("stub") && call.getPrevious() instanceof LdcInsnNode key) out.add((String) key.cst);
                }
            }
        }
        return out;
    }

    @Test
    void theListHasTheKeysTheGeneratedMethodsCountBy() {
        Map<String, ClassInfo> shim = new HashMap<>();
        shim.put("java/lang/Object", new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC));
        shim.put(SHIM, new ClassInfo(SHIM, "java/lang/Object", List.of(), ACC_PUBLIC));
        ShimIndex index = new ShimIndex(shim);
        Hierarchy h = new Hierarchy(index, null, Map.of(), V);

        ClassNode mod = new ClassNode();
        mod.version = V1_8;
        mod.access = ACC_PUBLIC;
        mod.name = "mod/Caller";
        mod.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + SYNTH + ";L" + SHIM + ";)V", null, null);
        mod.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, SYNTH, "take", "(L" + SHIM + ";)V", false);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SHIM, "missing", "(L" + SYNTH + ";)V", false);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKESTATIC, SHIM, "missingStatic", "(I)V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SYNTH, "field", "I");
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        h.addLocal(ClassInfo.of(mod));
        LinkReport report = new LinkReport();
        SynthDemand demand = new SynthDemand();
        ShimLinker.apply(mod, h, report, demand);
        demand.classes.add(SYNTH);

        // the text is all that is kept of a cached translation
        JsonObject found = UnfinishedMembers.of(V, "  note: x\n  0 unresolved link(s)\n" + report.render() + "  audit: ...\n    - no.Member.x()V   <- y\n", null);
        TreeSet<String> counted = list(found, "counted");
        assertEquals(3, counted.size(), counted + "\n" + report.render());
        assertTrue(counted.contains("net.legacy.Gone.take(L" + SHIM + ";)V"), counted.toString());
        TreeSet<String> keys = stubKeys(new SynthJarBuilder(V, index, null, demand).build());
        assertTrue(keys.containsAll(counted), counted + " in " + keys);
        assertEquals(new TreeSet<>(List.of("net.legacy.Gone.field:I")), list(found, "notCounted"));
    }

    @Test
    void constructorsAreNotCounted() {
        String text = "  " + LinkReport.SYNTHESIZED + " [2]\n    - legacyconnector_synth.v1_7_10.a.B.<init>(I)V   <- m.X\n    - legacyconnector.v1_7_10.a.C.<init>(I)V -> (IZ)V   <- m.X (+3 more)\n";
        JsonObject o = UnfinishedMembers.of(V, text, null);
        assertEquals(new TreeSet<>(), list(o, "counted"));
        assertEquals(2, list(o, "notCounted").size());
    }

    @Test
    void aJarOf1201ListsItsSoftLinks() {
        JsonObject audit = new Gson().fromJson("{\"kinds\":{\"soft-link\":[{\"member\":\"net/minecraft/A.b(Lnet/minecraft/C;)V  [no-op]\",\"sites\":1},"
                + "{\"member\":\"net/minecraft/A.fluent()V  [ignored]\",\"sites\":1}],\"soft-link-hot\":[{\"member\":\"net/minecraft/A.hot()V  [throws; the mod's own class]\",\"sites\":2}],"
                + "\"facade-stub\":[{\"member\":\"x.Y.z()V  [empty]\",\"sites\":1}]}}", JsonObject.class);
        JsonObject o = UnfinishedMembers.of(LegacyVersion.V1_20_1, "  Synthesized legacy APIs (link, but have no behaviour yet) [1]\n    - a.b()V   <- c\n", audit);
        assertEquals(new TreeSet<>(List.of("net.minecraft.A.b(Lnet.minecraft.C;)V", "net.minecraft.A.hot()V")), list(o, "counted"));
        assertEquals(new TreeSet<>(List.of("net.minecraft.A.fluent()V")), list(o, "notCounted"));
    }

    @Test
    void aJarWithoutReadableReportsGoesWithoutTheList() {
        JsonObject jar = new JsonObject();
        UnfinishedMembers.addTo(jar, V, null, null);
        assertEquals(new TreeSet<>(), list(jar.getAsJsonObject("unfinished"), "counted"));
        UnfinishedMembers.addTo(jar, LegacyVersion.V1_20_1, null, new Gson().fromJson("{\"kinds\":{\"soft-link\":[{}]}}", JsonObject.class));
        assertFalse(jar.has("unfinished"));
    }
}
