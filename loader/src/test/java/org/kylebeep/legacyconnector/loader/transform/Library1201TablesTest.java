package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.NativeLibraries1201;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The library tables of the 1.20.1 layer ({@code lib-*.tsv}, {@code libraries.tsv}). */
class Library1201TablesTest implements Opcodes {
    @Test
    void libraryRowsAreReadAfterTheMinecraftOnes() {
        Mc1201Tables t = Mc1201Tables.load();
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/ArchitecturyEventBuses", t.classes.get("dev/architectury/platform/forge/EventBuses"));
        assertNotNull(t.calls.get("vazkii/patchouli/api/IVariable.asStream()Ljava/util/stream/Stream;"));
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("top/theillusivec4/curios/api/type/capability/ICurioItem") && b.oldName().equals("getAttributeModifiers")));
        assertNotNull(t.fields.get("top/theillusivec4/curios/api/CuriosCapability.INVENTORY:Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;"));
        assertNotNull(t.calls.get("net/minecraft/world/item/ItemStack.getTag()Lnet/minecraft/nbt/CompoundTag;"), "the Minecraft rows are still there");
    }

    @Test
    void curiosApiCallGoesToTheHelper() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Uses";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "(Lnet/minecraft/world/entity/LivingEntity;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "top/theillusivec4/curios/api/CuriosApi", "getCuriosInventory",
                "(Lnet/minecraft/world/entity/LivingEntity;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.Counts c = Mc1201Migration.apply(n, new Mc1201Hierarchy());
        assertEquals(1, c.calls);
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(1);
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/CuriosCompat", call.owner);
    }

    @Test
    void geckoLibColourFloatsArePackedIntoOneInt() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Render";
        n.superName = "java/lang/Object";
        String oldDesc = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "(Lsoftware/bernie/geckolib/renderer/GeoEntityRenderer;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new InsnNode(ICONST_0));
        for (int i = 0; i < 4; i++) m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "software/bernie/geckolib/renderer/GeoEntityRenderer", "renderCubesOfBone", oldDesc, false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 10;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy());
        MethodInsnNode pack = null;
        MethodInsnNode call = null;
        for (var in : m.instructions) {
            if (in instanceof MethodInsnNode c) {
                if (c.name.equals("pack")) pack = c;
                else call = c;
            }
        }
        assertNotNull(pack, "the four floats are packed");
        assertEquals("(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", call.desc);
    }

    /**
     * A mod class that overrides GeckoLib's {@code renderRecursively} with the 4.8 signature gets a bridge with the 4.9 signature. The bridge must only call
     * the mod's old method: GeoEntityRenderer is a native library class that declares the new method, and the bridge used to run that first as well, so every
     * bone was rendered twice per level (2^depth: a dragon model filled a 2 GB vertex buffer in seconds, #534).
     */
    @Test
    void bridgeDoesNotCallTheNativeLibrarySuperMethodAsWell(@org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        String lib = "software/bernie/geckolib/renderer/GeoEntityRenderer";
        String neu = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/Entity;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/RenderType;"
                + "Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIII)V";
        String old = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/Entity;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/RenderType;"
                + "Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIIFFFF)V";
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC, lib, null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, "renderRecursively", neu, null, null);
        mv.visitCode();
        mv.visitInsn(RETURN);
        mv.visitMaxs(0, 12);
        mv.visitEnd();
        cw.visitEnd();
        Path jar = dir.resolve("geckolib.jar");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new java.util.zip.ZipEntry(lib + ".class"));
            out.write(cw.toByteArray());
            out.closeEntry();
        }
        NativeClasses1201.setJars(java.util.List.of(jar));
        try {
            ClassNode n = new ClassNode();
            n.version = V17;
            n.access = ACC_PUBLIC;
            n.name = "mod/DragonRenderer";
            n.superName = lib;
            MethodNode m = new MethodNode(ACC_PUBLIC, "renderRecursively", old, null, null);
            m.instructions.add(new InsnNode(RETURN));
            m.maxStack = 0;
            m.maxLocals = 14;
            n.methods.add(m);
            Mc1201Migration.apply(n, new Mc1201Hierarchy());
            MethodNode bridge = n.methods.stream().filter(x -> x.name.equals("renderRecursively") && x.desc.equals(neu)).findFirst().orElseThrow();
            int specials = 0;
            int virtuals = 0;
            for (var in : bridge.instructions) {
                if (in instanceof MethodInsnNode c && c.name.equals("renderRecursively")) {
                    if (c.getOpcode() == INVOKESPECIAL) specials++;
                    if (c.getOpcode() == INVOKEVIRTUAL) virtuals++;
                }
            }
            assertEquals(0, specials, "the library's own method must not run before the mod's override");
            assertEquals(1, virtuals, "the old override runs once");
        } finally {
            NativeClasses1201.setJars(java.util.List.of());
        }
    }

    /** A helper that answers Object (the layer cannot name GeckoLib's types) gets the caller's own type back with a cast, or the verifier rejects the class. */
    @Test
    void molangVariableCallGetsAHelperAndACastToTheCallersType() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Sampler";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "(Lsoftware/bernie/geckolib/core/molang/MolangParser;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("query.x"));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "software/bernie/geckolib/core/molang/MolangParser", "getVariable",
                "(Ljava/lang/String;)Lsoftware/bernie/geckolib/core/molang/LazyVariable;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy());
        MethodInsnNode helper = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) helper = c;
        assertEquals("molangVariable", helper.name);
        assertEquals(INVOKESTATIC, helper.getOpcode());
        assertEquals(org.objectweb.asm.Opcodes.CHECKCAST, helper.getNext().getOpcode());
    }

    /** {@code LazyVariable} extended mclib's {@code Variable}: mapped to two unrelated classes, passing one for the other fails verification (#901). */
    @Test
    void bothMolangVariableClassesAreTheOneOfTheNewLibrary() {
        Mc1201Tables t = Mc1201Tables.load();
        String variable = t.classes.get("software/bernie/geckolib/core/molang/LazyVariable");
        assertEquals("software/bernie/geckolib/loading/math/value/Variable", variable);
        assertEquals(variable, t.classes.get("com/eliotlash/mclib/math/Variable"));
        assertNotNull(t.calls.get(t.classes.get("software/bernie/geckolib/core/molang/MolangParser") + ".register(L" + variable + ";)V"), "the parser takes that class");
    }

    @Test
    void nativeLibraryJarIsSkippedOnlyWhenTheModernBuildIsInstalled() {
        LegacyJar jar = new LegacyJar(Path.of("architectury-9.2.14-forge.jar"));
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "architectury";
        jar.mods.add(mod);
        assertNull(NativeLibraries1201.replacing(jar, Set.of()));
        assertEquals("architectury", NativeLibraries1201.replacing(jar, Set.of("architectury")).modernModId());
        mod.legacyId = "somecontentmod";
        assertNull(NativeLibraries1201.replacing(jar, Set.of("somecontentmod")), "only libraries of the table");
        assertTrue(NativeLibraries1201.table().containsKey("curios"));
        assertTrue(Files.exists(Path.of(".")));
    }

    @Test
    void aRecipeOfAFallbackCreateKeepsItsOwnBase() {
        String base = "com/simibubi/create/content/processing/recipe/ProcessingRecipe";
        try {
            Mc1201Tables.setFallbackRoots(Set.of("com/simibubi/create/"));
            ClassNode own = new ClassNode();
            own.name = "com/example/MyRecipe";
            own.superName = base;
            Mc1201Migration.apply(own, new Mc1201Hierarchy());
            assertEquals(base, own.superName, "the 1.20.1 Create jar has the old base; the stand-in is built on Create 6");
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
        ClassNode onNative = new ClassNode();
        onNative.name = "com/example/MyRecipe";
        onNative.superName = base;
        Mc1201Migration.apply(onNative, new Mc1201Hierarchy());
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyProcessingRecipe", onNative.superName);
    }

    /** A loaded Mekanism of 1.16.5 has its own Coord4D, made from a place and a level: a saved machine calls it while the world loads. */
    @Test
    void aLoadedLibraryKeepsItsClassesInShortPackages() {
        String own = "mekanism/api/Coord4D", api = "mekanism/api/MekanismAPI";
        String ours = Mc1201Tables.load().classes.get(own);
        assertNotNull(ours);
        assertTrue(Mc1201Tables.load().calls.keySet().stream().anyMatch(k -> k.startsWith(api + ".")));
        try {
            Mc1201Tables.setFallbackRoots(Set.of("mekanism/common/tile/", own, api));
            Mc1201Tables off = Mc1201Tables.load();
            assertNull(off.classes.get(own));
            assertTrue(off.calls.keySet().stream().noneMatch(k -> k.startsWith(api + ".")));
            assertTrue(off.fields.keySet().stream().noneMatch(k -> k.startsWith(api + ".")));
            for (String name : new String[] {own, "L" + own + ";", own + "$Inner", "mekanism/common/tile/TileEntityMekanism"}) {
                assertTrue(Mc1201Tables.ofFallbackLibrary(name), name);
            }
            for (String name : new String[] {own + "X", "mekanism/api/", "mekanism/api/chemical/Chemical"}) assertFalse(Mc1201Tables.ofFallbackLibrary(name), name);
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
        assertEquals(ours, Mc1201Tables.load().classes.get(own), "an add-on beside the native Mekanism still gets the layer's");
    }

    @Test
    void fallbackLibraryRowsAreOff() {
        try {
            Mc1201Tables.setFallbackRoots(Set.of("software/bernie/geckolib/"));
            Mc1201Tables off = Mc1201Tables.load();
            assertNull(off.classes.get("software/bernie/geckolib/core/animatable/GeoAnimatable"), "the jar keeps its own class names");
            assertNull(off.calls.get("software/bernie/geckolib/renderer/DyeableGeoArmorRenderer.renderCubesOfBone(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"));
            assertNotNull(off.classes.get("dev/architectury/platform/forge/EventBuses"), "other libraries keep their rows");
            assertNotNull(off.calls.get("net/minecraft/world/item/ItemStack.getTag()Lnet/minecraft/nbt/CompoundTag;"));
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
        assertEquals("software/bernie/geckolib/animatable/GeoAnimatable", Mc1201Tables.load().classes.get("software/bernie/geckolib/core/animatable/GeoAnimatable"));
    }

    @Test
    void aFallbackLibrarysOwnBaseClassIsNotSwappedForANativeStandIn() {
        String base = "com/simibubi/create/content/processing/recipe/ProcessingRecipe";
        ClassNode recipe = new ClassNode();
        recipe.version = Opcodes.V17;
        recipe.access = Opcodes.ACC_PUBLIC;
        recipe.name = "m/CrushingRecipe";
        recipe.superName = base;
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(recipe);
        try {
            Mc1201Tables.setFallbackRoots(Set.of("com/simibubi/create/"));
            Mc1201Migration.apply(recipe, h);
            assertEquals(base, recipe.superName, "the translated library's own class is the super class");
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
        ClassNode addon = new ClassNode();
        addon.version = Opcodes.V17;
        addon.access = Opcodes.ACC_PUBLIC;
        addon.name = "m/AddonRecipe";
        addon.superName = base;
        Mc1201Hierarchy h2 = new Mc1201Hierarchy();
        h2.add(addon);
        Mc1201Migration.apply(addon, h2);
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyProcessingRecipe", addon.superName, "with the native build, the stand-in");
    }

    @Test
    void anAddonsNewProcessingSerializerIsTheLayers() {
        String pkg = "com/simibubi/create/content/processing/recipe/", old = pkg + "ProcessingRecipeSerializer", standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyProcessingRecipeSerializer";
        String desc = "(L" + pkg + "ProcessingRecipeBuilder$ProcessingRecipeFactory;)V", newDesc = "(L" + pkg + "StandardProcessingRecipe$Factory;)V";
        for (boolean translatedCreate : new boolean[] {false, true}) {
            ClassNode n = new ClassNode();
            n.version = V17;
            n.access = ACC_PUBLIC;
            n.name = "m/Addon";
            n.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "make", "(L" + pkg + "ProcessingRecipeBuilder$ProcessingRecipeFactory;)Ljava/lang/Object;", null, null);
            m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, old));
            m.instructions.add(new InsnNode(org.objectweb.asm.Opcodes.DUP));
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, old, "<init>", desc, false));
            m.instructions.add(new InsnNode(org.objectweb.asm.Opcodes.ARETURN));
            m.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;",
                    new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                    org.objectweb.asm.Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                    new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_NEWINVOKESPECIAL, old, "<init>", desc, false),
                    org.objectweb.asm.Type.getType("(L" + pkg + "ProcessingRecipeBuilder$ProcessingRecipeFactory;)L" + old + ";")));
            m.instructions.add(new InsnNode(org.objectweb.asm.Opcodes.ARETURN));
            m.maxStack = 3;
            m.maxLocals = 1;
            n.methods.add(m);
            try {
                if (translatedCreate) Mc1201Tables.setFallbackRoots(Set.of("com/simibubi/create/"));
                Mc1201Migration.apply(n, new Mc1201Hierarchy());
            } finally {
                Mc1201Tables.setFallbackRoots(Set.of());
            }
            int made = 0, called = 0, referred = 0;
            for (var in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.TypeInsnNode t && t.desc.equals(standIn)) made++;
                if (in instanceof MethodInsnNode c && c.owner.equals(standIn) && c.desc.equals(newDesc)) called++;
                if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode i) {
                    for (Object arg : i.bsmArgs) if (arg instanceof org.objectweb.asm.Handle h && h.getOwner().equals(standIn) && h.getDesc().equals(newDesc)) referred++;
                }
            }
            int expected = translatedCreate ? 0 : 1;
            assertEquals(expected, made);
            assertEquals(expected, called);
            assertEquals(expected, referred);
        }
    }

    @Test
    void superRenderToBufferKeepsTheSuperCall() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/MyModel";
        n.superName = "net/minecraft/client/model/Model";
        String desc = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V";
        MethodNode m = new MethodNode(ACC_PUBLIC, "renderToBuffer", desc, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ILOAD, 3));
        m.instructions.add(new VarInsnNode(ILOAD, 4));
        for (int i = 0; i < 4; i++) m.instructions.add(new VarInsnNode(FLOAD, 5 + i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/client/model/Model", "renderToBuffer", desc, false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 10;
        m.maxLocals = 9;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy());
        MethodInsnNode sup = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.name.equals("renderToBuffer")) sup = c;
        assertNotNull(sup);
        assertEquals(INVOKESPECIAL, sup.getOpcode(), "a static helper calling the virtual method would run the override again (StackOverflowError)");
        assertEquals("net/minecraft/client/model/Model", sup.owner);
        assertEquals("(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", sup.desc);
    }
}
