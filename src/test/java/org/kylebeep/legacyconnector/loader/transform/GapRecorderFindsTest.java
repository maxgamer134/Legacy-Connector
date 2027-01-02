package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Gaps;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The recorder finds a gap that is there: a mod's class is marked as the loader marks it, loaded and called as the game would call it with one hook
 * left out, and the report names that hook and what happened. Once for the in-place lanes and once for the shim lanes.
 */
class GapRecorderFindsTest {
    private static ClassNode mod(int version, String name, String... methods) {
        ClassNode c = new ClassNode();
        c.version = version;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = name;
        c.superName = "java/lang/Object";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(init);
        for (String method : methods) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method, "()V", null, null);
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxLocals = 1;
            c.methods.add(m);
        }
        return c;
    }

    private static Class<?> load(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        class Loader extends ClassLoader {
            Loader() {
                super(GapRecorderFindsTest.class.getClassLoader());
            }

            Class<?> define() {
                return defineClass(node.name.replace('/', '.'), bytes, 0, bytes.length);
            }
        }
        return new Loader().define();
    }

    private static void call(Class<?> type, String method) throws ReflectiveOperationException {
        type.getMethod(method).invoke(type.getConstructor().newInstance());
    }

    private static List<String> gaps(String mod) {
        return Gaps.report(Gaps.compare(), mod).stream().filter(l -> l.startsWith("  GAP ")).toList();
    }

    @Test
    void anOldNameTheGameNeverCallsIsASureGapInPlace() throws ReflectiveOperationException {
        GapHooks1201.Classes game = new GapHooks1201.Classes() {
            @Override
            public List<String> supers(String name) {
                return name.startsWith("gapfound/") ? List.of("net/minecraft/world/item/Item") : List.of();
            }

            @Override
            public Set<String> gameMethods(String name) {
                return name.equals("net/minecraft/world/item/Item") ? Set.of("use()V") : null;
            }

            @Override
            public boolean sealed(String owner, String nameAndDesc) {
                return false;
            }
        };
        ClassNode wand = mod(Opcodes.V17, "gapfound/Wand", "use", "useOn");
        GapHooks1201 hooks = new GapHooks1201(game, "gapfoundinplace", List.of(wand));
        hooks.apply(wand);
        hooks.manifest().lines().forEach(Gaps::addLine);
        Class<?> type = load(wand);
        call(type, "use");
        Gaps.trigger(Gaps.Trigger.ITEM_USE, type, "gapfound:wand");
        Gaps.trigger(Gaps.Trigger.ITEM_USE_ON, type, "gapfound:wand");
        List<String> found = gaps("gapfoundinplace");
        assertEquals(1, found.size(), found.toString());
        assertTrue(found.get(0).contains("gapfound.Wand.useOn: item used on a block (gapfound:wand) x1"), found.get(0));
    }

    @Test
    void aShimMethodTheLayerLeavesOutIsASureGap() throws ReflectiveOperationException {
        String shim = "legacyconnector/v0/Block";
        ClassInfo block = new ClassInfo(shim, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        block.methods.put("onBlockActivated()V", Opcodes.ACC_PUBLIC);
        block.methods.put("breakBlock()V", Opcodes.ACC_PUBLIC);
        GapMarksShim marks = new GapMarksShim(new Hierarchy(new ShimIndex(Map.of(shim, block)), null), "gapfoundshim", java.util.Set.of());
        ClassNode lamp = mod(Opcodes.V1_6, "gapfound/Lamp", "onBlockActivated", "breakBlock");
        lamp.superName = shim;
        marks.apply(lamp);
        lamp.superName = "java/lang/Object"; // the shim class itself is not needed to run the mod's methods
        marks.manifest().lines().forEach(Gaps::addLine);
        Class<?> type = load(lamp);
        call(type, "onBlockActivated");
        Gaps.trigger(Gaps.Trigger.BLOCK_USE_EMPTY, type, "gapfound:lamp");
        Gaps.trigger(Gaps.Trigger.BLOCK_BREAK, type, "gapfound:lamp");
        List<String> found = gaps("gapfoundshim");
        assertEquals(1, found.size(), found.toString());
        assertTrue(found.get(0).contains("gapfound.Lamp.breakBlock: block broken by a player (gapfound:lamp) x1"), found.get(0));
    }
}
