package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Hooks of 1.18.2 to 1.20.1 mods whose method or call 1.21.1 gave another shape, each run through the whole proof against the 1.21.1 member index. */
class MovedHooks1182Test implements Opcodes {
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String GRAPHICS = "Lnet/minecraft/client/gui/GuiGraphics;";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String SCREEN = "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";

    private static ClassNode mixin(String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/HookMixin";
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    /** A handler that reads all its arguments, so none can be cut. */
    private static MethodNode handler(ClassNode n, String desc, String injector, String selector, AnnotationNode at, Object... extra) {
        MethodNode m = new MethodNode(ACC_PRIVATE, "hook", desc, null, null);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            m.instructions.add(new InsnNode(t.getSize() == 2 ? POP2 : POP));
            slot += t.getSize();
        }
        Type ret = Type.getReturnType(desc);
        if (ret.getSort() != Type.VOID) m.instructions.add(new VarInsnNode(ret.getOpcode(ILOAD), 1));
        m.instructions.add(new InsnNode(ret.getOpcode(IRETURN)));
        m.maxLocals = slot;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(injector);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector)), "at", injector.equals(INJECT) ? new ArrayList<Object>(List.of(at)) : at));
        a.values.addAll(List.of(extra));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    private static AnnotationNode at(String value, String target) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", value));
        if (target != null) at.values.addAll(List.of("target", target));
        return at;
    }

    /** Runs the proof; nothing may be dropped. The method that carries the injector afterwards. */
    private static MethodNode moved(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        assertEquals(List.of(), List.copyOf(st.dropped));
        for (MethodNode m : n.methods) if (injector(m) != null) return m;
        throw new AssertionError("no injector left: " + st.repair.notes);
    }

    private static AnnotationNode injector(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.contains("/injection/") || a.desc.contains("/injector/")) return a;
        }
        return null;
    }

    private static Object value(AnnotationNode a, String key) {
        int i = a.values.indexOf(key);
        return i < 0 ? null : a.values.get(i + 1);
    }

    private static String selector(MethodNode m) {
        return String.valueOf(((List<?>) value(injector(m), "method")).get(0));
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi) out.add(mi.name);
        return out;
    }

    @Test
    void theHotbarSlotHookGetsThePartialTickOfBothOldShapes() {
        String tail = "Lnet/minecraft/world/entity/player/Player;" + STACK + "I";
        for (String[] c : new String[][] {{""}, {GRAPHICS}}) {
            ClassNode n = mixin("net/minecraft/client/gui/Gui");
            handler(n, "(" + c[0] + "IIF" + tail + CI + ")V", INJECT, "renderSlot(" + c[0] + "IIF" + tail + ")V", at("HEAD", null));
            MethodNode w = moved(n);
            assertEquals("renderSlot(" + GRAPHICS + "IILnet/minecraft/client/DeltaTracker;" + tail + ")V", selector(w));
            assertEquals(List.of("partialTick", "hook"), calls(w));
        }
    }

    @Test
    void theLootModifierHookOfAPlainListFollows() {
        String id = "Lnet/minecraft/resources/ResourceLocation;", ctx = "Lnet/minecraft/world/level/storage/loot/LootContext;";
        ClassNode n = mixin("net/neoforged/neoforge/common/CommonHooks");
        MethodNode h = handler(n, "(" + id + "Ljava/util/List;" + ctx + CIR + ")V", INJECT, "modifyLoot(" + id + "Ljava/util/List;" + ctx + ")Ljava/util/List;", at("RETURN", null));
        h.access |= ACC_STATIC;
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        MethodNode w = moved(n);
        String list = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;";
        assertEquals("modifyLoot(" + id + list + ctx + ")" + list, selector(w));
        assertTrue((w.access & ACC_STATIC) != 0);
    }

    @Test
    void aVariableIndexAtTheHeadNamesAParameter() {
        // the alpha of a model part's and a cube's draw, variable 8 of the old methods: a channel of the packed colour now
        String vc = "Lcom/mojang/blaze3d/vertex/VertexConsumer;";
        for (String[] c : new String[][] {{"net/minecraft/client/model/geom/ModelPart", "render", POSE},
                {"net/minecraft/client/model/geom/ModelPart$Cube", "compile", "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;"}}) {
            ClassNode n = mixin(c[0]);
            handler(n, "(F)F", MODIFY_VARIABLE, c[1] + "(" + c[2] + vc + "IIFFFF)V", at("HEAD", null), "index", 8);
            MethodNode w = moved(n);
            assertEquals("(I)I", w.desc);
            assertEquals(c[1] + "(" + c[2] + vc + "III)V", selector(w));
            assertEquals(List.of("colorAlpha", "hook", "withAlpha"), calls(w));
            assertEquals(2, value(injector(w), "ordinal"), "the third int is the colour");
        }
    }

    @Test
    void aVariableIndexOfAKeptParameterFollowsIt() {
        // renderClouds(PoseStack, Matrix4f, float, double x3) gained a matrix before the float: the first double is variable 4, now 5
        ClassNode n = mixin("net/minecraft/client/renderer/LevelRenderer");
        MethodNode h = handler(n, "(D)D", MODIFY_VARIABLE, "renderClouds(" + POSE + "Lorg/joml/Matrix4f;FDDD)V", at("HEAD", null), "index", 4);
        assertEquals(h, moved(n));
        assertEquals("renderClouds(" + POSE + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V", selector(h));
        assertEquals(5, value(injector(h), "index"));
    }

    @Test
    void theContainerScreensOwnTooltipCallIsTheGraphicsObjects() {
        String old = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderTooltip(" + POSE + STACK + "II)V";
        ClassNode n = mixin(SCREEN);
        handler(n, "(L" + SCREEN + ";" + POSE + STACK + "II)V", "Lorg/spongepowered/asm/mixin/injection/Redirect;", "renderTooltip(" + POSE + "II)V", at("INVOKE", old));
        MethodNode w = moved(n);
        assertEquals("renderTooltip(" + GRAPHICS + "II)V", selector(w));
        String args = "Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;" + STACK + "II";
        assertEquals("(" + GRAPHICS + args + ")V", w.desc);
        assertEquals(GRAPHICS + "renderTooltip(" + args + ")V", value((AnnotationNode) value(injector(w), "at"), "target"));
        boolean self = false;
        for (AbstractInsnNode i : w.instructions) self |= i instanceof TypeInsnNode t && t.desc.equals(SCREEN) && i.getPrevious() instanceof VarInsnNode v && v.var == 0;
        assertTrue(self, "the handler gets the screen it is mixed into");
        assertEquals(List.of("poseOf", "hook"), calls(w));
    }

    @Test
    void theInputTickKeepsTheSneakingSpeed() {
        String input = "Lnet/minecraft/client/player/Input;";
        ClassNode n = mixin("net/minecraft/client/player/LocalPlayer");
        handler(n, "(" + input + "Z" + OPERATION + ")V", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", "aiStep()V", at("INVOKE", input + "tick(Z)V"));
        MethodNode w = moved(n);
        assertEquals("(" + input + "ZF" + OPERATION + ")V", w.desc);
        assertEquals(List.of("inputTick", "hook"), calls(w));
    }

    @Test
    void aStructureStartsFeatureShadowReadsTheStructure() {
        String start = "net/minecraft/world/level/levelgen/structure/StructureStart";
        String feature = "Lorg/kylebeep/legacyconnector/v1_18_2/world/structure/ConfiguredStructureFeature1182;";
        ClassNode n = mixin(start);
        FieldNode f = new FieldNode(ACC_PRIVATE, "feature", feature, null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode h = handler(n, "(" + CI + ")V", INJECT, "placeInChunk", at("HEAD", null));
        h.instructions.insert(new InsnNode(POP));
        h.instructions.insert(new FieldInsnNode(GETFIELD, n.name, "feature", feature));
        h.instructions.insert(new VarInsnNode(ALOAD, 0));
        List<String> notes = new ArrayList<>();
        Mixin1201.removeUnusedMissingShadows(n, List.of(start), new Mc1201Hierarchy(), notes, Mc1201Tables.forSource("1.18.2"));
        assertTrue(n.fields.isEmpty() && n.methods.contains(h), String.valueOf(notes));
        assertNotNull(injector(h));
        assertEquals(List.of("getFeature"), calls(h));
    }

    private static final String BAKERY = "net/minecraft/client/resources/model/ModelBakery", MODELS = "Lnet/minecraft/client/resources/model/";

    /** A hook in uploadTextures ran right before the top-level models were baked: bakeModels, at the same read of them. */
    @Test
    void theHookBeforeTheModelsAreBakedFollows() {
        ClassNode n = mixin(BAKERY);
        handler(n, "(Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/util/profiling/ProfilerFiller;" + CIR + ")V", INJECT, "uploadTextures",
                at("FIELD", "L" + BAKERY + ";topLevelModels:Ljava/util/Map;"));
        MethodNode m = moved(n);
        assertEquals("(" + MODELS + "ModelBakery$TextureGetter;" + CI + ")V", m.desc);
        assertTrue(String.valueOf(value(injector(m), "method")).contains("bakeModels"));
    }

    /** cacheAndQueueDependencies took each state's and item's model: registerModel, with the location as the old class. */
    @Test
    void theHookOfEachTopLevelModelFollows() {
        ClassNode n = mixin(BAKERY);
        handler(n, "(Lnet/minecraft/resources/ResourceLocation;" + MODELS + "UnbakedModel;" + CI + ")V", INJECT, "cacheAndQueueDependencies", at("HEAD", null));
        MethodNode m = moved(n);
        assertEquals("(" + MODELS + "ModelResourceLocation;" + MODELS + "UnbakedModel;" + CI + ")V", m.desc);
        assertTrue(String.valueOf(value(injector(m), "method")).contains("registerModel"));
    }

    /** A hook that opens the world itself, without the experimental-settings question: its shadow of doLoadLevel goes to the layer's own opening. */
    @Test
    void openingAWorldWithoutTheQuestionFollows() {
        String flows = "net/minecraft/client/gui/screens/worldselection/WorldOpenFlows", screen = "Lnet/minecraft/client/gui/screens/Screen;", old = "(" + screen + "Ljava/lang/String;ZZ)V";
        ClassNode n = mixin(flows);
        n.access |= ACC_ABSTRACT;
        MethodNode shadow = new MethodNode(ACC_PROTECTED | ACC_ABSTRACT, "doLoadLevel", old, null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(shadow);
        MethodNode h = handler(n, "(" + screen + "Ljava/lang/String;" + CI + ")V", INJECT, "loadLevel", at("HEAD", null));
        org.objectweb.asm.tree.InsnList call = new org.objectweb.asm.tree.InsnList();
        call.add(new VarInsnNode(ALOAD, 0));
        call.add(new VarInsnNode(ALOAD, 1));
        call.add(new VarInsnNode(ALOAD, 2));
        call.add(new InsnNode(ICONST_0));
        call.add(new InsnNode(ICONST_0));
        call.add(new MethodInsnNode(INVOKEVIRTUAL, n.name, "doLoadLevel", old, false));
        h.instructions.insert(call);
        h.maxStack = 5;
        MethodNode m = moved(n);
        assertEquals("(Ljava/lang/String;Ljava/lang/Runnable;" + CI + ")V", m.desc);
        assertTrue(String.valueOf(value(injector(m), "method")).contains("openWorld"));
        List<String> calls = new ArrayList<>();
        for (MethodNode x : n.methods) for (AbstractInsnNode in : x.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.owner.substring(mi.owner.lastIndexOf('/') + 1) + "." + mi.name);
        assertTrue(calls.contains("ConnectionCompat.doLoadLevel"), calls.toString());
        assertTrue(!calls.contains("HookMixin.doLoadLevel"), calls.toString());
    }

    private static final String WORLD = "Lnet/minecraft/world/", LEVEL = WORLD + "level/Level;";

    /** Puts {@code @Local} (argsOnly or not) on parameters from {@code first} on. */
    @SuppressWarnings("unchecked")
    private static void locals(MethodNode m, int first, Object[]... values) {
        m.invisibleParameterAnnotations = (List<AnnotationNode>[]) new List<?>[Type.getArgumentTypes(m.desc).length];
        for (int i = 0; i < values.length; i++) {
            AnnotationNode a = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;");
            if (values[i].length > 0) a.values = new ArrayList<>(List.of(values[i]));
            m.invisibleParameterAnnotations[first + i] = new ArrayList<>(List.of(a));
        }
    }

    @Test
    void theEffectsOfFoodHookGetsTheEatenStack() {
        ClassNode n = mixin("net/minecraft/world/entity/LivingEntity");
        handler(n, "(" + STACK + LEVEL + WORLD + "entity/LivingEntity;" + CI + ")V", INJECT, "addEatEffect", at("HEAD", null));
        MethodNode m = moved(n);
        assertEquals("(" + WORLD + "food/FoodProperties;" + CI + ")V", m.desc);
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("eatenStack", "levelOf", "living", "hook"), calls);
    }

    @Test
    void theHookOfTheFirstModelFollowsWithItsLocation() {
        String location = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyModelResourceLocation;";
        ClassNode n = mixin("net/minecraft/client/resources/model/ModelBakery");
        handler(n, "(" + location + CI + ")V", INJECT, "loadTopLevel", at("HEAD", null));
        MethodNode m = moved(n);
        assertEquals("(Lnet/minecraft/client/resources/model/ModelResourceLocation;Lnet/minecraft/client/resources/model/UnbakedModel;" + CI + ")V", m.desc);
        assertTrue(String.valueOf(value(injector(m), "method")).contains("registerModel"));
    }

    @Test
    void aPointAtAMobsExplosionFollowsTheKindOfExplosion() {
        ClassNode n = mixin("net/minecraft/world/entity/projectile/LargeFireball");
        handler(n, "(" + WORLD + "phys/HitResult;" + CI + ")V", INJECT, "onHit", at("INVOKE",
                LEVEL + "explode(" + WORLD + "entity/Entity;DDDFZ" + WORLD + "level/Explosion$BlockInteraction;)" + WORLD + "level/Explosion;"));
        assertTrue(String.valueOf(((AnnotationNode) ((List<?>) value(injector(moved(n)), "at")).get(0)).values).contains("Level$ExplosionInteraction;"));
    }

    @Test
    void theWrapperOfTheChatsDrawingFollows() {
        String chat = "net/minecraft/client/gui/components/ChatComponent";
        ClassNode n = mixin(chat);
        AnnotationNode a = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("render"))));
        MethodNode h = handler(n, "(" + GRAPHICS + "III" + OPERATION + ")V", INJECT, "render", at("HEAD", null));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        assertEquals("(" + GRAPHICS + "IIIZ" + OPERATION + ")V", moved(n).desc);
    }

    /** The same method of 1.19.2 (pose stack, tick) still finds its own way beside 1.20.1's row. */
    @Test
    void theChatsDrawingOf1192StillFollows() {
        ClassNode n = mixin("net/minecraft/client/gui/components/ChatComponent");
        handler(n, "(Lcom/mojang/blaze3d/vertex/PoseStack;I" + CI + ")V", INJECT, "render", at("HEAD", null));
        assertEquals("(" + GRAPHICS + "IIIZ" + CI + ")V", moved(n).desc);
    }

    /** 1.19.2's hook of a player's texture loading (Capes) runs at 1.21.1's one skin getter, with the flag that lets it act once. */
    @Test
    void theHookOfAPlayersTexturesRunsAtTheSkinGetter() {
        ClassNode n = mixin("net/minecraft/client/multiplayer/PlayerInfo");
        FieldNode f = new FieldNode(ACC_PRIVATE, "pendingTextures", "Z", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode h = handler(n, "(" + CI + ")V", INJECT, "registerTextures", at("HEAD", null));
        h.instructions.insert(new InsnNode(POP));
        h.instructions.insert(new FieldInsnNode(GETFIELD, n.name, "pendingTextures", "Z"));
        h.instructions.insert(new VarInsnNode(ALOAD, 0));
        MethodNode w = moved(n);
        assertEquals("(" + CIR + ")V", w.desc);
        assertTrue(selector(w).startsWith("getSkin"), selector(w));
        assertTrue(calls(w).contains("defaultSkin"), calls(w).toString());
        assertTrue(n.methods.stream().anyMatch(m -> calls(m).contains("pendingTextures")), "the flag is read through the helper");
        assertTrue(n.fields.isEmpty(), "the shadow is gone");
    }

    private static final String SOURCES = "[Lorg/kylebeep/legacyconnector/v1_19_2/migrate/RepositorySource1192;";
    private static final String MODERN_SOURCES = "[Lnet/minecraft/server/packs/repository/RepositorySource;";

    private static ClassNode packSources(String target, String selector, String first) {
        ClassNode n = mixin(target);
        MethodNode m = handler(n, "(" + SOURCES + ")" + SOURCES, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", selector,
                at("INVOKE", "Lnet/minecraft/server/packs/repository/PackRepository;<init>(" + first + SOURCES + ")V"), "index", 1);
        m.access |= ACC_STATIC;
        for (AbstractInsnNode i : m.instructions) if (i instanceof VarInsnNode v) v.var = 0;
        return n;
    }

    /** 1.19.2 mods add global packs to the arguments of new PackRepository(type, sources...); 1.21.1's constructor takes the sources alone. */
    @Test
    void addedPackSourcesReachTheConstructorsNewShape() {
        for (String[] c : new String[][] {
                {"net/minecraft/client/gui/screens/worldselection/CreateWorldScreen", "openFresh", "Lnet/minecraft/server/packs/PackType;"},
                {"net/minecraft/client/Minecraft", "<init>", "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/PackConstructor1192;"}}) {
            ClassNode n = packSources(c[0], c[1], c[2]);
            MethodNode w = moved(n);
            assertEquals("(" + MODERN_SOURCES + ")" + MODERN_SOURCES, w.desc);
            assertEquals(0, value(injector(w), "index"));
            assertEquals("Lnet/minecraft/server/packs/repository/PackRepository;<init>(" + MODERN_SOURCES + ")V", value((AnnotationNode) value(injector(w), "at"), "target"));
            assertEquals(List.of("legacySources", "hook", "modernSources"), calls(w));
        }
    }

    /** The repositories of worlds are made by ServerPacksSource now; only the hooks at that call go there. */
    @Test
    void addedPackSourcesOfWorldsFollowToServerPacksSource() {
        for (String[] c : new String[][] {{"net/minecraft/server/Main", "main"},
                {"net/minecraft/client/gui/screens/worldselection/WorldOpenFlows", "createPackRepository"}}) {
            ClassNode n = packSources(c[0], c[1], "Lnet/minecraft/server/packs/PackType;");
            MethodNode w = moved(n);
            assertEquals(List.of("net/minecraft/server/packs/repository/ServerPacksSource"), Mixin1201.targetsOf(n));
            assertTrue(selector(w).startsWith("createPackRepository(Ljava/nio/file/Path;"), selector(w));
            assertEquals(List.of("legacySources", "hook", "modernSources"), calls(w));
        }
        ClassNode other = mixin("net/minecraft/server/Main");
        MethodNode m = handler(other, "([Ljava/lang/String;" + CI + ")V", INJECT, "main", at("HEAD", null));
        m.access |= ACC_STATIC;
        moved(other);
        assertEquals(List.of("net/minecraft/server/Main"), Mixin1201.targetsOf(other));
    }

    /** A loading screen mod's questions whether vanilla may draw its background, logo and the screen behind (Drippy, 1.18.2 and 1.19.2). */
    @Test
    void theLoadingOverlaysDrawingCallsAskTheirOldHooks() {
        String overlay = "net/minecraft/client/gui/screens/LoadingOverlay", self = "L" + overlay + ";", screen = "Lnet/minecraft/client/gui/screens/Screen;";
        String condition = "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;";
        String render = "render(" + POSE + "IIF)V";
        for (String[] c : new String[][] {
                {"fill(" + POSE + "IIIII)V", "(" + POSE + "IIIII)Z", GRAPHICS + "fill(Lnet/minecraft/client/renderer/RenderType;IIIII)V"},
                {"blit(" + POSE + "IIIIFFIIII)V", "(" + POSE + "IIIIFFIIII)Z", GRAPHICS + "blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"}}) {
            ClassNode n = mixin(overlay);
            returnsTrue(handler(n, c[1], condition, render, at("INVOKE", self + c[0])));
            MethodNode w = moved(n);
            assertEquals(c[2], value((AnnotationNode) value(injector(w), "at"), "target"));
            assertEquals(List.of("pose", "hook"), calls(w));
        }
        ClassNode n = mixin(overlay);
        returnsTrue(handler(n, "(" + screen + POSE + "IIF)Z", condition, render, at("INVOKE", screen + render)));
        assertEquals(screen + "render(" + GRAPHICS + "IIF)V", value((AnnotationNode) value(injector(moved(n)), "at"), "target"));
        n = mixin(overlay);
        handler(n, "(" + screen + POSE + "IIF" + OPERATION + ")V", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", render,
                at("INVOKE", screen + render));
        assertTrue(calls(moved(n)).contains("renderScreen"));
    }

    /** A wood mod's sign texture in the 1.19.2 sign editor (DoAPI's Terraform signs) is asked for where 1.21.1 takes it. */
    @Test
    void theSignEditorsTextureHookFollowsItsCall() {
        String material = "Lnet/minecraft/client/resources/model/Material;";
        ClassNode n = mixin("net/minecraft/client/gui/screens/inventory/SignEditScreen");
        handler(n, "(" + material + ")" + material, MODIFY_VARIABLE, "render", at("INVOKE_ASSIGN",
                "Lnet/minecraft/client/renderer/Sheets;getSignMaterial(Lnet/minecraft/world/level/block/state/properties/WoodType;)" + material));
        assertTrue(selector(moved(n)).startsWith("renderSignBackground"), selector(moved(n)));
        assertEquals(List.of("net/minecraft/client/gui/screens/inventory/SignEditScreen"), Mixin1201.targetsOf(n));
    }

    /** A script mod's loot modifier event, posted where 1.18.2 went through the listed modifiers (LootJS); other hooks of apply stay (its 1.19.2 one). */
    @Test
    void theHookAtTheListedLootModifiersFollowsItsCall() {
        String manager = "net/neoforged/neoforge/common/loot/LootModifierManager";
        ClassNode n = mixin(manager);
        handler(n, "(Ljava/util/ArrayList;Ljava/util/function/Consumer;)V", "Lorg/spongepowered/asm/mixin/injection/Redirect;", "apply",
                at("INVOKE", "Ljava/util/ArrayList;forEach(Ljava/util/function/Consumer;)V"), "remap", false);
        assertTrue(selector(moved(n)).startsWith("lc$locations"), selector(moved(n)));
        assertEquals(List.of(manager), Mixin1201.targetsOf(n));

        ClassNode later = mixin(manager);
        handler(later, "(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;" + CI + ")V", INJECT,
                "apply", at("RETURN", null));
        assertTrue(selector(moved(later)).startsWith("apply"), selector(moved(later)));
    }

    /** Architectury's and Porting Lib's spawn hooks: at the call of the mob's own finalizeSpawn, capturing the mob. 1.21.1 dropped its tag. */
    @Test
    void aSpawnerHookAtTheMobsFinalizeSpawnFollowsTheNewSignature() {
        String cat = "net/minecraft/world/entity/animal/Cat", level = "Lnet/minecraft/server/level/ServerLevel;", pos = "Lnet/minecraft/core/BlockPos;";
        String args = "Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;"
                + "Lnet/minecraft/world/entity/SpawnGroupData;";
        ClassNode n = mixin("net/minecraft/world/entity/npc/CatSpawner");
        handler(n, "(" + pos + level + CIR + "L" + cat + ";)V", INJECT, "spawnCat",
                at("INVOKE", "L" + cat + ";finalizeSpawn(" + args + "Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/SpawnGroupData;"),
                "locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILHARD"});
        AnnotationNode a = injector(moved(n));
        assertEquals("L" + cat + ";finalizeSpawn(" + args + ")Lnet/minecraft/world/entity/SpawnGroupData;",
                value((AnnotationNode) ((List<?>) value(a, "at")).get(0), "target"));
        assertTrue(java.util.Arrays.asList((String[]) value(a, "locals")).contains("CAPTURE_FAILSOFT"), "a changed body only skips it");
    }

    /** Sprites a mod adds to an atlas while its names are collected (Watut's icons, 1.18.2 and 1.19.2). */
    @Test
    void theSpritesAddedWhileAnAtlasIsStitchedMoveToTheLayersMethod() {
        String atlas = "net/minecraft/client/renderer/texture/TextureAtlas", profiler = "Lnet/minecraft/util/profiling/ProfilerFiller;";
        String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/AtlasStitch1201";
        ClassNode n = mixin(atlas);
        MethodNode hook = handler(n, "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/stream/Stream;" + profiler
                + "ILorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;Ljava/util/Set;)V", INJECT, "prepareToStitch",
                at("INVOKE", profiler + "popPush(Ljava/lang/String;)V"));
        hook.instructions.insert(new InsnNode(POP));
        hook.instructions.insert(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, atlas));
        hook.instructions.insert(new VarInsnNode(ALOAD, 0));
        MethodNode m = moved(n);
        assertEquals(List.of(standIn), Mixin1201.targetsOf(n));
        assertEquals("prepareToStitch", selector(m));
        assertTrue(calls(m).contains("atlas"), "the atlas is the stand-in's");
    }

    /** Trinkets' Mending: a hook of the start that keeps the player, and one that puts its own entry where the orb's item was found. */
    @Test
    void theHooksThatOfferTheOrbAnotherItemFollow() {
        String orb = "net/minecraft/world/entity/ExperienceOrb", player = "Lnet/minecraft/world/entity/player/Player;";
        String entry = "Ljava/util/Map$Entry;", selector = "repairPlayerItems(" + player + "I)I";
        ClassNode n = mixin(orb);
        MethodNode head = handler(n, "(" + player + "I" + CIR + ")V", INJECT, selector, at("HEAD", null));
        MethodNode found = handler(n, "(" + entry + ")" + entry, MODIFY_VARIABLE, selector, at("INVOKE_ASSIGN",
                "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getRandomItemWith(Lnet/minecraft/world/item/enchantment/Enchantment;"
                + "Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)" + entry));
        found.name = "found";
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        assertEquals(2, n.methods.stream().filter(m -> injector(m) != null).count(), String.valueOf(st.repair.notes));
        assertTrue(n.methods.stream().anyMatch(m -> calls(m).contains("enchantedEntry") && calls(m).contains("enchantedItem")), String.valueOf(st.repair.notes));
    }

    /** Porting Lib's hook of the found entry's stack: 1.21.1 reads no entry there, so it stays out rather than reaching Mixin with no place. */
    @Test
    void aHookOfTheFoundEntryThatIsNotReadAnyMoreStaysOut() {
        String orb = "net/minecraft/world/entity/ExperienceOrb", player = "Lnet/minecraft/world/entity/player/Player;";
        ClassNode n = mixin(orb);
        handler(n, "(Ljava/lang/Object;)Ljava/lang/Object;", "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "repairPlayerItems(" + player + "I)I",
                at("INVOKE", "Ljava/util/Map$Entry;getValue()Ljava/lang/Object;"));
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertTrue(n.methods.stream().noneMatch(m -> injector(m) != null), String.valueOf(st.repair.notes));
    }

    /** Calls with the same meaning: ChunkMap's write answers a future now, a screen's labels are drawn on the graphics. */
    @Test
    void hooksBesideACallThatOnlyChangedItsTypesFollow() {
        String write = "(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)";
        ClassNode n = mixin("net/minecraft/server/level/ChunkMap");
        handler(n, "(Lnet/minecraft/world/level/chunk/ChunkAccess;" + CIR + ")V", INJECT, "save", at("INVOKE", "Lnet/minecraft/server/level/ChunkMap;write" + write + "V"));
        assertEquals("Lnet/minecraft/server/level/ChunkMap;write" + write + "Ljava/util/concurrent/CompletableFuture;",
                value((AnnotationNode) ((List<?>) value(injector(moved(n)), "at")).get(0), "target"));

        n = mixin(SCREEN);
        handler(n, "(" + GRAPHICS + "IIF" + CI + ")V", INJECT, "render", at("INVOKE", "L" + SCREEN + ";renderLabels(" + POSE + "II)V"));
        assertEquals("L" + SCREEN + ";renderLabels(" + GRAPHICS + "II)V", value((AnnotationNode) ((List<?>) value(injector(moved(n)), "at")).get(0), "target"));
        n = mixin(SCREEN);
        handler(n, "(" + GRAPHICS + "IIF" + CI + ")V", INJECT, "render", at("INVOKE", "L" + SCREEN + ";renderBg(" + POSE + "FII)V"));
        assertEquals("L" + SCREEN + ";renderBg(" + GRAPHICS + "FII)V", value((AnnotationNode) ((List<?>) value(injector(moved(n)), "at")).get(0), "target"));
    }

    /** Architectury's chunk-generation spawn check: NeoForge asks its own event method where the mob's rules were asked. */
    @Test
    void theChunkGenerationSpawnRedirectAnswersForTheRules() {
        String mob = "Lnet/minecraft/world/entity/Mob;", reason = "Lnet/minecraft/world/entity/MobSpawnType;";
        ClassNode n = mixin("net/minecraft/world/level/NaturalSpawner");
        MethodNode hook = handler(n, "(" + mob + "Lnet/minecraft/world/level/LevelAccessor;" + reason + ")Z", "Lorg/spongepowered/asm/mixin/injection/Redirect;",
                "spawnMobsForChunkGeneration", at("INVOKE", "Lnet/minecraft/world/entity/Mob;checkSpawnRules(Lnet/minecraft/world/level/LevelAccessor;" + reason + ")Z"));
        hook.access = ACC_PRIVATE | ACC_STATIC;
        MethodNode w = moved(n);
        assertTrue(calls(w).containsAll(List.of("hook", "chunkSpawnPosition")), String.valueOf(calls(w)));
        assertTrue(String.valueOf(value((AnnotationNode) value(injector(w), "at"), "target")).startsWith("Lnet/neoforged/neoforge/event/EventHooks;checkSpawnPosition("));
    }

    /** The same redirect as 1.18.2 and 1.16.5 write it, with the method named by its old descriptor. */
    @Test
    void theOlderChunkGenerationSelectorsFindTheMethod() {
        String mob = "Lnet/minecraft/world/entity/Mob;", reason = "Lnet/minecraft/world/entity/MobSpawnType;", level = "Lnet/minecraft/world/level/ServerLevelAccessor;";
        String biome = "Lnet/minecraft/world/level/biome/Biome;";
        for (String old : List.of("Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/ChunkPos;", biome + "II")) {
            ClassNode n = mixin("net/minecraft/world/level/NaturalSpawner");
            MethodNode hook = handler(n, "(" + mob + "Lnet/minecraft/world/level/LevelAccessor;" + reason + ")Z", "Lorg/spongepowered/asm/mixin/injection/Redirect;",
                    "spawnMobsForChunkGeneration(" + level + old + "Ljava/util/Random;)V",
                    at("INVOKE", mob.substring(0, mob.length() - 1) + ";checkSpawnRules(Lnet/minecraft/world/level/LevelAccessor;" + reason + ")Z"));
            hook.access = ACC_PRIVATE | ACC_STATIC;
            MethodNode w = moved(n);
            assertTrue(calls(w).containsAll(List.of("hook", "chunkSpawnPosition")), String.valueOf(calls(w)));
            assertEquals("spawnMobsForChunkGeneration(" + level + "Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/util/RandomSource;)V", selector(w));
        }
    }

    /** Porting Lib's and KubeJS' hook of the old armour texture method, which the layer puts back. */
    @Test
    void aHookOfTheOldArmorLocationStays() {
        String rl = "Lnet/minecraft/resources/ResourceLocation;", args = "(Lnet/minecraft/world/item/ArmorItem;ZLjava/lang/String;";
        ClassNode n = mixin("net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer");
        handler(n, args + CIR + ")V", INJECT, "getArmorLocation" + args + ")" + rl, at("HEAD", null));
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals(1, n.methods.stream().filter(x -> injector(x) != null).count(), String.valueOf(st.repair.notes));
    }

    /** A Fabric refmap writes owner, name and descriptor; the mixin keeps a hook of the same class (Architectury's stitch events). */
    @Test
    void aSelectorWithItsOwnerMovesToo() {
        String atlas = "net/minecraft/client/renderer/texture/TextureAtlas", profiler = "Lnet/minecraft/util/profiling/ProfilerFiller;";
        String args = "Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/stream/Stream;" + profiler + "I";
        String preparations = "Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;";
        ClassNode n = mixin(atlas);
        MethodNode hook = handler(n, "(" + args + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;Ljava/util/Set;)V", INJECT,
                "L" + atlas + ";prepareToStitch(" + args + ")" + preparations, at("INVOKE", profiler + "popPush(Ljava/lang/String;)V"),
                "locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILHARD"});
        MethodNode stays = handler(n, "(" + preparations + CI + ")V", INJECT, "L" + atlas + ";reload(" + preparations + ")V", at("RETURN", null));
        stays.name = "afterUpload";
        Mixin1201.Stats st = new Mixin1201.Stats();
        ClassNode moved = Mixin1201.splitMoved(n, st);
        assertNotNull(moved, String.valueOf(st.repair.notes));
        assertTrue(moved.methods.stream().anyMatch(m -> m.name.equals(hook.name)), "the stitch hook is in the copy");
        assertEquals(List.of(atlas), Mixin1201.targetsOf(n));
    }

    /** 1.14.4's took the names as an Iterable: its hooks go to the layer's method of that shape. */
    @Test
    void theSpritesAddedInTheOldestShapeMoveToo() {
        String profiler = "Lnet/minecraft/util/profiling/ProfilerFiller;";
        ClassNode n = mixin("net/minecraft/client/renderer/texture/TextureAtlas");
        handler(n, "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/Iterable;" + profiler
                + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;Ljava/util/Set;)V", INJECT, "prepareToStitch",
                at("INVOKE", profiler + "popPush(Ljava/lang/String;)V"));
        assertEquals("prepareToStitch1144(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/Iterable;" + profiler
                + ")Ljava/util/Set;", selector(moved(n)), "the layer's method answers the set, not the preparations of 1.14.4's");
    }

    /** Hooks without a pose stack: the clouds of 1.13.2 and 1.14.4, the crosshair up to 1.15.2. */
    @Test
    void hooksOfTheTimeWithoutPoseStacksFollow() {
        ClassNode n = mixin("net/minecraft/client/renderer/LevelRenderer");
        handler(n, "(FDDD" + CI + ")V", INJECT, "renderClouds(FDDD)V", at("HEAD", null));
        assertEquals("renderClouds(" + POSE + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V", selector(moved(n)));
        n = mixin("net/minecraft/client/gui/Gui");
        handler(n, "(" + CI + ")V", INJECT, "renderCrosshair()V", at("HEAD", null));
        assertEquals("renderCrosshair(" + GRAPHICS + "Lnet/minecraft/client/DeltaTracker;)V", selector(moved(n)));
    }

    /** A sky hook gets the camera's rotation in its stack, as 1.20.1's level renderer had it there. */
    @Test
    void aSkyHooksStackHoldsTheRotation() {
        ClassNode n = mixin("net/minecraft/client/renderer/LevelRenderer");
        handler(n, "(" + POSE + "Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;" + CI + ")V", INJECT,
                "renderSky(" + POSE + "Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V", at("HEAD", null));
        assertTrue(calls(moved(n)).contains("cameraPose"));
    }

    /** Dynamic Crosshair's wrapper of the crosshair's drawing, in its 1.20.1 and its 1.19.2 shape. */
    @Test
    void theCrosshairsDrawingIsWrappedInItsOldShapes() {
        String sheet = "Lnet/minecraft/resources/ResourceLocation;", gui = "Lnet/minecraft/client/gui/Gui;";
        for (String[] c : new String[][] {{GRAPHICS, sheet, GRAPHICS, "blit"}, {gui, POSE, POSE, "blitBound"}, {gui, "", "", "blitPlain"}}) {
            ClassNode n = mixin("net/minecraft/client/gui/Gui");
            handler(n, "(" + c[0] + c[1] + "IIIIII" + OPERATION + ")V", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
                    "renderCrosshair(" + c[2] + ")V", at("INVOKE", c[0] + "blit(" + c[1] + "IIIIII)V"));
            MethodNode w = moved(n);
            assertEquals(GRAPHICS + "blitSprite(" + sheet + "IIII)V", value((AnnotationNode) value(injector(w), "at"), "target"));
            assertTrue(calls(w).containsAll(List.of("u", "v", c[3], "hook")), calls(w).toString());
        }
    }

    /** Highlighter's mark on a hotbar item, after the item is drawn. */
    @Test
    void theHotbarItemsDrawingCallIsFound() {
        String living = "Lnet/minecraft/world/entity/LivingEntity;", tail = "Lnet/minecraft/world/entity/player/Player;" + STACK + "I";
        ClassNode n = mixin("net/minecraft/client/gui/Gui");
        MethodNode h = handler(n, "(IIF" + tail + CI + POSE + ")V", INJECT, "renderSlot(IIF" + tail + ")V", at("INVOKE",
                "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderAndDecorateItem(" + living + STACK + "III)V"),
                "locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILEXCEPTION"});
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(ALOAD, 5));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        MethodNode w = moved(n);
        AnnotationNode at = (AnnotationNode) ((List<?>) value(injector(w), "at")).get(0);
        assertEquals(GRAPHICS + "renderItem(" + living + STACK + "III)V", value(at, "target"));
        assertTrue(!w.desc.contains("PoseStack"), "the pose stack the old body held at that point is gone: " + w.desc);
    }

    /** The same in 1.16.5, whose slot and item calls had no seed. */
    @Test
    void theHotbarItemsDrawingCallOf1165IsFound() {
        String living = "Lnet/minecraft/world/entity/LivingEntity;", tail = "Lnet/minecraft/world/entity/player/Player;" + STACK;
        ClassNode n = mixin("net/minecraft/client/gui/Gui");
        handler(n, "(IIF" + tail + CI + ")V", INJECT, "renderSlot(IIF" + tail + ")V", at("INVOKE",
                "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderAndDecorateItem(" + living + STACK + "II)V"));
        MethodNode w = moved(n);
        assertEquals("renderSlot(" + GRAPHICS + "IILnet/minecraft/client/DeltaTracker;" + tail + "I)V", selector(w));
        AnnotationNode at = (AnnotationNode) ((List<?>) value(injector(w), "at")).get(0);
        assertEquals(GRAPHICS + "renderItem(" + living + STACK + "III)V", value(at, "target"));
    }

    /** 1.16.5's clouds had no projection matrix. */
    @Test
    void theCloudHookOf1165GetsTheCamerasRotation() {
        ClassNode n = mixin("net/minecraft/client/renderer/LevelRenderer");
        handler(n, "(" + POSE + "FDDD" + CI + ")V", INJECT, "renderClouds(" + POSE + "FDDD)V", at("HEAD", null));
        MethodNode w = moved(n);
        assertEquals("renderClouds(" + POSE + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V", selector(w));
        assertTrue(java.util.Arrays.stream(w.instructions.toArray()).anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode m && m.name.equals("cameraPose")), "the pose stack holds the rotation");
    }

    /** Polytone's colour of an experience orb. */
    @Test
    void theOrbsVertexHookGetsTheTwoMatrices() {
        String consumer = "Lcom/mojang/blaze3d/vertex/VertexConsumer;", tail = "FFIIIFFI";
        ClassNode n = mixin("net/minecraft/client/renderer/entity/ExperienceOrbRenderer");
        String old = "(" + consumer + "Lorg/joml/Matrix4f;Lorg/joml/Matrix3f;" + tail;
        MethodNode h = handler(n, old + CI + ")V", INJECT, "vertex" + old + ")V", at("HEAD", null));
        h.access |= ACC_STATIC;
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(ALOAD, 2));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new InsnNode(RETURN));
        MethodNode w = moved(n);
        assertEquals("vertex(" + consumer + "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;" + tail + ")V", selector(w));
        assertEquals(List.of("poseMatrix", "poseNormal", "hook"), calls(w));
    }

    private static String point(MethodNode m) {
        Object at = value(injector(m), "at");
        return String.valueOf(value((AnnotationNode) (at instanceof List<?> l ? l.get(0) : at), "target"));
    }

    /** Hooks at a call that 1.21.1 still declares, but makes from another method or not at all: they used to be kept as they were and found nothing. */
    @Test
    void hooksAtACallTheMethodNoLongerMakesFollow() {
        String hit = "(Lnet/minecraft/world/phys/HitResult;)";
        for (String c : List.of("AbstractArrow", "AbstractHurtingProjectile", "ThrowableProjectile")) {
            String owner = "net/minecraft/world/entity/projectile/" + c;
            ClassNode n = mixin(owner);
            handler(n, "(" + CI + ")V", INJECT, "tick()V", at("INVOKE", "L" + owner + ";onHit" + hit + "V"));
            assertEquals("L" + owner + ";hitTargetOrDeflectSelf" + hit + "Lnet/minecraft/world/entity/projectile/ProjectileDeflection;", point(moved(n)));
        }
        ClassNode orb = mixin("net/minecraft/world/entity/ExperienceOrb");
        handler(orb, "(" + CI + ")V", INJECT, "scanForEntities()V", at("INVOKE_ASSIGN",
                "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;"));
        assertTrue(point(moved(orb)).contains("XpOrbTargetingEvent;getFollowingPlayer()"));
        ClassNode boot = mixin("net/minecraft/server/Bootstrap");
        handler(boot, "(" + CI + ")V", INJECT, "bootStrap()V", at("INVOKE", "Lnet/minecraft/core/Registry;freezeBuiltins()V")).access |= ACC_STATIC;
        assertEquals("Lnet/minecraft/core/registries/BuiltInRegistries;bootStrap()V", point(moved(boot)));
    }

    /** Polytone's colours of the level's number and of the hovered slot. */
    @Test
    void drawingThatHasItsOwnMethodNowIsHookedThere() {
        ClassNode gui = mixin("net/minecraft/client/gui/Gui");
        handler(gui, "(I)I", "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "renderExperienceBar(" + GRAPHICS + "I)V",
                at("INVOKE", GRAPHICS + "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I"), "index", 4);
        MethodNode w = moved(gui);
        assertEquals("renderExperienceLevel(" + GRAPHICS + "Lnet/minecraft/client/DeltaTracker;)V", selector(w));
        String screen = "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";
        ClassNode slots = mixin(screen);
        handler(slots, "(" + GRAPHICS + "IIII)Z", "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "render(" + GRAPHICS + "IIF)V",
                at("INVOKE", "L" + screen + ";renderSlotHighlight(" + GRAPHICS + "IIII)V"));
        assertEquals("renderSlotHighlight(" + GRAPHICS + "Lnet/minecraft/world/inventory/Slot;IIF)V", selector(moved(slots)));
    }

    /** Quark's enchantment checks of the anvil and its filter of mended items. */
    @Test
    void enchantmentQuestionsAskedOfTheItemNowAreWrapped() {
        // annotations keep the old class name, the code has the layer's class for it by then
        String enchantment = "Lnet/minecraft/world/item/enchantment/Enchantment;", standIn = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;";
        ClassNode anvil = mixin("net/minecraft/world/inventory/AnvilMenu");
        handler(anvil, "(" + standIn + STACK + OPERATION + ")Z", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", "createResult()V",
                at("INVOKE", enchantment + "canEnchant(" + STACK + ")Z"));
        MethodNode w = moved(anvil);
        assertEquals(STACK + "supportsEnchantment(Lnet/minecraft/core/Holder;)Z", point(w));
        assertTrue(calls(w).containsAll(List.of("enchantmentOf", "canEnchant", "hook")), calls(w).toString());
        String filter = "Ljava/util/function/Predicate;";
        ClassNode orb = mixin("net/minecraft/world/entity/ExperienceOrb");
        handler(orb, "(" + filter + ")" + filter, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "repairPlayerItems", at("INVOKE",
                "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getRandomItemWith(" + enchantment + "Lnet/minecraft/world/entity/LivingEntity;" + filter
                        + ")Ljava/util/Map$Entry;"));
        String landed = point(moved(orb));
        assertTrue(landed.contains("getRandomItemWith(Lnet/minecraft/core/component/DataComponentType;"), landed);
    }

    /** Shoulder Surfing's redirect of the camera's step back, with setup's own arguments after the call's. */
    @Test
    void theCamerasMoveIsRedirectedWithDoubles() {
        String camera = "Lnet/minecraft/client/Camera;", setup = "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF";
        ClassNode n = mixin("net/minecraft/client/Camera");
        handler(n, "(" + camera + "DDD" + setup + ")V", "Lorg/spongepowered/asm/mixin/injection/Redirect;", "setup(" + setup + ")V",
                at("INVOKE", camera + "move(DDD)V"));
        MethodNode w = moved(n);
        assertEquals(camera + "move(FFF)V", point(w));
        assertEquals("(" + camera + "FFF" + setup + ")V", w.desc);
    }

    private static void returnsTrue(MethodNode m) {
        AbstractInsnNode load = m.instructions.getLast().getPrevious();
        m.instructions.set(load, new InsnNode(ICONST_1));
    }

    /** A cauldron's click hook reads the click through @Local parameters: 1.21.1's method has each of them once, and the held stack as a parameter. */
    @Test
    void aReturnValueHookWithLocalsKeepsThem() {
        String result = WORLD + "InteractionResult;", tail = WORLD + "level/block/state/BlockState;" + LEVEL + "Lnet/minecraft/core/BlockPos;" + WORLD + "entity/player/Player;" + WORLD + "InteractionHand;" + STACK;
        ClassNode n = mixin("net/minecraft/world/level/block/AbstractCauldronBlock");
        MethodNode h = handler(n, "(" + result + tail + ")" + result, "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;", "use", at("RETURN", null));
        h.visibleAnnotations.get(0).values.set(3, new ArrayList<Object>(List.of(at("RETURN", null))));
        Object[] argsOnly = {"argsOnly", true};
        locals(h, 1, argsOnly, argsOnly, argsOnly, argsOnly, argsOnly, new Object[0]);
        MethodNode m = moved(n);
        assertEquals("(" + WORLD + "ItemInteractionResult;" + tail + ")" + WORLD + "ItemInteractionResult;", m.desc);
        for (int p = 1; p <= 6; p++) assertEquals(1, m.invisibleParameterAnnotations[p].size(), "the wrapper has the @Local of parameter " + p);
        assertTrue(String.valueOf(value(injector(m), "method")).contains("useItemOn"));
    }

    @Test
    void theFillingOfABrewedBottleFollows() {
        String potion = WORLD + "item/alchemy/Potion;";
        ClassNode n = mixin("net/minecraft/world/item/alchemy/PotionBrewing");
        handler(n, "(" + STACK + potion + OPERATION + ")" + STACK, "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", "mix",
                at("INVOKE", "Lnet/minecraft/world/item/alchemy/PotionUtils;setPotion(" + STACK + potion + ")" + STACK));
        MethodNode m = moved(n);
        assertEquals("(" + WORLD + "item/Item;Lnet/minecraft/core/Holder;" + OPERATION + ")" + STACK, m.desc);
    }

    private static final String WRAP = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String LIVING = "Lnet/minecraft/world/entity/LivingEntity;";

    /** The layer's copy of an old method spells only a class with a stand-in otherwise: a handler with captured parameters goes to it as it is. */
    @Test
    void theItemsOfAnEntitysEnchantmentLevelAreHookedInTheLayersCopy() {
        String legacy = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;";
        ClassNode n = mixin("net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode h = handler(n, "(Ljava/util/Map;" + OPERATION + legacy + LIVING + ")Ljava/util/Collection;", WRAP,
                "getEnchantmentLevel(Lnet/minecraft/world/item/enchantment/Enchantment;" + LIVING + ")I", at("INVOKE", "Ljava/util/Map;values()Ljava/util/Collection;"));
        h.access |= ACC_STATIC;
        List<AnnotationNode> local = List.of(new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;"));
        h.invisibleParameterAnnotations = new List[] {null, null, local, local};
        MethodNode w = moved(n);
        assertEquals("hook", w.name);
        assertEquals("getEnchantmentLevel(" + legacy + LIVING + ")I", selector(w));
        assertEquals("Ljava/util/Map;values()Ljava/util/Collection;", value(where(w), "target"));
    }

    private static AnnotationNode where(MethodNode m) {
        Object at = value(injector(m), "at");
        return (AnnotationNode) (at instanceof List<?> l ? l.get(0) : at);
    }

    @Test
    void theArmourOfTheMagicAbsorptionIsAskedInTheLayersMethod() {
        ClassNode n = mixin("net/minecraft/world/entity/LivingEntity");
        handler(n, "(" + LIVING + OPERATION + ")Ljava/lang/Iterable;", WRAP, "getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F",
                at("INVOKE", LIVING + "getArmorSlots()Ljava/lang/Iterable;"));
        assertEquals("lc$legacyArmorSlots()Ljava/lang/Iterable;", selector(moved(n)));
    }

    /** A replaced generator gets the eight old arguments; a wrapper's operation passes 1.21's three on. */
    @Test
    void thePiecesOfAJigsawStructureKeepTheOldCall() {
        String placement = "Lnet/minecraft/world/level/levelgen/structure/pools/JigsawPlacement;";
        String args = "Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;Lnet/minecraft/core/Holder;Ljava/util/Optional;"
                + "ILnet/minecraft/core/BlockPos;ZLjava/util/Optional;I";
        String modern = "Lnet/minecraft/world/level/levelgen/structure/pools/alias/PoolAliasLookup;Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;"
                + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/LiquidSettings;";
        for (String injector : List.of(REDIRECT, WRAP)) {
            ClassNode n = mixin("net/minecraft/world/level/levelgen/structure/structures/JigsawStructure");
            handler(n, "(" + args + (injector.equals(WRAP) ? OPERATION : "") + ")Ljava/util/Optional;", injector,
                    "findGenerationPoint(Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;)Ljava/util/Optional;",
                    at("INVOKE", placement + "addPieces(" + args + ")Ljava/util/Optional;"));
            MethodNode w = moved(n);
            assertEquals(placement + "addPieces(" + args + modern + ")Ljava/util/Optional;", value(where(w), "target"));
            assertTrue(w.desc.startsWith("(" + args + modern), w.desc);
            assertEquals(injector.equals(WRAP) ? List.of("modern", "valueOf", "valueOf", "valueOf", "call", "addPieces", "hook") : List.of("modern", "addPieces", "hook"), calls(w),
                    "a structure with aliases, padding or liquids runs the game's own call, through the other mods' wrappers");
        }
    }

    @Test
    void aButtonsBackgroundIsStillACutOfTheSheet() {
        String id = "Lnet/minecraft/resources/ResourceLocation;";
        ClassNode n = mixin("net/minecraft/client/gui/components/AbstractButton");
        handler(n, "(" + GRAPHICS + id + "IIIIIIIIII" + OPERATION + ")V", WRAP, "renderWidget(" + GRAPHICS + "IIF)V", at("INVOKE", GRAPHICS + "blitNineSliced(" + id + "IIIIIIIIII)V"));
        MethodNode w = moved(n);
        assertEquals(GRAPHICS + "blitSprite(" + id + "IIII)V", value(where(w), "target"));
        assertEquals("(" + GRAPHICS + id + "IIII" + OPERATION + ")V", w.desc);
        assertTrue(calls(w).containsAll(List.of("sheet", "v", "blit", "hook")), calls(w).toString());
    }

    @Test
    void theBreakEventOfASlotIsTheBrokenItemsCall() {
        String slot = "Lnet/minecraft/world/entity/EquipmentSlot;";
        ClassNode n = mixin("net/minecraft/world/entity/LivingEntity");
        handler(n, "(" + slot + CI + ")V", INJECT, "broadcastBreakEvent(" + slot + ")V", at("HEAD", null), "cancellable", true);
        MethodNode w = moved(n);
        assertEquals("onEquippedItemBroken(Lnet/minecraft/world/item/Item;" + slot + ")V", selector(w));
        assertEquals("(Lnet/minecraft/world/item/Item;" + slot + CI + ")V", w.desc);
    }

    /** One end of 1.20.1's use for filling and emptying the pot; a hook at another call of it stays where it was. */
    @Test
    void theEndOfAFlowerPotsUseIsTheLayersMethod() {
        String args = "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;";
        String result = "Lnet/minecraft/world/InteractionResult;";
        ClassNode n = mixin("net/minecraft/world/level/block/FlowerPotBlock");
        handler(n, "(" + args + CIR + ")V", INJECT, "use(" + args + ")" + result, at("INVOKE", result + "sidedSuccess(Z)" + result));
        assertEquals("lc$legacyUsed(" + args + ")" + result, selector(moved(n)));
        ClassNode other = mixin("net/minecraft/world/level/block/FlowerPotBlock");
        handler(other, "(" + args + CIR + ")V", INJECT, "use(" + args + ")" + result,
                at("INVOKE", "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/resources/ResourceLocation;)V"));
        assertTrue(selector(moved(other)).startsWith("useItemOn("));
    }

    /** 1.21.1 streams the entities over a pressed button without keeping the list: the hook of that local changes the call's answer. */
    @Test
    void theEntitiesOverAButtonAreTheCallsAnswer() {
        String find = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;";
        ClassNode n = mixin("net/minecraft/world/level/block/ButtonBlock");
        handler(n, "(Ljava/util/List;)Ljava/util/List;", MODIFY_VARIABLE,
                "checkPressed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V", at("INVOKE_ASSIGN", find));
        MethodNode w = moved(n);
        assertEquals("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", injector(w).desc);
        assertEquals("INVOKE", value(where(w), "value"));
        assertEquals(find, value(where(w), "target"));
    }


    @Test
    void theBakeOfEveryModelIsTheBakerysPutBackMethod() {
        String args = "Lnet/minecraft/resources/ResourceLocation;" + MODELS + "ModelState;Ljava/util/function/Function;";
        String bake = "bake(" + args + ")" + MODELS + "BakedModel;";
        ClassNode n = mixin("net/minecraft/client/resources/model/ModelBakery");
        String getModel = MODELS + "ModelBakery;getModel(Lnet/minecraft/resources/ResourceLocation;)" + MODELS + "UnbakedModel;";
        AnnotationNode at = at("INVOKE_ASSIGN", getModel);
        at.values.addAll(List.of("shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}));
        handler(n, "(" + args + CIR + ")V", INJECT, bake, at, "cancellable", true);
        MethodNode w = moved(n);
        assertEquals(bake, selector(w));
        assertEquals("INVOKE_ASSIGN", value(where(w), "value"));
        assertEquals(getModel, value(where(w), "target"));
    }

    @Test
    void theModelManagersOldReloadStepsAreKept() {
        String rm = "Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;", bakery = MODELS + "ModelBakery;";
        for (String point : new String[] {"HEAD", "RETURN"}) {
            ClassNode n = mixin("net/minecraft/client/resources/model/ModelManager");
            handler(n, "(" + rm + CIR + ")V", INJECT, "prepare(" + rm + ")" + bakery, at(point, null));
            assertEquals("prepare(" + rm + ")" + bakery, selector(moved(n)));
        }
        ClassNode n = mixin("net/minecraft/client/resources/model/ModelManager");
        String read = bakery + "getBakedTopLevelModels()Ljava/util/Map;";
        handler(n, "(" + bakery + rm + CI + ")V", INJECT, "apply(" + bakery + rm + ")V", at("INVOKE", read));
        MethodNode w = moved(n);
        assertEquals("lc$legacyApply(" + bakery + rm + ")V", selector(w));
        assertEquals(read, value(where(w), "target"));
    }

    /** Forge 1.18.2's shape of a block model's draw: no render type, and an answer 1.21.1 no longer gives. */
    @Test
    void theDrawOfABlockModelTakesTheRenderTypeAndKeepsItsLocals() {
        String args = "Lnet/minecraft/world/level/BlockAndTintGetter;" + MODELS + "BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
                + POSE + "Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/neoforged/neoforge/client/model/data/ModelData;";
        String type = "Lnet/minecraft/client/renderer/RenderType;", vec = "Lnet/minecraft/world/phys/Vec3;";
        ClassNode head = mixin("net/minecraft/client/renderer/block/ModelBlockRenderer");
        handler(head, "(" + args + CIR + ")V", INJECT, "tesselateBlock(" + args + ")Z", at("HEAD", null), "cancellable", true);
        MethodNode h = moved(head);
        assertEquals("tesselateBlock(" + args + type + ")V", selector(h));
        assertEquals("(" + args + type + CI + ")V", h.desc);
        ClassNode locals = mixin("net/minecraft/client/renderer/block/ModelBlockRenderer");
        handler(locals, "(" + args + CIR + "Z" + vec + ")V", INJECT, "tesselateBlock(" + args + ")Z",
                at("INVOKE_ASSIGN", "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)" + vec),
                "locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILHARD"});
        MethodNode l = moved(locals);
        assertEquals("(" + args + type + CI + "Z" + vec + ")V", l.desc);
        assertNotNull(value(injector(l), "locals"));
    }

    @Test
    void theRedirectOfAQuadsDrawWithoutAlphaFollows() {
        String vc = "Lcom/mojang/blaze3d/vertex/VertexConsumer;", quad = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;";
        ClassNode n = mixin("net/minecraft/client/renderer/entity/ItemRenderer");
        handler(n, "(" + vc + quad + "FFFIIZ)V", "Lorg/spongepowered/asm/mixin/injection/Redirect;", "renderQuadList(" + POSE + vc + "Ljava/util/List;" + STACK + "II)V",
                at("INVOKE", vc + "putBulkData(" + quad + "FFFIIZ)V"));
        MethodNode w = moved(n);
        assertEquals(vc + "putBulkData(" + quad + "FFFFIIZ)V", value(where(w), "target"));
        assertEquals("(" + vc + quad + "FFFFIIZ)V", w.desc);
        List<Integer> read = new ArrayList<>();
        for (AbstractInsnNode i : w.instructions) if (i instanceof VarInsnNode v && v.getOpcode() != ALOAD) read.add(v.var);
        assertEquals(List.of(4, 5, 6, 8, 9, 10), read, "the colour without the alpha, the light, the overlay and the flag");
    }

    @Test
    void aPackEntrysIconAndClickHooksFollow() {
        String entry = "net/minecraft/client/gui/screens/packs/TransferableSelectionList$PackEntry", id = "Lnet/minecraft/resources/ResourceLocation;";
        for (String shift : new String[] {"BEFORE", "AFTER"}) {
            ClassNode n = mixin(entry);
            AnnotationNode at = at("INVOKE", "Lnet/minecraft/client/gui/GuiComponent;blit(" + POSE + "IIFFIIII)V");
            at.values.addAll(List.of("ordinal", 0, "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", shift}));
            handler(n, "(" + POSE + "IIIIIIIZF" + CI + ")V", INJECT, "render(" + POSE + "IIIIIIIZF)V", at);
            MethodNode w = moved(n);
            assertEquals(GRAPHICS + "blit(" + id + "IIFFIIII)V", value(where(w), "target"));
            assertEquals(0, value(where(w), "ordinal"));
            assertEquals(shift, ((String[]) value(where(w), "shift"))[1]);
        }
        ClassNode n = mixin(entry);
        handler(n, "(DDI" + CIR + ")V", INJECT, "mouseClicked(DDI)Z",
                at("INVOKE", "Lnet/minecraft/client/gui/screens/packs/PackSelectionModel$Entry;getCompatibility()Lnet/minecraft/server/packs/repository/PackCompatibility;"), "cancellable", true);
        MethodNode w = moved(n);
        assertEquals("mouseClicked(DDI)Z", selector(w));
        assertEquals("L" + entry + ";handlePackSelection()Z", value(where(w), "target"));
    }

    @Test
    void theSideFacesOfAFlatItemModelGetTheSprite() {
        String sprite = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;", rest = "Ljava/lang/String;I";
        ClassNode n = mixin("net/minecraft/client/renderer/block/model/ItemModelGenerator");
        handler(n, "(" + sprite + rest + CIR + ")V", INJECT, "createSideElements(" + sprite + rest + ")Ljava/util/List;", at("RETURN", null));
        MethodNode w = moved(n);
        assertEquals("createSideElements(Lnet/minecraft/client/renderer/texture/SpriteContents;" + rest + ")Ljava/util/List;", selector(w));
        assertEquals(List.of("sprite", "hook"), calls(w));
    }

    private static final String GUI_SCREEN = "net/minecraft/client/gui/screens/Screen", COMPONENT = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;",
            BUILDER = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/CompatBufferBuilder;", TOOLTIP = "(" + POSE + "Ljava/util/List;II)V",
            GRADIENT = "(Lorg/joml/Matrix4f;" + BUILDER + "IIIIIII)V", IMAGE = "Lnet/minecraft/client/gui/Font;II" + POSE + "Lnet/minecraft/client/renderer/entity/ItemRenderer;I";

    /** A mixin of the screen that adds an interface, notes the box's edges at the third rectangle and draws its own component. */
    private static ClassNode tooltipMixin(String method, String gradient, String image) {
        ClassNode n = mixin(GUI_SCREEN);
        n.interfaces = new ArrayList<>(List.of("mod/GraphicsAccess"));
        n.fields.add(new FieldNode(ACC_PRIVATE, "topY", "I", null, null));
        AnnotationNode at = at("INVOKE", gradient);
        at.values.addAll(List.of("ordinal", 2));
        MethodNode edges = handler(n, "(Lorg/joml/Matrix4f;" + BUILDER + "IIIIIII)I", "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", method, at, "index", 2);
        InsnList note = new InsnList();
        note.add(new VarInsnNode(ALOAD, 0));
        note.add(new VarInsnNode(ILOAD, 4));
        note.add(new FieldInsnNode(PUTFIELD, n.name, "topY", "I"));
        edges.instructions.insert(note);
        handler(n, "(" + COMPONENT + IMAGE + ")V", "Lorg/spongepowered/asm/mixin/injection/Redirect;", method, at("INVOKE", image));
        n.methods.get(0).name = "edges";
        n.methods.get(1).name = "image";
        return n;
    }

    private static void staysOnTheScreen(ClassNode n, Mixin1201.Stats st) {
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        assertEquals(List.of(), List.copyOf(st.dropped));
        assertEquals(List.of(), List.copyOf(st.addedNodes), "the hooks stay in the mixin");
        assertEquals(List.of("mod/GraphicsAccess"), n.interfaces);
        assertEquals(List.of(GUI_SCREEN), Mixin1201.targetsOf(n));
        List<String> points = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if (injector(m) == null) continue;
            assertEquals("renderTooltipInternal" + TOOLTIP, selector(m));
            points.add(String.valueOf(value(where(m), "target")));
        }
        java.util.Collections.sort(points);
        assertEquals(List.of(COMPONENT + "renderImage(Lnet/minecraft/client/gui/Font;II" + GRAPHICS + ")V",
                "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/Tooltip1192;fillGradient" + GRADIENT), points);
        for (MethodNode m : n.methods) if (injector(m) != null && m.desc.endsWith(")I")) {
            assertEquals(2, value(where(m), "ordinal"));
            assertEquals(2, value(injector(m), "index"));
            assertEquals(GRADIENT.replace(")V", ")I"), m.desc, "all arguments of the new call, in the old order");
        }
    }

    @Test
    void theTooltipsBoxAndImageHooksStayOnTheScreen() {
        ClassNode n = tooltipMixin("renderTooltipInternal" + TOOLTIP, "L" + GUI_SCREEN + ";fillGradient" + GRADIENT, COMPONENT + "renderImage(" + IMAGE + ")V");
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        staysOnTheScreen(n, st);
    }

    /** The same hooks of a jar built with Yarn: only the refmap knows the names, and it gives Forge's ids. */
    @Test
    void theTooltipsHooksWrittenInYarnStayOnTheScreenToo() {
        String yarn = "Lnet/minecraft/client/gui/screen/Screen;";
        ClassNode n = tooltipMixin(yarn + "renderTooltipFromComponents(Lnet/minecraft/client/util/math/MatrixStack;Ljava/util/List;II)V", yarn + "fillGradient(XIIIIIII)V", "LTooltipComponent;drawItems(X)V");
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of(n.name, Map.of(yarn + "renderTooltipFromComponents(Lnet/minecraft/client/util/math/MatrixStack;Ljava/util/List;II)V", "L" + GUI_SCREEN + ";m_169383_" + TOOLTIP,
                yarn + "fillGradient(XIIIIIII)V", "L" + GUI_SCREEN + ";m_93123_" + GRADIENT, "LTooltipComponent;drawItems(X)V", COMPONENT + "m_183452_(" + IMAGE + ")V"));
        Mixin1201.apply(n, Map.of("m_169383_", "renderTooltipInternal", "m_93123_", "fillGradient", "m_183452_", "renderImage"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        staysOnTheScreen(n, st);
    }

    /** Hooks at other places of the method go to the class 1.21.1 draws tooltips in, whatever names the jar was built with. */
    @Test
    void otherHooksOfTheTooltipMethodStillMove() {
        for (boolean yarn : new boolean[] {false, true}) {
            ClassNode n = mixin(GUI_SCREEN);
            handler(n, "(" + POSE + "Ljava/util/List;II" + CI + ")V", INJECT, yarn ? "renderTooltipFromComponents" : "renderTooltipInternal", at("HEAD", null));
            Mixin1201.Stats st = new Mixin1201.Stats();
            if (yarn) st.refmapNames = Map.of(n.name, Map.of("renderTooltipFromComponents", "L" + GUI_SCREEN + ";m_169383_" + TOOLTIP));
            Mixin1201.apply(n, Map.of("m_169383_", "renderTooltipInternal"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
            assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
            assertEquals(List.of("net/minecraft/client/gui/GuiGraphics"), Mixin1201.targetsOf(n), "yarn " + yarn);
        }
    }

    private static final String CHAT = "net/minecraft/client/gui/components/ChatComponent", MESSAGE = "Lnet/minecraft/client/GuiMessage;", LINE = "Lnet/minecraft/client/GuiMessage$Line;",
            SHADOWED = "Lnet/minecraft/client/gui/Font;drawShadow(" + POSE + "Lnet/minecraft/util/FormattedCharSequence;FFI)I",
            DRAWN = GRAPHICS + "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I", RENDER = "render(" + GRAPHICS + "IIIZ)V";

    /** The line about to be drawn, as the message 1.18.2 kept for it. */
    @Test
    void theDrawnAndTheClickedChatLineReachTheirHooksAsMessages() {
        ClassNode n = mixin(CHAT);
        handler(n, "(" + MESSAGE + ")" + MESSAGE, MODIFY_VARIABLE, "render(" + POSE + "I)V", at("INVOKE", MESSAGE + "getAddedTime()I"));
        MethodNode w = moved(n);
        assertEquals(RENDER, selector(w));
        assertEquals("(" + LINE + ")" + LINE, w.desc);
        assertEquals(LINE + "addedTime()I", value(where(w), "target"));
        assertEquals(List.of("localMessage", "hook", "localLine"), calls(w));
        ClassNode clicked = mixin(CHAT);
        String style = "getClickedComponentStyleAt(DD)Lnet/minecraft/network/chat/Style;";
        handler(clicked, "(" + MESSAGE + ")" + MESSAGE, MODIFY_VARIABLE, style, at("STORE", null));
        MethodNode c = moved(clicked);
        assertEquals(style, selector(c));
        assertEquals("(" + LINE + ")" + LINE, c.desc);
    }

    /** The hook that moves the text runs before the one that draws at the place it noted: Mixin applies them in the order of the methods. */
    @Test
    void theChatLinesTextMovesAndTheHookBesideItFollows() {
        ClassNode n = mixin(CHAT);
        AnnotationNode first = at("INVOKE", SHADOWED), second = at("INVOKE", SHADOWED);
        first.values.addAll(List.of("ordinal", 0));
        second.values.addAll(List.of("ordinal", 0));
        MethodNode move = handler(n, "(" + POSE + "Lnet/minecraft/util/FormattedCharSequence;FFI)F", "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "render(" + POSE + "I)V", first, "index", 2);
        // the mod's handler uses the place and the colour, not the pose or the text
        move.instructions.clear();
        move.instructions.add(new VarInsnNode(FLOAD, 3));
        move.instructions.add(new InsnNode(FRETURN));
        move.name = "moveTheText";
        handler(n, "(" + POSE + "I" + CI + ")V", INJECT, "render(" + POSE + "I)V", second).name = "drawHead";
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        List<MethodNode> hooks = new ArrayList<>();
        for (MethodNode m : n.methods) if (injector(m) != null) hooks.add(m);
        assertEquals(2, hooks.size());
        assertTrue(hooks.get(0).name.startsWith("moveTheText") && hooks.get(1).name.startsWith("drawHead"), hooks.get(0).name + ", " + hooks.get(1).name);
        for (MethodNode m : hooks) {
            assertEquals(RENDER, selector(m));
            assertEquals(DRAWN, value(where(m), "target"));
            assertEquals(0, value(where(m), "ordinal"));
        }
        assertEquals(2, value(injector(hooks.get(0)), "index"));
        assertTrue(hooks.get(0).desc.endsWith(")I"), hooks.get(0).desc);
        assertEquals("(" + GRAPHICS + "IIIZ" + CI + ")V", hooks.get(1).desc);
    }

    @Test
    void theChatsWrappingWidthAndTheMessagesConstructorFollow() {
        ClassNode n = mixin(CHAT);
        handler(n, "(L" + CHAT + ";)I", "Lorg/spongepowered/asm/mixin/injection/Redirect;", "addMessage(Lnet/minecraft/network/chat/Component;IIZ)V", at("INVOKE", "L" + CHAT + ";getWidth()I"));
        assertEquals("addMessageToDisplayQueue(" + MESSAGE + ")V", selector(moved(n)));
        ClassNode made = mixin("net/minecraft/client/GuiMessage");
        handler(made, "(" + CI + ")V", INJECT, "<init>(ILjava/lang/Object;I)V", at("TAIL", null));
        MethodNode w = moved(made);
        assertEquals("lc$constructed(ILjava/lang/Object;I)V", selector(w));
        assertEquals("TAIL", value(where(w), "value"));
    }

    /** 1.19.2's taking of a server's resource pack, by Forge's names alone as the jar has them (it brings no refmap); the class's own members are named already. */
    @Test
    void theHookOfAServersResourcePackReadsThePackInUse() {
        String source = "net/minecraft/client/resources/ClientPackSource", pack = "Lnet/minecraft/server/packs/repository/Pack;",
                args = "Ljava/io/File;Lnet/minecraft/server/packs/repository/PackSource;";
        ClassNode n = mixin(source);
        FieldNode f = new FieldNode(ACC_PRIVATE, "serverPack", pack, null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode h = handler(n, "(" + args + CIR + ")V", INJECT, "m_118566_", at("INVOKE", "Lnet/minecraft/client/Minecraft;m_91088_()Ljava/util/concurrent/CompletableFuture;"));
        InsnList read = new InsnList();
        read.add(new VarInsnNode(ALOAD, 0));
        read.add(new FieldInsnNode(GETFIELD, n.name, "serverPack", pack));
        read.add(new InsnNode(POP));
        h.instructions.insert(read);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of("m_118566_", "setServerPack", "m_91088_", "delayTextureReload"), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        assertEquals(List.of(), List.copyOf(st.dropped));
        MethodNode w = null;
        for (MethodNode m : n.methods) if (injector(m) != null) w = m;
        assertNotNull(w);
        assertTrue(selector(w).startsWith("setServerPack"), selector(w));
        assertEquals("Lorg/kylebeep/legacyconnector/v1_19_2/migrate/ServerPack1192;reload(Lnet/minecraft/client/Minecraft;)Ljava/util/concurrent/CompletableFuture;", value(where(w), "target"));
        for (MethodNode m : n.methods) for (AbstractInsnNode i : m.instructions) assertTrue(!(i instanceof FieldInsnNode g && g.name.equals("serverPack")), "the field is gone");
        assertTrue(calls(h).contains("serverPack"), String.valueOf(calls(h)));
    }

    /** A hook at the end of 1.18.2's pack repository constructor walks the set of sources and adds its own. */
    @Test
    void theEndOfThePackRepositorysConstructorIsHooked() {
        String constructor = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/PackConstructor1192;";
        ClassNode n = mixin("net/minecraft/server/packs/repository/PackRepository");
        MethodNode h = handler(n, "(" + constructor + SOURCES + CI + ")V", INJECT,
                // the selector keeps the old class names, the handler has the stand-ins
                "L" + "net/minecraft/server/packs/repository/PackRepository;<init>(Lnet/minecraft/server/packs/repository/Pack$PackConstructor;" + MODERN_SOURCES + ")V", at("RETURN", null));
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, String.valueOf(st.repair.notes));
        MethodNode w = null;
        for (MethodNode m : n.methods) if (injector(m) != null) w = m;
        assertEquals("Lnet/minecraft/server/packs/repository/PackRepository;<init>(" + MODERN_SOURCES + ")V", selector(w));
        assertEquals("(" + MODERN_SOURCES + CI + ")V", w.desc);
        assertEquals("RETURN", value(where(w), "value"));
        assertTrue(calls(w).containsAll(List.of("defaultConstructor", "legacySources", "hook")), String.valueOf(calls(w)));
        InsnList cast = new InsnList();
        cast.add(new InsnNode(ACONST_NULL));
        cast.add(new TypeInsnNode(CHECKCAST, PackSourceCasts1192.SOURCE));
        cast.add(new InsnNode(POP));
        h.instructions.insert(cast);
        assertEquals(1, PackSourceCasts1192.apply(n));
        assertTrue(calls(h).contains("asLegacySource"));
        assertEquals(0, PackSourceCasts1192.apply(n));
    }

    private static void shadow(ClassNode n, String name, String desc) {
        n.visitField(ACC_PRIVATE, name, desc, null, null).visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", true).visitEnd();
    }

    /** Reads the mixin's own field at the head of the handler and drops the value. */
    private static void read(ClassNode n, MethodNode m, String name, String desc) {
        var l = new org.objectweb.asm.tree.InsnList();
        l.add(new VarInsnNode(ALOAD, 0));
        l.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, name, desc));
        l.add(new InsnNode(POP));
        m.instructions.insert(l);
    }

    /** Farmer's Delight's canvas sign (1.18.2, 1.19.2): the stored Material of the old render, with the sign from a shadow; another hook of the class stays. */
    @Test
    void theStoredSignTextureIsHookedWhereItIsStoredNow() {
        String screen = "net/minecraft/client/gui/screens/inventory/SignEditScreen", material = "Lnet/minecraft/client/resources/model/Material;";
        String sign = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;";
        ClassNode n = mixin(screen);
        shadow(n, "sign", sign);
        MethodNode h = handler(n, "(" + material + ")" + material, MODIFY_VARIABLE, "render", at("STORE", null));
        read(n, h, "sign", sign);
        handler(n, "(" + CI + ")V", INJECT, "init", at("RETURN", null)).name = "other";
        MethodNode moved = moved(n);
        assertTrue(selector(moved).startsWith("renderSignBackground"), selector(moved));
        assertEquals(List.of(screen), Mixin1201.targetsOf(n));
        assertEquals("net/minecraft/client/gui/screens/inventory/AbstractSignEditScreen", ((org.objectweb.asm.tree.FieldInsnNode) moved.instructions.get(1)).owner);
        assertTrue(selector(n.methods.stream().filter(m -> m.name.equals("other")).findFirst().orElseThrow()).startsWith("init"));
        // a local of another type is none of the row's: that hook is not moved
        ClassNode other = mixin(screen);
        handler(other, "(I)I", MODIFY_VARIABLE, "render", at("STORE", null));
        assertEquals(0, Mixin1201.moveWithin(other, new Mixin1201.Stats(), Map.of()));
    }

    /** Forbidden Arcanus 1.18.2 frames a tooltip and keeps it on the screen: its hook reads the screen's size, which GuiGraphics gives by a method. */
    @Test
    void aMovedTooltipHookReadsTheWindowsSize() {
        String pose = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        ClassNode n = mixin("net/minecraft/client/gui/screens/Screen");
        shadow(n, "width", "I");
        shadow(n, "height", "I");
        MethodNode h = handler(n, "(" + pose + "Ljava/util/List;II" + CI + ")V", INJECT, "renderTooltipInternal", at("INVOKE", pose + "popPose()V"));
        read(n, h, "width", "I");
        read(n, h, "height", "I");
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(List.of(), List.copyOf(st.dropped), String.valueOf(st.repair.notes));
        assertEquals(1, st.addedNodes.size(), String.valueOf(st.repair.notes));
        ClassNode copy = st.addedNodes.get(0);
        assertEquals(List.of("net/minecraft/client/gui/GuiGraphics"), Mixin1201.targetsOf(copy));
        List<String> asked = new ArrayList<>();
        for (MethodNode m : copy.methods) for (var in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode c && c.name.startsWith("gui")) asked.add(c.name + c.desc);
            assertTrue(!(in instanceof org.objectweb.asm.tree.FieldInsnNode), "no field is read any more");
        }
        String desc = "(Lnet/minecraft/client/gui/GuiGraphics;)I";
        assertEquals(List.of("guiHeight" + desc, "guiWidth" + desc), asked);
    }

    /** Oh The Biomes You'll Go 1.18.2 checks its configs before a world opens, and opens it through a shadow of the method it hooks. */
    @Test
    void theHookBeforeAWorldOpensStaysOnThePutBackMethod() {
        String dialog = "org/kylebeep/legacyconnector/v1_18_2/client/ExperimentalDialogType1182", args = "Ljava/lang/String;Ljava/util/function/Function;Ljava/util/function/Function;ZL" + dialog + ";Z";
        assertEquals(dialog, Mc1201Tables.forSource("1.18.2").classes.get("net/minecraft/client/Minecraft$ExperimentalDialogType"));
        assertEquals(dialog, Mc1201Tables.forSource("1.16.5").classes.get("net/minecraft/client/Minecraft$ExperimentalDialogType"));
        ClassNode n = mixin("net/minecraft/client/Minecraft");
        n.access |= ACC_ABSTRACT;
        MethodNode shadow = new MethodNode(ACC_PROTECTED | ACC_ABSTRACT, "doLoadLevel", "(" + args + ")V", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(shadow);
        handler(n, "(" + args + CI + ")V", INJECT, "doLoadLevel", at("HEAD", null), "remap", false);
        MethodNode m = moved(n);
        assertTrue(selector(m).startsWith("doLoadLevel"), selector(m));
        assertEquals("(" + args + CI + ")V", m.desc);
        assertTrue(n.methods.stream().anyMatch(s -> s.name.equals("doLoadLevel") && s.desc.equals("(" + args + ")V")));
        assertEquals("private", org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulatedAccess("net/minecraft/client/Minecraft", "doLoadLevel", "(" + args + ")V"));
    }

    /** TipTheScales 1.18.2: the display is resized when the GUI scale's slider is let go, and the screen's own resizing does nothing. */
    @Test
    void theVideoScreensOwnResizingIsHookedWhereItWas() {
        String screen = "net/minecraft/client/gui/screens/options/VideoSettingsScreen", client = "Lnet/minecraft/client/Minecraft;";
        ClassNode n = mixin(screen);
        handler(n, "(DDI" + CIR + ")V", INJECT, "mouseReleased", at("HEAD", null));
        assertTrue(selector(moved(n)).startsWith("mouseReleased"));
        for (String method : List.of("mouseClicked", "mouseReleased")) {
            n = mixin(screen);
            handler(n, "(" + client + ")V", REDIRECT, method, at("INVOKE", client + "resizeDisplay()V"));
            MethodNode m = moved(n);
            assertTrue(selector(m).startsWith(method.equals("mouseClicked") ? "lc$clickResize" : "mouseReleased"), selector(m));
            assertEquals(client + "resizeDisplay()V", value(where(m), "target"));
        }
        n = mixin(screen);
        handler(n, "(" + CI + ")V", INJECT, "init", at("HEAD", null));
        assertTrue(selector(moved(n)).startsWith("init"));
    }

    /** Cubes Without Borders swaps the full screen switch for its own control in the call that hands the options to the video settings' list. */
    @Test
    void theVideoOptionsAreHandedOverInTheOldCall() {
        String screen = "net/minecraft/client/gui/screens/options/VideoSettingsScreen", list = "Lnet/minecraft/client/gui/components/OptionsList;";
        String option = "[Lorg/kylebeep/legacyconnector/v1_16_5/client/Option1165;", now = "[Lnet/minecraft/client/OptionInstance;";
        String wrap = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", operation = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";
        for (var e : Map.of("1.15.2", "lc$addOptions", "1.16.5", "lc$addOptions", "1.17.1", "lc$addOptions1182", "1.18.2", "lc$addOptions1182", "1.20.1", "addOptions").entrySet()) {
            boolean own = e.getKey().equals("1.20.1");
            // the handler's code has the layer's class by then, the annotation the one the jar names (Cubes Without Borders 5.0.1: init, ordinal 0, no refmap)
            String options = own ? now : option, named = own ? now : "[Lnet/minecraft/client/Option;";
            for (String init : List.of("init", "init()V")) {
                ClassNode n = mixin(screen);
                AnnotationNode at = at("INVOKE", list + "addSmall(" + named + ")V");
                at.values.addAll(List.of("ordinal", 0));
                handler(n, "(" + list + options + operation + ")V", wrap, init, at);
                MethodNode m = translated(n, e.getKey());
                String into = selector(m);
                assertEquals(e.getValue(), into.indexOf('(') < 0 ? into : into.substring(0, into.indexOf('(')), e.getKey() + " " + init);
                String call = own ? list + "addSmall(" + now + ")V"
                        : "Lorg/kylebeep/legacyconnector/v1_18_2/client/VideoOptions1182;" + (e.getValue().endsWith("1182") ? "ask1182(" : "ask(") + list + option + ")V";
                assertEquals(call, value(where(m), "target"));
                assertEquals("(" + list + options + operation + ")V", m.desc);
                // Oculus adds its own entry to the array, by the argument's type or by its index
                for (Object[] index : new Object[][] {{}, {"index", 0}}) {
                    n = mixin(screen);
                    handler(n, "(" + options + ")" + options, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", init, at("INVOKE", list + "addSmall(" + named + ")V"), index);
                    m = translated(n, e.getKey());
                    assertEquals(call, value(where(m), "target"));
                    assertEquals(index.length == 0 ? null : own ? 0 : 1, value(injector(m), "index"));
                }
            }
        }
    }

    /** An injector that no row moves keeps the names its jar gave it. */
    @Test
    void aHookNoRowMovesKeepsItsNames() {
        String screen = "net/minecraft/client/gui/screens/options/VideoSettingsScreen", target = "Lnet/minecraft/client/Option;aCallNobodyKnows()V";
        ClassNode n = mixin(screen);
        handler(n, "(" + CI + ")V", INJECT, "init()V", at("INVOKE", target));
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.source = st.repair.source = "1.18.2";
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        assertTrue(st.repair.notes.stream().noneMatch(x -> x.contains("Option1165")), String.valueOf(st.repair.notes));
    }

    /** Runs the translation of a jar for {@code source} with that version's own class table; nothing may be dropped. */
    private static MethodNode translated(ClassNode n, String source) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.source = st.repair.source = source;
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource(source), st);
        assertEquals(List.of(), List.copyOf(st.dropped), source + " " + st.repair.notes);
        assertEquals(0, st.repair.dropped + st.repair.atDropped, source + " " + st.repair.notes);
        return n.methods.stream().filter(x -> injector(x) != null).findFirst().orElseThrow(() -> new AssertionError(source + " no injector left: " + st.repair.notes));
    }

    /** Roundabout 1.20.1 adds its button to the options screen's grid where the full grid was arranged, with the grid and its row helper as captured locals. */
    @Test
    void aButtonForTheOptionsGridGoesInBeforeTheGridIsHandedOver() {
        String layouts = "net/minecraft/client/gui/layouts/", grid = "L" + layouts + "GridLayout;", rows = "L" + layouts + "GridLayout$RowHelper;";
        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;", hard = "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;";
        ClassNode n = mixin("net/minecraft/client/gui/screens/options/OptionsScreen");
        handler(n, "(" + callback + grid + rows + ")V", INJECT, "init()V", at("INVOKE", grid + "arrangeElements()V"), "locals", new String[] {hard, "CAPTURE_FAILHARD"});
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.source = st.repair.source = "1.20.1";
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(List.of(), List.copyOf(st.dropped), String.valueOf(st.repair.notes));
        MethodNode m = n.methods.stream().filter(x -> injector(x) != null).findFirst().orElseThrow();
        String header = "L" + layouts + "LinearLayout;", element = "L" + layouts + "LayoutElement;";
        assertEquals("(" + callback + header + header + grid + rows + ")V", m.desc);
        assertEquals("L" + layouts + "HeaderAndFooterLayout;addToContents(" + element + ")" + element, value(where(m), "target"));
        List<Integer> handed = new java.util.ArrayList<>();
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.VarInsnNode v) handed.add(v.var);
        assertEquals(List.of(0, 1, 4, 5), handed, "the mixin, the callback, the grid, its row helper");
    }

    /** Applied Energistics 2 1.18.2 answers that a world with its dimension is no experimental one. */
    @Test
    void theHookOfTheWorldSettingsStabilityStays() {
        ClassNode n = mixin("net/minecraft/world/level/levelgen/WorldGenSettings");
        handler(n, "(" + CIR + ")V", INJECT, "stable", at("HEAD", null), "cancellable", true);
        assertTrue(selector(moved(n)).startsWith("stable"));
        assertEquals(List.of("net/minecraft/world/level/levelgen/WorldGenSettings"), Mixin1201.targetsOf(n));
    }
}
