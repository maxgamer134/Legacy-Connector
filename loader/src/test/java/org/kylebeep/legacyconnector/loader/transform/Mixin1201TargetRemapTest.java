package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code mixin-targets.tsv} rows (forms of {@link TargetRemap}): parameters reordered or removed, a parameter derived from a new one by a helper, a packed
 * value split into old floats, and a return type that became void (the handler's CallbackInfoReturnable is rebuilt). Each on a synthetic mixin run through
 * the whole proof against the real 1.21.1 member index.
 */
class Mixin1201TargetRemapTest implements Opcodes {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String TRACKER = "Lnet/minecraft/client/DeltaTracker;";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String VC = "Lcom/mojang/blaze3d/vertex/VertexConsumer;";
    private static final String M4 = "Lorg/joml/Matrix4f;";

    private static ClassNode mixin(String name, String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    private static MethodNode handler(ClassNode n, String name, String desc, String selector) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            m.instructions.add(new InsnNode(t.getSize() == 2 ? POP2 : POP));
            slot += t.getSize();
        }
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = slot;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(INJECT);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector))));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        a.values.add("at");
        a.values.add(new ArrayList<Object>(List.of(at)));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return st;
    }

    private static MethodNode find(ClassNode n, String name) {
        for (MethodNode m : n.methods) if (m.name.equals(name)) return m;
        return null;
    }

    private static long calls(MethodNode m, String name) {
        long c = 0;
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi && mi.name.equals(name)) c++;
        return c;
    }

    /** ATM7 run 95: YUNG's API fills its own data when 1.18.2's Beardifier constructor returns; 1.21.1 builds a Beardifier through a static factory. */
    @Test
    void anInjectIntoAMovedConstructorTargetsTheLayersMethod_beardifier() {
        ClassNode n = mixin("m/BeardifierMixin", "net/minecraft/world/level/levelgen/Beardifier");
        MethodNode h = handler(n, "onInit", "(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;" + CI + ")V", "<init>");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, "the inject stays");
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(INJECT, a.desc);
        @SuppressWarnings("unchecked")
        List<Object> method = (List<Object>) a.values.get(a.values.indexOf("method") + 1);
        assertEquals("lc$constructed(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)V", method.get(0));
    }

    /**
     * A hook of one method that is called like another method of the same class (an instancing renderer's {@code renderClouds} hook named {@code setupRender}):
     * once a wrapper took its annotation it was merged under that name, and a mixin selecting {@code setupRender} by name took it for the class's own.
     */
    @Test
    void aRetiredHandlerCalledLikeAMethodOfTheTargetGetsItsOwnName() {
        ClassNode n = mixin("m/FrameMixin", "net/minecraft/client/renderer/LevelRenderer");
        String desc = "(" + POSE + M4 + "FDDD" + CI + ")V";
        MethodNode h = handler(n, "setupRender", desc, "renderClouds(" + POSE + M4 + "FDDD)V");
        assertEquals(0, run(n).repair.dropped);
        MethodNode w = find(n, "setupRender$mcc1201");
        assertNotNull(w, "the wrapper has the annotation");
        assertEquals(null, find(n, "setupRender"), "nothing of the class's own method name is left");
        assertEquals("setupRender$mcc1201old", h.name);
        assertEquals(1, calls(w, "setupRender$mcc1201old"), "the wrapper calls the handler by its new name");
    }

    /**
     * An instancing renderer's frame hook, a {@code renderLevel} handler called {@code setupRender} in a {@code @Group}: 1.21.1 has no
     * compileChunksUntil, so the injector goes; the group annotation kept the handler as a plain method, which other mixins then took for the class's.
     */
    @Test
    void aDroppedHandlerInAGroupGoesWithItsInjector() {
        for (boolean called : new boolean[] {false, true}) {
            ClassNode n = mixin("m/BeginFrameMixin", "net/minecraft/client/renderer/LevelRenderer");
            String desc = "(" + POSE + "J" + CI + ")V";
            MethodNode h = handler(n, "setupRender", desc, "compileChunksUntil(J)V");
            AnnotationNode g = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Group;");
            g.values = new ArrayList<>(List.of("name", "setupRender", "min", 1));
            h.invisibleAnnotations.add(g);
            if (called) {
                MethodNode c = new MethodNode(ACC_PRIVATE, "lc$caller", desc, null, null);
                c.instructions.add(new VarInsnNode(ALOAD, 0));
                c.instructions.add(new VarInsnNode(ALOAD, 1));
                c.instructions.add(new VarInsnNode(LLOAD, 2));
                c.instructions.add(new VarInsnNode(ALOAD, 4));
                c.instructions.add(new MethodInsnNode(INVOKESPECIAL, n.name, "setupRender", desc, false));
                c.instructions.add(new InsnNode(RETURN));
                c.maxLocals = 5;
                c.maxStack = 5;
                n.methods.add(c);
            }
            assertEquals(1, run(n).repair.dropped);
            assertEquals(null, find(n, "setupRender"), "called: " + called);
            if (called) assertEquals(1, calls(find(n, "lc$caller"), "setupRender$mcc1201old"));
        }
    }

    /**
     * The handler a wrapper now calls is a plain method merged into the target as it is: a second mod's handler of the same name and descriptor met it there and
     * Mixin took it for an overwrite ("cannot reduce visibility"). It goes private and {@code @Unique}, so Mixin renames it on a clash.
     */
    @Test
    void theWrappedHandlerIsAPrivateUniqueMethod() {
        ClassNode n = mixin("m/RenderMixin", "net/minecraft/client/renderer/GameRenderer");
        MethodNode h = handler(n, "onRender", "(FJZ" + CI + ")V", "render(FJZ)V");
        h.access = org.objectweb.asm.Opcodes.ACC_PUBLIC;
        run(n);
        assertNotNull(find(n, "onRender$mcc1201"));
        assertEquals(org.objectweb.asm.Opcodes.ACC_PRIVATE, h.access);
        assertTrue(h.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")), "@Unique");
        assertTrue(h.invisibleAnnotations.stream().noneMatch(a -> a.desc.equals(INJECT)), "the injector moved to the wrapper");
    }

    @Test
    void helperDerivedParameters_gameRendererRender() {
        ClassNode n = mixin("m/RenderMixin", "net/minecraft/client/renderer/GameRenderer");
        handler(n, "onRender", "(FJZ" + CI + ")V", "render(FJZ)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onRender$mcc1201");
        assertNotNull(w);
        assertEquals("(" + TRACKER + "Z" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "partialTick"));
        assertEquals(1, calls(w, "noTime"));
        assertEquals(1, st.repair.repaired);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void packedColourSplitIntoFloats_modelPartRender() {
        ClassNode n = mixin("m/PartMixin", "net/minecraft/client/model/geom/ModelPart");
        handler(n, "onRender", "(" + POSE + VC + "IIFFFF" + CI + ")V", "render(" + POSE + VC + "IIFFFF)V");
        run(n);
        MethodNode w = find(n, "onRender$mcc1201");
        assertNotNull(w);
        assertEquals("(" + POSE + VC + "III" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "colorRed"));
        assertEquals(1, calls(w, "colorGreen"));
        assertEquals(1, calls(w, "colorBlue"));
        assertEquals(1, calls(w, "colorAlpha"));
    }

    @Test
    void modelRowAppliesToEverySubclass_renderToBuffer() {
        // the row names Model; a mixin into a concrete model (it overrides renderToBuffer in both versions) is adapted the same way
        for (String model : new String[] {"net/minecraft/client/model/HierarchicalModel", "net/minecraft/client/model/AgeableListModel",
                "net/minecraft/client/renderer/entity/EnderDragonRenderer$DragonModel"}) {
            ClassNode n = mixin("m/ModelMixin", model);
            handler(n, "onRender", "(" + POSE + VC + "IIFFFF" + CI + ")V", "renderToBuffer(" + POSE + VC + "IIFFFF)V");
            Mixin1201.Stats st = run(n);
            MethodNode w = find(n, "onRender$mcc1201");
            assertNotNull(w, model);
            assertEquals("(" + POSE + VC + "III" + CI + ")V", w.desc);
            assertEquals(1, calls(w, "colorAlpha"));
            assertEquals(1, st.repair.repaired, model);
        }
    }

    @Test
    void droppedPredicateParameter_fluidPushing() {
        ClassNode n = mixin("m/FluidMixin", "net/minecraft/world/entity/Entity");
        handler(n, "onPush", "(Ljava/util/function/Predicate;" + CI + ")V", "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onPush$mcc1201");
        assertNotNull(w);
        assertEquals("(" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "anyFluid"));
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void ambiguousAddedParameterPicksTheMappedIndex_renderClouds() {
        ClassNode n = mixin("m/CloudMixin", "net/minecraft/client/renderer/LevelRenderer");
        handler(n, "onClouds", "(" + POSE + M4 + "FDDD" + CI + ")V", "renderClouds(" + POSE + M4 + "FDDD)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onClouds$mcc1201");
        assertNotNull(w);
        assertEquals("(" + POSE + M4 + M4 + "FDDD" + CI + ")V", w.desc);
        // old matrix = the second new matrix (slot 3: this, poseStack, frustum, projection)
        boolean readsProjection = false;
        for (AbstractInsnNode i : w.instructions) if (i instanceof VarInsnNode v && v.getOpcode() == ALOAD && v.var == 3) readsProjection = true;
        assertTrue(readsProjection);
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void returnTypeBecameVoid_chatScreenHandleChatInput() {
        ClassNode n = mixin("m/ChatMixin", "net/minecraft/client/gui/screens/ChatScreen");
        MethodNode h = handler(n, "onInput", "(Ljava/lang/String;Z" + CIR + ")V", "handleChatInput(Ljava/lang/String;Z)Z");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onInput$mcc1201");
        assertNotNull(w, "a wrapper taking the plain CallbackInfo");
        assertEquals("(Ljava/lang/String;Z" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "returnableOf"), "the old handler gets a returnable made from the info");
        assertEquals(1, calls(w, "propagate"), "a cancel of the returnable cancels the info");
        assertEquals("(Ljava/lang/String;Z" + CIR + ")V", h.desc, "the original handler is untouched");
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void returnTypeBecameVoid_liquidBlockRendererTesselate() {
        // 1.18.2 tesselate(...)Z answered whether it drew; 1.21.1 returns nothing. A TAIL hook (fluid particles) takes a returnable
        String v = "Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/VertexConsumer;"
                + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;";
        ClassNode n = mixin("m/LiquidMixin", "net/minecraft/client/renderer/block/LiquidBlockRenderer");
        handler(n, "renderFluid", "(" + v + CIR + ")V", "tesselate(" + v + ")Z");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "renderFluid$mcc1201");
        assertNotNull(w);
        assertEquals("(" + v + CI + ")V", w.desc);
        assertEquals("tesselate(" + v + ")V", selector(w));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void droppedAndLeadingParameters_dropCustomDeathLootAndFinalizeSpawn() {
        ClassNode n = mixin("m/SkeletonMixin", "net/minecraft/world/entity/monster/Skeleton");
        handler(n, "onLoot", "(Lnet/minecraft/world/damagesource/DamageSource;IZ" + CI + ")V", "dropCustomDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;IZ)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onLoot$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z" + CI + ")V", w.desc);
        // the removed looting level is the one Forge passed for this death (DeathLooting1201.read); the injection answers nothing, so no answer call
        assertEquals(1, calls(w, "read"), "the removed looting level is read for this death");
        assertEquals(0, calls(w, "zeroInt"));
        assertEquals(1, st.repair.repaired);

        ClassNode m = mixin("m/MobMixin", "net/minecraft/world/entity/Mob");
        String spawnData = "Lnet/minecraft/world/entity/SpawnGroupData;";
        handler(m, "onSpawn", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;" + spawnData
                + "Lnet/minecraft/nbt/CompoundTag;" + CIR + ")V", "finalizeSpawn");
        run(m);
        // a name-only selector without a refmap: the table's one old signature that starts with the handler's parameters is used
        MethodNode ws = find(m, "onSpawn$mcc1201");
        assertNotNull(ws);
        assertEquals("(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;" + spawnData + CIR + ")V", ws.desc);
        assertEquals(1, calls(ws, "nullTag"));
    }

    @Test
    void staticTargetBecameInstanceWithCancelHook_crossbowShootProjectile() {
        // #367: 1.20.1's static per-ammo CrossbowItem.shootProjectile; 1.21.1's is an instance method handed the projectile already built
        ClassNode n = mixin("m/CrossbowMixin", "net/minecraft/world/item/CrossbowItem");
        String old = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;FZFFF)V";
        MethodNode h = handler(n, "shootNuke", old.substring(0, old.length() - 2) + CI + ")V", "Lnet/minecraft/world/item/CrossbowItem;shootProjectile" + old);
        h.access = ACC_PRIVATE | ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "shootNuke$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/projectile/Projectile;IFFFLnet/minecraft/world/entity/LivingEntity;" + CI + ")V", w.desc);
        assertEquals(0, w.access & ACC_STATIC, "the injection target is an instance method now: the wrapper is one too");
        assertEquals(1, calls(w, "ammoOf"));
        assertEquals(1, calls(w, "discardIfCancelled"), "a cancelled shot does not leave the built projectile in the level");
        boolean callsStatic = false;
        for (AbstractInsnNode i : w.instructions) if (i instanceof MethodInsnNode mi && mi.name.equals("shootNuke") && mi.getOpcode() == INVOKESTATIC) callsStatic = true;
        assertTrue(callsStatic, "the mod's static handler is called statically");
        assertEquals(1, st.repair.repaired);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void staticArrowFactoryBecameTheInstanceProjectileFactory_crossbowGetArrow() {
        // 1.20.1's static CrossbowItem.getArrow(level, shooter, crossbow, ammo); 1.21.1's instance createProjectile(level, shooter, weapon, ammo, crit)
        ClassNode n = mixin("m/CrossbowMixin", "net/minecraft/world/item/CrossbowItem");
        String args = "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;";
        MethodNode h = handler(n, "markArrows", "(" + args + CIR + ")V", "getArrow(" + args + ")Lnet/minecraft/world/entity/projectile/AbstractArrow;");
        h.access = ACC_PRIVATE | ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "markArrows$mcc1201");
        assertNotNull(w);
        assertEquals("(" + args + "Z" + CIR + ")V", w.desc);
        assertEquals(0, w.access & ACC_STATIC, "createProjectile is an instance method: the wrapper is one too");
        assertEquals("createProjectile(" + args + "Z)Lnet/minecraft/world/entity/projectile/Projectile;", selector(w));
        assertEquals(0, st.repair.dropped);
    }

    /**
     * A 1.19.2 loot table manager mixin extends the manager's parent (SimpleJsonResourceReloadListener) to compile, with a constructor that only passes
     * its arguments on. Its target is the layer's loot stand-in, which extends Object: Mixin refused the whole mixin ("Super class ... was not found in
     * the hierarchy"). It extends Object now and its HEAD hook of apply stays.
     */
    @Test
    void lootStandInMixinWithAJsonListenerParentExtendsObject() {
        String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData";
        String parent = "net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener";
        ClassNode n = mixin("m/LootTableManagerMixin", standIn);
        n.superName = parent;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Lcom/google/gson/Gson;Ljava/lang/String;)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESPECIAL, parent, "<init>", "(Lcom/google/gson/Gson;Ljava/lang/String;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        handler(n, "appendTables", "(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;" + CI + ")V",
                "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.dropped.size(), String.valueOf(st.dropped));
        assertEquals("java/lang/Object", n.superName);
        org.objectweb.asm.tree.MethodInsnNode call = null;
        int loads = 0;
        for (var in : find(n, "<init>").instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) call = mi;
            if (in instanceof VarInsnNode) loads++;
        }
        assertEquals("java/lang/Object.<init>()V", call.owner + "." + call.name + call.desc);
        assertEquals(1, loads, "only this is loaded");
        assertNotNull(find(n, "appendTables"));
        // the class still verifies
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        n.accept(w);
    }

    /**
     * Do a Barrel Roll's HUD mixin (1.18.2) extends GuiComponent to draw with its helpers; 1.21.1's Gui has no such parent: the helpers become static calls
     * (instance ones take the mixin first), the blit offset field its getter and setter, and the mixin extends Object.
     */
    @Test
    void aGuiComponentMixinDrawsThroughStaticHelpers() {
        String gc = Mixin1201.GUI_COMPONENT;
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        ClassNode n = mixin("m/InGameHudMixin", "net/minecraft/client/gui/Gui");
        n.superName = gc;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, gc, "<init>", "()V", false));
        init.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        MethodNode draw = new MethodNode(ACC_PUBLIC, "draw", "(" + ps + ")V", null, null);
        draw.instructions.add(new VarInsnNode(ALOAD, 0));
        draw.instructions.add(new VarInsnNode(ALOAD, 1));
        for (int i = 0; i < 6; i++) draw.instructions.add(new InsnNode(ICONST_0));
        draw.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "m/InGameHudMixin", "blit", "(" + ps + "IIIIII)V", false));
        draw.instructions.add(new VarInsnNode(ALOAD, 1));
        for (int i = 0; i < 5; i++) draw.instructions.add(new InsnNode(ICONST_0));
        draw.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/InGameHudMixin", "fill", "(" + ps + "IIIII)V", false));
        draw.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/InGameHudMixin", "GUI_ICONS_LOCATION", "Lnet/minecraft/resources/ResourceLocation;"));
        draw.instructions.add(new InsnNode(POP));
        draw.instructions.add(new VarInsnNode(ALOAD, 0));
        draw.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, "m/InGameHudMixin", "blitOffset", "I"));
        draw.instructions.add(new InsnNode(POP));
        draw.instructions.add(new InsnNode(RETURN));
        n.methods.add(draw);
        assertTrue(Mixin1201.reparentGuiComponentMixin(n));
        assertEquals("java/lang/Object", n.superName);
        List<String> calls = new ArrayList<>();
        for (MethodNode m : n.methods) for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode mi) calls.add(mi.getOpcode() + " " + mi.owner + "." + mi.name + mi.desc);
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi) calls.add("field " + fi.owner + "." + fi.name);
        }
        String gui = "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192";
        assertEquals(List.of(INVOKESPECIAL + " java/lang/Object.<init>()V",
                INVOKESTATIC + " " + gui + ".blit(Ljava/lang/Object;" + ps + "IIIIII)V",
                INVOKESTATIC + " " + gc + ".fill(" + ps + "IIIII)V",
                "field " + gc + ".GUI_ICONS_LOCATION",
                INVOKESTATIC + " " + gui + ".getBlitOffset(Ljava/lang/Object;)I"), calls);
    }

    /** A GuiComponent mixin that calls a parent method the stand-in does not host stays as it was. */
    @Test
    void aGuiComponentMixinUsingAnUnknownParentMethodIsLeft() {
        ClassNode n = mixin("m/OtherHudMixin", "net/minecraft/client/gui/Gui");
        n.superName = Mixin1201.GUI_COMPONENT;
        MethodNode m = new MethodNode(ACC_PUBLIC, "draw", "()V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "m/OtherHudMixin", "somethingElse", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        assertFalse(Mixin1201.reparentGuiComponentMixin(n));
        assertEquals(Mixin1201.GUI_COMPONENT, n.superName);
        assertEquals("m/OtherHudMixin", ((MethodInsnNode) m.instructions.get(1)).owner);
    }

    /** A constructor that does more than pass its arguments on keeps the parent: the mixin is not re-parented. */
    @Test
    void aConstructorThatDoesMoreIsNotForwarding() {
        String parent = "net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener";
        ClassNode n = mixin("m/LootTableManagerMixin2", "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData");
        n.superName = parent;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Lcom/google/gson/Gson;)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("loot_tables"));
        init.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESPECIAL, parent, "<init>", "(Lcom/google/gson/Gson;Ljava/lang/String;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        assertFalse(Mixin1201.reparentSplitCopy(n));
        assertEquals(parent, n.superName);
    }

    /**
     * 1.19.2 Player declared getDimensions(pose); 1.21.1 Player only inherits LivingEntity's final getDimensions, so Mixin would find nothing to inject
     * into. The row moves the injection to Player.getDefaultDimensions(pose), which answers the pose's box as the old method did.
     */
    @Test
    void anInjectionIntoAnOnlyInheritedMethodFollowsItsRow_playerGetDimensions() {
        ClassNode n = mixin("m/PlayerMixin", "net/minecraft/world/entity/player/Player");
        handler(n, "shrink", "(Lnet/minecraft/world/entity/Pose;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V",
                "getDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.dropped.size(), String.valueOf(st.dropped));
        String sel = selector(find(n, "shrink"));
        assertTrue(sel == null || !sel.startsWith("getDimensions"), "the selector left getDimensions: " + sel + " " + st.repair.notes);
        assertTrue(String.valueOf(st.repair.notes).contains("getDefaultDimensions"), String.valueOf(st.repair.notes));
    }

    /** An item overlay drawn at HEAD of ItemRenderer.renderGuiItemDecorations(font, stack, x, y, text): 1.20 moved it to GuiGraphics.renderItemDecorations. */
    @Test
    void guiItemDecorationsWithTextMoveToGuiGraphics() {
        ClassNode n = mixin("m/ItemRendererMixin", "net/minecraft/client/renderer/entity/ItemRenderer");
        String sel = "renderGuiItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V";
        handler(n, "overlay", "(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;" + CI + ")V", sel);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.dropped.size(), String.valueOf(st.dropped));
        // every injector moves and the mixin has no members of the old class: the whole mixin is retargeted
        Object value = n.invisibleAnnotations.get(0).values.get(1);
        assertEquals("[Lnet/minecraft/client/gui/GuiGraphics;]", String.valueOf(value));
        assertEquals("renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", selector(find(n, "overlay")));
    }

    /** An affix library adds protection at RETURN of 1.20.1 getDamageProtection(armor, source) -> int; 1.21.1 takes the entity and answers a float. */
    @Test
    void armorFromTheEntityAndAWholeNumberReturn_enchantmentHelperGetDamageProtection() {
        ClassNode n = mixin("m/ProtectionMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        String old = "(Ljava/lang/Iterable;Lnet/minecraft/world/damagesource/DamageSource;)I";
        MethodNode h = handler(n, "prot", "(Ljava/lang/Iterable;Lnet/minecraft/world/damagesource/DamageSource;" + CIR + ")V", "getDamageProtection" + old);
        h.access = ACC_PRIVATE | ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "prot$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;"
                + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "armorOf"));
        assertEquals(1, calls(w, "wholeProtection"));
        assertEquals(1, calls(w, "protectionWithFraction"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void damageBonusOfAMobTypeIsTheDamageAgainstTheTarget_enchantmentHelperGetDamageBonus() {
        ClassNode n = mixin("m/EnchantmentHelperMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        String old = "(Lnet/minecraft/world/item/ItemStack;Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMobType;)F";
        MethodNode h = handler(n, "bonus", "(Lnet/minecraft/world/item/ItemStack;Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMobType;" + CIR + ")V", "getDamageBonus" + old);
        h.access = ACC_PRIVATE | ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "bonus$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;"
                + "Lnet/minecraft/world/damagesource/DamageSource;F" + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "mobTypeOf"));
        assertEquals("modifyDamage(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;"
                + "Lnet/minecraft/world/damagesource/DamageSource;F)F", selector(w));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void wrapOperationAtABareNewInAMovedMethodFollowsTheRow_repairItemRecipeAssemble() {
        // the handler wraps `new ItemStack(item)` (NEW naming the class only) in assemble(CraftingContainer, RegistryAccess), which 1.21.1 made
        // assemble(CraftingInput, HolderLookup.Provider); the constructor is still ItemStack(ItemLike), so the point is the same
        ClassNode n = mixin("m/RepairItemRecipeMixin", "net/minecraft/world/item/crafting/RepairItemRecipe");
        MethodNode h = new MethodNode(ACC_PRIVATE, "copyTool", "(Lnet/minecraft/world/level/ItemLike;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)"
                + "Lnet/minecraft/world/item/ItemStack;", null, null);
        h.instructions.add(new InsnNode(ACONST_NULL));
        h.instructions.add(new InsnNode(ARETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "NEW", "target", "net/minecraft/world/item/ItemStack"));
        AnnotationNode w = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
        w.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(
                "assemble(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;")),
                "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(w));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals("assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
                String.valueOf(((List<?>) w.values.get(w.values.indexOf("method") + 1)).get(0)));
    }

    /** A @WrapOperation of a call 1.21.1 only renamed (A row, same descriptor, still static) follows it: isSameItemSameTags -> isSameItemSameComponents. */
    @Test
    void wrapOperationFollowsARenamedStaticCall_inventoryIsSameItemSameTags() {
        String stack = "Lnet/minecraft/world/item/ItemStack;";
        ClassNode n = mixin("m/InventoryMixin", "net/minecraft/world/entity/player/Inventory");
        MethodNode h = new MethodNode(ACC_PRIVATE, "ignoreNbt", "(" + stack + stack + "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)Z", null, null);
        h.instructions.add(new InsnNode(ICONST_0));
        h.instructions.add(new InsnNode(IRETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/item/ItemStack;isSameItemSameTags(" + stack + stack + ")Z"));
        AnnotationNode w = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
        w.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("findSlotMatchingItem")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(w));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.atDropped);
        assertEquals("Lnet/minecraft/world/item/ItemStack;isSameItemSameComponents(" + stack + stack + ")Z", at.values.get(at.values.indexOf("target") + 1));
    }

    /** An @Inject after a call of BlockEntity.load(tag) follows it to loadWithComponents(tag, registries), the call 1.21.1 makes there. */
    @Test
    void injectAfterBlockEntityLoadFollowsLoadWithComponents_structureTemplatePlaceInWorld() {
        ClassNode n = mixin("m/StructureTemplateMixin", "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate");
        MethodNode h = handler(n, "afterLoad", "(" + CI + ")V", "placeInWorld");
        AnnotationNode at = (AnnotationNode) ((List<?>) h.invisibleAnnotations.get(0).values.get(3)).get(0);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/level/block/entity/BlockEntity;load(Lnet/minecraft/nbt/CompoundTag;)V"));
        run(n);
        assertEquals("Lnet/minecraft/world/level/block/entity/BlockEntity;loadWithComponents(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/HolderLookup$Provider;)V",
                at.values.get(at.values.indexOf("target") + 1));
    }

    /** A @ModifyArg into a method 1.21.1 removed whose row (name=) names the method that makes the call now: loadStructure -> placeStructure. */
    @Test
    void modifyArgFollowsANamedRow_structureBlockEntityLoadStructure() {
        String level = "Lnet/minecraft/server/level/ServerLevel;", template = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;";
        String settings = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;";
        ClassNode n = mixin("m/StructureBlockEntityMixin", "net/minecraft/world/level/block/entity/StructureBlockEntity");
        MethodNode h = new MethodNode(ACC_PRIVATE, "modifySettings", "(" + settings + ")" + settings, null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;placeInWorld("
                + "Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;" + settings + "Lnet/minecraft/util/RandomSource;I)Z"));
        AnnotationNode w = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        w.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("loadStructure(" + level + "Z" + template + ")Z")),
                "at", new ArrayList<Object>(List.of(at)), "index", 3));
        h.visibleAnnotations = new ArrayList<>(List.of(w));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals("placeStructure(" + level + template + ")V", String.valueOf(((List<?>) w.values.get(w.values.indexOf("method") + 1)).get(0)));
    }

    /**
     * A renderer mixin that extends the target's superclass has a javac bridge (setupRotations(LivingEntity, ..)) calling its @Shadow of the target's own
     * overload. 1.21.1 added a scale parameter: the bridge pass keeps the old override as a shadow and adds the new-shape method calling it. Both shadows are
     * gone in 1.21.1; the new-shape method is the one the target already declares (its own bridge), so it is removed rather than made to answer a default
     * (merged, it would replace the target's bridge). The mixin and its other injectors stay.
     */
    @Test
    void bridgeChainOfMissingShadowsKeepsTheMixin_playerRendererSetupRotations() {
        String player = "Lnet/minecraft/client/player/AbstractClientPlayer;", pose = "Lcom/mojang/blaze3d/vertex/PoseStack;", living = "Lnet/minecraft/world/entity/LivingEntity;";
        ClassNode n = mixin("m/PlayerRendererMixin", "net/minecraft/client/renderer/entity/player/PlayerRenderer");
        n.superName = "net/minecraft/client/renderer/entity/LivingEntityRenderer";
        MethodNode shadow = new MethodNode(ACC_PROTECTED | ACC_ABSTRACT, "setupRotations", "(" + player + pose + "FFF)V", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(shadow);
        MethodNode old = new MethodNode(ACC_PROTECTED, "setupRotations", "(" + living + pose + "FFF)V", null, null);
        old.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        old.instructions.add(new VarInsnNode(ALOAD, 0));
        old.instructions.add(new VarInsnNode(ALOAD, 1));
        old.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "net/minecraft/client/player/AbstractClientPlayer"));
        old.instructions.add(new VarInsnNode(ALOAD, 2));
        old.instructions.add(new VarInsnNode(FLOAD, 3));
        old.instructions.add(new VarInsnNode(FLOAD, 4));
        old.instructions.add(new VarInsnNode(FLOAD, 5));
        old.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, "m/PlayerRendererMixin", "setupRotations", "(" + player + pose + "FFF)V", false));
        old.instructions.add(new InsnNode(RETURN));
        n.methods.add(old);
        MethodNode adapter = new MethodNode(ACC_PUBLIC | ACC_SYNTHETIC, "setupRotations", "(" + living + pose + "FFFF)V", null, null);
        adapter.instructions.add(new VarInsnNode(ALOAD, 0));
        adapter.instructions.add(new VarInsnNode(ALOAD, 1));
        adapter.instructions.add(new VarInsnNode(ALOAD, 2));
        adapter.instructions.add(new VarInsnNode(FLOAD, 3));
        adapter.instructions.add(new VarInsnNode(FLOAD, 4));
        adapter.instructions.add(new VarInsnNode(FLOAD, 5));
        adapter.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, "m/PlayerRendererMixin", "setupRotations", "(" + living + pose + "FFF)V", false));
        adapter.instructions.add(new InsnNode(RETURN));
        n.methods.add(adapter);
        handler(n, "onRenderHand", "(" + CI + ")V", "renderHand");
        Mixin1201.Stats st = run(n);
        assertTrue(st.dropped.isEmpty(), String.valueOf(st.dropped));
        assertTrue(n.methods.stream().noneMatch(m -> m == shadow || m == old || m == adapter), "both shadows and the compiler-made adapter are removed");
        assertNotNull(find(n, "onRenderHand"), "the injector stays");
    }

    @Test
    void lookupWithTheLastRecipeIdFollowsTheHolderOverload_recipeManagerGetRecipeFor() {
        // 1.20.1 getRecipeFor(type, container, level, lastRecipeId) -> Optional<Pair<id, recipe>>, HEAD cancellable (a mod choosing the recipe)
        ClassNode n = mixin("m/RecipeManagerMixin", "net/minecraft/world/item/crafting/RecipeManager");
        String type = "Lnet/minecraft/world/item/crafting/RecipeType;";
        String old = "(" + type + "Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;";
        handler(n, "pick", "(" + type + "Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;" + CIR + ")V",
                "getRecipeFor" + old);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "pick$mcc1201");
        assertNotNull(w);
        assertEquals("getRecipeFor(" + type + "Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;"
                + "Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;", selector(w));
        assertEquals(1, calls(w, "container"));
        assertEquals(1, calls(w, "holderId"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void packConstructorHookReadsTheOldArgumentsFromLocationAndSelection_pack() {
        // 1.20.1 Pack(id, required, resources, title, info, compatibility, position, fixedPosition, source), hooked at its end; 1.21.1
        // Pack(location, resources, metadata, selectionConfig). The resources supplier is the layer's one-method stand-in
        ClassNode n = mixin("m/PackMixin", "net/minecraft/server/packs/repository/Pack");
        String old = "Ljava/lang/String;ZLorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyResourcesSupplier;Lnet/minecraft/network/chat/Component;"
                + "Lnet/minecraft/server/packs/repository/Pack$Metadata;Lnet/minecraft/server/packs/repository/PackCompatibility;"
                + "Lnet/minecraft/server/packs/repository/Pack$Position;ZLnet/minecraft/server/packs/repository/PackSource;";
        handler(n, "init", "(" + old + CI + ")V", "<init>");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "init$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/packs/PackLocationInfo;Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;"
                + "Lnet/minecraft/server/packs/repository/Pack$Metadata;Lnet/minecraft/server/packs/PackSelectionConfig;" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "legacyPackSupplier"));
        assertEquals(1, calls(w, "packId"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void modifyVariableOfTheModelGetterAtHeadFollowsParentResolution_blockModelGetMaterials() {
        ClassNode n = mixin("m/BlockModelMixin", "net/minecraft/client/renderer/block/model/BlockModel");
        MethodNode h = new MethodNode(ACC_PRIVATE, "adjust", "(Ljava/util/function/Function;)Ljava/util/function/Function;", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode mv = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");
        mv.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("getMaterials(Ljava/util/function/Function;Ljava/util/Set;)Ljava/util/Collection;")),
                "at", at, "ordinal", 0));
        h.visibleAnnotations = new ArrayList<>(List.of(mv));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals("resolveParents(Ljava/util/function/Function;)V", String.valueOf(((List<?>) mv.values.get(mv.values.indexOf("method") + 1)).get(0)));
    }

    @Test
    void aFenceGateConstructorTailFollowsToTheConstructorEveryGateIsBuiltIn_fenceGate() {
        // 1.18.2 FenceGateBlock(Properties); 1.21.1 builds every gate in (Optional<WoodType>, Properties, Optional<SoundEvent>, Optional<SoundEvent>).
        // A mod that adds a property (waterlogged) sets its default there: dropped, the default state took the property's first value (true)
        ClassNode n = mixin("m/FenceGateBlockMixin", "net/minecraft/world/level/block/FenceGateBlock");
        String props = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        handler(n, "enhance", "(" + props + CI + ")V", "<init>(" + props + ")V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = find(n, "enhance$mcc1201");
        assertNotNull(w);
        assertEquals("(Ljava/util/Optional;" + props + "Ljava/util/Optional;Ljava/util/Optional;" + CI + ")V", w.desc);
        assertEquals("<init>(Ljava/util/Optional;" + props + "Ljava/util/Optional;Ljava/util/Optional;)V", selector(w));
    }

    @Test
    void forge1192PackConstructorHookFollowsToo_pack() {
        ClassNode n = mixin("m/PackMixin", "net/minecraft/server/packs/repository/Pack");
        String old = "Ljava/lang/String;ZLjava/util/function/Supplier;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;"
                + "Lnet/minecraft/server/packs/repository/PackCompatibility;Lnet/minecraft/server/packs/repository/Pack$Position;Z"
                + "Lnet/minecraft/server/packs/repository/PackSource;Z";
        handler(n, "init", "(" + old + CI + ")V", "<init>");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "init$mcc1201");
        assertNotNull(w);
        assertEquals(1, calls(w, "packResourcesSupplier"));
        assertEquals(1, calls(w, "packHidden"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void injectionIntoTheRebuildTaskCompileStaysOnTheLayerCopy_rebuildTaskCompile() {
        ClassNode n = mixin("m/RebuildTaskMixin", "net/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection$RebuildTask");
        MethodNode h = new MethodNode(ACC_PUBLIC, "layers", "(Ljava/util/Set;)Ljava/util/Set;", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;"));
        AnnotationNode mv = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");
        mv.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("compile")), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(mv));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals("compile", String.valueOf(((List<?>) mv.values.get(mv.values.indexOf("method") + 1)).get(0)));
    }

    @Test
    void injectionsIntoThe1192AtlasPointsStayOnTheLayerCopies_textureAtlasLegacyPoints() {
        // 1.19.2 TextureAtlas.getLoadedSprites and the per-texture lambda of getBasicSpriteInfos: the layer puts both back (E rows)
        ClassNode n = mixin("m/TextureAtlasMixin", "net/minecraft/client/renderer/texture/TextureAtlas");
        handler(n, "loaded", "(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/client/renderer/texture/Stitcher;I" + CIR + ")V",
                "getLoadedSprites(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/client/renderer/texture/Stitcher;I)Ljava/util/List;");
        handler(n, "info", "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/Queue;" + CI + ")V",
                "lambda$getBasicSpriteInfos$2(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/Queue;)V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertNotNull(find(n, "loaded"));
        assertNotNull(find(n, "info"));
    }

    @Test
    void theAtlasLoopAndFileLookupAreLayerCopies_textureAtlasModernFixVariant() {
        // a library's variant for a performance mod's atlas code (Fusion's for ModernFix): at RETURN of 1.19.2's getBasicSpriteInfos it reads each
        // texture's metadata through the shadowed getResourceLocation; both are put back (E rows), so the handler is not dropped
        String rl = "Lnet/minecraft/resources/ResourceLocation;";
        ClassNode n = mixin("m/TextureAtlasMixinModernFix", "net/minecraft/client/renderer/texture/TextureAtlas");
        MethodNode shadow = new MethodNode(ACC_PRIVATE, "getResourceLocation", "(" + rl + ")" + rl, null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        shadow.instructions.add(new InsnNode(ACONST_NULL));
        shadow.instructions.add(new InsnNode(ARETURN));
        n.methods.add(shadow);
        handler(n, "gather", "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/Set;" + CIR + ")V",
                "getBasicSpriteInfos(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/Set;)Ljava/util/Collection;");
        MethodNode gather = find(n, "gather");
        gather.instructions.clear();
        gather.instructions.add(new VarInsnNode(ALOAD, 0));
        gather.instructions.add(new InsnNode(ACONST_NULL));
        gather.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, "m/TextureAtlasMixinModernFix", "getResourceLocation", "(" + rl + ")" + rl, false));
        gather.instructions.add(new InsnNode(POP));
        gather.instructions.add(new InsnNode(RETURN));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.join("\n", st.repair.notes));
        assertNotNull(find(n, "gather"));
    }

    @Test
    void injectsCapturingTheOldDoorBehaviorsLocalsStayOnTheLayerCopies_interactWithDoor() {
        // 1.18.2 InteractWithDoor.start and closeDoorsThatIHaveOpenedOrPassedThrough(level, entity, previous, next), hooked with their locals
        // (a mod opening its tall doors): 1.19.3 made them lambdas; the layer puts both back with 1.18.2's locals (E rows), so nothing is dropped
        String lvl = "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;";
        String node = "Lnet/minecraft/world/level/pathfinder/Node;";
        ClassNode n = mixin("m/OpenDoorsTaskMixin", "net/minecraft/world/entity/ai/behavior/InteractWithDoor");
        handler(n, "p1", "(" + lvl + "J" + CI + "Lnet/minecraft/world/level/pathfinder/Path;" + node + node + "Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/level/block/state/BlockState;)V", "start(" + lvl + "J)V");
        handler(n, "p2", "(" + lvl + "J" + CI + "Lnet/minecraft/world/level/pathfinder/Path;" + node + node + ")V", "start(" + lvl + "J)V");
        MethodNode close = handler(n, "toDoor", "(" + lvl + node + node + CI + "Lnet/minecraft/world/entity/ai/Brain;Ljava/util/Iterator;"
                + "Lnet/minecraft/core/GlobalPos;Lnet/minecraft/core/BlockPos;)V", "closeDoorsThatIHaveOpenedOrPassedThrough(" + lvl + node + node + ")V");
        close.access |= ACC_STATIC;
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.join("\n", st.repair.notes));
        assertEquals("start(" + lvl + "J)V", selector(find(n, "p1")));
        assertEquals("closeDoorsThatIHaveOpenedOrPassedThrough(" + lvl + node + node + ")V", selector(find(n, "toDoor")));
    }

    @Test
    void injectionsIntoThe1165AtlasPointsStayOnTheLayerCopies_textureAtlasLegacyPoints1165() {
        // 1.16.5's shape of the same points (Fusion 1.16): the per-texture lambda with a ConcurrentLinkedQueue and the per-sprite lambda of getLoadedSprites
        ClassNode n = mixin("m/TextureAtlasMixin", "net/minecraft/client/renderer/texture/TextureAtlas");
        String q = "Ljava/util/concurrent/ConcurrentLinkedQueue;";
        handler(n, "info", "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/ResourceManager;" + q + CI + ")V",
                "lambda$getBasicSpriteInfos$2(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/ResourceManager;" + q + ")V");
        String loaded = "(I" + q + "Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;Lorg/kylebeep/legacyconnector/v1_16_5/client/SpriteInfo1165;IIII";
        handler(n, "loaded", loaded + CI + ")V", "lambda$getLoadedSprites$4" + loaded + ")V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertNotNull(find(n, "loaded"));
        assertNotNull(find(n, "info"));
    }

    @Test
    void selectorOfALayerAddedMethodNamesItsStandIn_fusion1165LoadedSprite() {
        // the refmap value of a 1.16.5 jar names TextureAtlasSprite$Info, whose 1.16.5 stand-in the layer's per-sprite copy takes: the selector follows the
        // copy (a selector of a 1.21.1 method keeps a stand-in's old name, as no 1.21.1 method takes it)
        ClassNode n = mixin("m/TextureAtlasMixin", "net/minecraft/client/renderer/texture/TextureAtlas");
        String q = "Ljava/util/concurrent/ConcurrentLinkedQueue;";
        String args = "(I" + q + "Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;%sIIII";
        String info = String.format(args, "Lorg/kylebeep/legacyconnector/v1_16_5/client/SpriteInfo1165;");
        handler(n, "loaded", info + CI + ")V", "lambda$getLoadedSprites$4" + String.format(args, "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite$Info;") + ")V");
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.16.5"), st);
        assertEquals(0, st.repair.dropped);
        MethodNode m = find(n, "loaded");
        assertNotNull(m);
        AnnotationNode inject = (m.visibleAnnotations != null ? m.visibleAnnotations : m.invisibleAnnotations).get(0);
        assertEquals(List.of("lambda$getLoadedSprites$4" + info + ")V"), inject.values.get(inject.values.indexOf("method") + 1));
    }

    @Test
    void handlerThatDoesNotMatchTheOldShapeIsNotWrapped() {
        ClassNode n = mixin("m/BadMixin", "net/minecraft/client/renderer/GameRenderer");
        // captures (long) where the old target has (float): not a prefix of the old signature
        handler(n, "onRender", "(J" + CI + ")V", "render(FJZ)V");
        Mixin1201.Stats st = run(n);
        assertNull(find(n, "onRender$mcc1201"));
        assertEquals(0, st.repair.repaired);
    }

    @Test
    void subclassOfARemappedMethodFollowsTheRow_finalizeSpawnOfZombie() {
        // the table names Mob/AbstractSkeleton/WitherSkeleton; a mixin into any other mob overriding finalizeSpawn changed with them
        String lvl = "Lnet/minecraft/world/level/ServerLevelAccessor;";
        String diff = "Lnet/minecraft/world/DifficultyInstance;";
        String type = "Lnet/minecraft/world/entity/MobSpawnType;";
        String grp = "Lnet/minecraft/world/entity/SpawnGroupData;";
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        ClassNode n = mixin("m/ZombieMixin", "net/minecraft/world/entity/monster/Zombie");
        handler(n, "onSpawn", "(" + lvl + diff + type + grp + tag + CIR + ")V", "finalizeSpawn(" + lvl + diff + type + grp + tag + ")" + grp);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onSpawn$mcc1201");
        assertNotNull(w);
        assertEquals("(" + lvl + diff + type + grp + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "nullTag"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void holderParameterUnwrappedForTheOldHandler_itemStackEnchant() {
        ClassNode n = mixin("m/EnchantMixin", "net/minecraft/world/item/ItemStack");
        handler(n, "onEnchant", "(Lnet/minecraft/world/item/enchantment/Enchantment;I" + CI + ")V", "enchant(Lnet/minecraft/world/item/enchantment/Enchantment;I)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onEnchant$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/core/Holder;I" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "enchantmentOf"));
        assertEquals(0, st.repair.dropped);
    }

    private static final String MRV = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String ATTACH = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EntityDimensions;F)Lnet/minecraft/world/phys/Vec3;";

    @Test
    void pureRenameTakesTheNewName_fireBlockTryCatchFire() {
        String d = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V";
        ClassNode n = mixin("m/FireMixin", "net/minecraft/world/level/block/FireBlock");
        MethodNode h = handler(n, "onBurn", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;" + CI + ")V", "tryCatchFire" + d);
        Mixin1201.Stats st = run(n);
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(List.of("checkBurnOut" + d), a.values.get(1));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void injectIntoReturnTypeThatChangedIsWrapped_boatMountedHeight() {
        ClassNode n = mixin("m/BoatMixin", "net/minecraft/world/entity/vehicle/Boat");
        handler(n, "onHeight", "(" + CIR + ")V", "getMountedHeightOffset()D");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onHeight$mcc1201");
        assertNotNull(w);
        assertEquals(ATTACH.substring(0, ATTACH.indexOf(')')) + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "attachmentToHeight"));
        assertEquals(1, calls(w, "heightToAttachment"));
        assertEquals(1, calls(w, "propagateValue"));
        assertEquals(0, st.repair.dropped);
    }

    /** Up to 1.19.4 a hook of the dragon fight's saveData() added its keys to the returned tag; 1.21.1 returns a record, which the hook cannot cast. */
    @Test
    void injectIntoTheDragonFightsSaveGetsTheTag() {
        for (String selector : List.of("saveData", "saveData()Lnet/minecraft/nbt/CompoundTag;")) {
            ClassNode n = mixin("m/FightMixin", "net/minecraft/world/level/dimension/end/EndDragonFight");
            MethodNode h = handler(n, "onSave", "(" + CIR + ")V", selector);
            h.signature = "(" + CIR.substring(0, CIR.length() - 1) + "<Lnet/minecraft/nbt/CompoundTag;>;)V";
            Mixin1201.Stats st = run(n);
            assertEquals(0, st.repair.dropped, selector + " " + st.repair.notes);
            MethodNode w = find(n, "onSave$mcc1201");
            assertNotNull(w, selector + " " + st.repair.notes);
            assertEquals(1, calls(w, "savedTag"));
            assertEquals(1, calls(w, "savedData"));
        }
    }

    @Test
    void injectIntoTheSplitBlockUseFollowsUseItemOn() {
        // 1.20.1 BlockStateBase.use(level, player, hand, hit) -> 1.21.1 useItemOn(stack, level, player, hand, hit): the call made at the same point of a
        // click; the handler keeps its CallbackInfoReturnable<InteractionResult>, the wrapper converts the result both ways
        String args = "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/world/phys/BlockHitResult;";
        ClassNode n = mixin("m/UseMixin", "net/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase");
        handler(n, "onUse", "(" + args + CIR + ")V", "use(" + args + ")Lnet/minecraft/world/InteractionResult;");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode w = find(n, "onUse$mcc1201");
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertEquals("(Lnet/minecraft/world/item/ItemStack;" + args + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "itemResultToResult"));
        assertEquals(1, calls(w, "resultToItemResult"));
        String selector = String.valueOf(w.invisibleAnnotations.get(0).values);
        assertTrue(selector.contains("useItemOn(Lnet/minecraft/world/item/ItemStack;"), selector);
    }

    @Test
    void modifyReturnValueOfReturnTypeThatChangedIsWrapped_boatMountedHeight() {
        ClassNode n = mixin("m/BoatMrv", "net/minecraft/world/entity/vehicle/Boat");
        MethodNode m = new MethodNode(ACC_PRIVATE, "scale", "(D)D", null, null);
        m.instructions.add(new VarInsnNode(DLOAD, 1));
        m.instructions.add(new InsnNode(DRETURN));
        m.maxLocals = 3;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(MRV);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("getMountedHeightOffset()D"))));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "scale$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EntityDimensions;F)Lnet/minecraft/world/phys/Vec3;", w.desc);
        assertEquals(1, calls(w, "scale"));
        assertEquals(0, st.repair.dropped);
        assertTrue(w.invisibleAnnotations.contains(a));
    }

    @Test
    void everyRowOfTheTableResolvesAgainstTheIndex() throws Exception {
        int rows = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                TargetRemap.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.20.1/mixin-targets.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (!line.startsWith("M\t")) continue;
                String[] f = line.split("\t", -1);
                TargetRemap.Entry e = TargetRemap.method(f[1], f[2], f[3]);
                assertNotNull(e, line);
                String name = e.newName() != null ? e.newName() : TargetRemap.renamed(f[1], f[2]); // name= flag, R rows: the 1.21.1 name of a renamed method
                // a native library's class (Sodium, Embeddium, Jade) is not in the index: SodiumRenderRows1201Test
                if (!f[1].startsWith("net/caffeinemc/") && !f[1].startsWith("org/embeddedt/") && !f[1].startsWith("snownee/jade/")) assertTrue(McMembers1201.get(f[1]).methods().contains(name + e.newDesc())
                        || TargetRemap.emulated(f[1], name).contains(e.newDesc()), "1.21.1 or the layer (E row) has " + f[1] + "." + name + e.newDesc());
                assertEquals(Type.getArgumentTypes(f[3]).length, e.argMap().size(), "one source per old parameter: " + line);
                rows++;
            }
        }
        assertTrue(rows >= 15, "rows read: " + rows);
    }

    /** ATM9: Balm bakes its mods' models at the return of ModelBakery.bakeModels, whose sprite function became a TextureGetter. */
    @Test
    void spriteFunctionFromTheTextureGetter_modelBakeryBakeModels() {
        ClassNode n = mixin("m/ModelBakeryMixin", "net/minecraft/client/resources/model/ModelBakery");
        handler(n, "onBake", "(Ljava/util/function/BiFunction;" + CI + ")V", "bakeModels(Ljava/util/function/BiFunction;)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onBake$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/client/resources/model/ModelBakery$TextureGetter;" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "spriteFunction"));
        assertEquals(0, st.repair.dropped);
    }

    @SuppressWarnings("unchecked")
    private static String selector(MethodNode m) {
        for (AnnotationNode a : m.invisibleAnnotations) {
            if (!a.desc.equals(INJECT)) continue;
            return String.valueOf(((List<Object>) a.values.get(a.values.indexOf("method") + 1)).get(0));
        }
        return null;
    }

    private static boolean loadsThis(MethodNode m) {
        for (AbstractInsnNode i : m.instructions) if (i instanceof VarInsnNode v && v.getOpcode() == org.objectweb.asm.Opcodes.ALOAD && v.var == 0) return true;
        return false;
    }

    /** 1.20.2 dropped updateRegistryTags' RegistryAccess argument: the wrapper hands the old handler the access the object itself holds ({@code Helper@this}). */
    @Test
    void droppedArgumentReadFromTheTargetInstance_updateRegistryTags() {
        ClassNode n = mixin("m/ReloadableServerResourcesMixin", "net/minecraft/server/ReloadableServerResources");
        handler(n, "onTags", "(Lnet/minecraft/core/RegistryAccess;" + CI + ")V", "updateRegistryTags(Lnet/minecraft/core/RegistryAccess;)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onTags$mcc1201");
        assertNotNull(w);
        assertEquals("(" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "registryAccessOf"));
        assertTrue(loadsThis(w), "the helper gets the target instance");
        assertEquals("updateRegistryTags()V", selector(w));
        assertEquals(0, st.repair.dropped);
    }

    /** A static target has no instance: a {@code Helper@this} argument cannot be given, and the handler is not wrapped with a wrong value. */
    @Test
    void theTargetInstanceIsNotAvailableToAStaticHandler() {
        ClassNode n = mixin("m/ReloadableServerResourcesMixin", "net/minecraft/server/ReloadableServerResources");
        MethodNode h = handler(n, "onTags", "(Lnet/minecraft/core/RegistryAccess;" + CI + ")V", "updateRegistryTags(Lnet/minecraft/core/RegistryAccess;)V");
        h.access |= org.objectweb.asm.Opcodes.ACC_STATIC;
        run(n);
        assertNull(find(n, "onTags$mcc1201"));
    }

    /** 1.20.2 loadResources takes the layered registry access; the old handler gets its composite (the frozen access 1.20.1 passed). */
    @Test
    void layeredAccessToTheFrozenOne_loadResources() {
        String rest = "Lnet/minecraft/world/flag/FeatureFlagSet;Lnet/minecraft/commands/Commands$CommandSelection;ILjava/util/concurrent/Executor;Ljava/util/concurrent/Executor;";
        String old = "(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/RegistryAccess$Frozen;" + rest + ")Ljava/util/concurrent/CompletableFuture;";
        ClassNode n = mixin("m/ReloadableServerResourcesMixin", "net/minecraft/server/ReloadableServerResources");
        MethodNode h = handler(n, "onLoad", "(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/RegistryAccess$Frozen;" + rest + CIR + ")V",
                "loadResources" + old);
        h.access |= org.objectweb.asm.Opcodes.ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onLoad$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/LayeredRegistryAccess;" + rest + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "compositeAccess"));
        assertEquals(0, st.repair.dropped);
    }

    /** 1.20.5 folded loadRegistryContents into loadContentsFromManager (arguments reordered, the registry key read from the registry). */
    @Test
    void renamedAndReorderedWithTheKeyFromTheRegistry_loadRegistryContents() {
        ClassNode n = mixin("m/RegistryDataLoaderMixin", "net/minecraft/resources/RegistryDataLoader");
        MethodNode h = handler(n, "onLoad", "(Lnet/minecraft/resources/RegistryOps$RegistryInfoLookup;Lnet/minecraft/server/packs/resources/ResourceManager;"
                + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/WritableRegistry;Lcom/mojang/serialization/Decoder;Ljava/util/Map;" + CI + ")V", "loadRegistryContents");
        h.access |= org.objectweb.asm.Opcodes.ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onLoad$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/resources/RegistryOps$RegistryInfoLookup;"
                + "Lnet/minecraft/core/WritableRegistry;Lcom/mojang/serialization/Decoder;Ljava/util/Map;" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "registryKey"));
        assertTrue(selector(w).startsWith("loadContentsFromManager"), selector(w));
        assertEquals(0, st.repair.dropped);
    }

    /** Forge's onFinalizeSpawn(mob, level, difficulty, type, data, tag) is NeoForge's finalizeMobSpawn without the tag: kept, moved there. */
    @Test
    void renamedAndTagDropped_eventHooksOnFinalizeSpawn() {
        String args = "Lnet/minecraft/world/entity/Mob;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;"
                + "Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;";
        ClassNode n = mixin("m/EventHooksMixin", "net/neoforged/neoforge/event/EventHooks");
        handler(n, "onSpawn", "(" + args + "Lnet/minecraft/nbt/CompoundTag;" + CIR + ")V", "onFinalizeSpawn");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.stream().anyMatch(m -> m.invisibleAnnotations != null && String.valueOf(selector(m)).startsWith("finalizeMobSpawn(" + args + ")")),
                "an injection into finalizeMobSpawn");
    }

    /** 1.16's TileEntity.load(state, tag) on a block entity that overrides it: 1.21.1's loadAdditional(tag, registries), the state from the block entity. */
    @Test
    void sixteenBlockEntityLoadIsLoadAdditionalWithTheEntitysOwnState_jukebox() {
        String state = "Lnet/minecraft/world/level/block/state/BlockState;", tag = "Lnet/minecraft/nbt/CompoundTag;";
        ClassNode n = mixin("m/JukeboxBlockEntityMixin", "net/minecraft/world/level/block/entity/JukeboxBlockEntity");
        handler(n, "onRead", "(" + state + tag + CI + ")V", "load(" + state + tag + ")V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = find(n, "onRead$mcc1201");
        assertNotNull(w, () -> "a wrapper: " + st.repair.notes);
        assertEquals("loadAdditional(" + tag + "Lnet/minecraft/core/HolderLookup$Provider;)V", selector(w));
        assertEquals(1, calls(w, "blockStateOf"));
        assertTrue(loadsThis(w), "the helper gets the target instance");
    }

    /** 1.16 TileEntity.save(tag) returned the tag it wrote; 1.21.1 writes the data in saveAdditional(tag, registries) of the same class (a sign's). */
    @Test
    void sixteenBlockEntitySaveIsSaveAdditional_sign() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        ClassNode n = mixin("m/SignBlockEntityMixin", "net/minecraft/world/level/block/entity/SignBlockEntity");
        handler(n, "onWrite", "(" + tag + CIR + ")V", "save(" + tag + ")" + tag);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.stream().anyMatch(m -> m.invisibleAnnotations != null
                && String.valueOf(selector(m)).equals("saveAdditional(" + tag + "Lnet/minecraft/core/HolderLookup$Provider;)V")), "an injection into saveAdditional: " + st.repair.notes);
    }

    /** 1.20.1's Minecraft.clearLevel(screen) tore the world down; 1.21.1 does it in disconnect(screen, keepPacks), not the one-argument disconnect. */
    @Test
    void clearLevelIsTheTwoArgumentDisconnect_minecraft() {
        String screen = "Lnet/minecraft/client/gui/screens/Screen;";
        ClassNode n = mixin("m/MinecraftMixin", "net/minecraft/client/Minecraft");
        handler(n, "onLeave", "(" + screen + CI + ")V", "clearLevel(" + screen + ")V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.stream().anyMatch(m -> m.invisibleAnnotations != null && String.valueOf(selector(m)).equals("disconnect(" + screen + "Z)V")),
                "an injection into disconnect(Screen, boolean)");
    }

    /** The one without a screen (the way out of a server) is disconnect(). */
    @Test
    void clearLevelWithoutAScreenIsDisconnect_minecraft() {
        ClassNode n = mixin("m/MinecraftMixin", "net/minecraft/client/Minecraft");
        handler(n, "onDisconnect", "(" + CI + ")V", "clearLevel()V");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.stream().anyMatch(m -> m.invisibleAnnotations != null && String.valueOf(selector(m)).equals("disconnect()V")),
                "an injection into disconnect()");
    }

    /** StructureBlockEntity.loadStructure(level, unlimited, template) is the private placeStructure(level, template), not the public one-argument one. */
    @Test
    void loadStructureIsTheTwoArgumentPlaceStructure_structureBlockEntity() {
        String level = "Lnet/minecraft/server/level/ServerLevel;", template = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;";
        ClassNode n = mixin("m/StructureBlockEntityMixin", "net/minecraft/world/level/block/entity/StructureBlockEntity");
        handler(n, "onLoad", "(" + level + "Z" + template + CIR + ")V", "loadStructure(" + level + "Z" + template + ")Z");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.stream().anyMatch(m -> m.invisibleAnnotations != null
                && String.valueOf(selector(m)).equals("placeStructure(" + level + template + ")V")), "an injection into placeStructure(ServerLevel, StructureTemplate)");
    }

    /** setViewDistance is setServerViewDistance in 1.21.1, same parameter. */
    @Test
    void renamedMethod_chunkMapSetViewDistance() {
        ClassNode n = mixin("m/ChunkMapMixin", "net/minecraft/server/level/ChunkMap");
        MethodNode h = handler(n, "onView", "(I" + CI + ")V", "setViewDistance");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(selector(h).startsWith("setServerViewDistance"), selector(h));
    }

    /** Entity.canEnterPose is put back by the layer (E row): an injection into it is kept. */
    @Test
    void injectionIntoARestoredMethodStays_entityCanEnterPose() {
        ClassNode n = mixin("m/EntityMixin", "net/minecraft/world/entity/Entity");
        MethodNode h = handler(n, "onPose", "(Lnet/minecraft/world/entity/Pose;" + CIR + ")V", "canEnterPose");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(selector(h).startsWith("canEnterPose"), selector(h));
    }

    /**
     * An @Inject at a call 1.21.1 makes on another object (A row with a new owner): 1.19.2 chat rendering drew each line with
     * {@code font.drawShadow(poseStack, line, x, y, color)}, 1.21.1 with {@code guiGraphics.drawString(font, line, x, y, color)}.
     */
    @Test
    void injectAtACallMadeOnAnotherObjectFollowsIt_chatLineText() {
        ClassNode n = mixin("m/ChatComponentMixin", "net/minecraft/client/gui/components/ChatComponent");
        MethodNode h = new MethodNode(ACC_PRIVATE, "beforeLine", "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        h.instructions.add(new InsnNode(RETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target",
                "Lnet/minecraft/client/gui/Font;drawShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/util/FormattedCharSequence;FFI)I", "ordinal", 0));
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inj.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inj));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.atDropped);
        assertEquals("Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I",
                at.values.get(at.values.indexOf("target") + 1));
    }

    /**
     * The chat line hook as a 1.19.2 mod wrote it: a name-only selector into render(PoseStack, int), whose handler takes the pose stack, at the line's
     * font.drawShadow call. Both changes apply: the handler follows render(GuiGraphics, int, int, int, boolean) and the point the drawString call.
     */
    @Test
    void poseStackInjectAtTheChatLineTextFollowsBothChanges() {
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        ClassNode n = mixin("m/ChatComponentMixin", "net/minecraft/client/gui/components/ChatComponent");
        MethodNode h = new MethodNode(ACC_PUBLIC, "beforeName", "(" + ps + "ILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;"
                + "Lcom/llamalad7/mixinextras/sugar/ref/LocalFloatRef;)V", null, null);
        AnnotationNode share = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Share;");
        share.values = new ArrayList<>(List.of("value", "opacity"));
        h.invisibleParameterAnnotations = new List[] {null, null, null, new ArrayList<>(List.of(share))};
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target",
                "Lnet/minecraft/client/gui/Font;drawShadow(" + ps + "Lnet/minecraft/util/FormattedCharSequence;FFI)I", "ordinal", 0));
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inj.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inj));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        StringBuilder sb = new StringBuilder();
        for (MethodNode m : n.methods) sb.append(m.name).append(m.desc).append(' ').append(m.visibleAnnotations).append('\n');
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes + "\n" + sb);
        MethodNode injector = null;
        for (MethodNode m : n.methods) if (m.visibleAnnotations != null && m.visibleAnnotations.stream().anyMatch(a -> a.desc.equals(inj.desc))) injector = m;
        assertNotNull(injector, st.repair.notes + "\n" + sb);
        assertEquals("(Lnet/minecraft/client/gui/GuiGraphics;IIIZLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;"
                + "Lcom/llamalad7/mixinextras/sugar/ref/LocalFloatRef;)V", injector.desc);
        // the @Share sugar rides on the wrapper's parameter
        assertEquals("Lcom/llamalad7/mixinextras/sugar/Share;", injector.invisibleParameterAnnotations[6].get(0).desc);
        assertEquals("Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I",
                at.values.get(at.values.indexOf("target") + 1));
    }

    /** A plain captured local after the callback is not sugar: the wrapper refuses it, and the drop is noted (it was silent). */
    @Test
    void aWrapperThatCannotCarryACapturedLocalIsANotedDrop() {
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        ClassNode n = mixin("m/ChatComponentMixin", "net/minecraft/client/gui/components/ChatComponent");
        MethodNode h = new MethodNode(ACC_PUBLIC, "beforeName", "(" + ps + "ILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;F)V", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "TAIL"));
        inj.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inj));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertTrue(st.repair.notes.stream().anyMatch(s -> s.contains("cannot be wrapped")), String.valueOf(st.repair.notes));
        assertEquals(1, st.repair.dropped, String.valueOf(st.repair.notes));
    }

    /**
     * A @ModifyArg of the x of the chat line's font.drawShadow(poseStack, text, float x, float y, color), in the all-arguments form with @Share sugar
     * (a mod that moves the line right): it modifies graphics.drawString(font, text, int x, int y, color)'s x through a wrapper that makes the old
     * arguments (the pose stack, never read, is null) and casts the answer.
     */
    @Test
    void modifyArgOfAMovedCallFollowsItWithItsValueCast_chatLineX() {
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;", fcs = "Lnet/minecraft/util/FormattedCharSequence;";
        ClassNode n = mixin("m/ChatComponentMixin", "net/minecraft/client/gui/components/ChatComponent");
        MethodNode h = new MethodNode(ACC_PUBLIC, "moveText", "(" + ps + fcs + "FFILcom/llamalad7/mixinextras/sugar/ref/LocalIntRef;)F", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 6));
        h.instructions.add(new VarInsnNode(FLOAD, 4));
        h.instructions.add(new InsnNode(F2I));
        h.instructions.add(new MethodInsnNode(INVOKEINTERFACE, "com/llamalad7/mixinextras/sugar/ref/LocalIntRef", "set", "(I)V", true));
        h.instructions.add(new VarInsnNode(FLOAD, 3));
        h.instructions.add(new InsnNode(FRETURN));
        AnnotationNode share = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Share;");
        share.values = new ArrayList<>(List.of("value", "y"));
        h.invisibleParameterAnnotations = new List[] {null, null, null, null, null, new ArrayList<>(List.of(share))};
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/client/gui/Font;drawShadow(" + ps + fcs + "FFI)I", "ordinal", 0));
        AnnotationNode ma = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        ma.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render")), "at", at, "index", 2));
        h.visibleAnnotations = new ArrayList<>(List.of(ma));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        MethodNode w = null;
        for (MethodNode m : n.methods) if (m.visibleAnnotations != null && m.visibleAnnotations.contains(ma)) w = m;
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertEquals("(Lnet/minecraft/client/gui/Font;" + fcs + "IIILcom/llamalad7/mixinextras/sugar/ref/LocalIntRef;)I", w.desc);
        assertEquals("Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;" + fcs + "III)I", at.values.get(at.values.indexOf("target") + 1));
        assertEquals(2, ma.values.get(ma.values.indexOf("index") + 1));
        assertEquals("Lcom/llamalad7/mixinextras/sugar/Share;", w.invisibleParameterAnnotations[5].get(0).desc);
        assertEquals(1, calls(w, "toFloat") > 0 ? 1 : 0);
        // the pose stack the handler never reads: null
        assertEquals(ACONST_NULL, w.instructions.get(1).getOpcode());
    }

    /** The same @ModifyArg whose handler reads the pose stack the new call cannot give: not moved. */
    @Test
    void modifyArgThatReadsAnUnmakeableArgumentStays() {
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;", fcs = "Lnet/minecraft/util/FormattedCharSequence;";
        ClassNode n = mixin("m/ChatComponentMixin", "net/minecraft/client/gui/components/ChatComponent");
        MethodNode h = new MethodNode(ACC_PUBLIC, "moveText", "(" + ps + fcs + "FFI)F", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new VarInsnNode(FLOAD, 3));
        h.instructions.add(new InsnNode(FRETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/client/gui/Font;drawShadow(" + ps + fcs + "FFI)I"));
        AnnotationNode ma = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        ma.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render")), "at", at, "index", 2));
        h.visibleAnnotations = new ArrayList<>(List.of(ma));
        n.methods.add(h);
        run(n);
        assertTrue(h.visibleAnnotations.contains(ma));
    }

    private static final String CHAT = "net/minecraft/client/gui/components/ChatComponent";
    private static final String ADD5 = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V";

    private static AnnotationNode argsOnlyLocal() {
        AnnotationNode l = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;");
        l.values = new ArrayList<>(List.of("argsOnly", Boolean.TRUE));
        return l;
    }

    /**
     * A hook at the head of 1.19.2's addMessage(content, signature, addedTime, tag, refresh) that also reads the flag through @Local(argsOnly): 1.21.1 makes
     * the GuiMessage before the message's lines (1.19.2 after them), so the head is the head of addMessage(content, signature, tag) for a new message
     * (no rebuild, the GUI ticks) and, through a second wrapper kept to the rebuild, the head of addMessageToDisplayQueue(message).
     */
    @Test
    void aHeadHookOfTheOldAddMessageRunsBeforeTheMessageIsMadeAndDuringARebuild() {
        ClassNode n = mixin("m/ChatMixin", CHAT);
        MethodNode h = new MethodNode(ACC_PRIVATE, "setRefreshing", "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;I"
                + "Lnet/minecraft/client/GuiMessageTag;ZLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;Z)V", null, null);
        h.instructions.add(new VarInsnNode(ILOAD, 7));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        h.invisibleParameterAnnotations = new List[] {null, null, null, null, null, null, new ArrayList<>(List.of(argsOnlyLocal()))};
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inj.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(ADD5)), "at", new ArrayList<Object>(List.of(at))));
        h.invisibleAnnotations = new ArrayList<>(List.of(inj));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "setRefreshing$mcc1201");
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertEquals("(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;"
                + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", w.desc);
        assertEquals("addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", selector(w));
        assertEquals(1, calls(w, "guiTicks"));
        // no rebuild: the flag, captured and through @Local(argsOnly), is the constant
        assertEquals(2, calls(w, "noFlag"));
        assertEquals(0, calls(w, "refreshing"));
        MethodNode r = find(n, "setRefreshing$mcc1201h2");
        assertNotNull(r, String.valueOf(st.repair.notes));
        assertEquals("(Lnet/minecraft/client/GuiMessage;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", r.desc);
        assertEquals("addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V", selector(r));
        // the onlyIf test and the flag twice
        assertEquals(3, calls(r, "refreshing"));
        assertEquals(1, calls(r, "messageContent"));
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
    }

    /** A @ModifyExpressionValue of the chat width in the old addMessage moves with its call to addMessageToDisplayQueue (S row). */
    @Test
    void aValueOfACallInTheOldAddMessageMovesWithIt() {
        ClassNode n = mixin("m/ChatMixin", CHAT);
        MethodNode h = new MethodNode(ACC_PRIVATE, "fixWidth", "(I)I", null, null);
        h.instructions.add(new VarInsnNode(ILOAD, 1));
        h.instructions.add(new InsnNode(IRETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + CHAT + ";getWidth()I"));
        AnnotationNode mev = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;");
        mev.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(ADD5)), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(mev));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals(List.of("addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V"), mev.values.get(1), String.valueOf(st.repair.notes));
        assertEquals("L" + CHAT + ";getWidth()I", at.values.get(at.values.indexOf("target") + 1));
    }

    /**
     * A @ModifyArg of the text wrapped into lines in the old addMessage, reading the refresh flag through @Local(argsOnly): it moves to
     * addMessageToDisplayQueue (S row) and the flag becomes a variable of the handler set from the layer.
     */
    @Test
    void aModifyArgReadingTheOldFlagMovesAndGetsTheFlagFromTheLayer() {
        ClassNode n = mixin("m/ChatMixin", CHAT);
        String ft = "Lnet/minecraft/network/chat/FormattedText;";
        MethodNode h = new MethodNode(ACC_PRIVATE, "headPosition", "(" + ft + "Z)" + ft, null, null);
        h.instructions.add(new VarInsnNode(ILOAD, 2));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        h.maxLocals = 3;
        h.invisibleParameterAnnotations = new List[] {null, new ArrayList<>(List.of(argsOnlyLocal()))};
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target",
                "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(" + ft + "ILnet/minecraft/client/gui/Font;)Ljava/util/List;"));
        AnnotationNode ma = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        ma.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(ADD5)), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(ma));
        n.methods.add(h);
        Mixin1201.Stats st = run(n);
        assertEquals("(" + ft + ")" + ft, h.desc, String.valueOf(st.repair.notes));
        assertEquals(List.of("addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V"), ma.values.get(1));
        assertEquals(1, calls(h, "refreshing"));
        // the flag lives in a variable after the text: stored to and read from slot 2
        assertEquals(ISTORE, h.instructions.get(1).getOpcode());
        assertEquals(2, ((VarInsnNode) h.instructions.get(1)).var);
        assertEquals(2, ((VarInsnNode) h.instructions.get(2)).var);
        assertEquals(1, ((VarInsnNode) h.instructions.get(4)).var);
    }

    private static MethodNode wrapper(ClassNode n) {
        for (MethodNode m : n.methods) if (!m.name.equals("hook") && m.invisibleAnnotations != null && calls(m, "hook") == 1) return m;
        return null;
    }

    /** Block and item hooks of 1.16.5 to 1.20.4 by name only, as a mod whose names are not in a refmap descriptor writes them. */
    @Test
    void hooksOfBlockAndItemMethodsThatLostParametersStay() {
        String state = "Lnet/minecraft/world/level/block/state/BlockState;", pos = "Lnet/minecraft/core/BlockPos;", type = "Lnet/minecraft/world/level/pathfinder/PathComputationType;";
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;", stack = "Lnet/minecraft/world/item/ItemStack;";
        ClassNode path = mixin("m/PathMixin", "net/minecraft/world/level/block/state/BlockBehaviour");
        handler(path, "hook", "(" + state + "Lnet/minecraft/world/level/BlockGetter;" + pos + type + cir + ")V", "isPathfindable");
        assertEquals(0, run(path).repair.dropped);
        MethodNode w = wrapper(path);
        assertEquals("(" + state + type + cir + ")V", w.desc);
        assertEquals(1, calls(w, "level"));
        assertEquals(1, calls(w, "pos"));

        ClassNode destroy = mixin("m/DestroyMixin", "net/minecraft/world/level/block/Block");
        String args = "Lnet/minecraft/world/level/Level;" + pos + state + "Lnet/minecraft/world/entity/player/Player;";
        handler(destroy, "hook", "(" + args + CI + ")V", "playerWillDestroy");
        assertEquals(0, run(destroy).repair.dropped);
        w = wrapper(destroy);
        assertEquals("(" + args + cir + ")V", w.desc);
        assertEquals(1, calls(w, "stateUnchanged"), "a cancel answers the state it was given");

        ClassNode armor = mixin("m/ArmorMixin", "net/neoforged/neoforge/client/ClientHooks");
        String entity = "Lnet/minecraft/world/entity/Entity;", slot = "Lnet/minecraft/world/entity/EquipmentSlot;", text = "Ljava/lang/String;";
        MethodNode h = handler(armor, "hook", "(" + entity + stack + text + slot + text + cir + ")V", "getArmorTexture");
        h.access |= ACC_STATIC;
        h.instructions.clear();
        h.instructions.add(new InsnNode(RETURN));
        assertEquals(0, run(armor).repair.dropped);
        w = wrapper(armor);
        assertEquals("(" + entity + stack + "Lnet/minecraft/world/item/ArmorMaterial$Layer;Z" + slot + cir + ")V", w.desc);
        assertEquals(1, calls(w, "locationText"));
        assertEquals(1, calls(w, "textLocation"));

        ClassNode rarity = mixin("m/RarityMixin", "net/minecraft/world/item/Item");
        h = handler(rarity, "hook", "(" + stack + cir + ")V", "getRarity");
        assertEquals(0, run(rarity).repair.dropped);
        assertEquals("lc$getRarity", selector(h));
    }

    /** An injector of another kind than {@code @Inject} at a call, for {@link #handler}'s method. */
    private static MethodNode atCall(MethodNode m, String injector, String target) {
        AnnotationNode a = m.invisibleAnnotations.get(0);
        a.desc = "Lorg/spongepowered/asm/mixin/injection/" + injector + ";";
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(a.values.indexOf("at") + 1)).get(0);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target));
        return m;
    }

    private static final String NM = "Lnet/minecraft/";

    /** 1.16.5 hooks whose method only takes or answers other types now. */
    @Test
    void hooksOfMethodsWhoseTypesChangedStay() {
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;", pos = NM + "core/BlockPos;", level = NM + "world/level/Level;";
        String block = NM + "world/level/block/Block;", state = NM + "world/level/block/state/BlockState;", random = "Ljava/util/Random;";
        ClassNode template = mixin("m/TemplateMixin", "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate");
        String fill = "(" + level + pos + pos + "Z" + block;
        handler(template, "hook", fill + CI + ")V", "fillFromWorld" + fill + ")V");
        assertEquals(0, run(template).repair.dropped);
        assertEquals("(" + level + pos + NM + "core/Vec3i;Z" + block + CI + ")V", wrapper(template).desc);

        ClassNode packet = mixin("m/PacketMixin", "net/minecraft/world/level/block/entity/BlockEntity");
        String data = NM + "network/protocol/game/ClientboundBlockEntityDataPacket;";
        handler(packet, "hook", "(" + cir + ")V", "getUpdatePacket()" + data);
        assertEquals(0, run(packet).repair.dropped);
        assertEquals(1, calls(wrapper(packet), "blockEntityPacket"));

        ClassNode boat = mixin("m/BoatMixin", "net/minecraft/world/entity/vehicle/Boat");
        handler(boat, "hook", "(" + cir + ")V", "getControllingPassenger()" + NM + "world/entity/Entity;");
        assertEquals(0, run(boat).repair.dropped);
        assertEquals(1, calls(wrapper(boat), "livingController"));

        ClassNode sky = mixin("m/SkyMixin", "net/minecraft/client/multiplayer/ClientLevel$ClientLevelData");
        handler(sky, "hook", "(" + cir + ")V", "getClearColorScale()D");
        assertEquals(0, run(sky).repair.dropped);
        assertEquals(1, calls(wrapper(sky), "doubleToFloat"));

        ClassNode chest = mixin("m/ChestMixin", "net/minecraft/world/level/levelgen/structure/StructurePiece");
        String accessor = NM + "world/level/ServerLevelAccessor;", box = NM + "world/level/levelgen/structure/BoundingBox;";
        MethodNode h = handler(chest, "hook", "(" + state + ")" + state, "createChest(" + accessor + box + random + pos + NM + "resources/ResourceLocation;" + state + ")Z");
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        atCall(h, "ModifyArg", accessor + "setBlock(" + pos + state + "I)Z");
        assertEquals(0, run(chest).repair.dropped);
        List<?> methods = (List<?>) h.invisibleAnnotations.get(0).values.get(1);
        assertEquals("createChest(" + accessor + box + NM + "util/RandomSource;" + pos + NM + "resources/ResourceKey;" + state + ")Z", methods.get(0));

        ClassNode tick = mixin("m/TickMixin", "net/minecraft/client/multiplayer/ClientLevel");
        h = handler(tick, "hook", "(" + block + state + level + pos + random + ")V", "doAnimateTick(IIII" + random + "Z" + NM + "core/BlockPos$MutableBlockPos;)V");
        atCall(h, "Redirect", block + "animateTick(" + state + level + pos + random + ")V");
        assertEquals(0, run(tick).repair.dropped);

        ClassNode data1 = mixin("m/DataMixin", "net/minecraft/client/multiplayer/ClientPacketListener");
        h = handler(data1, "hook", "(" + data + CI + pos + NM + "world/level/block/entity/BlockEntity;)V", "handleBlockEntityData(" + data + ")V");
        atCall(h, "Inject", data + "getType()I");
        h.invisibleAnnotations.get(0).values.addAll(List.of("locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILHARD"}));
        assertEquals(0, run(data1).repair.dropped + run(data1).repair.atDropped);
        assertEquals("lc$blockEntityData(" + data + ")V", selector(h));
    }

    /** A hook at the end of the player renderer's setupRotations (a rider lying on a board) stays when 1.20.5 adds the scale behind its parameters. */
    @Test
    void aHookOfThePlayersSetupRotationsStays() {
        ClassNode n = mixin("m/PlayerRotationsMixin", "net/minecraft/client/renderer/entity/player/PlayerRenderer");
        String args = "(" + NM + "client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF";
        MethodNode m = handler(n, "rotations", args + CI + ")V", "setupRotations" + args + ")V");
        AnnotationNode at = (AnnotationNode) ((List<?>) m.invisibleAnnotations.get(0).values.get(m.invisibleAnnotations.get(0).values.indexOf("at") + 1)).get(0);
        at.values = new ArrayList<>(List.of("value", "TAIL"));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        MethodNode hook = n.methods.stream().filter(x -> x.invisibleAnnotations != null && x.desc.startsWith(args + "F")).findFirst().orElseThrow();
        assertEquals(args + "F" + CI + ")V", hook.desc);
        assertEquals("setupRotations" + args + "F)V", selector(hook));
    }

    /** An overwrite of a renderer's setupRotations takes the scale 1.20.5 added. */
    @Test
    void anOverwriteOfSetupRotationsStays() {
        ClassNode n = mixin("m/DrownedMixin", "net/minecraft/client/renderer/entity/DrownedRenderer");
        String args = "(" + NM + "world/entity/monster/Drowned;Lcom/mojang/blaze3d/vertex/PoseStack;FFF";
        MethodNode m = handler(n, "setupRotations", args + ")V", "x");
        m.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Overwrite;")));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("setupRotations") && x.desc.equals(args + "F)V")));
    }

    /** javac copies the annotation to the generic method's bridge: the target's own bridge does its work, and a forward to the mixin's goes with it. */
    @Test
    void anOverwrittenBridgeLeavesTheTargetsOwn() {
        ClassNode n = mixin("m/DrownedMixin", "net/minecraft/client/renderer/entity/DrownedRenderer");
        String rest = "Lcom/mojang/blaze3d/vertex/PoseStack;FFF", real = "(" + NM + "world/entity/monster/Drowned;" + rest, bridge = "(" + NM + "world/entity/LivingEntity;" + rest;
        MethodNode m = handler(n, "setupRotations", real + ")V", "x"), b = handler(n, "setupRotations", bridge + ")V", "x"), f = handler(n, "setupRotations", bridge + "F)V", "x");
        for (MethodNode o : List.of(m, b)) o.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Overwrite;")));
        f.invisibleAnnotations = null;
        b.access = ACC_PROTECTED | ACC_BRIDGE | ACC_SYNTHETIC;
        f.access = ACC_PUBLIC | ACC_SYNTHETIC;
        b.instructions.insert(new MethodInsnNode(INVOKEVIRTUAL, n.name, "setupRotations", real + ")V", false));
        f.instructions.insert(new MethodInsnNode(INVOKEVIRTUAL, n.name, "setupRotations", bridge + ")V", false));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        assertTrue(n.methods.stream().noneMatch(x -> x.desc.contains("LivingEntity;")), "both bridges are gone");
        assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("setupRotations") && x.desc.equals(real + "F)V")));
    }

    /** 1.16 hooks whose method takes other parameters or answers a new object: the map's data, a chunk read from disk, a placed structure, a sapling. */
    @Test
    void hooksOfMapsChunksStructuresAndSaplingsStay() {
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;", pos = NM + "core/BlockPos;", tag = NM + "nbt/CompoundTag;";
        String map = NM + "world/level/saveddata/maps/MapItemSavedData;", player = NM + "world/entity/player/Player;", level = NM + "server/level/ServerLevel;";
        String state = NM + "world/level/block/state/BlockState;", stack = NM + "world/item/ItemStack;", getter = NM + "world/level/BlockGetter;";
        ClassNode n = mixin("m/MapMixin", "net/minecraft/world/level/saveddata/maps/MapItemSavedData");
        handler(n, "load", "(" + tag + CI + ")V", "load(" + tag + ")V");
        MethodNode lock = handler(n, "lock", "(" + map + CI + ")V", "lockData");
        assertEquals(0, run(n).repair.dropped);
        assertEquals("lc$load(" + tag + ")V", selector(find(n, "load$mcc1201")));
        assertTrue(selector(lock).toString().startsWith("lc$lockData"), String.valueOf(selector(lock)));

        n = mixin("m/PacketMixin", "net/minecraft/world/level/saveddata/maps/MapItemSavedData");
        String args = stack + getter + player, packet = NM + "network/protocol/Packet;";
        handler(n, "hook", "(" + args + cir + ")V", "getUpdatePacket(" + args + ")" + packet);
        assertEquals(0, run(n).repair.dropped);
        assertEquals(1, calls(wrapper(n), "mapStack"));

        n = mixin("m/ChunkMixin", "net/minecraft/world/level/chunk/storage/ChunkSerializer");
        String read = level + NM + "world/level/levelgen/structure/templatesystem/StructureTemplateManager;" + NM + "world/entity/ai/village/poi/PoiManager;"
                + NM + "world/level/ChunkPos;" + tag, event = "Lnet/neoforged/bus/api/Event;", proto = NM + "world/level/chunk/ProtoChunk;";
        MethodNode head = handler(n, "head", "(" + read + cir + ")V", "read(" + read + ")" + proto);
        head.access |= ACC_STATIC;
        MethodNode arg = handler(n, "arg", "(" + event + ")" + event, "read(" + read + ")" + proto);
        arg.access |= ACC_STATIC;
        arg.instructions.clear();
        arg.instructions.add(new VarInsnNode(ALOAD, 0));
        arg.instructions.add(new InsnNode(ARETURN));
        atCall(arg, "ModifyArg", "Lnet/neoforged/bus/api/IEventBus;post(" + event + ")Z");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
        String values = flat(arg.invisibleAnnotations.get(0));
        assertTrue(values.contains("RegionStorageInfo") && values.contains("post(" + event + ")" + event), values);

        n = mixin("m/TemplateMixin", "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate");
        String place = "placeInWorld(" + NM + "world/level/ServerLevelAccessor;" + pos + pos + NM
                + "world/level/levelgen/structure/templatesystem/StructurePlaceSettings;Ljava/util/Random;I)Z";
        MethodNode var = handler(n, "state", "(" + state + ")" + state, place);
        var.instructions.clear();
        var.instructions.add(new VarInsnNode(ALOAD, 1));
        var.instructions.add(new InsnNode(ARETURN));
        atCall(var, "ModifyVariable", NM + "world/level/levelgen/structure/templatesystem/StructureTemplate$StructureBlockInfo;nbt:" + tag);
        AnnotationNode mv = var.invisibleAnnotations.get(0);
        mv.values = new ArrayList<>(mv.values);
        mv.values.addAll(List.of("index", 21));
        assertEquals(0, run(n).repair.dropped);
        assertEquals(22, mv.values.get(mv.values.indexOf("index") + 1));

        // 1.18.2 had the state in slot 22 already; a handler that also takes the level gets it from the wrapper
        n = mixin("m/TemplateMixin", "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate");
        var = handler(n, "state", "(" + state + NM + "world/level/ServerLevelAccessor;)" + state, place);
        var.instructions.clear();
        var.instructions.add(new VarInsnNode(ALOAD, 1));
        var.instructions.add(new InsnNode(ARETURN));
        atCall(var, "ModifyVariable", NM + "world/level/levelgen/structure/templatesystem/StructureTemplate$StructureBlockInfo;nbt:" + tag);
        var.invisibleAnnotations.get(0).values = new ArrayList<>(var.invisibleAnnotations.get(0).values);
        var.invisibleAnnotations.get(0).values.addAll(List.of("index", 22));
        st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
        MethodNode wrapped = n.methods.stream().filter(m -> m.name.startsWith("state$")).findFirst().orElseThrow();
        assertTrue(wrapped.desc.startsWith("(" + state + NM + "world/level/ServerLevelAccessor;"), wrapped.desc);
        mv = wrapped.invisibleAnnotations.get(0);
        assertEquals(22, mv.values.get(mv.values.indexOf("index") + 1));
        assertTrue(flat(mv).contains("util/RandomSource;I)Z"), flat(mv));

        n = mixin("m/SaplingMixin", "net/minecraft/world/level/block/SaplingBlock");
        String grow = level + pos + state + NM + "util/RandomSource;"; // Random1182Pass ran before
        MethodNode sapling = handler(n, "grow", "(" + grow + CI + ")V", "advanceTree(" + grow + ")V");
        atCall(sapling, "Inject", NM + "world/level/block/grower/AbstractTreeGrower;growTree(" + level + NM + "world/level/chunk/ChunkGenerator;" + pos + state
                + "Ljava/util/Random;)Z");
        st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
    }

    /** 1.16's flag of a night to skip: a hook after its second write runs after 1.21.1 has counted the sleepers, and its shadow reads and writes the layer's. */
    @Test
    void aHookOfTheSleepFlagRunsAfterTheCount() {
        String level = "net/minecraft/server/level/ServerLevel";
        ClassNode n = mixin("m/SleepMixin", level);
        MethodNode h = handler(n, "flag", "(" + CI + ")V", "updateSleepingPlayerList()V");
        AnnotationNode at = (AnnotationNode) ((List<?>) h.invisibleAnnotations.get(0).values.get(h.invisibleAnnotations.get(0).values.indexOf("at") + 1)).get(0);
        at.values = new ArrayList<>(List.of("value", "FIELD", "target", "L" + level + ";allPlayersSleeping:Z", "ordinal", 1,
                "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
        assertEquals("INVOKE", at.values.get(at.values.indexOf("value") + 1));
        assertTrue(at.values.get(at.values.indexOf("target") + 1).toString().contains("SleepStatus;update("), at.values.toString());
        assertEquals("AFTER", ((String[]) at.values.get(at.values.indexOf("shift") + 1))[1]);
        assertTrue(!at.values.contains("ordinal"), at.values.toString());
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        assertEquals("allPlayersSleeping", t.calls.get(level + ".$get$allPlayersSleeping()Z").helperName());
        assertEquals("setAllPlayersSleeping", t.calls.get(level + ".$set$allPlayersSleeping(Z)V").helperName());
    }

    private static String flat(Object o) {
        if (o instanceof AnnotationNode a) return flat(a.values);
        if (o instanceof List<?> l) return l.stream().map(x -> flat(x)).toList().toString();
        return String.valueOf(o);
    }

    /** A map's hook after the read of its stack's tag (framed frames' markers). */
    @Test
    void aHookAtTheMapStacksTagStays() {
        String stack = NM + "world/item/ItemStack;", player = NM + "world/entity/player/Player;";
        ClassNode n = mixin("m/MapMixin", "net/minecraft/world/level/saveddata/maps/MapItemSavedData");
        MethodNode h = handler(n, "hook", "(" + player + stack + CI + ")V", "tickCarriedBy(" + player + stack + ")V");
        AnnotationNode at = (AnnotationNode) ((List<?>) h.invisibleAnnotations.get(0).values.get(3)).get(0);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", stack + "getTag()" + NM + "nbt/CompoundTag;"));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
        assertTrue(String.valueOf(at.values).contains("getOrDefault("), String.valueOf(at.values));
    }

    /** The two glints 1.21.1 no longer has are no loss; another hook of the same method is. */
    @Test
    void theGoneGlintsAreCovered() {
        String type = NM + "client/renderer/RenderType;", buffers = NM + "client/renderer/MultiBufferSource;";
        for (String glint : List.of("armorGlint", "somethingElse")) {
            ClassNode n = mixin("m/GlintMixin", "net/minecraft/client/renderer/entity/ItemRenderer");
            MethodNode h = handler(n, "hook", "()" + type, "getArmorFoilBuffer(" + buffers + type + "ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;");
            h.access |= ACC_STATIC;
            h.instructions.clear();
            h.instructions.add(new InsnNode(ACONST_NULL));
            h.instructions.add(new InsnNode(ARETURN));
            atCall(h, "Redirect", type + glint + "()" + type);
            Mixin1201.Stats st = run(n);
            assertEquals(glint.equals("armorGlint") ? 1 : 0, st.repair.covered, st.repair.notes.toString());
        }
    }

    /** 1.16.5's record music and the jigsaw placer's shuffled pieces. */
    @Test
    void aRecordHookAndAShuffledPoolRedirectStay() {
        ClassNode n = mixin("m/RecordMixin", "net/minecraft/client/renderer/LevelRenderer");
        String args = "(" + NM + "sounds/SoundEvent;" + NM + "core/BlockPos;";
        MethodNode h = handler(n, "hook", args + "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecordItem;" + CI + ")V",
                "playRecord" + args + NM + "world/item/RecordItem;)V");
        assertEquals(0, run(n).repair.dropped);
        assertTrue(selector(h).startsWith("playStreamingMusic"), selector(h));

        String pool = NM + "world/level/levelgen/structure/pools/StructureTemplatePool;";
        n = mixin("m/JigsawMixin", "net/minecraft/world/level/levelgen/structure/pools/JigsawPlacement$Placer");
        h = handler(n, "hook", "(" + pool + "Ljava/util/Random;)Ljava/util/List;", "tryPlacingChildren(" + NM
                + "world/level/levelgen/structure/PoolElementStructurePiece;Lorg/apache/commons/lang3/mutable/MutableObject;IIZ)V");
        h.instructions.clear();
        h.instructions.add(new InsnNode(ACONST_NULL));
        h.instructions.add(new InsnNode(ARETURN));
        atCall(h, "Redirect", pool + "getShuffledTemplates(Ljava/util/Random;)Ljava/util/List;");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
    }

    /** A check of every element of a pool (1.16.5, 1.17.1: a building that may stand once in a village) redirects the placer's second {@code Iterator.next()}. */
    @Test
    void aRedirectOfAJavaCallFollowsARowThatKeepsTheOrder() {
        String placer = "net/minecraft/world/level/levelgen/structure/pools/JigsawPlacement$Placer", next = "Ljava/util/Iterator;next()Ljava/lang/Object;";
        String old = "tryPlacingChildren(" + NM + "world/level/levelgen/structure/PoolElementStructurePiece;Lorg/apache/commons/lang3/mutable/MutableObject;IIZ";
        for (String end : new String[] {")V", NM + "world/level/LevelHeightAccessor;)V"}) {
            ClassNode n = mixin("m/OnceMixin", placer);
            MethodNode h = redirectOf(n, "(Ljava/util/Iterator;)Ljava/lang/Object;", old + end, next);
            Mixin1201.Stats st = run(n);
            assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
            String now = String.valueOf(h.invisibleAnnotations.getFirst().values.get(1));
            assertTrue(now.endsWith("structure/templatesystem/LiquidSettings;)V]"), now);
            assertEquals("(Ljava/util/Iterator;)Ljava/lang/Object;", h.desc);
        }
        // the row names Iterator only: the order of other Java calls is not known
        ClassNode n = mixin("m/OtherMixin", placer);
        redirectOf(n, "(Ljava/util/List;)Ljava/util/Iterator;", old + ")V", "Ljava/util/List;iterator()Ljava/util/Iterator;");
        assertEquals(1, run(n).repair.dropped);
    }

    private static MethodNode redirectOf(ClassNode n, String desc, String target, String call) {
        MethodNode h = handler(n, "hook", desc, target);
        h.instructions.clear();
        h.instructions.add(new InsnNode(ACONST_NULL));
        h.instructions.add(new InsnNode(ARETURN));
        atCall(h, "Redirect", call);
        return h;
    }

    /** Forge's render stage hook: 1.20.1 handed on the pose stack, 1.21.1 the view matrix it held. */
    @Test
    void hooksOfTheRenderStageFollowItsNewArguments() {
        String hooks = "net/neoforged/neoforge/client/ClientHooks", stage = "Lnet/neoforged/neoforge/client/event/RenderLevelStageEvent$Stage;";
        String type = "Lnet/minecraft/client/renderer/RenderType;", renderer = "Lnet/minecraft/client/renderer/LevelRenderer;";
        String rest = "ILnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;";
        for (String[] f : new String[][] {{type, M4}, {stage, POSE + M4}}) {
            String old = "(" + f[0] + renderer + POSE + M4 + rest, now = "(" + f[0] + renderer + f[1] + M4 + rest;
            ClassNode n = mixin("mod/mixin/StageMixin", hooks);
            MethodNode m = handler(n, "stage", old + CI + ")V", "dispatchRenderStage" + old + ")V");
            m.access |= ACC_STATIC;
            m.instructions.clear();
            m.instructions.add(new InsnNode(RETURN));
            Mixin1201.Stats st = run(n);
            assertEquals(List.of(), st.dropped);
            MethodNode placed = n.methods.stream().filter(x -> x.desc.equals(now + CI + ")V")).findFirst().orElseThrow();
            assertEquals(1, calls(placed, "viewPose"), "the mod's handler still gets a pose stack");
        }
    }

    @Test
    void aPointAfterTheOldTerrainLayerCallFollowsToTheSectionLayer() {
        String renderer = "net/minecraft/client/renderer/LevelRenderer", type = "Lnet/minecraft/client/renderer/RenderType;";
        ClassNode n = mixin("mod/LinesMixin", renderer);
        MethodNode hook = handler(n, "lines", "(" + CI + ")V", "renderLevel");
        AnnotationNode inject = hook.invisibleAnnotations.getFirst();
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + renderer + ";renderChunkLayer(" + type + POSE + "DDD)V", "ordinal", 2));
        inject.values.set(inject.values.indexOf("at") + 1, new ArrayList<Object>(List.of(at)));
        run(n);
        assertEquals("L" + renderer + ";renderSectionLayer(" + type + "DDD" + M4 + M4 + ")V", at.values.get(3));
    }
}
