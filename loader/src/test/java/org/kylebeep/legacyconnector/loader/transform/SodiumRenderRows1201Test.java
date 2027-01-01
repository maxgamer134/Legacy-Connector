package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Sodium's chunk rendering classes (lib-classes.tsv): a 1.20.1 mod that mixes into them means Sodium 0.5's, which Sodium 0.8 keeps under net/caffeinemc.
 * An older source's SodiumWorldRenderer is the stand-in with 0.2's calls (onChunkAdded), which the real class no longer has: naming the real class there
 * would break those calls, and mixins of members it lost would start to apply to it.
 */
class SodiumRenderRows1201Test {
    private static final String OLD = "me/jellysquid/mods/sodium/client/";
    private static final String NEW = "net/caffeinemc/mods/sodium/client/";
    private static final String STAND_IN = "org/kylebeep/legacyconnector/v1_20_1/migrate/SodiumWorldRenderer02";

    @Test
    void a1201ModReachesTheRealChunkRenderer() {
        var classes = Mc1201Tables.forSource("1.20.1").classes;
        for (String c : List.of("render/SodiumWorldRenderer", "render/chunk/RenderSection", "render/chunk/RenderSectionManager",
                "render/chunk/DefaultChunkRenderer", "render/chunk/shader/ChunkShaderInterface", "gl/shader/ShaderLoader", "gl/device/CommandList", "gl/device/GLRenderDevice$ImmediateCommandList", "gui/screen/ConfigCorruptedScreen", "render/chunk/compile/pipeline/BlockRenderer")) {
            assertEquals(NEW + c, classes.get(OLD + c), c);
        }
    }

    @Test
    void anOlderModKeepsTheStandInWithTheOldCalls() {
        for (String source : List.of("1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2")) {
            assertEquals(STAND_IN, Mc1201Tables.forSource(source).classes.get(OLD + "render/SodiumWorldRenderer"), source);
        }
    }

    /** Sodium 0.8 calls {@code sodium$push} on what implements its interface; a 1.20.1 mod's buffer has {@code push} and was the end of the game there. */
    @Test
    void aModsOwnBufferIsNotTakenForOneOfTodays() {
        String old = "net/caffeinemc/mods/sodium/api/vertex/buffer/VertexBufferWriter";
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "testmod/Writer", null, "java/lang/Object", new String[] {"com/mojang/blaze3d/vertex/VertexConsumer", old});
        ClassNode out = new ClassNode();
        var rows = Mc1201Tables.forSource("1.20.1").classes;
        n.accept(new org.objectweb.asm.commons.ClassRemapper(out, new org.objectweb.asm.commons.SimpleRemapper(rows)));
        assertEquals(List.of("com/mojang/blaze3d/vertex/VertexConsumer", "org/kylebeep/legacyconnector/v1_20_1/migrate/VertexBufferWriter05"), out.interfaces);
    }

    /** The option screen was rewritten: a row would let a mixin apply to a class without the members it names. */
    @Test
    void theRewrittenOptionScreenHasNoRow() {
        assertNull(Mc1201Tables.forSource("1.20.1").classes.get(OLD + "gui/SodiumOptionsGUI"));
    }

    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String LOCAL = "Lcom/llamalad7/mixinextras/sugar/Local;";
    private static final String RENDERER = NEW + "render/chunk/DefaultChunkRenderer";
    private static final String REGION = "L" + NEW + "render/chunk/region/RenderRegion;";
    private static final String FILL = "L" + NEW + "gl/device/MultiDrawBatch;" + REGION + "L" + NEW + "render/chunk/data/SectionRenderDataStorage;L" + NEW
            + "render/chunk/lists/ChunkRenderList;L" + NEW + "render/viewport/CameraTransform;L" + NEW + "render/chunk/terrain/TerrainRenderPass;Z";

    /** A mixin of {@code target} with one {@code @Inject(method = method)} handler, whose parameters after the callback are {@code @Local}s. */
    private static ClassNode mixin(String target, String method, String desc, int access) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "m/HookMixin";
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        MethodNode h = new MethodNode(access, "hook", desc, null, null);
        h.instructions.add(new InsnNode(Opcodes.RETURN));
        h.maxLocals = 20;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(method)), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        Type[] args = Type.getArgumentTypes(desc);
        int cb = 0;
        while (!args[cb].getDescriptor().equals(CI)) cb++;
        if (cb < args.length - 1) {
            @SuppressWarnings("unchecked")
            List<AnnotationNode>[] sugar = new List[args.length];
            for (int i = cb + 1; i < args.length; i++) sugar[i] = new ArrayList<>(List.of(new AnnotationNode(LOCAL)));
            h.invisibleParameterAnnotations = sugar;
        }
        n.methods.add(h);
        return n;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.20.1"), st);
        assertTrue(st.dropped.isEmpty(), st.dropped.toString());
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        return st;
    }

    private static Object selector(MethodNode m) {
        if (m.visibleAnnotations != null) for (AnnotationNode a : m.visibleAnnotations) {
            if (a.desc.endsWith("/Inject;")) return ((List<?>) a.values.get(a.values.indexOf("method") + 1)).get(0);
        }
        return null;
    }

    /** The one method that carries the injection; it must call the mod's own handler. */
    private static MethodNode injected(ClassNode n) {
        List<MethodNode> with = n.methods.stream().filter(m -> selector(m) != null).toList();
        assertEquals(1, with.size());
        return with.get(0);
    }

    private static boolean calls(MethodNode m, String name) {
        for (var i : m.instructions) if (i instanceof MethodInsnNode c && c.name.equals(name)) return true;
        return false;
    }

    /** Sodium 0.8 added a flag to the method: by its name alone Mixin fails "Invalid descriptor" and leaves the renderer half woven. */
    @Test
    void aHookOfAMethodThatGainedAFlagGetsTheNewShapeAndKeepsItsLocal() {
        ClassNode n = mixin(RENDERER, "fillCommandBuffer", "(" + FILL + CI + "I)V", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        run(n);
        MethodNode w = injected(n);
        assertEquals("fillCommandBuffer(" + FILL + "Z)V", selector(w));
        assertEquals("(" + FILL + "Z" + CI + "I)V", w.desc);
        assertTrue((w.access & Opcodes.ACC_STATIC) != 0);
        assertTrue(calls(w, "hook"));
        assertEquals(LOCAL, w.invisibleParameterAnnotations[9].get(0).desc);
        // 0.8 fills a batch once and keeps it, where the hook counted frames: the batch is emptied as render fetches it
        MethodNode e = n.methods.stream().filter(m -> m.name.equals("legacyconnector$emptyKept$getCachedBatch")).findFirst().orElseThrow();
        assertEquals("(L" + NEW + "gl/device/MultiDrawBatch;)L" + NEW + "gl/device/MultiDrawBatch;", e.desc);
        assertTrue(calls(e, "clear"));
        assertTrue(e.visibleAnnotations.get(0).values.toString().contains("render("), e.visibleAnnotations.get(0).values.toString());
    }

    @Test
    void theOtherReshapedMethodsHaveTheirRows() {
        String render = "L" + NEW + "render/chunk/ChunkRenderMatrices;L" + NEW + "gl/device/CommandList;L" + NEW + "render/chunk/lists/ChunkRenderListIterable;L" + NEW
                + "render/chunk/terrain/TerrainRenderPass;L" + NEW + "render/viewport/CameraTransform;";
        ClassNode n = mixin(RENDERER, "render", "(" + render + CI + "L" + NEW + "render/chunk/shader/ChunkShaderInterface;" + REGION + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("render(" + render + "Z)V", selector(injected(n)));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("emptyKept")), "a hook of render runs every frame as it is");

        String entity = "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderBuffers;Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;F"
                + "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;DDDLnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;"
                + "Lnet/minecraft/world/level/block/entity/BlockEntity;";
        n = mixin(NEW + "render/SodiumWorldRenderer", "renderBlockEntity", "(" + entity + CI + ")V", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        run(n);
        assertEquals("renderBlockEntity(" + entity + "Lnet/minecraft/client/player/LocalPlayer;Lcom/llamalad7/mixinextras/sugar/ref/LocalBooleanRef;)V", selector(injected(n)));

        String info = "L" + NEW + "render/chunk/data/BuiltSectionInfo;";
        n = mixin(NEW + "render/chunk/RenderSection", "setRenderState", "(" + info + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("setRenderState(" + info + ")Z", selector(injected(n)));
        assertEquals("(" + info + CIR + ")V", injected(n).desc);
        assertTrue(calls(injected(n), "unchanged"));
    }

    /** A handler of arguments no row names stays as it is: nothing about the library is guessed. */
    @Test
    void aHookWithoutARowIsLeftAlone() {
        ClassNode n = mixin(NEW + "render/chunk/region/RenderRegion", "delete", "(L" + NEW + "gl/device/CommandList;" + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("delete", selector(injected(n)));
        assertEquals("hook", injected(n).name);
    }

    /** Sodium 0.5's ChunkShaderInterface was a class; 0.8's is an interface, which a class mixin cannot target ("target type mismatch"). */
    @Test
    void aMixinOfTheShaderInterfaceGoesOntoItsImplementation() {
        String args = "L" + NEW + "render/chunk/shader/ShaderBindingContext;L" + NEW + "render/chunk/shader/ChunkShaderOptions;";
        ClassNode n = mixin(NEW + "render/chunk/shader/ChunkShaderInterface", "<init>", "(" + args + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        AnnotationNode a = n.invisibleAnnotations.get(0);
        assertTrue(a.values.toString().contains(NEW + "render/chunk/shader/DefaultShaderInterface"), a.values.toString());
    }

    private static final String WORLD = NEW + "render/SodiumWorldRenderer", MANAGER = NEW + "render/chunk/RenderSectionManager", SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String COLLECTOR = "org/kylebeep/legacyconnector/compat/VisibleChunkCollector05", LISTS = "org/kylebeep/legacyconnector/compat/SodiumSectionLists";

    /** A mod's own section lists (Valkyrien Skies' ships): the types it names, with the collector as a stand-in. */
    @Test
    void aModsOwnSectionListsHaveTheirTypes() {
        var classes = Mc1201Tables.forSource("1.20.1").classes;
        for (String c : List.of("render/viewport/Viewport", "render/chunk/ChunkRenderer", "render/chunk/lists/SortedRenderLists", "render/chunk/terrain/DefaultTerrainRenderPasses")) {
            assertEquals(NEW + c, classes.get(OLD + c), c);
        }
        assertEquals(COLLECTOR, classes.get(OLD + "render/chunk/lists/VisibleChunkCollector"));
        assertEquals(NEW + "render/chunk/TaskQueueType", classes.get(OLD + "render/chunk/ChunkUpdateType"));
    }

    @Test
    void theGraphUpdateAndTheLayerDrawAreHookedInTheirNewShape() {
        String update = "Lnet/minecraft/client/Camera;L" + NEW + "render/viewport/Viewport;IZ";
        ClassNode n = mixin(MANAGER, "createTerrainRenderList", "(" + update + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("createTerrainRenderList(" + update + ")Z", selector(injected(n)));
        assertEquals("(" + update + CIR + ")V", injected(n).desc);

        String type = "Lnet/minecraft/client/renderer/RenderType;", pose = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        n = mixin(WORLD, "drawChunkLayer", "(" + type + pose + "DDD" + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("drawChunkLayer(" + type + "L" + NEW + "render/chunk/ChunkRenderMatrices;DDD)V", selector(injected(n)));
        MethodInsnNode made = null;
        for (var i : injected(n).instructions) if (i instanceof MethodInsnNode c && c.name.equals("pose")) made = c;
        assertEquals(LISTS + ".pose(Ljava/lang/Object;)" + pose, made.owner + "." + made.name + made.desc);
    }

    @Test
    void embeddiumsDrawsHandTheOldHooksAPose() {
        String type = "Lnet/minecraft/client/renderer/RenderType;", pose = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        ClassNode n = mixin("org/embeddedt/embeddium/impl/render/EmbeddiumWorldRenderer", "drawChunkLayer", "(" + type + pose + "DDD" + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("drawChunkLayer(" + type + "Lorg/joml/Matrix4f;DDD)V", selector(injected(n)));
        assertEquals("(" + type + "Lorg/joml/Matrix4f;DDD" + CI + ")V", injected(n).desc);

        String rest = "Lnet/minecraft/client/renderer/RenderBuffers;Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;Lnet/minecraft/client/Camera;F";
        n = mixin("org/embeddedt/embeddium/impl/render/EmbeddiumWorldRenderer", "renderBlockEntities", "(" + pose + rest + CI + ")V", Opcodes.ACC_PRIVATE);
        run(n);
        assertEquals("renderBlockEntities(Lorg/joml/Matrix4f;" + rest + ")V", selector(injected(n)));
        assertEquals("(Lorg/joml/Matrix4f;" + rest + CI + ")V", injected(n).desc);
    }

    private static void shadowField(ClassNode n, String name, String desc) {
        n.visitField(Opcodes.ACC_PRIVATE, name, desc, null, null).visitAnnotation(SHADOW, true).visitEnd();
    }

    @Test
    void shadowsOfTheRenamedFieldsFollow() {
        String level = "Lnet/minecraft/client/multiplayer/ClientLevel;";
        ClassNode n = mixin(MANAGER, "resetRenderLists", "(" + CI + ")V", Opcodes.ACC_PRIVATE);
        shadowField(n, "world", level);
        shadowField(n, "rebuildLists", "Ljava/util/Map;");
        MethodNode h = injected(n);
        var read = new org.objectweb.asm.tree.InsnList();
        read.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        read.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, n.name, "rebuildLists", "Ljava/util/Map;"));
        read.add(new InsnNode(Opcodes.POP));
        h.instructions.insert(read);
        h.maxStack = 1;
        run(n);
        assertEquals(List.of("level", "taskLists"), n.fields.stream().map(f -> f.name).toList());
        assertEquals("taskLists", ((org.objectweb.asm.tree.FieldInsnNode) injected(n).instructions.get(1)).name);
    }

    private static final String ENTITIES = "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderBuffers;Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;F"
            + "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;DDDLnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;";
    private static final String ALL = "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderBuffers;Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;Lnet/minecraft/client/Camera;F";
    private static final String GLOWED = "Lcom/llamalad7/mixinextras/sugar/ref/LocalBooleanRef;", ADDED = "Lnet/minecraft/client/player/LocalPlayer;" + GLOWED;

    /** A mixin that redirects the draw of the block entities, calls it itself through a shadow, and changes the lists it reads. */
    private static ClassNode blockEntities() {
        ClassNode n = mixin(WORLD, "isEntityVisible", "(" + CI + ")V", Opcodes.ACC_PRIVATE);
        n.methods.clear();
        MethodNode shadow = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_ABSTRACT, "renderBlockEntities", "(" + ENTITIES + ")V", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SHADOW)));
        n.methods.add(shadow);
        MethodNode h = new MethodNode(Opcodes.ACC_PUBLIC, "redirect", "(L" + WORLD + ";" + ENTITIES + ")V", null, null);
        h.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 2;
        for (Type t : Type.getArgumentTypes("(" + ENTITIES + ")V")) {
            h.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
            slot += t.getSize();
        }
        h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, n.name, "renderBlockEntities", "(" + ENTITIES + ")V", false);
        h.visitInsn(Opcodes.ACONST_NULL);
        h.visitVarInsn(Opcodes.ASTORE, slot);
        h.visitInsn(Opcodes.RETURN);
        h.visitMaxs(slot, slot + 1);
        h.visibleAnnotations = new ArrayList<>(List.of(injector("Lorg/spongepowered/asm/mixin/injection/Redirect;", "renderBlockEntities(" + ALL + ")V",
                "L" + WORLD + ";renderBlockEntities(" + ENTITIES + ")V", false)));
        n.methods.add(h);
        String lists = "L" + NEW + "render/chunk/lists/SortedRenderLists;";
        MethodNode e = new MethodNode(Opcodes.ACC_PRIVATE, "lists", "(" + lists + ")" + lists, null, null);
        e.visitVarInsn(Opcodes.ALOAD, 1);
        e.visitInsn(Opcodes.ARETURN);
        e.visitMaxs(1, 2);
        e.visibleAnnotations = new ArrayList<>(List.of(injector("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "renderBlockEntities(" + ENTITIES + ")V",
                "L" + MANAGER + ";getRenderLists()" + lists, true)));
        n.methods.add(e);
        return n;
    }

    private static AnnotationNode injector(String kind, String method, String target, boolean list) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target));
        AnnotationNode a = new AnnotationNode(kind);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(method)), "at", list ? new ArrayList<Object>(List.of(at)) : at));
        return a;
    }

    private static MethodNode named(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    @Test
    void aRedirectHandsTheAddedArgumentsOn() {
        ClassNode n = blockEntities();
        run(n);
        assertEquals("(" + ENTITIES + ADDED + ")V", named(n, "renderBlockEntities").desc);
        MethodNode h = named(n, "redirect");
        assertEquals("(L" + WORLD + ";" + ENTITIES + ADDED + ")V", h.desc);
        String a = h.visibleAnnotations.get(0).values.toString();
        assertTrue(a.contains("renderBlockEntities(" + ALL + GLOWED + ")V"), a);
        assertEquals("L" + WORLD + ";renderBlockEntities(" + ENTITIES + ADDED + ")V", ((AnnotationNode) h.visibleAnnotations.get(0).values.get(3)).values.get(3));
        List<Integer> loads = new ArrayList<>();
        MethodInsnNode call = null;
        int stored = -1;
        for (var i : h.instructions) {
            if (i instanceof MethodInsnNode c) call = c;
            else if (i instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == Opcodes.ASTORE) stored = v.var;
            else if (i instanceof org.objectweb.asm.tree.VarInsnNode v) loads.add(v.var);
        }
        assertEquals("(" + ENTITIES + ADDED + ")V", call.desc);
        // this, five references and floats, three doubles, the dispatcher, then the player and the flag; the handler's own local is behind them
        assertEquals(List.of(0, 2, 3, 4, 5, 6, 7, 9, 11, 13, 14, 15), loads);
        assertEquals(16, stored);
        assertTrue(selectorOf(named(n, "lists")).equals("renderBlockEntities(" + ENTITIES + ADDED + ")V"), selectorOf(named(n, "lists")));
    }

    private static String selectorOf(MethodNode m) {
        return String.valueOf(((List<?>) m.visibleAnnotations.get(0).values.get(1)).get(0));
    }

    /** Another method of the mixin calls the shadow, with no added arguments to give: the shadow and the redirect keep their shape. */
    @Test
    void aShadowSomethingElseCallsKeepsItsShape() {
        ClassNode n = blockEntities();
        MethodNode other = new MethodNode(Opcodes.ACC_PRIVATE, "other", "()V", null, null);
        other.visitMethodInsn(Opcodes.INVOKEVIRTUAL, n.name, "renderBlockEntities", "(" + ENTITIES + ")V", false);
        other.visitInsn(Opcodes.RETURN);
        other.visitMaxs(15, 1);
        n.methods.add(other);
        org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.libraryAddedParameters(n, List.of(WORLD),
                new org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.Counts());
        assertEquals("(" + ENTITIES + ")V", named(n, "renderBlockEntities").desc);
        assertEquals("(L" + WORLD + ";" + ENTITIES + ")V", named(n, "redirect").desc);
        assertEquals("renderBlockEntities(" + ALL + ")V", selectorOf(named(n, "redirect")));
    }

    /** The calls of the collector and of the draw reach the layer, which gives the caller its Sodium type back. */
    @Test
    void theCallsOfAModsOwnListsReachTheLayer() {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "m/Ships", null, "java/lang/Object", null);
        String section = "L" + NEW + "render/chunk/RenderSection;", lists = "L" + NEW + "render/chunk/lists/SortedRenderLists;", collector = "L" + COLLECTOR + ";";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "collect", "(" + collector + section + ")" + lists, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, COLLECTOR, "visit", "(" + section + "Z)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, COLLECTOR, "createRenderLists", "()" + lists, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(3, 2);
        n.methods.add(m);
        String args = "L" + NEW + "render/chunk/ChunkRenderMatrices;L" + NEW + "gl/device/CommandList;L" + NEW + "render/chunk/lists/ChunkRenderListIterable;L" + NEW
                + "render/chunk/terrain/TerrainRenderPass;L" + NEW + "render/viewport/CameraTransform;";
        MethodNode d = new MethodNode(Opcodes.ACC_STATIC, "draw", "(L" + NEW + "render/chunk/ChunkRenderer;" + args + ")V", null, null);
        for (int i = 0; i < 6; i++) d.visitVarInsn(Opcodes.ALOAD, i);
        d.visitMethodInsn(Opcodes.INVOKEINTERFACE, NEW + "render/chunk/ChunkRenderer", "render", "(" + args + ")V", true);
        d.visitInsn(Opcodes.RETURN);
        d.visitMaxs(6, 6);
        n.methods.add(d);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.20.1"));
        String object = "Ljava/lang/Object;";
        assertEquals(List.of(COLLECTOR + ".visit(" + collector + object + "Z)V", COLLECTOR + ".createRenderLists(" + collector + ")" + object), callsOf(m));
        assertTrue(m.instructions.get(m.instructions.size() - 2) instanceof org.objectweb.asm.tree.TypeInsnNode c && lists.equals("L" + c.desc + ";"));
        assertEquals(List.of(LISTS + ".render(" + object.repeat(6) + ")V"), callsOf(d));
    }

    private static List<String> callsOf(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }
}
