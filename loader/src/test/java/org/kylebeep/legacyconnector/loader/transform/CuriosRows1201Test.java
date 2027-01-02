package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Rows for methods Curios 9 still declares with the 1.20.1 descriptor but answers otherwise (holders for attributes, ids for UUIDs, lists that take nothing). */
class CuriosRows1201Test implements Opcodes {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/CuriosCompat";
    private static final String EVENT = "top/theillusivec4/curios/api/event/CurioAttributeModifierEvent";
    private static final String STACKS = "top/theillusivec4/curios/api/type/inventory/ICurioStacksHandler";
    private static final String CURIO = "top/theillusivec4/curios/api/type/capability/ICurioItem";

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** The native build with one class that declares the method. */
    private static void installed(Path dir, String owner, int access, String name, String desc) throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, access | ACC_ABSTRACT, owner, null, "java/lang/Object", null);
        cw.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, name, desc, null, null).visitEnd();
        cw.visitEnd();
        Path jar = dir.resolve("native-curios.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry(owner + ".class"));
            z.write(cw.toByteArray());
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
    }

    private static ClassNode cls(String name) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static void migrate(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    private static MethodInsnNode migratedCall(String owner, boolean itf, String name, String desc) {
        ClassNode n = cls("test/Listener");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "(L" + owner + ";)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(itf ? INVOKEINTERFACE : INVOKEVIRTUAL, owner, name, desc, itf));
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        migrate(n);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) return c;
        throw new AssertionError("the call is gone");
    }

    @Test
    void theEventsModifiersAreKeyedByAttributeForTheMod(@TempDir Path dir) throws IOException {
        String desc = "()Lcom/google/common/collect/Multimap;";
        installed(dir, EVENT, ACC_PUBLIC, "getModifiers", desc);
        MethodInsnNode call = migratedCall(EVENT, false, "getModifiers", desc);
        assertEquals(HELPER + ".eventModifiers(L" + EVENT + ";)Lcom/google/common/collect/Multimap;", call.owner + "." + call.name + call.desc);
    }

    @Test
    void theEventsOriginalModifiersToo(@TempDir Path dir) throws IOException {
        String desc = "()Lcom/google/common/collect/Multimap;";
        installed(dir, EVENT, ACC_PUBLIC, "getOriginalModifiers", desc);
        MethodInsnNode call = migratedCall(EVENT, false, "getOriginalModifiers", desc);
        assertEquals(HELPER + ".eventOriginalModifiers", call.owner + "." + call.name);
    }

    @Test
    void aSlotsModifiersAreKeyedByUuidForTheMod(@TempDir Path dir) throws IOException {
        installed(dir, STACKS, ACC_PUBLIC | ACC_INTERFACE, "getModifiers", "()Ljava/util/Map;");
        MethodInsnNode call = migratedCall(STACKS, true, "getModifiers", "()Ljava/util/Map;");
        assertEquals(HELPER + ".stackModifiers", call.owner + "." + call.name);
    }

    /** A curio adds its lines to the list it is given; Curios 9 hands over one that refuses. */
    @Test
    void aTooltipOverrideGetsAListThatTakesLines() {
        for (String name : List.of("getSlotsTooltip", "getAttributesTooltip")) {
            ClassNode n = cls("test/Ring");
            n.interfaces.add(CURIO);
            MethodNode m = new MethodNode(ACC_PUBLIC, name, "(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new InsnNode(ARETURN));
            n.methods.add(m);
            migrate(n);
            MethodNode now = n.methods.stream().filter(x -> x.name.equals(name) && x.desc.contains("TooltipContext")).findFirst().orElseThrow();
            boolean copied = false;
            for (AbstractInsnNode in : now.instructions) copied |= in instanceof MethodInsnNode c && c.owner.equals(HELPER) && c.name.equals("mutable");
            assertTrue(copied, name);
        }
    }

    /** An override that asks its superclass: the native item answers the method with an id, the one with a UUID is the interface's empty default. */
    @Test
    void anOverridesSuperCallReachesTheNativeItemsModifiers(@TempDir Path dir) throws IOException {
        String context = "Ltop/theillusivec4/curios/api/SlotContext;", id = "Lnet/minecraft/resources/ResourceLocation;", stack = "Lnet/minecraft/world/item/ItemStack;";
        String result = ")Lcom/google/common/collect/Multimap;", old = "(" + context + "Ljava/util/UUID;" + stack + result;
        String book = "testlib/item/Book", base = "testlib/item/CurioBase";
        Path jar = dir.resolve("native-books.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            for (String owner : List.of(CURIO, base, book)) {
                boolean itf = owner.equals(CURIO);
                ClassWriter cw = new ClassWriter(0);
                cw.visit(V17, ACC_PUBLIC | ACC_ABSTRACT | (itf ? ACC_INTERFACE : 0), owner, null, owner.equals(book) ? base : "java/lang/Object",
                        owner.equals(base) ? new String[] {CURIO} : null);
                if (!owner.equals(book)) cw.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, "getAttributeModifiers", "(" + context + id + stack + result, null, null).visitEnd();
                if (itf) cw.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, "getAttributeModifiers", old, null, null).visitEnd();
                cw.visitEnd();
                z.putNextEntry(new ZipEntry(owner + ".class"));
                z.write(cw.toByteArray());
                z.closeEntry();
            }
        }
        NativeClasses1201.setJars(List.of(jar));
        ClassNode n = cls("test/OldBook");
        n.superName = book;
        MethodNode m = new MethodNode(ACC_PUBLIC, "getAttributeModifiers", old, null, null);
        for (int i = 0; i < 4; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, book, "getAttributeModifiers", old, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = 4;
        n.methods.add(m);
        migrate(n);
        MethodInsnNode call = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.getOpcode() == INVOKESPECIAL) call = c;
        assertEquals(book + ".getAttributeModifiers(" + context + id + stack + result, call.owner + "." + call.name + call.desc);
        MethodInsnNode after = (MethodInsnNode) call.getNext();
        assertEquals(HELPER + ".rawKeys(Lcom/google/common/collect/Multimap;" + result, after.owner + "." + after.name + after.desc);
        assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("getAttributeModifiers") && x.desc.equals("(" + context + id + stack + result)),
                "the method Curios calls");
    }

    @Test
    void aTooltipUnderTheNameCuriosFiveUsedIsAskedFor() {
        String list = "Ljava/util/List;", stack = "Lnet/minecraft/world/item/ItemStack;";
        ClassNode n = cls("test/Trinket");
        n.interfaces = new java.util.ArrayList<>(List.of(CURIO));
        MethodNode old = new MethodNode(ACC_PUBLIC, "getTagsTooltip", "(" + list + stack + ")" + list, null, null);
        old.instructions.add(new VarInsnNode(ALOAD, 1));
        old.instructions.add(new InsnNode(ARETURN));
        n.methods.add(old);
        migrate(n);
        assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("getSlotsTooltip")
                && m.desc.equals("(" + list + "Lnet/minecraft/world/item/Item$TooltipContext;" + stack + ")" + list)), () -> n.methods.stream().map(m -> m.name + m.desc).toList().toString());
    }

    @Test
    void theApiOfCuriosOneHasClassesToLinkTo() {
        String api = "top/theillusivec4/curios/api/", layer = "org/kylebeep/legacyconnector/v1_14_4/curios/";
        assertEquals(layer + "CurioImc1144", Mc1201Tables.classOf(api + "imc/CurioIMCMessage"));
        assertEquals(layer + "CuriosApi1144", Mc1201Tables.classOf(api + "CuriosAPI"));
        assertEquals(layer + "Curio1144", Mc1201Tables.classOf(api + "capability/ICurio"));
    }
}
