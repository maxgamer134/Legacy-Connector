package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** {@link CollapsedTypeTests1201}: instanceof of a Forge class the class map folds onto a broader one (Ingredient, ModelData) tests what the class meant. */
class CollapsedTypeTests1201Test {
    private static final String STRICT = "net/minecraftforge/common/crafting/StrictNBTIngredient";
    private static final String PARTIAL = "net/minecraftforge/common/crafting/PartialNBTIngredient";
    private static final String INGREDIENT = "net/minecraft/world/item/crafting/Ingredient";

    /** A comparator shaped like a mod's: {@code a instanceof StrictNBTIngredient}, {@code (StrictNBTIngredient) a}, {@code b instanceof PartialNBTIngredient}. */
    private static byte[] jarClass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Cmp", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "cmp", "(Ljava/lang/Object;Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, STRICT);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, STRICT);
        mv.visitInsn(Opcodes.POP);
        mv.visitLdcInsn(org.objectweb.asm.Type.getObjectType(STRICT));
        mv.visitInsn(Opcodes.POP);
        mv.visitLdcInsn(org.objectweb.asm.Type.getObjectType(INGREDIENT));
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, PARTIAL);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void instanceofOfAFoldedClassBecomesItsTestAndACastKeepsTheBroaderClass() {
        ClassNode node = new ClassNode();
        AtomicInteger count = new AtomicInteger();
        SimpleRemapper classMap = new SimpleRemapper(Map.of(STRICT, INGREDIENT, PARTIAL, INGREDIENT));
        new ClassReader(jarClass()).accept(new CollapsedTypeTests1201(new ClassRemapper(node, classMap), count), 0);
        MethodNode m = node.methods.stream().filter(x -> x.name.equals("cmp")).findFirst().orElseThrow();
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t) seen.add((t.getOpcode() == Opcodes.INSTANCEOF ? "instanceof " : "checkcast ") + t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
            if (in instanceof org.objectweb.asm.tree.LdcInsnNode l) seen.add("ldc " + ((org.objectweb.asm.Type) l.cst).getInternalName());
        }
        assertEquals(List.of("Round6Compat.isStrictIngredient(Ljava/lang/Object;)Z", "checkcast " + INGREDIENT,
                "ldc legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyStrictNBTIngredient", "ldc " + INGREDIENT,
                "Round6Compat.isPartialIngredient(Ljava/lang/Object;)Z"), seen);
        assertEquals(3, count.get());
    }

    @Test
    void aLiteralNamesAStandInThatIsAnIngredientSubclass() throws Exception {
        for (String standIn : CollapsedTypeTests1201.LITERALS.values()) {
            String file = "src/main/java/" + standIn + ".java";
            java.nio.file.Path p = java.nio.file.Path.of("..").resolve(file);
            assertTrue(java.nio.file.Files.isRegularFile(p), "stand-in source exists: " + file);
            assertTrue(java.nio.file.Files.readString(p).contains("extends AbstractIngredient"), "stand-in is an Ingredient subclass: " + file);
        }
        assertEquals(CollapsedTypeTests1201.TESTS.keySet(), CollapsedTypeTests1201.LITERALS.keySet());
    }

    /** A colour handler shaped like a mod's: {@code item instanceof DyeableLeatherItem ? ((DyeableLeatherItem) item)...}; the game's leather is none today. The armour class keeps its test and its cast: both answer the same way. */
    @Test
    void theDyeableItemsAreAskedForThroughTheHelper() {
        String dyeable = "net/minecraft/world/item/DyeableLeatherItem", standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDyeableLeatherItem";
        String armor = "net/minecraft/world/item/DyeableArmorItem";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Dye", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "dye", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, dyeable);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, armor);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, armor);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, dyeable);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(new CollapsedTypeTests1201(new ClassRemapper(node, new SimpleRemapper(Map.of(dyeable, standIn))), new AtomicInteger()), 0);
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : node.methods.get(0).instructions) {
            if (in instanceof TypeInsnNode t) seen.add(t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        }
        assertEquals(List.of("DyeableTests1201.asDyeable(Ljava/lang/Object;)L" + standIn + ";", armor, armor,
                "DyeableTests1201.isDyeable(Ljava/lang/Object;)Z"), seen);
    }

    /** A stack-size override shaped like a mod's: {@code if (item instanceof BowlFoodItem) ...} (the vanilla stews are plain items in 1.21.1). */
    @Test
    void instanceofBowlFoodItemTestsTheVanillaStewsToo() {
        String bowl = "net/minecraft/world/item/BowlFoodItem";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Stack", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "soup", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, bowl);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        AtomicInteger count = new AtomicInteger();
        new ClassReader(cw.toByteArray()).accept(new CollapsedTypeTests1201(node, count), 0);
        MethodNode m = node.methods.stream().filter(x -> x.name.equals("soup")).findFirst().orElseThrow();
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t) seen.add("type " + t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        }
        assertEquals(List.of("Round6Compat.isBowlFood(Ljava/lang/Object;)Z"), seen);
        assertEquals(1, count.get());
    }

    /** Every component class the pass knows has its test and cast in the runtime helper, under the name the class map gives it. */
    @Test
    void everyComponentClassIsRenamedByTheClassMapToTheStandInThePassAlsoKnows() throws Exception {
        List<String> rows = java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/legacyconnector/forward/1.18.2/mc-classes.tsv"));
        for (Map.Entry<String, String> e : CollapsedTypeTests1201.COMPONENT_TYPES.entrySet()) {
            if (!e.getKey().startsWith("net/minecraft/")) continue;
            String to = rows.stream().filter(r -> r.startsWith(e.getKey() + "\t")).findFirst().orElseThrow().split("\t")[1];
            assertEquals(e.getValue(), CollapsedTypeTests1201.COMPONENT_TYPES.get(to), e.getKey());
        }
    }

    /** 1.16-1.18 component classes (stage B's stand-ins): a test and a cast decide by the contents, so the game's own components pass (row Pixelmon 2). */
    @Test
    void componentTestsAndCastsGoThroughTheContents() {
        String translatable = "org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTranslatableComponent1182";
        String text = "org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTextComponent1182";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Menu", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "key", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, translatable);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, translatable);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, text);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        AtomicInteger count = new AtomicInteger();
        new ClassReader(cw.toByteArray()).accept(new CollapsedTypeTests1201(node, count), 0);
        MethodNode m = node.methods.stream().filter(x -> x.name.equals("key")).findFirst().orElseThrow();
        assertEquals(3, count.get());
        // the jar's 1.18 names, as the pass sees them before the class map: the class map renames the cast's type afterwards
        String old = "net/minecraft/network/chat/TranslatableComponent";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Old", null, "java/lang/Object", null);
        MethodVisitor v = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "key", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        v.visitCode();
        v.visitVarInsn(Opcodes.ALOAD, 0);
        v.visitTypeInsn(Opcodes.CHECKCAST, old);
        v.visitInsn(Opcodes.ARETURN);
        v.visitMaxs(0, 0);
        v.visitEnd();
        w.visitEnd();
        ClassNode renamed = new ClassNode();
        new ClassReader(w.toByteArray()).accept(new CollapsedTypeTests1201(new ClassRemapper(renamed, new SimpleRemapper(Map.of(old, translatable))),
                new AtomicInteger()), 0);
        MethodInsnNode cast = (MethodInsnNode) java.util.Arrays.stream(renamed.methods.get(0).instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals("asTranslatable(Ljava/lang/Object;)L" + translatable + ";", cast.name + cast.desc);
        count.set(3);
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t) seen.add(t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.name + c.desc);
        }
        assertEquals(List.of("isTranslatable(Ljava/lang/Object;)Z", "asTranslatable(Ljava/lang/Object;)L" + translatable + ";",
                "isText(Ljava/lang/Object;)Z"), seen);
        assertEquals(3, count.get());
    }

    @Test
    void otherTypeTestsAreLeftToTheClassMap() {
        assertTrue(CollapsedTypeTests1201.TESTS.keySet().stream().allMatch(k -> k.endsWith("NBTIngredient")),
                "only classes folded onto a broader one get a test; a plain rename keeps instanceof");
    }

    @Test
    void instanceofOfForgeModelDataClassesTestsWhatTheyMeant() {
        String map = "net/minecraftforge/client/model/data/ModelDataMap";
        String empty = "net/minecraftforge/client/model/data/EmptyModelData";
        String modelData = "net/neoforged/neoforge/client/model/data/ModelData";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Model", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "quads", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, map);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, map);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, empty);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        AtomicInteger count = new AtomicInteger();
        SimpleRemapper classMap = new SimpleRemapper(Map.of(map, modelData, empty, modelData));
        new ClassReader(cw.toByteArray()).accept(new CollapsedTypeTests1201(new ClassRemapper(node, classMap), count), 0);
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : node.methods.stream().filter(x -> x.name.equals("quads")).findFirst().orElseThrow().instructions) {
            if (in instanceof TypeInsnNode t) seen.add((t.getOpcode() == Opcodes.INSTANCEOF ? "instanceof " : "checkcast ") + t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        }
        assertEquals(List.of("ModelDataBox1182.isModelDataMap(Ljava/lang/Object;)Z", "checkcast " + modelData,
                "ModelDataBox1182.isEmptyModelData(Ljava/lang/Object;)Z"), seen);
        assertEquals(2, count.get());
    }

    private static final String DPR = "net/minecraftforge/resource/DelegatingPackResources";

    private static byte[] packClass(boolean cast) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/PackTest", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "fromMod", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, DPR);
        if (cast) {
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitTypeInsn(Opcodes.CHECKCAST, DPR);
            mv.visitInsn(Opcodes.POP);
        }
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static List<String> packTest(boolean cast) {
        ClassNode node = new ClassNode();
        ClassReader reader = new ClassReader(packClass(cast));
        reader.accept(new CollapsedTypeTests1201(node, new AtomicInteger(), reader), 0);
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : node.methods.stream().filter(x -> x.name.equals("fromMod")).findFirst().orElseThrow().instructions) {
            if (in instanceof TypeInsnNode t) seen.add((t.getOpcode() == Opcodes.INSTANCEOF ? "instanceof " : "checkcast ") + t.desc);
            if (in instanceof MethodInsnNode c) seen.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        }
        return seen;
    }

    @Test
    void instanceofDelegatingPackResourcesAloneAsksWhetherThePackIsAModPack() {
        assertEquals(List.of("Round6Compat.isModResourcePack"), packTest(false));
    }

    @Test
    void aClassThatAlsoCastsToDelegatingPackResourcesKeepsTheTest() {
        assertEquals(List.of("instanceof " + DPR, "checkcast " + DPR), packTest(true));
    }

    /** #659: a mod draws its fallback when a model's sprite is the missing one; that class is no sprite any more, so the plain test was never true. */
    @Test
    void theMissingSpriteIsTestedByName() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "m/Models", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "missing", "(Ljava/lang/Object;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, "net/minecraft/client/renderer/texture/MissingTextureAtlasSprite");
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(new CollapsedTypeTests1201(node, new AtomicInteger()), 0);
        MethodInsnNode call = (MethodInsnNode) node.methods.get(0).instructions.get(1);
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/client/MissingSprites1192.isMissing", call.owner + "." + call.name);
        assertTrue(java.nio.file.Files.isRegularFile(java.nio.file.Path.of("..").resolve("src/main/java/" + call.owner + ".java")));
    }
}
