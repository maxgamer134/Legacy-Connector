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

    private static final String CONTEXT = "Ltop/theillusivec4/curios/api/SlotContext;", STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String USED = "(" + CONTEXT + STACK + ")V", LOOT = "(" + CONTEXT + "Lnet/minecraft/world/level/storage/loot/LootContext;" + STACK + ")I";

    /** What the class answers a call of Curios with: owner and name of the call in its method, null without the method. */
    private static String answer(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) {
            if (!m.name.equals(name) || !m.desc.equals(desc)) continue;
            String last = "";
            for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) last = c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name;
            return last;
        }
        return null;
    }

    /** Curios 9 asks an empty curio for the sound and the enchantments of an item that says nothing itself. */
    @Test
    void anItemIsAskedForItsOwnSoundAndItsStacksEnchantments(@TempDir Path dir) throws IOException {
        installed(dir, CURIO, ACC_PUBLIC | ACC_INTERFACE, "onEquipFromUse", USED);
        ClassNode ring = cls("test/SoundRing");
        ring.interfaces.add(CURIO);
        migrate(ring);
        assertEquals("CuriosCompat.equipFromUse", answer(ring, "onEquipFromUse", USED));
        assertEquals("CuriosCompat.ownLooting", answer(ring, "getLootingLevel", LOOT));
        assertEquals("CuriosCompat.ownFortune", answer(ring, "getFortuneLevel", LOOT));
        // an item with a method of its own keeps it
        ClassNode own = cls("test/OwnRing");
        own.interfaces.add(CURIO);
        for (String name : List.of("onEquipFromUse", "playRightClickEquipSound")) {
            ClassNode n = name.equals("onEquipFromUse") ? own : cls("test/OldRing");
            if (n != own) n.interfaces.add(CURIO);
            MethodNode m = new MethodNode(ACC_PUBLIC, name, n == own ? USED : "(Lnet/minecraft/world/entity/LivingEntity;" + STACK + ")V", null, null);
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
            migrate(n);
            assertEquals(1, n.methods.stream().filter(x -> x.name.equals("onEquipFromUse")).count(), name);
            assertTrue(!"CuriosCompat.equipFromUse".equals(answer(n, "onEquipFromUse", USED)), name);
        }
    }

    /** {@code ICurioItem.super.onEquipFromUse(context, stack)} played the item's own sound. */
    @Test
    void aSuperCallPlaysTheItemsOwnSound(@TempDir Path dir) throws IOException {
        installed(dir, CURIO, ACC_PUBLIC | ACC_INTERFACE, "onEquipFromUse", USED);
        ClassNode ring = cls("test/SuperRing");
        ring.interfaces.add(CURIO);
        MethodNode m = new MethodNode(ACC_PUBLIC, "onEquipFromUse", USED, null, null);
        for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, CURIO, "onEquipFromUse", USED, true));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = m.maxLocals = 3;
        ring.methods.add(m);
        migrate(ring);
        assertEquals("CuriosCompat.equipFromUse", answer(ring, "onEquipFromUse", USED));
    }

    @Test
    void theDropEventsSayTheLootingLevel(@TempDir Path dir) throws IOException {
        for (String event : List.of("DropRulesEvent", "CurioDropsEvent")) {
            String owner = "top/theillusivec4/curios/api/event/" + event;
            installed(dir, owner, ACC_PUBLIC, "getLootingLevel", "()I");
            MethodInsnNode call = migratedCall(owner, false, "getLootingLevel", "()I");
            assertEquals(HELPER + ".lootingLevel(L" + owner + ";)I", call.owner + "." + call.name + call.desc);
        }
    }

    /** Curios 9 hands {@code getDropRule} a looting level of 0: the method works it out before the mod's code reads it. */
    @Test
    void aDropRuleIsGivenTheLootingLevel() {
        String given = "(" + CONTEXT + "Lnet/minecraft/world/damagesource/DamageSource;I", rule = ")Ltop/theillusivec4/curios/api/type/capability/ICurio$DropRule;";
        for (String desc : List.of(given + "Z" + STACK + rule, given + "Z" + rule)) {
            ClassNode ring = cls("test/RuleRing");
            MethodNode m = new MethodNode(ACC_PUBLIC, "getDropRule", desc, null, null);
            m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = 1;
            m.maxLocals = 6;
            ring.methods.add(m);
            migrate(ring);
            assertEquals("CuriosCompat.ruleLooting", answer(ring, "getDropRule", desc));
        }
    }
}
