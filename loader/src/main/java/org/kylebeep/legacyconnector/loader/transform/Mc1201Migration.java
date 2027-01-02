package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.tree.AnnotationNode;
import java.util.ArrayList;
import java.util.Set;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Hierarchy.Origin;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.Bridge;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.Call;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.Field;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Minecraft 1.20.1 to 1.21.1 for one class of a mod (names are already Mojang's): the part of the migration that renaming cannot express.
 * <ol>
 *   <li><b>Calls</b> whose signature, owner semantics or argument types changed go to a static helper ({@code mc-calls.tsv}); constructors that
 *       became factories or take other arguments ({@code new ResourceLocation(String)}, {@code new MobEffectInstance(MobEffect, ...)}) are rewritten
 *       from the {@code NEW, DUP, args, INVOKESPECIAL} pattern to {@code args, INVOKESTATIC};</li>
 *   <li><b>Static fields</b> that changed type or name ({@code MobEffects.X} is a {@code Holder} now) are read in the new form and converted back;</li>
 *   <li><b>Bridge methods</b> for overridden methods whose signature changed ({@code BlockEntity.load(CompoundTag)} to
 *       {@code loadAdditional(CompoundTag, HolderLookup.Provider)}): the class gets the 1.21.1-shaped method, which calls the mod's method, like the
 *       bridge methods javac emits for covariant overrides ({@code mc-bridges.tsv});</li>
 *   <li>Calls of a bridged method that resolve to Minecraft's own implementation ({@code super.saveAdditional(tag)}, {@code blockEntity.load(tag)})
 *       get the extra {@code HolderLookup.Provider} argument from the context the helpers keep.</li>
 * </ol>
 * A call is only touched when no class of the mod declares the method on the way up from its receiver type: the mod's own methods keep their signatures.
 */
public final class Mc1201Migration {
    private static final String PACK_SERIALIZER_1192 = "org/kylebeep/legacyconnector/v1_19_2/migrate/PackMetadataSectionSerializer1192";

    private static final String CONTEXT = Mc1201Tables.HELPER_PACKAGE + "MigrateContext";
    private static final String PROVIDER = "net/minecraft/core/HolderLookup$Provider";
    private static final String HOLDER = "net/minecraft/core/Holder";
    private static final String RECIPE = "net/minecraft/world/item/crafting/Recipe";
    private static final String ABSTRACT_WIDGET = "net/minecraft/client/gui/components/AbstractWidget";
    private static final String LEGACY_WIDGET_NARRATION = "updateNarration";
    private static final String MODERN_WIDGET_NARRATION = "updateWidgetNarration";
    private static final String WIDGET_NARRATION_DESC =
            "(Lnet/minecraft/client/gui/narration/NarrationElementOutput;)V";

    /** What {@link #apply} did, per kind (for the report line). */
    static final class Counts {
        /** Super calls a superclass swap pointed at its stand-in, which declares the method: no call row applies to them. */
        final java.util.Set<AbstractInsnNode> standInSuperCalls = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int calls;
        int constructors;
        int fields;
        int bridges;
        int providerCalls;
        int widgetNarrationOverrides;
        /** Classes (names in this jar) generated as the 1.20.1-shaped {@code ItemPredicate} base of the jar's subclasses of it. */
        final java.util.Set<String> itemPredicateStandIns = new java.util.TreeSet<>();
        /** Classes (names in this jar) generated as the base of the jar's subclasses of 1.21.1 records ({@link RecordStandIns1165}), with the record. */
        final java.util.Map<String, String> recordStandIns = new java.util.TreeMap<>();
        /** The class being migrated and the static methods generated for method handles whose call rule rewrites the call in place (see redirectHandles). */
        ClassNode current;
        final java.util.List<MethodNode> trampolines = new java.util.ArrayList<>();

        int total() {
            return calls + constructors + fields + bridges + providerCalls
                    + widgetNarrationOverrides;
        }

        void add(Counts o) {
            calls += o.calls;
            constructors += o.constructors;
            fields += o.fields;
            bridges += o.bridges;
            providerCalls += o.providerCalls;
            widgetNarrationOverrides += o.widgetNarrationOverrides;
            itemPredicateStandIns.addAll(o.itemPredicateStandIns);
            recordStandIns.putAll(o.recordStandIns);
        }

        @Override
        public String toString() {
            return calls + " call(s) redirected to helpers, "
                    + widgetNarrationOverrides + " AbstractWidget narration override(s) renamed to updateWidgetNarration, "
                    + constructors + " constructor(s) made factory calls, "
                    + fields + " static field read(s) converted, "
                    + bridges + " bridge method(s) for changed overrides, "
                    + providerCalls + " call(s) given the registry provider";
        }
    }

    private Mc1201Migration() {}

    static Counts apply(ClassNode node, Mc1201Hierarchy h) {
        return apply(node, h, Mc1201Tables.get());
    }

    static Counts apply(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t) {
        Counts c = new Counts();
        renameWidgetNarrationOverride(node, h, c);
        renameOverrides(node, h, t, c);
        migratePoseEyeHeight(node, h, c);
        swapMobBucketSuper(node);
        swapPathPackSuper(node);
        swapChatSerializerSuper(node);
        swapBiomeSourceSuper(node);
        swapDamageSourceSuper(node, c);
        swapBehaviorSuper(node, c);
        swapLootContextSuper(node);
        swapProcessingRecipeSuper(node);
        swapItemPredicateSuper(node, c);
        String recordHost = node.superName;
        String recordStandIn = RecordStandIns1165.swapSuper(node);
        if (recordStandIn != null) c.recordStandIns.put(recordStandIn, recordHost);
        swapMinMaxBoundsSuper(node);
        renameBusConstant(node);
        keepAbstractOnlyInMethods(node, h);
        keepLayerReadOnlyInMethods(node, h);
        dropEmptySubscriber(node);
        clientExtensionsOffServer(node);
        // a switch over a class that is no enum any more: a value its table does not know takes the default branch
        c.calls += FormerEnumSwitch1201.apply(node, t);
        c.calls += WidenedStandInTests1201.apply(node, t);
        c.current = node;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            rewriteBody(m, h, t, c);
        }
        // a method reference that needs an in-place call rule (BucketItem::new) points at a generated static method now; its body is rewritten like any other
        for (int i = 0; i < c.trampolines.size(); i++) {
            MethodNode tramp = c.trampolines.get(i);
            node.methods.add(tramp);
            rewriteBody(tramp, h, t, c);
        }
        c.trampolines.clear();
        castBridgeReturns(node);
        // calls to methods 1.21.1 made protected, on objects that are not the caller's own class
        c.calls += ProtectedCalls1201.apply(node, h);
        c.current = null;
        compartmentSlots(node, h, c);
        addBridges(node, h, t, c);
        addDefaults(node, h, t, c);
        defaultSuperCalls(node, h, t, c);
        // an interface default that mixins of Forge custom ingredients override: a plain Ingredient asks its custom part first (IngredientMixins1201)
        c.calls += IngredientMixins1201.dispatch(node, h);
        // getClass() == Ingredient.class (a vanilla ingredient): a plain Ingredient carrying a custom part answers the part's class there only
        c.calls += IngredientClassCompare1201.apply(node);
        // a pose's own matrix handed to VertexBuffer.drawWithShader: the camera's rotation is in RenderSystem's model view there (LevelPose1201)
        c.calls += PoseDraw1201Pass.apply(node);
        // the pose of a level stage in a jar that fills the matrices of its own GL programs: with the rotation, and RenderSystem without it (StageModelView1201)
        c.calls += RawPose1201Pass.apply(node, h);
        // values whose 1.20.1 type implemented an interface they reach (Holder as Supplier, Reader/Writer as Function/BiConsumer): adapted
        c.calls += ValueAdapters1201.apply(node);
        // a mixin class names its target's supertypes only to compile against them: what it declares is merged into a 1.21.1 class that already has
        // the 1.21.1 behaviour, so the members that give a legacy subclass that behaviour must not be added there (the background gate of a mixin
        // extending Screen was merged into AbstractContainerScreen: no container screen drew its panel, vanilla's creative inventory included)
        if (isMixinClass(node)) return c;
        if ((node.access & Opcodes.ACC_INTERFACE) == 0) {
            addPackLocation(node, h, c);
            addScreenBackgroundGate(node, c);
            addOwnBackgroundBridge(node, h, c);
            addContainerBackgroundGate(node, h, c);
            addRecipeSerializerCodecs(node, c);
            addTriggerCodec(node, c);
            addInstanceValidate(node, c);
            addContainerItems(node, c);
            keepInventoryDefaults(node, h, c);
            addConditionCodec(node, c);
            addSerializerCodec(node, c);
        } else {
            addRecipeSerializerInterfaceCodecs(node, c);
        }
        return c;
    }

    static boolean isMixinClass(ClassNode node) {
        for (var list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list == null) continue;
            for (var a : list) if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(a.desc)) return true;
        }
        return false;
    }

    /**
     * A javac bridge method returns what the specific method returns, as its own (wider) return type. When that type is a 1.20.1 class the layer renamed to
     * a stand-in of the migrate package ({@code AbstractCriterionTriggerInstance} became {@code LegacyCriterionInstance}), the specific method may return a
     * vanilla class that extended it in 1.20.1 but does not extend the stand-in (a mod trigger extending {@code InventoryChangeTrigger} returns its
     * {@code TriggerInstance}): the class failed to verify. The bridge casts its result, so the class loads; a call through the bridge with such a value
     * fails there, as the value cannot serve as the stand-in.
     */
    static void castBridgeReturns(ClassNode node) {
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_BRIDGE) == 0 || m.instructions == null) continue;
            Type ret = Type.getReturnType(m.desc);
            if (ret.getSort() != Type.OBJECT || !ret.getInternalName().startsWith("org/kylebeep/legacyconnector/v1_20_1/migrate/")) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in.getOpcode() != Opcodes.ARETURN) continue;
                AbstractInsnNode prev = in.getPrevious();
                if (prev instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST && cast.desc.equals(ret.getInternalName())) continue;
                m.instructions.insertBefore(in, new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
            }
        }
    }

    /**
     * 1.20.1 widgets override NarratableEntry.updateNarration(output). In 1.21.1
     * AbstractWidget makes updateNarration final and delegates to the new
     * updateWidgetNarration hook. Preserve the mod's implementation under the
     * new hook name instead of removing it or leaving an abstract-method gap.
     */
    private static void renameWidgetNarrationOverride(ClassNode node, Mc1201Hierarchy hierarchy, Counts counts) {
        if (!hierarchy.isSubclassOf(node.name, ABSTRACT_WIDGET)) return;
        MethodNode legacy = declared(node, LEGACY_WIDGET_NARRATION, WIDGET_NARRATION_DESC);
        if (legacy == null) return;
        if ((legacy.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) {
            throw new IllegalStateException(
                    "Minecraft widget narration override has unexpected access flags in " + node.name);
        }
        if (declared(node, MODERN_WIDGET_NARRATION, WIDGET_NARRATION_DESC) != null) {
            throw new IllegalStateException(
                    "Both legacy and modern widget narration hooks are declared in " + node.name);
        }
        legacy.name = MODERN_WIDGET_NARRATION;
        counts.widgetNarrationOverrides++;
    }

    /**
     * 1.20.1's {@code Screen.render} drew no background: a screen asked for one by calling {@code renderBackground(GuiGraphics)} itself, and a screen that
     * did not (a custom main menu painting its own image first) got none. 1.21.1's {@code Screen.render} starts with {@code renderBackground}, which blurs
     * everything drawn so far and dims the world, so the mod's own picture, logo and splash text came out blurred or gone. A direct subclass of
     * {@code Screen} gets an override that only draws the background once the screen has asked for it (the explicit call, rewritten to
     * {@code ClientCompat.renderBackground}, records the request).
     */
    /**
     * The same for a container screen (a mod class right below a Minecraft container screen): 1.20.1's {@code AbstractContainerScreen.render} drew the
     * container's own background layer ({@code renderBg}) and no screen background; the dimming gradient came only from the screen's explicit
     * {@code renderBackground(GuiGraphics)}. 1.21.1's {@code render} starts with {@code renderBackground}, which draws the gradient and then {@code renderBg},
     * so a mod that draws its panel first and then calls {@code super.render} (as 1.16-1.20.1 code could) got the gradient laid over its panel.
     * The override draws the gradient only when the screen asks for it ({@code ClientCompat.renderBackground}, drawn right there, as 1.20.1 did),
     * and {@code renderBg} where {@code render} asks.
     *
     * <p>Below one of the game's own windows (a furnace of a mod that leaves {@code render} to {@code AbstractFurnaceScreen}) the game's {@code render} asked:
     * every container screen of 1.13.2 to 1.20.1 began it with {@code renderBackground}, only {@code AbstractContainerScreen} and
     * {@code EffectRenderingInventoryScreen} did not. 1.21.1 dropped those calls, so there the override draws the gradient as well.
     */
    private static void addContainerBackgroundGate(ClassNode node, Mc1201Hierarchy h, Counts c) {
        String container = "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";
        if (node.superName == null || !node.superName.startsWith("net/minecraft/")) return;
        if (!node.superName.equals(container) && !h.isSubclassOf(node.superName, container)) return;
        String desc = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
        if (declared(node, "renderBackground", desc) != null) return;
        String compat = "org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "renderBackground", desc, null, null);
        LabelNode layer = new LabelNode();
        InsnList gradient = new InsnList();
        gradient.add(new VarInsnNode(Opcodes.ALOAD, 0));
        gradient.add(new VarInsnNode(Opcodes.ALOAD, 1));
        gradient.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "renderTransparentBackground", "(Lnet/minecraft/client/gui/GuiGraphics;)V", false));
        boolean gameAsked = !node.superName.equals(container) && !node.superName.equals("net/minecraft/client/gui/screens/inventory/EffectRenderingInventoryScreen");
        // the window's own render called renderBackground(graphics): a subclass's override of it draws the background
        if (gameAsked) {
            ownBackgroundElse(m.instructions, layer);
            m.instructions.add(gradient);
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, compat, "backgroundDrawingNow", "()Z", false));
        m.instructions.add(new JumpInsnNode(Opcodes.IFEQ, layer));
        if (!gameAsked) m.instructions.add(gradient);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.instructions.add(layer);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 4));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 3));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "renderBg", "(Lnet/minecraft/client/gui/GuiGraphics;FII)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 5;
        m.maxLocals = 5;
        node.methods.add(m);
        c.bridges++;
    }

    /** Jumps to {@code drawn} when the screen's own 1.20.1 {@code renderBackground(GuiGraphics)} has just run ({@code ClientCompat.ownOldBackground}). */
    private static void ownBackgroundElse(InsnList code, LabelNode drawn) {
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat", "ownOldBackground",
                "(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/GuiGraphics;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFNE, drawn));
    }

    /**
     * The game's screens (container windows aside) whose 1.20.1 {@code render} called {@code renderBackground(GuiGraphics)} on itself, under their
     * 1.21.1 names; their subclasses count too. Read from the 1.20.1 client: every {@code Screen} whose render (or the options screens'
     * {@code basicListRender}) calls it. 1.21.1's screens reach the background through {@code Screen.render}'s four-argument method only.
     */
    private static final List<String> SCREENS_ASKING_FOR_BACKGROUND = java.util.stream.Stream.of("AlertScreen", "BackupConfirmScreen", "ConfirmScreen",
            "ConnectScreen", "CreateFlatWorldScreen", "CreditsAndAttributionScreen", "DatapackLoadFailureScreen", "DemoIntroScreen",
            "DirectJoinServerScreen", "DisconnectedScreen", "EditServerScreen", "GenericWaitingScreen", "LevelLoadingScreen", "NoticeWithLinkScreen", "OutOfMemoryScreen",
            "PauseScreen", "PresetFlatWorldScreen", "ProgressScreen", "ShareToLanScreen", "achievement/StatsScreen", "advancements/AdvancementsScreen",
            "inventory/AbstractCommandBlockEditScreen", "inventory/AbstractSignEditScreen", "inventory/BookEditScreen", "inventory/BookViewScreen",
            "inventory/JigsawBlockEditScreen", "inventory/StructureBlockEditScreen", "multiplayer/JoinMultiplayerScreen", "options/AccessibilityOptionsScreen",
            "options/ChatOptionsScreen", "options/MouseSettingsScreen", "options/OnlineOptionsScreen", "options/OptionsScreen",
            "options/SkinCustomizationScreen", "options/SoundOptionsScreen", "options/VideoSettingsScreen", "options/controls/ControlsScreen",
            "options/controls/KeyBindsScreen", "reporting/ChatReportScreen", "reporting/ChatSelectionScreen", "reporting/ReportReasonSelectionScreen",
            "social/SocialInteractionsScreen", "worldselection/ConfirmExperimentalFeaturesScreen", "worldselection/CreateWorldScreen",
            "worldselection/EditWorldScreen", "worldselection/ExperimentsScreen", "worldselection/OptimizeWorldScreen")
            .map(name -> "net/minecraft/client/gui/screens/" + name).toList();

    /**
     * A mod class right below one of {@link #SCREENS_ASKING_FOR_BACKGROUND} (or below a game subclass of one): the four-argument method runs the
     * screen's own {@code renderBackground(GuiGraphics)} when it, or a subclass, has one, else the game's as before.
     */
    private static void addOwnBackgroundBridge(ClassNode node, Mc1201Hierarchy h, Counts c) {
        String sup = node.superName;
        if (sup == null || !sup.startsWith("net/minecraft/")) return;
        if (SCREENS_ASKING_FOR_BACKGROUND.stream().noneMatch(screen -> sup.equals(screen) || h.isSubclassOf(sup, screen))) return;
        String desc = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
        if (declared(node, "renderBackground", desc) != null) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "renderBackground", desc, null, null);
        LabelNode drawn = new LabelNode();
        ownBackgroundElse(m.instructions, drawn);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 3));
        m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 4));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, sup, "renderBackground", desc, false));
        m.instructions.add(drawn);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 5;
        m.maxLocals = 5;
        node.methods.add(m);
        c.bridges++;
    }

    private static void addScreenBackgroundGate(ClassNode node, Counts c) {
        if (!"net/minecraft/client/gui/screens/Screen".equals(node.superName)) return;
        String desc = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
        if (declared(node, "renderBackground", desc) != null) return;
        String compat = "org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "renderBackground", desc, null, null);
        LabelNode skip = new LabelNode();
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, compat, "backgroundRequested", "(Lnet/minecraft/client/gui/screens/Screen;)Z", false));
        m.instructions.add(new JumpInsnNode(Opcodes.IFEQ, skip));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 3));
        m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 4));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/client/gui/screens/Screen", "renderBackground", desc, false));
        m.instructions.add(skip);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 5;
        m.maxLocals = 5;
        node.methods.add(m);
        c.bridges++;
    }

    /**
     * A class implementing {@code PackResources} the 1.20.1 way names itself with {@code packId()}; 1.21.1 asks every pack for its
     * {@code location()} (the server calls it for each data pack when a player joins), so one built from the pack id is added. The interface may also
     * come through one of the mod's own interfaces (KubeJS's {@code ExportablePackResources}); the first class of the chain that implements it gets the
     * method.
     */
    private static void addPackLocation(ClassNode node, Mc1201Hierarchy h, Counts c) {
        String pack = "net/minecraft/server/packs/PackResources";
        if (node.interfaces == null || (node.access & Opcodes.ACC_INTERFACE) != 0) return;
        boolean implementsPack = false;
        for (String i : node.interfaces) if (i.equals(pack) || h.isSubclassOf(i, pack)) implementsPack = true;
        if (!implementsPack) return;
        String desc = "()Lnet/minecraft/server/packs/PackLocationInfo;";
        if (declared(node, "location", desc) != null) return;
        // a Minecraft pack class above it (PathPackResources) brings its own location
        if (node.superName != null && !"java/lang/Object".equals(node.superName) && h.isSubclassOf(node.superName, pack)) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "location", desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Mc1201Tables.HELPER_PACKAGE + "MiscCompat", "packLocation",
                "(Ljava/lang/Object;)Lnet/minecraft/server/packs/PackLocationInfo;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        c.bridges++;
    }

    /** A recipe condition written for 1.20.1 ({@code getID()} and {@code test}) lacks the {@code codec()} of 1.21.1: the codec of the serializer registered under its id. */
    /**
     * A class implementing {@code EntityDataSerializer} with the 1.20.1 methods {@code write(FriendlyByteBuf, T)} / {@code read(FriendlyByteBuf)} gets the
     * {@code codec()} 1.21.1 asks for: a stream codec that calls those two methods on the object (see {@code MiscCompat.serializerCodec}).
     */
    private static void addSerializerCodec(ClassNode node, Counts c) {
        if (node.interfaces == null || node.interfaces.stream().noneMatch(i -> i.startsWith("net/minecraft/network/syncher/EntityDataSerializer"))) return;
        String desc = "()Lnet/minecraft/network/codec/StreamCodec;";
        if (declared(node, "codec", desc) != null) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "codec", desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat", "serializerCodec",
                "(Ljava/lang/Object;)Lnet/minecraft/network/codec/StreamCodec;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        c.bridges++;
    }

    private static void addConditionCodec(ClassNode node, Counts c) {
        if (node.interfaces == null || !node.interfaces.contains("net/neoforged/neoforge/common/conditions/ICondition")) return;
        String desc = "()Lcom/mojang/serialization/MapCodec;";
        if (declared(node, "codec", desc) != null) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "codec", desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        if (declared(node, "getID", "()Lnet/minecraft/resources/ResourceLocation;") != null) {
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getID", "()Lnet/minecraft/resources/ResourceLocation;", false));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/CraftingHelper", "conditionCodecOf",
                    "(Lnet/minecraft/resources/ResourceLocation;)Lcom/mojang/serialization/MapCodec;", false));
        } else {
            // an abstract condition base leaves getID() to its subclasses: 1.21.1's ICondition has no such method, so the name cannot link from here
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/CraftingHelper",
                    "conditionCodecOfCondition", "(Ljava/lang/Object;)Lcom/mojang/serialization/MapCodec;", false));
        }
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        c.bridges++;
    }

    /**
     * 1.21.1's {@code BaseContainerBlockEntity} has two abstract methods 1.20.1's lacked, {@code getItems()} and {@code setItems(NonNullList)} (the base class now
     * reads and writes the stack list for item components). A block entity that extends it directly and implements {@code Container} itself gets both, answered
     * by {@code ContainerItemsCompat} through the mod's own {@code getContainerSize/getItem/setItem}.
     */
    private static void addContainerItems(ClassNode node, Counts c) {
        if (!"net/minecraft/world/level/block/entity/BaseContainerBlockEntity".equals(node.superName)) return;
        String helper = Mc1201Tables.HELPER_PACKAGE + "ContainerItemsCompat";
        if (declared(node, "getItems", "()Lnet/minecraft/core/NonNullList;") == null) {
            MethodNode m = new MethodNode(Opcodes.ACC_PROTECTED, "getItems", "()Lnet/minecraft/core/NonNullList;", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "items", "(Ljava/lang/Object;)Lnet/minecraft/core/NonNullList;", false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            node.methods.add(m);
            c.bridges++;
        }
        if (declared(node, "setItems", "(Lnet/minecraft/core/NonNullList;)V") == null) {
            MethodNode m = new MethodNode(Opcodes.ACC_PROTECTED, "setItems", "(Lnet/minecraft/core/NonNullList;)V", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "setItems", "(Ljava/lang/Object;Lnet/minecraft/core/NonNullList;)V", false));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 2;
            m.maxLocals = 2;
            node.methods.add(m);
            c.bridges++;
        }
    }

    /** The {@code Container} methods 1.21.1's {@code BaseContainerBlockEntity} answers itself, from {@code getItems()}. */
    private static final String[][] CONTAINER_METHODS = {
            {"isEmpty", "()Z"}, {"getItem", "(I)Lnet/minecraft/world/item/ItemStack;"}, {"removeItem", "(II)Lnet/minecraft/world/item/ItemStack;"},
            {"removeItemNoUpdate", "(I)Lnet/minecraft/world/item/ItemStack;"}, {"setItem", "(ILnet/minecraft/world/item/ItemStack;)V"},
            {"clearContent", "()V"}, {"stillValid", "(Lnet/minecraft/world/entity/player/Player;)Z"}};

    /**
     * A block entity whose {@code Container} methods are defaults of an interface of its own (a delegated inventory): 1.21.1's base class has methods of
     * those names, which Java prefers to any default, and they ask {@code getItems()} - the view of the container, so the two called each other until the
     * stack ran out. The class gets the methods, calling the default it used in 1.20.1.
     */
    static void keepInventoryDefaults(ClassNode node, Mc1201Hierarchy h, Counts c) {
        String base = "net/minecraft/world/level/block/entity/BaseContainerBlockEntity";
        if (node.interfaces == null || node.interfaces.isEmpty()) return;
        List<ClassNode> chain = new ArrayList<>(List.of(node));
        String parent = node.superName;
        for (ClassNode up; parent != null && !base.equals(parent) && (up = h.modClass(parent)) != null; parent = up.superName) chain.add(up);
        if (!base.equals(parent)) return;
        for (String[] method : CONTAINER_METHODS) {
            if (chain.stream().anyMatch(n -> declared(n, method[0], method[1]) != null)) continue;
            for (String direct : node.interfaces) {
                if (!hasDefault(direct, method[0], method[1], h)) continue;
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method[0], method[1], null, null);
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                int slot = 1;
                for (org.objectweb.asm.Type type : org.objectweb.asm.Type.getArgumentTypes(method[1])) {
                    m.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), slot));
                    slot += type.getSize();
                }
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, direct, method[0], method[1], true));
                m.instructions.add(new InsnNode(org.objectweb.asm.Type.getReturnType(method[1]).getOpcode(Opcodes.IRETURN)));
                m.maxStack = slot;
                m.maxLocals = slot;
                node.methods.add(m);
                c.bridges++;
                break;
            }
        }
    }

    private static boolean hasDefault(String name, String method, String desc, Mc1201Hierarchy h) {
        ClassNode itf = h.modClass(name);
        if (itf == null) return false;
        MethodNode own = declared(itf, method, desc);
        if (own != null) return (own.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0;
        return itf.interfaces != null && itf.interfaces.stream().anyMatch(up -> hasDefault(up, method, desc, h));
    }

    /** A class that implements {@code CriterionTriggerInstance} itself (not through {@code AbstractCriterionTriggerInstance}) lacks 1.21.1's abstract {@code validate(CriterionValidator)}: nothing to validate. */
    private static void addInstanceValidate(ClassNode node, Counts c) {
        if (node.interfaces == null || !node.interfaces.contains("net/minecraft/advancements/CriterionTriggerInstance")) return;
        String desc = "(Lnet/minecraft/advancements/critereon/CriterionValidator;)V";
        if (declared(node, "validate", desc) != null) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "validate", desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 0;
        m.maxLocals = 2;
        node.methods.add(m);
        c.bridges++;
    }

    /** A class that implements {@code CriterionTrigger} itself (no {@code SimpleCriterionTrigger} base) lacks the {@code codec()} of 1.21.1: it reads the legacy instance. */
    private static void addTriggerCodec(ClassNode node, Counts c) {
        if (node.interfaces == null || !node.interfaces.contains("net/minecraft/advancements/CriterionTrigger")) return;
        String desc = "()Lcom/mojang/serialization/Codec;";
        if (declared(node, "codec", desc) != null) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "codec", desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Mc1201Tables.HELPER_PACKAGE + "CritCompat", "directCodec", "(Ljava/lang/Object;)Lcom/mojang/serialization/Codec;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        c.bridges++;
    }

    /**
     * A recipe serializer written for 1.20.1 ({@code fromJson}/{@code fromNetwork}/{@code toNetwork}) lacks the {@code codec()} and {@code streamCodec()} of 1.21.1:
     * the class gets both, answered by {@code RecipeCompat} from the legacy methods.
     */
    /**
     * A mod's own interface that extends {@code RecipeSerializer} and gives its legacy methods as defaults (Patchouli's {@code BookRecipeSerializer}: the
     * serializer classes implementing it declare none of {@code fromJson}/{@code fromNetwork} themselves, so they get no codec of their own and the game's
     * abstract {@code codec()} throws {@code AbstractMethodError}): the interface gets {@code codec()} and {@code streamCodec()} as default methods,
     * answered by {@code RecipeCompat} like a class's (which finds the interface's default legacy methods).
     */
    static void addRecipeSerializerInterfaceCodecs(ClassNode node, Counts c) {
        if (node.interfaces == null || !node.interfaces.contains("net/minecraft/world/item/crafting/RecipeSerializer")) return;
        boolean legacyDefaults = node.methods.stream().anyMatch(m -> (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0
                && (m.name.equals("fromJson") && m.desc.startsWith("(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)L")
                    || m.name.equals("fromNetwork") && m.desc.startsWith("(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)")));
        if (!legacyDefaults) return;
        addRecipeSerializerCodecMethods(node, c);
    }

    private static void addRecipeSerializerCodecs(ClassNode node, Counts c) {
        if (declared(node, "fromNetwork", "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraft/world/item/crafting/Recipe;") == null
                && node.methods.stream().noneMatch(m -> m.name.equals("fromNetwork") && m.desc.startsWith("(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)"))
                // a serializer that only has fromJson of its own and inherits fromNetwork/toNetwork as defaults of a mod interface (Mantle's LoggingRecipeSerializer)
                && node.methods.stream().noneMatch(m -> m.name.equals("fromJson") && m.desc.startsWith("(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)L"))) return;
        addRecipeSerializerCodecMethods(node, c);
    }

    private static void addRecipeSerializerCodecMethods(ClassNode node, Counts c) {
        String helper = Mc1201Tables.HELPER_PACKAGE + "RecipeCompat";
        String[][] adds = {{"codec", "()Lcom/mojang/serialization/MapCodec;", "(Ljava/lang/Object;)Lcom/mojang/serialization/MapCodec;"},
                {"streamCodec", "()Lnet/minecraft/network/codec/StreamCodec;", "(Ljava/lang/Object;)Lnet/minecraft/network/codec/StreamCodec;"}};
        for (String[] a : adds) {
            if (declared(node, a[0], a[1]) != null) continue;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, a[0], a[1], null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, a[0], a[2], false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            node.methods.add(m);
            c.bridges++;
        }
    }

    /** The 1.21.1 type interfaces whose single {@code codec()} returns a {@code MapCodec} (it was a {@code Codec} in 1.20.1: a lambda {@code () -> CODEC} implements them). */
    private static final java.util.Set<String> MAP_CODEC_TYPES = java.util.Set.of(
            "net/minecraft/world/level/levelgen/structure/StructureType",
            "net/minecraft/world/level/levelgen/structure/pools/StructurePoolElementType",
            "net/minecraft/world/level/levelgen/blockpredicates/BlockPredicateType",
            "net/minecraft/world/level/levelgen/structure/placement/StructurePlacementType",
            "net/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessorType",
            "net/minecraft/world/level/levelgen/structure/templatesystem/RuleTestType",
            "net/minecraft/world/level/levelgen/structure/templatesystem/PosRuleTestType",
            "net/minecraft/world/level/levelgen/structure/templatesystem/rule/blockentity/RuleBlockEntityModifierType",
            "net/minecraft/world/level/levelgen/placement/PlacementModifierType",
            "net/minecraft/world/level/levelgen/feature/featuresize/FeatureSizeType",
            "net/minecraft/world/level/levelgen/feature/foliageplacers/FoliagePlacerType",
            "net/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProviderType",
            "net/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacerType",
            "net/minecraft/util/valueproviders/IntProviderType",
            "net/minecraft/util/valueproviders/FloatProviderType",
            "net/minecraft/world/level/levelgen/heightproviders/HeightProviderType");

    /**
     * {@code StructureType<S> type = () -> CODEC}: the lambda is built as a {@code Supplier} of the old codec instead, and a helper makes the interface
     * (via a proxy) whose {@code codec()} converts it to the {@code MapCodec} 1.21.1 asks for.
     */
    private static boolean codecLambda(MethodNode m, org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
        if (!d.name.equals("codec") || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || d.bsmArgs.length < 3
                || !(d.bsmArgs[0] instanceof Type sam) || !sam.getDescriptor().equals("()Lcom/mojang/serialization/Codec;")) return false;
        Type made = Type.getReturnType(d.desc);
        if (made.getSort() != Type.OBJECT || !MAP_CODEC_TYPES.contains(made.getInternalName())) return false;
        d.name = "get";
        d.desc = d.desc.substring(0, d.desc.indexOf(')') + 1) + "Ljava/util/function/Supplier;";   // captured arguments (a lambda over a codec parameter) stay
        d.bsmArgs[0] = Type.getMethodType("()Ljava/lang/Object;");
        d.bsmArgs[2] = Type.getMethodType("()Lcom/mojang/serialization/Codec;");
        InsnList after = new InsnList();
        after.add(new org.objectweb.asm.tree.LdcInsnNode(made));
        after.add(new InsnNode(Opcodes.SWAP));
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/EntityCompat", "codecTypeLambda",
                "(Ljava/lang/Class;Ljava/util/function/Supplier;)Ljava/lang/Object;", false));
        after.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, made.getInternalName()));
        m.instructions.insert(d, after);
        return true;
    }

    /**
     * A class extending {@code ItemPredicate} (a final record in 1.21.1; Mekanism's {@code CustomItemPredicate}, Apotheosis, Forbidden Arcanus): it extends the
     * stand-in {@code LegacyItemPredicate} instead, whose constructors are the 1.20.1 ones ({@code ()} and the eight parts) and whose {@code test} asks the
     * mod's {@code matches}. The superclass constructor calls follow.
     */
    private static void swapItemPredicateSuper(ClassNode node, Counts counts) {
        final String pred = "net/minecraft/advancements/critereon/ItemPredicate";
        if (!pred.equals(node.superName)) return;
        // the stand-in cannot be compiled into the layer (javac refuses to extend the record): it is generated into the jar, in the package of the first subclass
        int slash = node.name.lastIndexOf('/');
        String standIn = (slash < 0 ? "" : node.name.substring(0, slash + 1)) + "$LegacyItemPredicate";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(pred) && call.name.equals("<init>")) {
                    call.owner = standIn;
                }
            }
        }
        node.superName = standIn;
        counts.itemPredicateStandIns.add(standIn);
    }

    /**
     * A class extending {@code MinMaxBounds} (an abstract class in 1.20.1, an interface in 1.21.1: a range of its own number type for an advancement
     * trigger): it extends the stand-in {@code LegacyMinMaxBounds}, which has the 1.20.1 fields, constructor and static helpers and implements the
     * 1.21.1 interface, instead. The superclass constructor calls follow; calls of the inherited static helpers resolve through the new superclass.
     */
    private static void swapMinMaxBoundsSuper(ClassNode node) {
        final String bounds = "net/minecraft/advancements/critereon/MinMaxBounds";
        final String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMinMaxBounds";
        if (!bounds.equals(node.superName)) return;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(bounds) && call.name.equals("<init>")) {
                    call.owner = standIn;
                    call.itf = false;
                }
            }
        }
        node.superName = standIn;
    }

    /**
     * A class extending Create's {@code ProcessingRecipe} (an addon's own machine recipe; Create 6 renamed the 1.20.1 class to {@code StandardProcessingRecipe} and
     * made {@code ProcessingRecipe} a generic base with no id): it extends the stand-in {@code LegacyProcessingRecipe}, which has the 1.20.1 constructor and
     * {@code rollResults()}, instead; the superclass constructor call follows. Not when the pack's 1.20.1 Create jar is the fallback library: then the
     * old base classes are there and the stand-ins (built on Create 6's classes) are not usable.
     */
    private static void swapProcessingRecipeSuper(ClassNode node) {
        final String pkg = "com/simibubi/create/content/processing/recipe/";
        final String mig = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
        if (Mc1201Tables.ofFallbackLibrary(pkg)) return;
        String standIn, ctorDesc;
        // the pack translates Create itself (no Create 6 installed): its classes and its addons keep Create's own recipe base
        if (Mc1201Tables.ofFallbackLibrary(pkg)) return;
        swapNewProcessingSerializer(node, pkg, mig);
        if ((pkg + "ProcessingRecipe").equals(node.superName)) {
            standIn = mig + "LegacyProcessingRecipe";
            ctorDesc = "(Lcom/simibubi/create/foundation/recipe/IRecipeTypeInfo;L" + pkg + "ProcessingRecipeParams;)V";
        } else if ((pkg + "ProcessingRecipeParams").equals(node.superName) || (pkg + "ProcessingRecipeBuilder$ProcessingRecipeParams").equals(node.superName)) {
            standIn = mig + "LegacyProcessingRecipeParams";
            ctorDesc = "(Lnet/minecraft/resources/ResourceLocation;)V";
        } else if ((pkg + "StandardProcessingRecipe$Serializer").equals(node.superName) || (pkg + "ProcessingRecipeSerializer").equals(node.superName)) {
            standIn = mig + "LegacyProcessingRecipeSerializer";
            ctorDesc = "(L" + pkg + "StandardProcessingRecipe$Factory;)V";
        } else {
            return;
        }
        String base = node.superName;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(base)) {
                    call.owner = standIn;
                    if (call.name.equals("<init>")) call.desc = ctorDesc;   // other super calls (writeToJson...) keep the descriptor the stand-in declares
                }
            }
        }
        node.superName = standIn;
    }

    /**
     * {@code new ProcessingRecipeSerializer<>(factory)} (also as a constructor reference): an addon makes one for each recipe class of its own. Create 6's
     * serializer knows the standard fields only; the layer's also lets the recipe class read and write its own ({@code readAdditional}).
     */
    private static void swapNewProcessingSerializer(ClassNode node, String pkg, String mig) {
        String standIn = mig + "LegacyProcessingRecipeSerializer", desc = "(L" + pkg + "StandardProcessingRecipe$Factory;)V";
        java.util.Set<String> names = java.util.Set.of(pkg + "ProcessingRecipeSerializer", pkg + "StandardProcessingRecipe$Serializer");
        for (MethodNode m : node.methods) {
            // the superclass constructor call of a subclass is not one of these: swapProcessingRecipeSuper moves it
            boolean made = false;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in.getOpcode() == Opcodes.NEW && names.contains(((org.objectweb.asm.tree.TypeInsnNode) in).desc)) {
                    ((org.objectweb.asm.tree.TypeInsnNode) in).desc = standIn;
                    made = true;
                } else if (made && in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && names.contains(call.owner)) {
                    call.owner = standIn;
                    call.desc = desc;
                } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof org.objectweb.asm.Handle h && h.getTag() == Opcodes.H_NEWINVOKESPECIAL && names.contains(h.getOwner())) {
                            indy.bsmArgs[i] = new org.objectweb.asm.Handle(Opcodes.H_NEWINVOKESPECIAL, standIn, "<init>", desc, false);
                        }
                    }
                }
            }
        }
    }

    /**
     * A class extending the 1.20.1/1.19.2 chat {@code Component.Serializer} or {@code Style.Serializer}, which were Gson adapters then (a mod's own text
     * adapter that writes extra component kinds and hands the rest to the base): in 1.21.1 both only hold codecs and static methods, so Gson refuses the
     * object. Such a class extends the layer's adapter for that type instead, which reads and writes through the 1.21.1 codecs; the mod's own
     * {@code serialize}/{@code deserialize} overrides still win, and its superclass calls follow.
     */
    private static void swapChatSerializerSuper(ClassNode node) {
        final String mig = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyComponentSerializer";
        String standIn;
        if ("net/minecraft/network/chat/Component$Serializer".equals(node.superName)) standIn = mig;
        else if ("net/minecraft/network/chat/Style$Serializer".equals(node.superName)) standIn = mig + "$StyleAdapter";
        else return;
        String base = node.superName;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(base)) call.owner = standIn;
            }
        }
        node.superName = standIn;
    }

    /**
     * A class extending {@code PathPackResources} and calling the 1.20.1 constructor {@code (String, Path, boolean)} (LDLib's {@code CustomResourcePack}):
     * it extends the stand-in {@code LegacyPathPackResources}, which has that constructor, instead.
     */
    private static void swapPathPackSuper(ClassNode node) {
        final String pack = "net/minecraft/server/packs/PathPackResources";
        final String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPathPackResources";
        final String desc = "(Ljava/lang/String;Ljava/nio/file/Path;Z)V";
        if (!pack.equals(node.superName)) return;
        boolean swapped = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(pack) && call.name.equals("<init>") && call.desc.equals(desc)) {
                    call.owner = standIn;
                    swapped = true;
                }
            }
        }
        if (swapped) node.superName = standIn;
    }

    /**
     * A class extending {@code BiomeSource} and calling its 1.19.2/1.18.2 constructor {@code (Stream)} or {@code (List)} of possible biomes (Blue Skies):
     * it extends the stand-in {@code LegacyBiomeSource}, which has those constructors and answers 1.19.4's {@code collectPossibleBiomes()} from them.
     */
    static void swapBiomeSourceSuper(ClassNode node) {
        final String source = "net/minecraft/world/level/biome/BiomeSource";
        final String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyBiomeSource";
        if (!source.equals(node.superName)) return;
        boolean swapped = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(source) && call.name.equals("<init>")
                        && (call.desc.equals("(Ljava/util/stream/Stream;)V") || call.desc.equals("(Ljava/util/List;)V"))) {
                    call.owner = standIn;
                    swapped = true;
                }
            }
        }
        if (swapped) node.superName = standIn;
    }

    /**
     * A class extending {@code DamageSource} and calling its 1.19.2 constructor {@code (String msgId)} (Twilight-style "excluded entity" sources made in a
     * static field while the mod loads): it extends the stand-in {@code LegacyDamageSource1192}, which has that constructor, instead. Its type is then
     * looked up per use like every other legacy source (the generated {@code damage_type} of its id once a world exists): with {@code super(holder)}
     * the type was fixed when the class initialised, before any world, as an unregistered type that a damage packet cannot send.
     */
    private static void swapDamageSourceSuper(ClassNode node, Counts counts) {
        final String source = "net/minecraft/world/damagesource/DamageSource";
        final String standIn = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyDamageSource1192";
        if (!source.equals(node.superName)) return;
        boolean legacy = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(source) && call.name.equals("<init>")
                        && call.desc.equals("(Ljava/lang/String;)V")) {
                    legacy = true;
                }
            }
        }
        if (!legacy) return;
        // every super call goes to the stand-in, which declares the 1.19.2 builder and flag methods itself, and keeps no call row: through the static
        // rows of DamageSource a super.bypassArmor() inside the mod's own bypassArmor() override would call the override again and never return
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(source)) {
                    call.owner = standIn;
                    if (!call.name.equals("<init>")) counts.standInSuperCalls.add(call);
                }
            }
        }
        node.superName = standIn;
    }

    /** The brain behaviors 1.19.3 (and before it) left as factories, which a mod's subclass extends: factory class to the stand-in with its old shape. */
    static final java.util.Map<String, String> FORMER_BEHAVIORS = java.util.Map.of(
            "net/minecraft/world/entity/ai/behavior/RandomStroll", "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyRandomStroll1192",
            "net/minecraft/world/entity/ai/behavior/SetWalkTargetFromLookTarget",
            "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacySetWalkTargetFromLookTarget1192",
            "net/minecraft/world/entity/ai/behavior/DoNothing", "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyDoNothing1192",
            "net/minecraft/world/entity/ai/behavior/AcquirePoi", "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyAcquirePoi1192",
            "net/minecraft/world/entity/ai/behavior/ValidateNearbyPoi", "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyValidateNearbyPoi1192");

    /**
     * A class extending a behavior that is a factory today (a villager mod's stroll, wait or point-of-interest task): it extends the stand-in, a
     * {@code Behavior} with the old constructors and methods; its super calls follow. Only the superclass: {@code new RandomStroll(..)} elsewhere
     * stays with the constructor rows of {@code mc-calls.tsv}.
     */
    static void swapBehaviorSuper(ClassNode node, Counts counts) {
        String factory = node.superName;
        String standIn = factory == null ? null : FORMER_BEHAVIORS.get(factory);
        if (standIn == null) return;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                // no behavior had a constructor without arguments: for this mod's version the class was a holder of static methods as it is today
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(factory) && call.desc.equals("()V")) return;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(factory)) {
                    call.owner = standIn;
                    if (!call.name.equals("<init>")) counts.standInSuperCalls.add(call);
                } else if (in instanceof FieldInsnNode field && field.owner.equals(factory) && field.getOpcode() != Opcodes.GETSTATIC) {
                    field.owner = standIn;
                }
            }
        }
        node.superName = standIn;
    }

    /**
     * A class extending {@code LootContext} and calling its 1.19.2 constructor {@code (random, luck, level, tables, conditions, params, dynamicDrops)}
     * (a recipe viewer's random context, made without a level): it extends the stand-in {@code LegacyLootContext1192}, which has that constructor.
     */
    private static void swapLootContextSuper(ClassNode node) {
        final String context = "net/minecraft/world/level/storage/loot/LootContext";
        final String standIn = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyLootContext1192";
        final String desc = "(Lnet/minecraft/util/RandomSource;FLnet/minecraft/server/level/ServerLevel;Ljava/util/function/Function;Ljava/util/function/Function;Ljava/util/Map;Ljava/util/Map;)V";
        if (!context.equals(node.superName)) return;
        boolean swapped = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(context) && call.name.equals("<init>")
                        && call.desc.equals(desc)) {
                    call.owner = standIn;
                    swapped = true;
                }
            }
        }
        if (swapped) node.superName = standIn;
    }

    /**
     * A bucket class extending {@code MobBucketItem} and calling the 1.20.1 supplier constructor (Aquaculture's fish bucket): it extends the stand-in
     * {@code LegacyMobBucketItem}, which has that constructor, instead.
     */
    private static void swapMobBucketSuper(ClassNode node) {
        final String mob = "net/minecraft/world/item/MobBucketItem";
        final String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMobBucketItem";
        final String desc = "(Ljava/util/function/Supplier;Ljava/util/function/Supplier;Ljava/util/function/Supplier;Lnet/minecraft/world/item/Item$Properties;)V";
        if (!mob.equals(node.superName)) return;
        boolean swapped = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(mob) && call.name.equals("<init>") && call.desc.equals(desc)) {
                    call.owner = standIn;
                    swapped = true;
                }
            }
        }
        if (swapped) node.superName = standIn;
    }

    /**
     * {@code @Mod.EventBusSubscriber(bus = Bus.FORGE)}: the enum constant is {@code GAME} in NeoForge 21.1 (FML would fail with "No enum constant FORGE" while
     * scanning); the default (no value) needs nothing.
     */
    private static void renameBusConstant(ClassNode node) {
        if (node.visibleAnnotations == null) return;
        for (var a : node.visibleAnnotations) {
            if (!a.desc.equals("Lnet/neoforged/fml/common/EventBusSubscriber;") || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if (a.values.get(i + 1) instanceof String[] e && e.length == 2 && e[0].equals("Lnet/neoforged/fml/common/EventBusSubscriber$Bus;") && e[1].equals("FORGE")) {
                    a.values.set(i + 1, new String[] {e[0], "GAME"});
                }
            }
        }
    }

    /** NeoForge's client extension interfaces: a default method of each needs a client class to verify. */
    private static final Set<String> CLIENT_EXTENSIONS = Set.of("net/neoforged/neoforge/client/extensions/common/IClientItemExtensions",
            "net/neoforged/neoforge/client/extensions/common/IClientBlockExtensions", "net/neoforged/neoforge/client/extensions/common/IClientFluidTypeExtensions",
            "net/neoforged/neoforge/client/extensions/common/IClientMobEffectExtensions");

    /**
     * A class that is itself a client extension object ({@code class ArmorItem implements IItemRenderProperties}) keeps the interface on the client only
     * ({@code @OnlyIn(value = CLIENT, _interface = ...)}, which FML's dist cleaner applies). The JVM links a class's interfaces with it, and verifying
     * {@code IClientItemExtensions.getGenericArmorModel} (a {@code HumanoidModel} returned as a {@code Model}) loads a client class: on a dedicated
     * server the item's class could not be loaded, and the mod's item class died with it (Ice and Fire registered no item).
     */
    static void clientExtensionsOffServer(ClassNode node) {
        List<AnnotationNode> marks = new ArrayList<>();
        for (String itf : node.interfaces) {
            if (!CLIENT_EXTENSIONS.contains(itf)) continue;
            AnnotationNode mark = new AnnotationNode("Lnet/neoforged/api/distmarker/OnlyIn;");
            mark.values = new ArrayList<>(List.of("value", new String[] {"Lnet/neoforged/api/distmarker/Dist;", "CLIENT"}, "_interface", Type.getObjectType(itf)));
            marks.add(mark);
        }
        if (marks.isEmpty()) return;
        if (node.visibleAnnotations == null) node.visibleAnnotations = new ArrayList<>();
        // the class's own interface marks join them: one annotation type may stand on a class once, several go into its container
        for (var it = node.visibleAnnotations.iterator(); it.hasNext(); ) {
            AnnotationNode a = it.next();
            if (a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;")) {
                marks.add(a);
                it.remove();
            } else if (a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIns;") && a.values != null && a.values.size() == 2) {
                for (Object o : (List<?>) a.values.get(1)) marks.add((AnnotationNode) o);
                it.remove();
            }
        }
        if (marks.size() == 1) {
            node.visibleAnnotations.add(marks.get(0));
            return;
        }
        AnnotationNode all = new AnnotationNode("Lnet/neoforged/api/distmarker/OnlyIns;");
        all.values = new ArrayList<>(List.of("value", marks));
        node.visibleAnnotations.add(all);
    }

    /**
     * An abstract method marked {@code @OnlyIn(CLIENT)} (Vanimals' BaseMod.onClientSetup) is removed by the dist cleaner on a dedicated server, but the same class
     * still names it in a method reference ({@code addListener(this::onClientSetup)}), so its constructor died with NoSuchMethodError. An abstract method has no
     * code to keep off the server, so the marker goes. Not when its signature names a client-only class ({@code LayerDefinition constructLayerDefinition()}
     * of an interface): kept on a server, reading the methods of the type (the event bus does, for a subscriber class implementing it) loads that class
     * and fails, where Forge had removed the method. The same for a type that only leads to a client class ({@code GeoArmorRenderer<?> supplyRenderer()}: the
     * library's renderer extends {@code HumanoidModel}).
     */
    static void keepAbstractOnlyInMethods(ClassNode node, Mc1201Hierarchy h) {
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_ABSTRACT) == 0 || m.visibleAnnotations == null || !clientOnly(m) || namesClientClass(m) || signatureReachesClient(m, h)) continue;
            m.visibleAnnotations.removeIf(a -> a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;"));
        }
    }

    /**
     * A class that implements one of the layer's stand-ins for a vanilla type (an armor material: {@code LegacyArmorMaterial}) copied the old vanilla
     * {@code @OnlyIn(CLIENT)} of methods the client alone called then ({@code ArmorMaterial.getName}). The layer reads them on both sides to build the
     * 1.21.1 object, and the dist cleaner had removed them on a dedicated server (AbstractMethodError for every such armor). The marker goes from methods
     * whose signature names game and Java types only and whose code names no class that is or extends a client class; any other method keeps it. The code
     * counts with the class's own lambdas and private helpers it hands work to: a screen factory whose lambdas return a mod's client-only type
     * ({@code getScreenAddons}) keeps the marker, or the verifier loads that type with the class on a dedicated server, where Forge had removed the method
     * and its lambdas. An interface the migration itself adds to a class (bridge rows, {@link Mc1201Hierarchy#isLayerMarker}) does not make the class a
     * stand-in: an armor item that got {@code LegacyAttributeSource} lost the marker of its renderer factory in every subclass translated after it, and
     * the verifier then loaded the renderer, a client model, with the item class on a server.
     */
    static void keepLayerReadOnlyInMethods(ClassNode node, Mc1201Hierarchy h) {
        boolean marked = false;
        for (MethodNode m : node.methods) if (clientOnly(m)) marked = true;
        if (!marked || !reachesLayerType(node.name, h)) return;
        for (MethodNode m : node.methods) {
            if (!clientOnly(m) || (m.access & Opcodes.ACC_STATIC) != 0 || namesClientClass(m) || usesClientClass(m, h) || namesForeignClass(m)) continue;
            if (helpersNeedClient(node, m, h)) continue;
            m.visibleAnnotations.removeIf(a -> a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;"));
        }
    }

    /**
     * Whether the signature of {@code m} names a class of a mod or a library: it may be a client-only class (an item's
     * {@code @OnlyIn(CLIENT) CustomRenderer createItemRenderer()}, or GeckoLib's {@code GeoArmorRenderer} there), which the verifier loads with the class on a
     * server. The methods the layer reads ({@code ArmorMaterial.getName}) take and return game and Java types only.
     */
    private static boolean namesForeignClass(MethodNode m) {
        for (String t : signatureTypes(m)) {
            if (!t.startsWith("java/") && !t.startsWith("net/minecraft/") && !t.startsWith("com/mojang/") && !t.startsWith("net/neoforged/")
                    && !t.startsWith("com/google/") && !t.startsWith("org/kylebeep/legacyconnector/")) return true;
        }
        return false;
    }

    /**
     * Whether a private method or lambda of {@code node} that {@code m} calls or takes a handle of (and so on, transitively) names a client class or a
     * class of a mod or a library (a client-only interface of another jar) in its signature, or a client class in its code.
     */
    private static boolean helpersNeedClient(ClassNode node, MethodNode m, Mc1201Hierarchy h) {
        java.util.Map<String, MethodNode> own = new java.util.HashMap<>();
        for (MethodNode x : node.methods) own.put(x.name + x.desc, x);
        ArrayDeque<MethodNode> todo = new ArrayDeque<>(java.util.List.of(m));
        java.util.Set<MethodNode> seen = new java.util.HashSet<>(java.util.List.of(m));
        while (!todo.isEmpty()) {
            MethodNode cur = todo.poll();
            if (cur != m && (namesClientClass(cur) || usesClientClass(cur, h) || namesForeignClass(cur))) return true;
            if (cur.instructions == null) continue;
            for (AbstractInsnNode in : cur.instructions) {
                java.util.List<String> keys = new java.util.ArrayList<>();
                if (in instanceof MethodInsnNode c && c.owner.equals(node.name)) keys.add(c.name + c.desc);
                else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
                    for (Object a : d.bsmArgs) if (a instanceof org.objectweb.asm.Handle hd && hd.getOwner().equals(node.name)) keys.add(hd.getName() + hd.getDesc());
                }
                for (String k : keys) {
                    MethodNode t = own.get(k);
                    if (t != null && (t.access & Opcodes.ACC_PRIVATE) != 0 && seen.add(t)) todo.add(t);
                }
            }
        }
        return false;
    }

    /** The class names in the parameters and return type of {@code m}, arrays by their element. */
    private static java.util.List<String> signatureTypes(MethodNode m) {
        java.util.List<Type> types = new java.util.ArrayList<>(java.util.Arrays.asList(Type.getArgumentTypes(m.desc)));
        types.add(Type.getReturnType(m.desc));
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Type t : types) {
            if (t.getSort() == Type.ARRAY) t = t.getElementType();
            if (t.getSort() == Type.OBJECT) out.add(t.getInternalName());
        }
        return out;
    }

    private static boolean signatureReachesClient(MethodNode m, Mc1201Hierarchy h) {
        for (String t : signatureTypes(m)) if (reachesClient(t, h)) return true;
        return false;
    }

    /** Whether {@code name} is a client class or has one above it: loading it on a dedicated server fails. An unknown class counts as not. */
    private static boolean reachesClient(String name, Mc1201Hierarchy h) {
        ArrayDeque<String> todo = new ArrayDeque<>(java.util.List.of(name));
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String s = todo.poll();
            if (s == null || !seen.add(s) || s.startsWith("java/")) continue;
            if (SubscriberClientMethods.clientClass(s)) return true;
            todo.addAll(h.supers(s));
        }
        return false;
    }

    private static boolean clientOnly(MethodNode m) {
        return m.visibleAnnotations != null && m.visibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;"));
    }

    private static boolean reachesLayerType(String name, Mc1201Hierarchy h) {
        ArrayDeque<String> todo = new ArrayDeque<>(h.supers(name));
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String s = todo.poll();
            if (s == null || !seen.add(s) || s.startsWith("java/") || Mc1201Hierarchy.isLayerMarker(s)) continue;
            if (s.startsWith("org/kylebeep/legacyconnector/")) return true;
            todo.addAll(h.supers(s));
        }
        return false;
    }

    private static boolean usesClientClass(MethodNode m, Mc1201Hierarchy h) {
        if (m.instructions == null) return false;
        for (AbstractInsnNode in : m.instructions) {
            String text = switch (in) {
                case MethodInsnNode mi -> mi.owner + " " + mi.desc;
                case FieldInsnNode fi -> fi.owner + " " + fi.desc;
                case TypeInsnNode ti -> ti.desc;
                case org.objectweb.asm.tree.InvokeDynamicInsnNode id -> id.desc + " " + java.util.Arrays.toString(id.bsmArgs);
                case org.objectweb.asm.tree.LdcInsnNode ldc -> String.valueOf(ldc.cst);
                default -> null;
            };
            // the verifier loads the classes a method creates or casts to
            if (in instanceof TypeInsnNode ti && reachesClient(Type.getObjectType(ti.desc).getSort() == Type.ARRAY
                    ? Type.getObjectType(ti.desc).getElementType().getClassName().replace('.', '/') : ti.desc, h)) return true;
            if (text != null && (text.contains("net/minecraft/client/") || text.contains("net/neoforged/neoforge/client/") || text.contains("com/mojang/blaze3d/"))) {
                return true;
            }
        }
        return false;
    }


    /** Whether the parameter, return or declared exception types of {@code m} (what reflection resolves) include a client-only class. */
    static boolean namesClientClass(MethodNode m) {
        if (clientType(m.desc)) return true;
        if (m.exceptions != null) for (String e : m.exceptions) if (clientType("L" + e + ";")) return true;
        return false;
    }

    private static boolean clientType(String desc) {
        return desc.contains("Lnet/minecraft/client/") || desc.contains("Lnet/neoforged/neoforge/client/") || desc.contains("Lcom/mojang/blaze3d/");
    }

    /** Forge ignored {@code @Mod.EventBusSubscriber} on a class without {@code @SubscribeEvent} methods; NeoForge's automatic subscriber throws, so the annotation goes. */
    private static void dropEmptySubscriber(ClassNode node) {
        if (node.visibleAnnotations == null) return;
        org.objectweb.asm.tree.AnnotationNode sub = null;
        for (var a : node.visibleAnnotations) if (a.desc.equals("Lnet/neoforged/fml/common/EventBusSubscriber;")) sub = a;
        if (sub == null) return;
        int subscribers = 0;
        int clientOnly = 0;
        for (MethodNode m : node.methods) {
            if (m.visibleAnnotations == null || m.visibleAnnotations.stream().noneMatch(a -> a.desc.equals("Lnet/neoforged/bus/api/SubscribeEvent;"))) continue;
            subscribers++;
            // FML removes @OnlyIn(CLIENT) methods on a dedicated server: a class with only those has no subscribers there
            if (m.visibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;") && a.values != null && a.values.size() >= 2
                    && a.values.get(1) instanceof String[] e && e[1].equals("CLIENT"))
                    // a handler of a client event (RenderLevelStageEvent...) or one that mentions a client class: reading the methods of the class on a server loads it
                    || m.desc.contains("Lnet/minecraft/client/") || m.desc.contains("Lnet/neoforged/neoforge/client/") || m.desc.contains("FMLClientSetupEvent")) clientOnly++;
        }
        if (subscribers == 0) {
            // kept: Subscribers1201 replaces it by a load of the class (Forge loaded such a class for its static initializer: Aquaculture's Hooks registers its hook items there)
            return;
        } else if (subscribers == clientOnly && (sub.values == null || !sub.values.contains("value"))) {
            if (sub.values == null) sub.values = new java.util.ArrayList<>();
            sub.values.add("value");
            sub.values.add(new java.util.ArrayList<Object>(java.util.Collections.singletonList((Object) new String[] {"Lnet/neoforged/api/distmarker/Dist;", "CLIENT"})));
        }
    }

    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String LIVING_ENTITY = "net/minecraft/world/entity/LivingEntity";
    private static final String POSE_ARG = "(Lnet/minecraft/world/entity/Pose;)";
    private static final String ENTITY_DIMENSIONS = "net/minecraft/world/entity/EntityDimensions";
    private static final String LEGACY_POSE_EYE_HEIGHT = "mcc$legacyPoseEyeHeight";
    private static final String ASK_EYE_HEIGHT = "mcc$askPoseEyeHeight";
    private static final String ASK_EYE_HEIGHT_DESC = "(L" + ENTITY_DIMENSIONS + ";Lnet/minecraft/world/entity/Pose;)F";

    /** The pose getter is final on the host and reads eye height from the dimensions override. */
    private static void migratePoseEyeHeight(ClassNode node, Mc1201Hierarchy h, Counts c) {
        if (!h.isSubclassOf(node.name, ENTITY)) return;
        String eyeDesc = POSE_ARG + "F";
        String dimensionsDesc = POSE_ARG + "L" + ENTITY_DIMENSIONS + ";";
        String dimensionsName = h.isSubclassOf(node.name, LIVING_ENTITY) ? "getDefaultDimensions" : "getDimensions";
        MethodNode eyeHeight = declared(node, "getEyeHeight", eyeDesc);
        if (eyeHeight != null && (eyeHeight.access & Opcodes.ACC_STATIC) == 0) {
            eyeHeight.name = LEGACY_POSE_EYE_HEIGHT;
        } else {
            eyeHeight = null;
        }
        // A legacy super call must bypass this class's dimensions override to avoid recursion.
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL
                        || !call.name.equals("getEyeHeight") || !call.desc.equals(eyeDesc)
                        || !h.isSubclassOf(call.owner, ENTITY)) continue;
                if (h.declaredIn(call.owner, LEGACY_POSE_EYE_HEIGHT, eyeDesc) == Origin.MOD
                        || h.declaredIn(call.owner, call.name, eyeDesc) == Origin.MOD) {
                    call.name = LEGACY_POSE_EYE_HEIGHT;
                } else {
                    call.name = dimensionsName;
                    call.desc = dimensionsDesc;
                    method.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                            ENTITY_DIMENSIONS, "eyeHeight", "()F", false));
                }
            }
        }
        if (eyeHeight == null || (eyeHeight.access & Opcodes.ACC_ABSTRACT) != 0) return;
        askEyeHeight(node, eyeHeight, eyeDesc);
        MethodNode dimensions = declared(node, dimensionsName, dimensionsDesc);
        if (dimensions != null && (dimensions.access & Opcodes.ACC_ABSTRACT) == 0 && clientOnly(eyeHeight) && !clientOnly(dimensions)) {
            clientEyeHeight(node, dimensions);
            c.bridges++;
            return;
        }
        if (dimensions == null) {
            dimensions = new MethodNode(Opcodes.ACC_SYNTHETIC | (dimensionsName.equals("getDimensions")
                    ? Opcodes.ACC_PUBLIC : Opcodes.ACC_PROTECTED), dimensionsName, dimensionsDesc, null, null);
            dimensions.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            dimensions.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            dimensions.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, dimensionsName, dimensionsDesc, false));
            dimensions.instructions.add(new InsnNode(Opcodes.ARETURN));
            dimensions.maxLocals = 2;
            // Create's deployer has its eye height for the client only: FML removes the method on a dedicated server, where the game's own height counts
            if (clientOnly(eyeHeight)) dimensions.visibleAnnotations = new java.util.ArrayList<>(eyeHeight.visibleAnnotations);
            node.methods.add(dimensions);
        }
        for (AbstractInsnNode insn : dimensions.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.ARETURN) continue;
            InsnList adapt = new InsnList();
            adapt.add(new InsnNode(Opcodes.DUP));
            adapt.add(new VarInsnNode(Opcodes.ALOAD, 0));
            adapt.add(new InsnNode(Opcodes.SWAP));
            adapt.add(new VarInsnNode(Opcodes.ALOAD, 1));
            adapt.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, ASK_EYE_HEIGHT, ASK_EYE_HEIGHT_DESC, false));
            adapt.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ENTITY_DIMENSIONS, "withEyeHeight", "(F)L" + ENTITY_DIMENSIONS + ";", false));
            dimensions.instructions.insertBefore(insn, adapt);
        }
        dimensions.maxStack = Math.max(4, dimensions.maxStack + 3);
        c.bridges++;
    }

    /**
     * A class with its own dimensions and an eye height for the client only: FML removes the eye height on a dedicated server, the dimensions stay. The class's
     * method becomes a private one, and the new one adds the eye height where the game is a client.
     */
    private static void clientEyeHeight(ClassNode node, MethodNode dimensions) {
        MethodNode all = new MethodNode(dimensions.access, dimensions.name, dimensions.desc, dimensions.signature,
                dimensions.exceptions == null ? null : dimensions.exceptions.toArray(new String[0]));
        dimensions.name = "mcc$own$" + dimensions.name;
        dimensions.access = dimensions.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL) | Opcodes.ACC_PRIVATE;
        org.objectweb.asm.tree.LabelNode server = new org.objectweb.asm.tree.LabelNode();
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        all.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, dimensions.name, dimensions.desc, false));
        all.instructions.add(new VarInsnNode(Opcodes.ASTORE, 2));
        all.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, "net/neoforged/fml/loading/FMLEnvironment", "dist", "Lnet/neoforged/api/distmarker/Dist;"));
        all.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/neoforged/api/distmarker/Dist", "isClient", "()Z", false));
        all.instructions.add(new JumpInsnNode(Opcodes.IFEQ, server));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        all.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, ASK_EYE_HEIGHT, ASK_EYE_HEIGHT_DESC, false));
        all.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ENTITY_DIMENSIONS, "withEyeHeight", "(F)L" + ENTITY_DIMENSIONS + ";", false));
        all.instructions.add(new InsnNode(Opcodes.ARETURN));
        all.instructions.add(server);
        all.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_APPEND, 1, new Object[] {ENTITY_DIMENSIONS}, 0, null));
        all.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        all.instructions.add(new InsnNode(Opcodes.ARETURN));
        all.maxStack = 4;
        all.maxLocals = 3;
        node.methods.add(all);
    }

    /**
     * The question the dimensions put to the class's eye height. The dimensions knew nothing of the eyes up to 1.20.1, so the mod's method may ask for them
     * ({@code getDimensions(pose).height * 3}): asked for the same pose again from in there, the dimensions keep the eyes they have, else the two would call each other forever.
     */
    private static void askEyeHeight(ClassNode node, MethodNode eyeHeight, String eyeDesc) {
        String guard = "org/kylebeep/legacyconnector/v1_20_1/migrate/EyeQuestions1201";
        MethodNode ask = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, ASK_EYE_HEIGHT, ASK_EYE_HEIGHT_DESC, null, null);
        if (clientOnly(eyeHeight)) ask.visibleAnnotations = new java.util.ArrayList<>(eyeHeight.visibleAnnotations);
        org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode(), end = new org.objectweb.asm.tree.LabelNode(),
                failed = new org.objectweb.asm.tree.LabelNode();
        InsnList l = ask.instructions;
        l.add(new VarInsnNode(Opcodes.ALOAD, 0));
        l.add(new VarInsnNode(Opcodes.ALOAD, 2));
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, guard, "begin", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
        l.add(new JumpInsnNode(Opcodes.IFNE, start));
        l.add(new VarInsnNode(Opcodes.ALOAD, 1));
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ENTITY_DIMENSIONS, "eyeHeight", "()F", false));
        l.add(new InsnNode(Opcodes.FRETURN));
        l.add(start);
        l.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        l.add(new VarInsnNode(Opcodes.ALOAD, 0));
        l.add(new VarInsnNode(Opcodes.ALOAD, 2));
        l.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, LEGACY_POSE_EYE_HEIGHT, eyeDesc, false));
        l.add(end);
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, guard, "end", "()V", false));
        l.add(new InsnNode(Opcodes.FRETURN));
        l.add(failed);
        l.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/Throwable"}));
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, guard, "end", "()V", false));
        l.add(new InsnNode(Opcodes.ATHROW));
        ask.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, failed, null));
        ask.maxStack = 2;
        ask.maxLocals = 3;
        node.methods.add(ask);
    }

    /** Renames a legacy override of a now-final method, including its super and own-class calls, or disables it if no replacement exists. */
    private static void renameOverrides(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        for (String[] row : t.overrides) {
            if (row[0].equals(ABSTRACT_WIDGET) && row[1].equals("render") && followWidgetRenderPair(node, h, row)) {
                c.bridges++;
                continue;
            }
            MethodNode decl = declared(node, row[1], row[2]);
            if (decl == null || (decl.access & Opcodes.ACC_STATIC) != 0 || !h.isSubclassOf(node.name, row[0])) continue;
            boolean disable = row[3].equals("-");
            String newName = disable ? "mcc$disabled$" + row[1] : row[3];
            MethodNode hook = declared(node, newName, row[2]);
            if (hook != null) {
                if (row[0].equals(ABSTRACT_WIDGET) && row[1].equals("render")) {
                    migrateWidgetRenderPair(node, h, decl, hook);
                    c.bridges++;
                }
                continue;
            }
            // The class's own calls of the inherited override point (a 1.16-1.19.2 widget overriding only render and calling this.renderButton(...),
            // the inherited drawing, as 1.16 widgets copying Widget.render did) reached the superclass's method. Once the override takes that name they would reach
            // the override itself and recurse, so they become super calls (the call rows then carry them on, renderButton -> renderWidget).
            if (!disable) {
                for (MethodNode m : node.methods) {
                    if (m.instructions == null || (m.access & Opcodes.ACC_STATIC) != 0) continue;
                    for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                        if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.owner.equals(node.name)
                                && call.name.equals(newName) && call.desc.equals(row[2])) {
                            call.setOpcode(Opcodes.INVOKESPECIAL);
                            call.owner = node.superName;
                        }
                    }
                }
            }
            decl.name = newName;
            c.bridges++;
            if (disable) continue;
            // a super call with a row of its own means something else than the method the override is now (PoseStack.mulPoseMatrix)
            boolean ownSuper = superCallRow(row, t);
            for (MethodNode m : node.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof MethodInsnNode call && call.name.equals(row[1]) && call.desc.equals(row[2])
                            && (call.getOpcode() == Opcodes.INVOKESPECIAL ? !ownSuper && h.isSubclassOf(call.owner, row[0]) && !call.owner.equals(node.name)
                                    : call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.owner.equals(node.name))) {
                        call.name = newName;
                    }
                }
            }
        }
    }

    private static boolean superCallRow(String[] row, Mc1201Tables t) {
        return t.calls.containsKey(row[0] + "." + row[1] + row[2] + "@special");
    }

    /**
     * The name an override of the mod has after {@link #renameOverrides}, for a call from another class ({@code dynamicPack.getName()} in a class
     * translated before the pack's own class still finds {@code getName} declared there, and the rename left the call without a target). Only for a row
     * whose old name is gone from the game (a member row renames it the same way, or its super calls have a row): a widget's {@code render} stays callable. Null: the call keeps its name.
     */
    private static String renamedOverride(String owner, String name, String desc, Mc1201Hierarchy h, Mc1201Tables t) {
        for (String[] row : t.overrides) {
            if (!row[1].equals(name) || !row[2].equals(desc) || row[3].equals("-") || !row[3].equals(t.renamedMember(row[0], name, desc)) && !superCallRow(row, t)) continue;
            if (h.isSubclassOf(owner, row[0]) && h.nearestDeclares(owner, name + desc, row[3] + desc)) return row[3];
        }
        return null;
    }

    /** The name a widget's own drawing has once its {@code render} took the drawing hook's name ({@link #migrateWidgetRenderPair}). */
    private static final String WIDGET_DRAW = "mcc$legacy$renderWidget";

    /** Whether the class overrides both {@code render} and the drawing hook {@code render} calls, translated already or not. */
    private static boolean isWidgetRenderPair(String name, Mc1201Hierarchy h, String[] row) {
        return h.modDeclaresAll(name, row[1] + row[2], row[3] + row[2]) || h.modDeclaresAll(name, row[3] + row[2], WIDGET_DRAW + row[2]);
    }

    /** Whether a super class of the mod set is such a pair. */
    private static boolean belowWidgetRenderPair(String name, Mc1201Hierarchy h, String[] row) {
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(h.supers(name));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String sup = todo.poll();
            if (!seen.add(sup) || h.isMinecraft(sup)) continue;
            if (isWidgetRenderPair(sup, h, row)) return true;
            todo.addAll(h.supers(sup));
        }
        return false;
    }

    /**
     * The other classes of a widget family whose base class overrides {@code render} and the drawing hook ({@link #migrateWidgetRenderPair}): what they
     * override is moved the same way. A subclass that overrides the drawing only (Mekanism's {@code GuiSlot} below {@code GuiElement}, whose
     * {@code render} moves the pose to the window) took the place of the base class's {@code render} otherwise, and drew without it. Calls of the
     * drawing on such a class follow from wherever they come. True when {@code node} is below a pair and is done here.
     */
    private static boolean followWidgetRenderPair(ClassNode node, Mc1201Hierarchy h, String[] row) {
        boolean below = h.isSubclassOf(node.name, ABSTRACT_WIDGET) && belowWidgetRenderPair(node.name, h, row);
        for (MethodNode method : node.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode in : method.instructions) {
                if (!(in instanceof MethodInsnNode call) || !call.desc.equals(row[2]) || call.getOpcode() == Opcodes.INVOKESTATIC) continue;
                if (call.name.equals(row[3]) && h.isSubclassOf(call.owner, ABSTRACT_WIDGET)
                        && (isWidgetRenderPair(call.owner, h, row) || belowWidgetRenderPair(call.owner, h, row))) {
                    call.name = WIDGET_DRAW;
                } else if (below && call.name.equals(row[1]) && h.isSubclassOf(call.owner, ABSTRACT_WIDGET)
                        && (call.getOpcode() == Opcodes.INVOKESPECIAL || call.owner.equals(node.name))) {
                    call.name = row[3];   // the base class's render, under its new name
                }
            }
        }
        if (!below) return false;
        MethodNode render = declared(node, row[1], row[2]), hook = declared(node, row[3], row[2]);
        if (hook != null) hook.name = WIDGET_DRAW;
        if (render != null) {
            render.name = row[3];
            render.access &= ~Opcodes.ACC_FINAL;
        }
        return true;
    }

    private static void migrateWidgetRenderPair(ClassNode node, Mc1201Hierarchy h, MethodNode render, MethodNode hook) {
        String originalRender = render.name;
        String originalHook = hook.name;
        String draw = WIDGET_DRAW;
        while (declared(node, draw, hook.desc) != null) draw += "$";
        render.name = originalHook;
        hook.name = draw;
        // The old render() was final (Patchouli's GuiButtonBook); it is the renderWidget hook now and its subclasses override that (GuiButtonBookEye).
        render.access &= ~Opcodes.ACC_FINAL;
        for (MethodNode method : node.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode in : method.instructions) {
                if (!(in instanceof MethodInsnNode call) || !call.desc.equals(render.desc)) continue;
                if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals(originalRender)
                        && !call.owner.equals(node.name) && h.isSubclassOf(call.owner, ABSTRACT_WIDGET)) {
                    // Vanilla render now wraps this hook. Calling it here would enter the same hook again.
                    call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    call.owner = node.name;
                    call.name = draw;
                } else if (call.owner.equals(node.name) && call.name.equals(originalHook)) {
                    call.name = draw;
                }
            }
        }
    }

    // ------------------------------------------------------------------ calls and fields

    private static AbstractInsnNode nextOpcode(AbstractInsnNode instruction) {
        AbstractInsnNode next = instruction.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        return next;
    }

    private static boolean sizesEquipmentSlotSwitchTable(MethodNode method, MethodInsnNode call) {
        if (call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals("net/minecraft/world/entity/EquipmentSlot")
                || !call.name.equals("values") || !call.desc.equals("()[Lnet/minecraft/world/entity/EquipmentSlot;")) return false;
        AbstractInsnNode length = nextOpcode(call);
        if (length == null || length.getOpcode() != Opcodes.ARRAYLENGTH) return false;
        if (!(nextOpcode(length) instanceof org.objectweb.asm.tree.IntInsnNode allocation)
                || allocation.getOpcode() != Opcodes.NEWARRAY || allocation.operand != Opcodes.T_INT) return false;
        // Switch tables are indexed by the runtime ordinal, including slots added since 1.20.1.
        return method.name.startsWith("$SWITCH_TABLE$") // ECJ initializes its table lazily.
                || (method.name.equals("<clinit>") && nextOpcode(allocation) instanceof FieldInsnNode field
                        && field.getOpcode() == Opcodes.PUTSTATIC && field.name.startsWith("$SwitchMap$") && field.desc.equals("[I"));
    }

    /**
     * {@code INVOKESTATIC E.values()} followed by {@code ARRAYLENGTH, NEWARRAY int} in a compiler-made switch map ({@code <clinit>} storing a
     * {@code $SwitchMap$} field, ECJ's {@code $SWITCH_TABLE$} method), for any enum: the values() rows that narrow other enums to their 1.20.1 constants
     * (ArmorItem.Type) must not shrink a table indexed by the runtime ordinal ({@link #sizesEquipmentSlotSwitchTable} does the same for EquipmentSlot).
     * A mod's own per-constant table outside a switch map keeps the legacy size.
     */
    static boolean switchMapSize(MethodNode method, MethodInsnNode call) {
        if (call.getOpcode() != Opcodes.INVOKESTATIC || !call.name.equals("values") || !call.desc.equals("()[L" + call.owner + ";")) return false;
        AbstractInsnNode length = nextOpcode(call);
        if (length == null || length.getOpcode() != Opcodes.ARRAYLENGTH) return false;
        if (!(nextOpcode(length) instanceof org.objectweb.asm.tree.IntInsnNode allocation)
                || allocation.getOpcode() != Opcodes.NEWARRAY || allocation.operand != Opcodes.T_INT) return false;
        return method.name.startsWith("$SWITCH_TABLE$")
                || (method.name.equals("<clinit>") && nextOpcode(allocation) instanceof FieldInsnNode field
                        && field.getOpcode() == Opcodes.PUTSTATIC && field.name.startsWith("$SwitchMap$") && field.desc.equals("[I"));
    }

    /**
     * Whether the running game's class still has {@code values()}. Forge's {@code PlantType} (an enum until 1.15) and {@code BannerPattern} (until 1.18.2)
     * are plain classes now: their values() row must also apply in a switch map, whose class initialiser failed with NoSuchMethodError otherwise.
     */
    static boolean stillEnum(String owner) {
        if (owner.startsWith("legacyconnector/") || owner.startsWith("org/kylebeep/legacyconnector/")) return false;   // a layer enum keeps its own values(): it has no row
        McMembers1201.Members members = McMembers1201.get(owner);
        return members == null || members.methods().contains("values()[L" + owner + ";");
    }

    /** Whether the cast types what a {@code Supplier.get()} (a registry object's too) or {@code Holder.value()} just answered. */
    private static boolean suppliedValue(TypeInsnNode cast) {
        AbstractInsnNode before = cast.getPrevious();
        while (before != null && before.getOpcode() < 0) before = before.getPrevious();
        return before instanceof MethodInsnNode call && call.desc.equals("()Ljava/lang/Object;") && (call.name.equals("get") || call.name.equals("value"));
    }

    private static final String ENTITY_TYPE_VIEW = "org/kylebeep/legacyconnector/v1_20_1/migrate/EntityTypeView1201";
    /** 1.20.1's two EntityTypePredicate subclasses, by their own names and as mc-classes renames them, to the view's nested class. */
    private static final java.util.Map<String, String> ENTITY_TYPE_VIEWS = java.util.Map.of(
            "net/minecraft/advancements/critereon/EntityTypePredicate$TypePredicate", "Type",
            "net/minecraft/advancements/critereon/EntityTypePredicate$TagPredicate", "Tag",
            ENTITY_TYPE_VIEW + "$Type", "Type",
            ENTITY_TYPE_VIEW + "$Tag", "Tag");

    /**
     * The two classes are one record in 1.21.1: {@code instanceof} and casts ask {@code EntityTypeView1201}, field reads go to its view. Other uses of
     * the class constant ({@code Class::isInstance}) are not covered.
     */
    private static void entityTypeViews(MethodNode m, Counts c) {
        for (AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof TypeInsnNode ti && (ti.getOpcode() == Opcodes.CHECKCAST || ti.getOpcode() == Opcodes.INSTANCEOF)) {
                String kind = ENTITY_TYPE_VIEWS.get(ti.desc);
                if (kind == null) continue;
                boolean cast = ti.getOpcode() == Opcodes.CHECKCAST;
                m.instructions.set(ti, new MethodInsnNode(Opcodes.INVOKESTATIC, ENTITY_TYPE_VIEW, (cast ? "as" : "is") + kind,
                        cast ? "(Ljava/lang/Object;)L" + ENTITY_TYPE_VIEW + "$" + kind + ";" : "(Ljava/lang/Object;)Z", false));
                c.calls++;
            } else if (in instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD) {
                String kind = ENTITY_TYPE_VIEWS.get(f.owner);
                if (kind != null) f.owner = ENTITY_TYPE_VIEW + "$" + kind;
            }
        }
    }

    private static void rewriteBody(MethodNode m, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        // first, so that nothing below sees a cast to a class that is gone; bodies of every stage's jars pass here, class names already renamed
        entityTypeViews(m, c);
        Deque<TypeInsnNode> news = new ArrayDeque<>();
        AbstractInsnNode next;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = next) {
            next = in.getNext(); // InsnList.set/remove clear the replaced node's links
            if (in instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.NEW) {
                news.push(ti);
            } else if (in instanceof TypeInsnNode ti && (ti.getOpcode() == Opcodes.CHECKCAST || ti.getOpcode() == Opcodes.INSTANCEOF)
                    && ti.desc.equals("java/util/function/Supplier")) {
                // Forge's Holder was a Supplier: a getDelegate(..) holder kept in a Supplier list and cast back is one again (EarlyCalls1201.supplier, which a mixin plugin may call)
                boolean cast = ti.getOpcode() == Opcodes.CHECKCAST;
                m.instructions.set(ti, new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/EarlyCalls1201",
                        cast ? "supplier" : "isSupplier", cast ? "(Ljava/lang/Object;)Ljava/util/function/Supplier;" : "(Ljava/lang/Object;)Z", false));
                c.calls++;
            } else if (in instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.CHECKCAST && ti.desc.equals(CODEC) && suppliedValue(ti)) {
                // SERIALIZER.get() of a registry of codecs in 1.20.1 (biome modifier serializers, chunk generators ...) that holds map codecs in 1.21.1
                m.instructions.set(ti, new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/EntityCompat",
                        "asCodec", "(Ljava/lang/Object;)" + CODEC_DESC, false));
                c.calls++;
            } else if (in instanceof TypeInsnNode ti && (ti.getOpcode() == Opcodes.CHECKCAST || ti.getOpcode() == Opcodes.INSTANCEOF)
                    && ti.desc.equals(PACK_SERIALIZER_1192)) {
                // 1.19.2's pack section serializer (a stand-in): the game's own PackMetadataSection.TYPE is one too, as 1.19.2's game passed its serializer
                boolean cast = ti.getOpcode() == Opcodes.CHECKCAST;
                m.instructions.set(ti, new MethodInsnNode(Opcodes.INVOKESTATIC, PACK_SERIALIZER_1192, cast ? "cast" : "isInstance",
                        cast ? "(Ljava/lang/Object;)L" + PACK_SERIALIZER_1192 + ";" : "(Ljava/lang/Object;)Z", false));
                c.calls++;
            } else if (in instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.CHECKCAST && ListedRecipes1201.cast(m, ti, h)) {
                c.calls++;
            } else if (in instanceof MethodInsnNode call) {
                if (sizesEquipmentSlotSwitchTable(m, call)) continue;
                if (!call.name.equals("<init>")
                        && (h.isMinecraft(call.owner)
                                || (h.isMod(call.owner) && h.declaredIn(call.owner, call.name, call.desc) != Origin.MOD))) {
                    // Renamed Minecraft members can be called directly on Minecraft classes or inherited through a mod-owned subclass.
                    // A method declared by the mod itself must keep its own name.
                    for (String ancestor : h.minecraftAncestors(call.owner)) {
                        String renamed = t.renamedMember(ancestor, call.name, call.desc);
                        if (!renamed.equals(call.name)) {
                            call.name = renamed;
                            c.calls++;
                            break;
                        }
                    }
                }
                String override = call.getOpcode() == Opcodes.INVOKESTATIC ? null : renamedOverride(call.owner, call.name, call.desc, h, t);
                if (override != null) {
                    call.name = override;
                    c.calls++;
                }
                if (CLASSES_THAT_BECAME_INTERFACES.contains(call.owner) && !call.itf) {
                    call.itf = true;
                    if (call.getOpcode() == Opcodes.INVOKEVIRTUAL) call.setOpcode(Opcodes.INVOKEINTERFACE);
                    c.calls++;
                }
                if (call.getOpcode() == Opcodes.INVOKEINTERFACE && isClassNow(call.owner, h)) {
                    call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    call.itf = false;
                }
                if (call.name.equals("<init>")) {
                    TypeInsnNode made = call.getOpcode() == Opcodes.INVOKESPECIAL && !news.isEmpty() && news.peek().desc.equals(call.owner) ? news.pop() : null;
                    // without a NEW this is a super (or this) call: an @special row rewrites it where the plain row names a factory
                    Call rule = made == null && call.getOpcode() == Opcodes.INVOKESPECIAL ? t.calls.get(call.owner + ".<init>" + call.desc + "@special") : null;
                    if (rule == null) rule = t.calls.get(call.owner + ".<init>" + call.desc);
                    if (rule != null && rule.helper().startsWith("=")) {
                        inPlace(m, call, rule);
                        c.constructors++;
                        // stages chain: the constructor an earlier stage's row gives may have a later stage's row (1.17 DiggerItem(.., Tag, ..) is 1.18's
                        // DiggerItem(.., TagKey, ..), which 1.21.1 changed again); only a row that changed the descriptor goes on, so none repeats
                        for (int i = 0; i < 4; i++) {
                            String was = call.desc;
                            Call more = made == null && call.getOpcode() == Opcodes.INVOKESPECIAL ? t.calls.get(call.owner + ".<init>" + call.desc + "@special") : null;
                            if (more == null) more = t.calls.get(call.owner + ".<init>" + call.desc);
                            if (more == null || more == rule || !more.helper().startsWith("=")) break;
                            // a row that keeps the descriptor is for calls written that way: the row before gave the constructor all it needs
                            if (call.desc.equals(more.helperDesc())) break;
                            inPlace(m, call, more);
                            rule = more;
                            if (call.desc.equals(was)) break;
                        }
                        // ... and the constructor the in-place rows gave may have a later stage's factory row: Forge 36's new ModConfig(type,
                        // ForgeConfigSpec, container, file) is 1.20.1's ModConfig(type, IConfigSpec, ...) after stage A1, which stage D builds through
                        // RoundCompat.newModConfig (1.21.1 has no such constructor). Only a built object (NEW, DUP) goes to a factory.
                        Call last = made != null ? t.calls.get(call.owner + ".<init>" + call.desc) : null;
                        if (last != null && !last.helper().startsWith("=") && made.getNext() != null && made.getNext().getOpcode() == Opcodes.DUP) {
                            toFactory(m, call, made, last);
                        }
                    } else if (made != null && rule != null && made.getNext() != null && made.getNext().getOpcode() == Opcodes.DUP) {
                        toFactory(m, call, made, rule);
                        c.constructors++;
                    }
                } else if (call.owner.startsWith("[")) {
                    // array clone and friends
                } else if (switchMapSize(m, call) && stillEnum(call.owner)) {
                    // an enum switch's ordinal table (new int[E.values().length]) must cover every constant of the running game, so a values() row that
                    // narrows the constants to the legacy set (ArmorItem.Type) is not applied here
                } else if (c.standInSuperCalls.contains(call)) {
                    // a super call the superclass swap pointed at its stand-in's own method
                } else if (ModConfigSubclass1201.standInHas(call)) {
                    // super.getConfigData() and super.save() of a mod's config class: the stand-in's own methods, not the helper, which asks the mod's object again
                } else if (superChangeDimension(m, call, h)) {
                    c.calls++;
                } else if (redirectMarked(m, call, h, t, c.current)) {
                    c.calls++;
                    // an in-place row keeps the call: what it now names may be a bridged method of a later stage that needs the registry provider
                    // (1.17 super.save(tag) is 1.18 super.saveAdditional(tag), and 1.21.1 adds the provider)
                    if ((call.getPrevious() != null || m.instructions.getFirst() == call) && addProvider(m, call, h, t)) c.providerCalls++;
                } else if (addProvider(m, call, h, t)) {
                    c.providerCalls++;
                }
            } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
                if (codecLambda(m, d)) c.calls++;   // the stack grew: counted so the class gets its frames and limits computed again
                if (holderSetFactoryLambda(m, d)) c.calls++;
                registryBufferLambda(d);
                if (adaptLambda(m, d, t, c) || ListedRecipes1201.lambda(c.current, d, h, c.trampolines)) c.calls++;
                redirectHandles(d, h, t, c);
                if (concatOfItems(d)) c.calls++;
            } else if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals("net/minecraft/client/Minecraft")
                    && (f.name.equals("gui") || f.name.equals("f_91065_")) && f.getNext() instanceof TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST
                    && (cast.desc.endsWith("/gui/overlay/ForgeGui") || cast.desc.equals(FORGE_INGAME_GUI_1182))) {
                // Forge 1.20.1's Minecraft.gui IS a ForgeGui and mods cast it ((ForgeGui) mc.gui, for leftHeight or shouldDrawSurvivalElements); the plain Gui of 1.21.1
                // is not one: the layer's ForgeGui (a Gui of its own, the instance overlays receive) stands in, the cast stays. Forge 1.18.2's ForgeIngameGui likewise.
                m.instructions.insertBefore(f, new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
                if (cast.desc.equals(FORGE_INGAME_GUI_1182)) {
                    m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE_INGAME_GUI_1182, "instance", "()L" + FORGE_INGAME_GUI_1182 + ";", false));
                } else {
                    m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/net/minecraftforge/client/gui/overlay/ForgeGui", "mcc$instance",
                            "()Llegacyconnector/v1_20_1/net/minecraftforge/client/gui/overlay/ForgeGui;", false));
                }
                c.fields++;
            } else if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
                    && f.name.equals("entityData") && f.desc.equals("Lnet/minecraft/network/syncher/SynchedEntityData;")
                    && h.inheritsEntityData(f.owner, f.name, f.desc)) {
                // Keep the protected field access and substitute a view only while its owner is initializing.
                m.instructions.insertBefore(f, new InsnNode(Opcodes.DUP));
                m.instructions.insert(f, new MethodInsnNode(Opcodes.INVOKESTATIC, CONTEXT, "entityData",
                        "(Lnet/minecraft/world/entity/Entity;" + f.desc + ")" + f.desc, false));
                m.maxStack++;
                c.fields++;
            } else if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.PUTFIELD)) {
                // a renamed Minecraft field read through a mod subclass (a minecart subclass's this.lSteps, 1.21.1's lerpSteps): mc-members.tsv names the
                // field on the Minecraft class, the instruction names the subclass; the class remapper only sees the latter
                if (h.isMod(f.owner) && !h.declaredByModOrPeer(f.owner, f.name, f.desc)) {
                    for (String ancestor : h.minecraftAncestors(f.owner)) {
                        if (ancestor.equals(f.owner)) continue;
                        String renamed = t.renamedMember(ancestor, f.name, ":" + f.desc);
                        if (!renamed.equals(f.name)) {
                            f.name = renamed;
                            c.fields++;
                            break;
                        }
                    }
                }
                // an instance field Minecraft dropped: mc-calls.tsv rows named $get$field / $set$field (descriptors "()T" / "(T)V") with a helper taking the receiver
                boolean get = f.getOpcode() == Opcodes.GETFIELD;
                String cd = get ? "()" + f.desc : "(" + f.desc + ")V";
                Call rule = null;
                for (String owner : h.declaredByModOrPeer(f.owner, f.name, f.desc) ? List.<String>of() : h.minecraftAncestors(f.owner)) {
                    rule = t.calls.get(owner + (get ? ".$get$" : ".$set$") + f.name + cd);
                    if (rule != null) break;
                }
                // a type that library classes of any name had fields of: the row "* $get$* ()T" hands the object and the field's name to its helper
                if (rule == null && get && !h.declaredByModOrPeer(f.owner, f.name, f.desc) && (rule = t.calls.get("*.$get$*" + cd)) != null) {
                    m.instructions.insertBefore(f, new org.objectweb.asm.tree.LdcInsnNode(f.name));
                    m.maxStack++;
                }
                if (rule != null) {
                    String hd = rule.helperDesc() != null ? rule.helperDesc() : "(L" + rule.owner() + ";" + cd.substring(1);
                    // a client receiver (Minecraft.player.level of a packet class loaded on a server) is typed as the helper's parameter first: the verifier
                    // would load LocalPlayer to check it against Entity, which the dist cleaner refuses on a dedicated server
                    org.objectweb.asm.Type[] helperArgs = org.objectweb.asm.Type.getArgumentTypes(hd);
                    String receiverType = helperArgs.length > 0 && helperArgs[0].getSort() == org.objectweb.asm.Type.OBJECT ? helperArgs[0].getInternalName() : null;
                    if (f.owner.startsWith("net/minecraft/client/") && receiverType != null && !f.owner.equals(receiverType)) {
                        if (get) {
                            m.instructions.insertBefore(f, new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, receiverType));
                        } else if (f.desc.equals("J") || f.desc.equals("D")) {
                            // receiver below a two-slot value: v r v -> v r -> cast -> r v r -> r v
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.DUP2_X1));
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.POP2));
                            m.instructions.insertBefore(f, new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, receiverType));
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.DUP_X2));
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.POP));
                        } else {
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.SWAP));
                            m.instructions.insertBefore(f, new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, receiverType));
                            m.instructions.insertBefore(f, new InsnNode(Opcodes.SWAP));
                        }
                    }
                    m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), rule.helperName(), hd, false));
                    c.fields++;
                }
            } else if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC) {
                // a class of the jar itself keeps its own field (Farmer's Delight translated as a mod reads its ModBiomeFeatures.WILD_CROP RegistryObject;
                // the rows exist for other mods that use it as a library)
                Field rule = h.isMod(f.owner) ? null : t.fields.get(f.owner + "." + f.name + ":" + f.desc);
                boolean own = rule == null && h.ownStatic(f.owner, f.name, f.desc);
                if (rule == null && !own) {
                    // a static field inherited from a Minecraft class (a mod item reading Item.BASE_ATTACK_DAMAGE_UUID through its own class)
                    for (String owner : h.minecraftAncestors(f.owner)) {
                        rule = t.fields.get(owner + "." + f.name + ":" + f.desc);
                        if (rule != null) break;
                    }
                }
                if (rule != null) {
                    rewriteField(m, f, rule);
                    c.fields++;
                } else if (!own && codecBecameMapCodec(m, f, h) || LibraryRegistryFields1201.apply(m, f, h)) {
                    c.fields++;
                }
            } else if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC && !h.isMod(f.owner)) {
                // a static field of Minecraft that mods WRITE and that no longer exists (Chicken.FOOD_ITEMS = ...): mc-calls.tsv rows named $put$field
                // (descriptor "(T)V") with a static helper taking the value
                Call rule = null;
                if (!h.ownStatic(f.owner, f.name, f.desc)) for (String owner : h.minecraftAncestors(f.owner)) {
                    rule = t.calls.get(owner + ".$put$" + f.name + "(" + f.desc + ")V");
                    if (rule != null) break;
                }
                if (rule != null) {
                    String hd = rule.helperDesc() != null ? rule.helperDesc() : "(" + f.desc + ")V";
                    m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), rule.helperName(), hd, false));
                    c.fields++;
                }
            }
        }
    }

    private static final String CODEC = "com/mojang/serialization/Codec";
    private static final String CODEC_DESC = "L" + CODEC + ";";
    private static final String MAP_CODEC = "com/mojang/serialization/MapCodec";

    /**
     * A {@code CODEC} constant that was a {@code Codec} in 1.20.1 and is a {@code MapCodec} in 1.21.1 (the subtypes of a dispatched type:
     * {@code RandomSpreadStructurePlacement.CODEC}, placers, state providers ...). The JVM resolves a field by name and descriptor up the superclasses, so
     * the old read silently binds to the PARENT's dispatch codec ({@code StructurePlacement.CODEC}), which wants a {@code "type"} key the mod's data never
     * had: nothing reports it as unresolved. The read takes the class's own map codec as a codec, as 1.20.1's field was.
     */
    private static boolean codecBecameMapCodec(MethodNode m, FieldInsnNode f, Mc1201Hierarchy h) {
        if (!f.desc.equals(CODEC_DESC) || h.isMod(f.owner)) return false;
        for (String owner : h.minecraftAncestors(f.owner)) {
            McMembers1201.Members members = McMembers1201.get(owner);
            if (members == null) continue;
            if (members.fields().contains(f.name + ":" + CODEC_DESC)) return false;
            if (!members.fields().contains(f.name + ":L" + MAP_CODEC + ";")) continue;
            f.owner = owner;
            f.desc = "L" + MAP_CODEC + ";";
            // the call takes the field's value from the stack and leaves the codec in its place: the stack depth does not change
            m.instructions.insert(f, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MAP_CODEC, "codec", "()" + CODEC_DESC, false));
            return true;
        }
        return false;
    }

    /** A read of a Minecraft class's static {@code Codec} field that the 1.21.1 class itself declares, under the same name, as a {@code MapCodec}. */
    static boolean codecBecameMapCodec(FieldInsnNode f) {
        if (!CODEC_DESC.equals(f.desc) || !(f.owner.startsWith("net/minecraft/") || f.owner.startsWith("net/neoforged/"))) return false;
        McMembers1201.Members members = McMembers1201.get(f.owner);
        return members != null && members.fields().contains(f.name + ":L" + MAP_CODEC + ";") && !members.fields().contains(f.name + ":" + CODEC_DESC);
    }

    /** Library interfaces of 1.20.1 that are classes now under the renamed name (GeckoLib's {@code CoreGeoBone} became {@code GeoBone}): their calls are virtual. */
    /** Classes of 1.20.1 that are interfaces in 1.21.1 (DataResult: Datafixer Upper 6 to 8): static calls need an interface method reference. */
    static final java.util.Set<String> CLASSES_THAT_BECAME_INTERFACES = java.util.Set.of("com/mojang/serialization/DataResult", "net/minecraft/client/renderer/texture/atlas/SpriteResourceLoader",
            "net/minecraft/advancements/critereon/MinMaxBounds");

    private static final java.util.Set<String> CLASSES_THAT_WERE_INTERFACES = java.util.Set.of("software/bernie/geckolib/cache/object/GeoBone", "software/bernie/geckolib/core/animatable/model/CoreGeoBone",
            "software/bernie/geckolib/model/GeoModel", "software/bernie/geckolib/core/animatable/model/CoreGeoModel",
            "software/bernie/geckolib/cache/object/BakedGeoModel", "software/bernie/geckolib/core/animatable/model/CoreBakedGeoModel");

    /**
     * A library interface of 1.20.1 that is a class in the library's 1.21.1 build, as the pack runs it: the native build, or the class the renamed name
     * points to. Not when the mod set itself declares the name as an interface: the 1.20.1 library is translated and hosted (no native build installed),
     * and its own interface calls stay interface calls (GeckoLib 4.8's own CoreGeoBone.updateRotation failed with "Found interface CoreGeoBone, but class
     * was expected", which failed the first resource reload and made NeoForge run every mod's setup twice).
     */
    static boolean isClassNow(String owner, Mc1201Hierarchy h) {
        if (Boolean.TRUE.equals(h.isInterface(owner))) return false;
        if (CLASSES_THAT_WERE_INTERFACES.contains(owner)) return true;
        // any other library interface whose installed 1.21.1 build declares a class under that name (a library-table rename onto a class: Jade 11's
        // IProgressStyle is Jade 15's abstract class ProgressStyle): an interface call there fails when it runs ("Found class ..., but interface was
        // expected"; GTCEu's Jade provider crashed the client when a machine was looked at), and linking alone never notices
        if (owner.startsWith("java/") || owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/")) return false;
        NativeClasses1201.Info info = NativeClasses1201.info(owner);
        return info != null && !info.isInterface();
    }

    /**
     * A lambda or method reference for a library functional interface whose method changed its parameters (Architectury's {@code ClientGuiEvent.RenderHud}:
     * {@code (GuiGraphics, float)} became {@code (GuiGraphics, DeltaTracker)}): lib-lambdas.tsv rows. The metafactory gets a generated static adapter with the
     * new signature that converts the parameters (a static helper per changed parameter, and one more entry for the result, {@code Class.method} in the migrate package, or {@code -}; Round 9's {@code CauldronInteraction} is a row too) and calls
     * the original implementation. When the method lost or gained parameters, a sixth column says where each OLD parameter comes from, comma separated:
     * {@code N} (new parameter N), {@code N:Class.method} (new parameter N through a helper that returns the old type) or {@code -} (null / zero); the
     * converter column then holds only the result converter. A new descriptor written {@code name(desc)} renames the interface's method too;
     * {@code interface:X} makes the lambda an instance of the layer's X instead, {@code interface:X>Class.method} hands that X to a static helper for the result.
     */
    /** The bootstrap that builds Java's string concatenation with an item's 1.20.1 text ({@code ObjectNames1201.concat}, which names no game class: mixin config plugins run it). */
    static final org.objectweb.asm.Handle ITEM_CONCAT = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC,
            "org/kylebeep/legacyconnector/v1_20_1/migrate/ObjectNames1201", "concat",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;", false);

    /**
     * {@code "" + item} in Java 9+ code is an {@code invokedynamic} of {@code StringConcatFactory.makeConcatWithConstants}, which turns an object into text
     * with {@code String.valueOf}: an item gave its path up to 1.20.1 and its whole id in 1.21.1. A site with an argument that may hold an item (Object,
     * a container of java.util, a game or mod class) gets the layer's bootstrap, which builds the same concatenation and filters only the arguments whose type can hold an item
     * through {@code ObjectNames1201.stringOf}; the stack is untouched. Sites of strings, primitives and boxes stay as they are.
     */
    static boolean concatOfItems(org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
        if (!d.bsm.getOwner().equals("java/lang/invoke/StringConcatFactory") || !d.bsm.getName().equals("makeConcatWithConstants")) return false;
        for (Type a : Type.getArgumentTypes(d.desc)) {
            if (a.getSort() == Type.OBJECT && (a.getInternalName().equals("java/lang/Object") || a.getInternalName().equals("java/lang/Iterable")
                    || a.getInternalName().startsWith("java/util/") || !a.getInternalName().startsWith("java/"))) {
                d.bsm = ITEM_CONCAT;
                return true;
            }
        }
        return false;
    }

    private static boolean adaptLambda(MethodNode method, org.objectweb.asm.tree.InvokeDynamicInsnNode d, Mc1201Tables t, Counts c) {
        if (t.lambdas.isEmpty() || c.current == null || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || d.bsmArgs.length < 3
                || !(d.bsmArgs[0] instanceof Type sam) || !(d.bsmArgs[1] instanceof org.objectweb.asm.Handle impl)) return false;
        String[] row = t.lambdas.get(Type.getReturnType(d.desc).getInternalName() + "." + d.name + sam.getDescriptor());
        if (row == null) return false;
        if (row[3].startsWith("interface:")) {   // the interface got another method: a sub-interface of the layer keeps the old one and answers the new one
            String made = row[3].substring("interface:".length());
            int wrap = made.indexOf('>');   // "interface:X>Class.method": X only has the old method (one class cannot declare both), the helper makes the game's interface from it
            Type wanted = Type.getReturnType(d.desc);
            Type old = Type.getObjectType(wrap < 0 ? made : made.substring(0, wrap));
            d.desc = Type.getMethodDescriptor(old, Type.getArgumentTypes(d.desc));
            if (wrap >= 0) {
                String helper = made.substring(wrap + 1);
                int dot = helper.lastIndexOf('.');
                method.instructions.insert(d, new MethodInsnNode(Opcodes.INVOKESTATIC, helperClass(helper.substring(0, dot)), helper.substring(dot + 1),
                        Type.getMethodDescriptor(wanted, old), false));
            }
            return true;
        }
        int shape = row[3].indexOf('(');   // "newName(desc)": the interface's method got another name too
        String samName = shape > 0 ? row[3].substring(0, shape) : d.name;
        Type newSam = Type.getMethodType(row[3].substring(shape));
        Type[] oldParams = sam.getArgumentTypes();
        Type[] newParams = newSam.getArgumentTypes();
        String[] conv = row.length > 4 ? row[4].split(",") : new String[0];
        String[] sources = row.length > 5 ? row[5].split(",") : null;
        if (sources == null && oldParams.length == 0) sources = new String[0];   // the old method took nothing: whatever the new one gets is left alone
        if (sources == null && oldParams.length != newParams.length) return false;
        if (sources != null && sources.length != oldParams.length) return false;
        Type[] captured = Type.getArgumentTypes(d.desc);
        StringBuilder desc = new StringBuilder("(");
        for (Type ct : captured) desc.append(ct.getDescriptor());
        for (Type np : newParams) desc.append(np.getDescriptor());
        String adapterDesc = desc.append(')').append(newSam.getReturnType().getDescriptor()).toString();
        String name = "mcc$lambda$" + c.trampolines.size() + "$" + d.name;
        int op = switch (impl.getTag()) {
            case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
            case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
            case Opcodes.H_INVOKESPECIAL, Opcodes.H_INVOKEVIRTUAL -> Opcodes.INVOKEVIRTUAL;
            case Opcodes.H_NEWINVOKESPECIAL -> Opcodes.INVOKESPECIAL;   // a constructor reference (Recipe::new)
            default -> -1;
        };
        if (op < 0) return false;
        MethodNode a = new MethodNode(Opcodes.ASM9, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, adapterDesc, null, null);
        if (impl.getTag() == Opcodes.H_NEWINVOKESPECIAL) {
            a.visitTypeInsn(Opcodes.NEW, impl.getOwner());
            a.visitInsn(Opcodes.DUP);
        }
        // the parameters the implementation takes (receiver first for an instance method): an erased interface (StateDefinition.Factory's Object owner)
        // leaves a value typed by the interface, which the metafactory used to cast to the implementation's type; the adapter has to do the same
        Type[] implArgs = Type.getArgumentTypes(impl.getDesc());
        if (impl.getTag() != Opcodes.H_INVOKESTATIC && impl.getTag() != Opcodes.H_NEWINVOKESPECIAL) {
            Type[] withReceiver = new Type[implArgs.length + 1];
            withReceiver[0] = Type.getObjectType(impl.getOwner());
            System.arraycopy(implArgs, 0, withReceiver, 1, implArgs.length);
            implArgs = withReceiver;
        }
        int slot = 0;
        for (Type ct : captured) { a.visitVarInsn(ct.getOpcode(Opcodes.ILOAD), slot); slot += ct.getSize(); }
        if (sources != null) {
            int[] newSlot = new int[newParams.length];
            for (int i = 0, s = slot; i < newParams.length; i++) { newSlot[i] = s; s += newParams[i].getSize(); }
            for (int i = 0; i < oldParams.length; i++) {
                String src = sources[i].strip();
                Type onStack = oldParams[i];
                if (src.equals("-")) {
                    switch (oldParams[i].getSort()) {
                        case Type.OBJECT, Type.ARRAY -> a.visitInsn(Opcodes.ACONST_NULL);
                        case Type.LONG -> a.visitInsn(Opcodes.LCONST_0);
                        case Type.FLOAT -> a.visitInsn(Opcodes.FCONST_0);
                        case Type.DOUBLE -> a.visitInsn(Opcodes.DCONST_0);
                        default -> a.visitInsn(Opcodes.ICONST_0);
                    }
                } else {
                    int colon = src.indexOf(':');
                    int n = Integer.parseInt(colon < 0 ? src : src.substring(0, colon));
                    a.visitVarInsn(newParams[n].getOpcode(Opcodes.ILOAD), newSlot[n]);
                    onStack = newParams[n];
                    if (colon >= 0) {
                        String cv = src.substring(colon + 1);
                        int dot = cv.lastIndexOf('.');
                        a.visitMethodInsn(Opcodes.INVOKESTATIC, helperClass(cv.substring(0, dot)), cv.substring(dot + 1),
                                "(" + newParams[n].getDescriptor() + ")" + oldParams[i].getDescriptor(), false);
                        onStack = oldParams[i];
                    }
                }
                int at = captured.length + i;
                if (at < implArgs.length) adaptArgument(a, onStack, implArgs[at], !src.equals("-"));
            }
        }
        for (int i = 0; sources == null && i < newParams.length; i++) {
            a.visitVarInsn(newParams[i].getOpcode(Opcodes.ILOAD), slot);
            slot += newParams[i].getSize();
            String cv = i < conv.length ? conv[i] : "-";
            Type onStack = newParams[i];
            if (cv.equals("-") && !newParams[i].equals(oldParams[i]) && oldParams[i].getSort() == Type.OBJECT) {
                a.visitTypeInsn(Opcodes.CHECKCAST, oldParams[i].getInternalName());   // the interface is generic now: the impl keeps its own type
                onStack = oldParams[i];
            }
            if (!cv.equals("-")) {
                int dot = cv.lastIndexOf('.');
                a.visitMethodInsn(Opcodes.INVOKESTATIC, helperClass(cv.substring(0, dot)), cv.substring(dot + 1),
                        "(" + newParams[i].getDescriptor() + ")" + oldParams[i].getDescriptor(), false);
                onStack = oldParams[i];
            }
            int at = captured.length + i;
            if (at < implArgs.length) adaptArgument(a, onStack, implArgs[at], true);
        }
        a.visitMethodInsn(op, impl.getOwner(), impl.getName(), impl.getDesc(), impl.isInterface());
        String rc = sources != null ? (conv.length > 0 ? conv[0] : "-") : conv.length > newParams.length ? conv[newParams.length] : "-";
        Type implReturn = impl.getTag() == Opcodes.H_NEWINVOKESPECIAL ? Type.getObjectType(impl.getOwner()) : Type.getReturnType(impl.getDesc());
        adaptResult(a, implReturn, rc.equals("-") ? newSam.getReturnType() : sam.getReturnType());
        if (!rc.equals("-")) {   // one more converter than parameters: the result (old return type to the new one)
            int dot = rc.lastIndexOf('.');
            a.visitMethodInsn(Opcodes.INVOKESTATIC, helperClass(rc.substring(0, dot)), rc.substring(dot + 1),
                    "(" + sam.getReturnType().getDescriptor() + ")" + newSam.getReturnType().getDescriptor(), false);
        }
        a.visitInsn(newSam.getReturnType().getOpcode(Opcodes.IRETURN));
        a.visitMaxs(0, 0);
        c.trampolines.add(a);
        d.name = samName;
        d.bsmArgs[0] = newSam;
        d.bsmArgs[1] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, c.current.name, name, adapterDesc, (c.current.access & Opcodes.ACC_INTERFACE) != 0);
        d.bsmArgs[2] = newSam;
        return true;
    }

    /**
     * The value on the stack as the implementation's parameter takes it, as the metafactory made it: boxed, unboxed or widened when either side is a
     * primitive ({@code function::apply} of a factory with an {@code int} parameter passes an {@code Integer}), otherwise cast when {@code cast} asks.
     */
    private static void adaptArgument(MethodNode m, Type from, Type to, boolean cast) {
        if (from.getSort() < Type.ARRAY || to.getSort() < Type.ARRAY) adaptResult(m, from, to);
        else if (cast && !to.equals(from) && !to.getInternalName().equals("java/lang/Object")) m.visitTypeInsn(Opcodes.CHECKCAST, to.getInternalName());
    }

    /**
     * The conversions of a method reference's result that the metafactory did itself (an {@code int} method for a {@code float} interface, boxing,
     * unboxing, a dropped result): the generated adapter returns the value itself, and without them the verifier rejects the whole class.
     */
    static void adaptResult(MethodNode m, Type from, Type to) {
        if (from.equals(to) || from.getSort() == Type.VOID) return;
        if (to.getSort() == Type.VOID) {
            m.visitInsn(from.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
            return;
        }
        boolean fromObject = from.getSort() >= Type.ARRAY;
        boolean toObject = to.getSort() >= Type.ARRAY;
        if (fromObject && toObject) {
            // a generic implementation answers Object (factory::apply); the metafactory cast it to the interface's type
            if (!to.getDescriptor().equals("Ljava/lang/Object;")) m.visitTypeInsn(Opcodes.CHECKCAST, to.getInternalName());
            return;
        }
        var g = new org.objectweb.asm.commons.GeneratorAdapter(Opcodes.ASM9, m, m.access, m.name, m.desc) { };
        if (fromObject) g.unbox(to);
        else if (toObject) g.valueOf(from);
        else g.cast(from, to);
    }

    /** Functional interfaces whose buffer parameter became a {@code RegistryFriendlyByteBuf}: a lambda written for the 1.20.1 {@code FriendlyByteBuf} would not link. */
    private static final java.util.Set<String> REGISTRY_BUFFER_INTERFACES = java.util.Set.of("net/neoforged/neoforge/network/IContainerFactory");

    /**
     * {@code (id, inv, buf) -> ...} for {@code IContainerFactory}: the lambda method keeps taking the {@code FriendlyByteBuf} (a supertype), but the
     * metafactory's own method types must name the {@code RegistryFriendlyByteBuf} of the interface.
     */
    private static boolean holderSetFactoryLambda(MethodNode method, org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
        String target = "Lnet/neoforged/neoforge/registries/holdersets/HolderSetType;";
        String compat = Mc1201Tables.HELPER_PACKAGE + "HolderSetTypeCompat";
        String factory = "L" + compat + "$Factory;";
        Type legacySam = Type.getMethodType("(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Codec;Z)Lcom/mojang/serialization/Codec;");
        if (!indy.desc.endsWith(")" + target) || !indy.name.equals("makeCodec")
                || !indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                || indy.bsmArgs.length < 3 || !legacySam.equals(indy.bsmArgs[0])) return false;
        indy.desc = indy.desc.substring(0, indy.desc.length() - target.length()) + factory;
        method.instructions.insert(indy, new MethodInsnNode(Opcodes.INVOKESTATIC, compat, "adapt", "(" + factory + ")" + target, false));
        return true;
    }

    private static void registryBufferLambda(org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
        if (!d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || d.bsmArgs.length < 3) return;
        if (!REGISTRY_BUFFER_INTERFACES.contains(Type.getReturnType(d.desc).getInternalName())) return;
        for (int i : new int[] {0, 2}) {
            if (!(d.bsmArgs[i] instanceof Type t) || t.getSort() != Type.METHOD) continue;
            d.bsmArgs[i] = Type.getMethodType(t.getDescriptor().replace("Lnet/minecraft/network/FriendlyByteBuf;", "Lnet/minecraft/network/RegistryFriendlyByteBuf;"));
        }
    }

    /**
     * Method references ({@code ItemStack::of}, {@code Foo::new}) are handles, not calls: a call rule that redirects to a static helper
     * (not the in-place {@code =} rules) applies to the handle as well; the helper takes the receiver first, as a static handle does for an
     * unbound instance reference. A bound receiver ({@code obj::method}) is passed as the first captured argument, which is the same shape.
     */
    private static void redirectHandles(org.objectweb.asm.tree.InvokeDynamicInsnNode d, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        if (d.bsmArgs == null) return;
        for (int i = 0; i < d.bsmArgs.length; i++) {
            if (!(d.bsmArgs[i] instanceof org.objectweb.asm.Handle hd)) continue;
            int tag = hd.getTag();
            // H_INVOKEINTERFACE (9) counts too: Recipe::getId, ItemStack-like interface references are handles of an interface method
            if (tag < Opcodes.H_INVOKEVIRTUAL || tag > Opcodes.H_INVOKEINTERFACE || hd.getOwner().startsWith("[")) continue;
            if (tag == Opcodes.H_INVOKEINTERFACE && isClassNow(hd.getOwner(), h)) {
                // CoreGeoBone::resetStateChanges: the method reference of an interface that is a class now (a REF_invokeInterface handle on a class fails with "should be CONSTANT_MethodRef")
                d.bsmArgs[i] = hd = new org.objectweb.asm.Handle(Opcodes.H_INVOKEVIRTUAL, hd.getOwner(), hd.getName(), hd.getDesc(), false);
                c.calls++;
                tag = hd.getTag();
            }
            if (CLASSES_THAT_BECAME_INTERFACES.contains(hd.getOwner()) && !hd.isInterface()) {
                // DataResult::success: a static method reference to a class that is an interface now
                d.bsmArgs[i] = hd = new org.objectweb.asm.Handle(tag == Opcodes.H_INVOKEVIRTUAL ? Opcodes.H_INVOKEINTERFACE : tag, hd.getOwner(), hd.getName(), hd.getDesc(), true);
                c.calls++;
                tag = hd.getTag();
            }
            boolean ctor = tag == Opcodes.H_NEWINVOKESPECIAL;
            boolean special = tag == Opcodes.H_INVOKESPECIAL;
            String override = ctor || tag == Opcodes.H_INVOKESTATIC ? null : renamedOverride(hd.getOwner(), hd.getName(), hd.getDesc(), h, t);
            if (override == null && !ctor && (h.isMinecraft(hd.getOwner())
                    || (h.isMod(hd.getOwner()) && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) != Origin.MOD))) {
                // pack::getName through a class of the mod, FluidTags::getCollection of the game itself (a row whose descriptor holds a class a later stage
                // renames matches only now, after the class names changed): the member row of the game type, as for a direct call (rewriteBody)
                for (String ancestor : h.minecraftAncestors(hd.getOwner())) {
                    String renamed = t.renamedMember(ancestor, hd.getName(), hd.getDesc());
                    if (renamed.equals(hd.getName())) continue;
                    override = renamed;
                    break;
                }
            }
            if (override != null) {
                d.bsmArgs[i] = hd = new org.objectweb.asm.Handle(tag, hd.getOwner(), override, hd.getDesc(), hd.isInterface());
                c.calls++;
            }
            Call rule = null;
            boolean nativeRow = false;
            boolean shapeRow = false;   // found as an @virtual or @special row, which says what the receiver becomes
            // constructors are not inherited: MaterialStatsId::new (a ResourceLocation subclass) is not ResourceLocation::new
            for (String owner : ctor ? List.of(hd.getOwner()) : h.minecraftAncestors(hd.getOwner())) {
                if (special) {
                    if (hd.isInterface()) rule = t.calls.get(owner + "." + hd.getName() + hd.getDesc() + "@default");
                    if (rule == null) rule = t.calls.get(owner + "." + hd.getName() + hd.getDesc() + "@special");
                } else if (!ctor && tag != Opcodes.H_INVOKESTATIC) {
                    rule = t.calls.get(owner + "." + hd.getName() + hd.getDesc() + "@virtual");
                }
                shapeRow = rule != null;
                if (rule == null) rule = t.calls.get(owner + "." + hd.getName() + hd.getDesc());
                if (rule == null && !special) {
                    // as for a direct call: a native library's own method that a row replaces all the same
                    rule = t.calls.get(owner + "." + hd.getName() + hd.getDesc() + "@native");
                    nativeRow = rule != null && NativeClasses1201.info(hd.getOwner()) != null;
                }
                if (rule != null) break;
            }
            if (rule == null) continue;
            // texture::processLegacySkin: a row for the older static method cannot take the reference's receiver (as for a direct call)
            if (!ctor && tag != Opcodes.H_INVOKESTATIC && !shapeRow && takesNoReceiver(rule, hd.getDesc())
                    && hostHasInstanceMethod(rule, hd.getName(), hd.getDesc())) continue;
            // a mod's own static method with a Minecraft name and descriptor (ModifierItemPredicate::fromJson in a class extending ItemPredicate) is the
            // mod's, as for a direct INVOKESTATIC: redirecting it to the vanilla helper made the mod's predicate factory call the helper, which called it again
            if (tag == Opcodes.H_INVOKESTATIC && h.isMod(hd.getOwner()) && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) == Origin.MOD) continue;
            if (rule.helper().equals("=")) {
                // an in-place rename of a method that kept its descriptor (Holder::get is Holder::value now): the handle follows, unless the mod declares the method
                if (rule.helperDesc() == null && !rule.helperName().equals("-") && !ctor && tag != Opcodes.H_INVOKESTATIC
                        && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) != Origin.MOD) {
                    d.bsmArgs[i] = new org.objectweb.asm.Handle(tag, hd.getOwner(), rule.helperName(), hd.getDesc(), hd.isInterface());
                    c.calls++;
                } else if (rule.helperDesc() != null && c.current != null && !ctor && !special
                        && (sameOrCastBack(Type.getReturnType(hd.getDesc()), Type.getReturnType(rule.helperDesc()), h)
                                || narrowsReturn(h, Type.getReturnType(hd.getDesc()), Type.getReturnType(rule.helperDesc()))) && !(tag != Opcodes.H_INVOKESTATIC
                        && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) == Origin.MOD)) {
                    // the renamed method also changed its descriptor (FriendlyByteBuf::writeNbt takes a Tag now): the reference goes through a generated method
                    // with the old shape, whose call the rule rewrites like a direct call (not for super::m: a static method cannot make that super call)
                    d.bsmArgs[i] = trampoline(c, hd, tag, trampolineReceiver(d, i, hd, tag, c.current, h));
                    c.calls++;
                }
                continue;
            }
            if (rule.helper().startsWith("=")) {
                if (c.current != null && !(tag != Opcodes.H_INVOKESTATIC && !ctor && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) == Origin.MOD)) {
                    d.bsmArgs[i] = trampoline(c, hd, tag, trampolineReceiver(d, i, hd, tag, c.current, h));
                    c.calls++;
                }
                continue;
            }
            if (!ctor && !nativeRow && tag != Opcodes.H_INVOKESTATIC && h.declaredIn(hd.getOwner(), hd.getName(), hd.getDesc()) == Origin.MOD) {
                if (!special && c.current != null && t.calls.containsKey(rule.owner() + "." + hd.getName() + hd.getDesc() + "@own")) {
                    // tank::save: the generated method makes the call, which the row then completes
                    d.bsmArgs[i] = trampoline(c, hd, tag, trampolineReceiver(d, i, hd, tag, c.current, h));
                    c.calls++;
                }
                continue;
            }
            String desc = rule.helperDesc();
            if (desc == null) {
                if (ctor) desc = hd.getDesc().substring(0, hd.getDesc().length() - 1) + "L" + hd.getOwner() + ";";
                else desc = tag == Opcodes.H_INVOKESTATIC ? hd.getDesc() : "(L" + rule.owner() + ";" + hd.getDesc().substring(1);
            }
            // A method handle has no following POP instruction to discard a changed return value. Keep it legacy-shaped;
            // direct call sites can be adapted safely when the old return value is immediately discarded.
            if (Type.getReturnType(hd.getDesc()).getSort() != Type.VOID && Type.getReturnType(desc).getSort() == Type.VOID) continue;
            d.bsmArgs[i] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, rule.helper(), rule.helperName(), desc, false);
            if (i == 1 && d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) widenCaptured(d, desc);
            c.calls++;
        }
    }

    /**
     * Whether a renamed method's new return type still answers its old one: the same type, or a subtype (Registry::getOrCreateHolderOrThrow returned a
     * Holder, Registry::getHolderOrThrow returns a Holder.Reference), so a trampoline of the old shape can return the new method's value as is.
     */
    static boolean narrowsReturn(Mc1201Hierarchy h, Type before, Type now) {
        if (now.equals(before)) return true;
        if (before.getSort() != Type.OBJECT || now.getSort() != Type.OBJECT) return false;
        return before.getInternalName().equals("java/lang/Object") || h.isSubclassOf(now.getInternalName(), before.getInternalName());
    }

    /**
     * A lambda whose implementation became a static helper: the metafactory wants the captured values typed exactly as the helper's leading
     * parameters, where a virtual implementation took a receiver of any subclass ({@code BooleanValue::get} captures a {@code BooleanValue}, and the
     * helper of {@code ConfigValue.get} takes a {@code ConfigValue}). The factory's parameters widen to the helper's; the call site's values still fit.
     */
    private static void widenCaptured(org.objectweb.asm.tree.InvokeDynamicInsnNode d, String implDesc) {
        Type[] captured = Type.getArgumentTypes(d.desc);
        Type[] impl = Type.getArgumentTypes(implDesc);
        boolean changed = false;
        for (int k = 0; k < captured.length && k < impl.length; k++) {
            if (captured[k].getSort() == Type.OBJECT && impl[k].getSort() == Type.OBJECT && !captured[k].equals(impl[k])) {
                captured[k] = impl[k];
                changed = true;
            }
        }
        if (changed) d.desc = Type.getMethodDescriptor(Type.getReturnType(d.desc), captured);
    }

    /**
     * The receiver type of a trampoline for an instance handle, or null for the handle's owner. A method reference to a protected method a class
     * inherits from another package ({@code this::addButton} in a {@code Screen} subclass) was legal because its receiver is that class: the static
     * trampoline that now makes the call must take the receiver as that class too, or the verifier refuses the protected call on a receiver of the
     * owner's type ("Bad access to protected data in invokevirtual"). The call site says which receiver the lambda holds: the bound receiver (first
     * captured value) or, for an unbound reference, the first parameter of the instantiated method type. When that is the calling class or a subclass of
     * it, the trampoline takes the calling class, whatever the method's access (a public method accepts that receiver as well).
     */
    static String trampolineReceiver(org.objectweb.asm.tree.InvokeDynamicInsnNode d, int i, org.objectweb.asm.Handle hd, int tag, ClassNode node,
            Mc1201Hierarchy h) {
        if (node == null || (tag != Opcodes.H_INVOKEVIRTUAL && tag != Opcodes.H_INVOKESPECIAL) || hd.getOwner().equals(node.name)) return null;
        if (packageOf(hd.getOwner()).equals(packageOf(node.name)) || !h.isSubclassOf(node.name, hd.getOwner())) return null;
        if (i != 1 || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || d.bsmArgs.length < 3) return null;
        Type[] captured = Type.getArgumentTypes(d.desc);
        Type receiver = null;
        if (captured.length > 0) receiver = captured[0];
        else if (d.bsmArgs[2] instanceof Type inst && inst.getSort() == Type.METHOD && inst.getArgumentTypes().length > 0) receiver = inst.getArgumentTypes()[0];
        if (receiver == null || receiver.getSort() != Type.OBJECT) return null;
        String r = receiver.getInternalName();
        return r.equals(node.name) || h.isSubclassOf(r, node.name) ? node.name : null;
    }

    private static String packageOf(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? "" : internalName.substring(0, slash);
    }

    /**
     * A handle whose call the tables rewrite in place (a {@code =args} constructor row: {@code BucketItem::new}) cannot name a helper: the handle goes to a
     * generated static method of the class that makes the call the handle stood for, and the normal rewrite then changes that call.
     */
    static org.objectweb.asm.Handle trampoline(Counts c, org.objectweb.asm.Handle hd, int tag, String receiver) {
        ClassNode node = c.current;
        Type[] args = Type.getArgumentTypes(hd.getDesc());
        Type ret = Type.getReturnType(hd.getDesc());
        boolean ctor = tag == Opcodes.H_NEWINVOKESPECIAL;
        boolean isStatic = tag == Opcodes.H_INVOKESTATIC;
        StringBuilder desc = new StringBuilder("(");
        if (!ctor && !isStatic) desc.append('L').append(receiver != null ? receiver : hd.getOwner()).append(';');
        for (Type a : args) desc.append(a.getDescriptor());
        desc.append(')').append(ctor ? "L" + hd.getOwner() + ";" : ret.getDescriptor());
        String name = "lambda$mcc1201$" + (node.methods.size() + c.trampolines.size());
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, desc.toString(), null, null);
        org.objectweb.asm.tree.InsnList il = m.instructions;
        int slot = 0;
        if (ctor) {
            il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, hd.getOwner()));
            il.add(new org.objectweb.asm.tree.InsnNode(Opcodes.DUP));
        } else if (!isStatic) {
            il.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot++));
        }
        for (Type a : args) {
            il.add(new org.objectweb.asm.tree.VarInsnNode(a.getOpcode(Opcodes.ILOAD), slot));
            slot += a.getSize();
        }
        int op = ctor ? Opcodes.INVOKESPECIAL : isStatic ? Opcodes.INVOKESTATIC : tag == Opcodes.H_INVOKEINTERFACE ? Opcodes.INVOKEINTERFACE : tag == Opcodes.H_INVOKESPECIAL ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL;
        il.add(new MethodInsnNode(op, hd.getOwner(), hd.getName(), hd.getDesc(), hd.isInterface()));
        il.add(new org.objectweb.asm.tree.InsnNode(ctor ? Opcodes.ARETURN : ret.getOpcode(Opcodes.IRETURN)));
        m.maxStack = slot + 3;
        m.maxLocals = slot;
        c.trampolines.add(m);
        return new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, node.name, name, desc.toString(), (node.access & Opcodes.ACC_INTERFACE) != 0);
    }

    private static final String SUPER_CALLS = Mc1201Tables.HELPER_PACKAGE + "SuperCalls";
    /** Forge 1.18.2's ForgeIngameGui as forward stage B renames it (the instance overlays receive). */
    private static final String FORGE_INGAME_GUI_1182 = "org/kylebeep/legacyconnector/v1_18_2/client/gui/ForgeIngameGui1182";

    /**
     * {@link #redirect}, with a super call marked around the helper call (see {@code SuperCalls}): a super call of a bridged method, and a super call of
     * the very method that makes it ({@code getMaterials} calling {@code super.getMaterials}). A helper may answer such a call by calling the method on the
     * object again (virtually, or through the legacy interface the class implements), which lands in the mod's own override, which makes the super call
     * again, without end; so that method gets a guard at its start ({@link #superReentryGuard}) that answers the second entry as the super class does.
     */
    private static boolean redirectMarked(MethodNode m, MethodInsnNode call, Mc1201Hierarchy h, Mc1201Tables t, ClassNode caller) {
        boolean superCall = caller != null && call.getOpcode() == Opcodes.INVOKESPECIAL && !call.itf && (m.access & Opcodes.ACC_STATIC) == 0
                && h.declaredIn(call.owner, call.name, call.desc) != Origin.MOD;
        boolean selfSuper = superCall && !call.name.equals("<init>") && m.name.equals(call.name) && m.desc.equals(call.desc)
                && (caller.access & Opcodes.ACC_INTERFACE) == 0;
        boolean mark = superCall && (selfSuper || t.superCallNeedsMark(call.owner, call.name, call.desc, h));
        String key = call.name + call.desc;
        AbstractInsnNode before = call.getPrevious();
        if (!redirect(m, call, h, t)) return false;
        // rewritten in place, it still is the super call: nothing comes back (and what stands in front of it may be a converter of its arguments)
        if (!mark || m.instructions.contains(call)) return true;
        AbstractInsnNode now = before == null ? m.instructions.getFirst() : before.getNext();
        if (!(now instanceof MethodInsnNode helper) || helper.getOpcode() != Opcodes.INVOKESTATIC) return true;
        if (selfSuper) superReentryGuard(m, key, caller);
        InsnList enter = new InsnList();
        enter.add(new VarInsnNode(Opcodes.ALOAD, 0));
        enter.add(new org.objectweb.asm.tree.LdcInsnNode(key));
        superCallsWithClass(enter, "enter", caller, "V");
        m.instructions.insertBefore(helper, enter);
        exitAfter(m, helper);
        m.maxStack += 3;
        return true;
    }

    /**
     * {@code SuperCalls.<name>(self, key, the class this code runs in)}. A mixin's code runs in its target, which only Mixin knows: it turns the mixin's
     * own class constant into the target's, and leaves a string alone.
     */
    private static void superCallsWithClass(InsnList il, String name, ClassNode in, String returns) {
        boolean mixin = isMixinClass(in);
        il.add(new org.objectweb.asm.tree.LdcInsnNode(mixin ? Type.getObjectType(in.name) : in.name));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SUPER_CALLS, name, "(Ljava/lang/Object;Ljava/lang/String;" + (mixin ? "Ljava/lang/Class;)" : "Ljava/lang/String;)")
                + returns, false));
    }

    /**
     * The mark ends when the helper returns, and also when it throws: a mark left behind sends the next ordinary call of the method to the super class,
     * which has no such method any more (one recipe that failed to parse made every later one of its serializer fail). The handler sits right behind the
     * call, inside whatever try blocks of the mod cover it.
     */
    static void exitAfter(MethodNode m, MethodInsnNode helper) {
        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode handler = new LabelNode();
        LabelNode done = new LabelNode();
        InsnList after = new InsnList();
        after.add(end);
        after.add(new JumpInsnNode(Opcodes.GOTO, done));
        after.add(handler);
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SUPER_CALLS, "exit", "()V", false));
        after.add(new InsnNode(Opcodes.ATHROW));
        after.add(done);
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SUPER_CALLS, "exit", "()V", false));
        m.instructions.insertBefore(helper, start);
        m.instructions.insert(helper, after);
        // first in the table: the innermost block of the call
        m.tryCatchBlocks.add(0, new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, null));
    }

    /**
     * At the start of the mod method {@code m} whose redirected super call has its own name and descriptor: when it is entered again on the same object while
     * that super call is pending ({@code SuperCalls.reentered}), the helper has dispatched back to the override; the method then answers as its super class
     * does ({@code SuperCalls.invokeSuper}: an invokespecial of the super class's method, found when it runs), instead of running the override again.
     * Added once per method. The class and method type are constants, so later stages' renames reach them.
     */
    static void superReentryGuard(MethodNode m, String key, ClassNode caller) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof MethodInsnNode mi && mi.owner.equals(SUPER_CALLS) && mi.name.equals("reentered")) return;
        }
        Type[] args = Type.getArgumentTypes(m.desc);
        Type ret = Type.getReturnType(m.desc);
        InsnList g = new InsnList();
        LabelNode run = new LabelNode();
        g.add(new VarInsnNode(Opcodes.ALOAD, 0));
        g.add(new org.objectweb.asm.tree.LdcInsnNode(key));
        superCallsWithClass(g, "reentered", caller, "Z");
        g.add(new JumpInsnNode(Opcodes.IFEQ, run));
        g.add(new VarInsnNode(Opcodes.ALOAD, 0));
        g.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getObjectType(caller.name)));
        g.add(new org.objectweb.asm.tree.LdcInsnNode(m.name));
        g.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getMethodType(m.desc)));
        g.add(new org.objectweb.asm.tree.LdcInsnNode(args.length));
        g.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        int slot = 1;
        for (int i = 0; i < args.length; i++) {
            g.add(new InsnNode(Opcodes.DUP));
            g.add(new org.objectweb.asm.tree.LdcInsnNode(i));
            g.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot));
            box(g, args[i]);
            g.add(new InsnNode(Opcodes.AASTORE));
            slot += args[i].getSize();
        }
        g.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SUPER_CALLS, "invokeSuper",
                "(Ljava/lang/Object;Ljava/lang/Class;Ljava/lang/String;Ljava/lang/invoke/MethodType;[Ljava/lang/Object;)Ljava/lang/Object;", false));
        if (ret.getSort() == Type.VOID) {
            g.add(new InsnNode(Opcodes.POP));
            g.add(new InsnNode(Opcodes.RETURN));
        } else {
            unbox(g, ret);
            g.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        }
        g.add(run);
        m.instructions.insert(g);
        m.maxStack += 8;
    }

    private static void box(InsnList g, Type t) {
        String w = wrapper(t);
        if (w != null) g.add(new MethodInsnNode(Opcodes.INVOKESTATIC, w, "valueOf", "(" + t.getDescriptor() + ")L" + w + ";", false));
    }

    private static void unbox(InsnList g, Type t) {
        String w = wrapper(t);
        if (w == null) {
            g.add(new TypeInsnNode(Opcodes.CHECKCAST, t.getSort() == Type.ARRAY ? t.getDescriptor() : t.getInternalName()));
            return;
        }
        g.add(new TypeInsnNode(Opcodes.CHECKCAST, w));
        g.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, w, t.getClassName() + "Value", "()" + t.getDescriptor(), false));
    }

    private static String wrapper(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.FLOAT -> "java/lang/Float";
            case Type.LONG -> "java/lang/Long";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }

    /** Methods {@code java.lang.Object} declares that a table row may redirect: only calls whose owner is Object itself. */
    private static final java.util.Set<String> OBJECT_METHODS = java.util.Set.of("toString()Ljava/lang/String;", "hashCode()I", "equals(Ljava/lang/Object;)Z");

    /** The first rule found at the receiver type or one of its Minecraft ancestors, if no mod class declares the method. */
    static boolean redirect(MethodNode m, MethodInsnNode call, Mc1201Hierarchy h, Mc1201Tables t) {
        Call rule = null;
        boolean special = call.getOpcode() == Opcodes.INVOKESPECIAL;
        boolean nativeRow = false, specialRow = false, virtualRow = false;
        for (String owner : h.minecraftAncestors(call.owner)) {
            // Interface.super.method(): the old interface's own default. A super call into a class (Sheep) runs that class's method and never takes such a row
            if (special && call.itf) rule = t.calls.get(owner + "." + call.name + call.desc + "@default");
            if (special && rule == null) rule = t.calls.get(owner + "." + call.name + call.desc + "@special");
            else if (!special) rule = t.calls.get(owner + "." + call.name + call.desc + "@virtual");   // rows that must not touch super calls
            specialRow = special && rule != null;
            virtualRow = !special && rule != null;
            if (rule == null) rule = t.calls.get(owner + "." + call.name + call.desc);
            if (rule == null && !special) {
                rule = t.calls.get(owner + "." + call.name + call.desc + "@native");
                nativeRow = rule != null;
            }
            if (rule != null) break;
        }
        if (rule == null && special && h.reachesUnknown(call.owner)) {
            // super.appendHoverText(...) through a class of a library that is not in the set (its native 1.21.1 build replaces the 1.20.1 copy): the class is not
            // known, and the old signature does not exist in it either way, so the rule of the Minecraft method with that name and descriptor applies
            rule = t.specialRuleForUnknown(call.name, call.desc);
        }
        if (rule == null) return false;
        // a method the native 1.21.1 library still declares is a real target, so rows leave it alone; an @native row is for a method that kept its
        // signature but answers differently for a translated mod (PuzzlesLib's loader query), on a call made through the library's own class
        boolean nativeTarget = nativeRow && NativeClasses1201.info(call.owner) != null;
        if (call.getOpcode() != Opcodes.INVOKESTATIC && !special && !nativeTarget && h.declaredIn(call.owner, call.name, call.desc) == Origin.MOD) {
            return ownAnswer(m, call, t.calls.get(rule.owner() + "." + call.name + call.desc + "@own"));
        }
        // an abstract class of the mod that declares a method the host no longer has (Forge's createTileEntity) calls its subclasses' own: the row's default
        // asked the block again, which ended back in that call until the stack ran out
        if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && h.modDeclaresAbstract(call.owner, call.name, call.desc) && !hostHasInstanceMethod(rule, call.name, call.desc)) {
            return ownAnswer(m, call, t.calls.get(rule.owner() + "." + call.name + call.desc + "@own"));
        }
        // a row on Object stands for a legacy interface erased to Object (Forge's IForgeRegistryEntry): Object itself declares no such method, so a mod's own
        // abstract method of that name and descriptor is not an override of it (Registrate's Builder.getRegistryType() went to the registry entry helper and
        // answered the builder's class: "Unknown registration ... for type BlockBuilder", no block of the mod registered)
        if (call.getOpcode() != Opcodes.INVOKESTATIC && "java/lang/Object".equals(rule.owner()) && h.modDeclaresAbstract(call.owner, call.name, call.desc)) return false;
        // a row for a method Object itself declares (toString) is for calls made on a receiver typed Object (a script engine's host object): a call on
        // any other class resolves to that class's own method, and the rows of Minecraft classes (Item.toString) are found before this one
        if (call.getOpcode() != Opcodes.INVOKESTATIC && "java/lang/Object".equals(rule.owner()) && !"java/lang/Object".equals(call.owner)
                && OBJECT_METHODS.contains(call.name + call.desc)) return false;
        // a static method the mod declares is its own even when an ancestor's instance method has its name and descriptor (Botania's
        // TileCorporeaIndex.clearCache() met the row of BlockEntity.clearCache(): the redirect left no receiver for the helper, a VerifyError)
        if (call.getOpcode() == Opcodes.INVOKESTATIC && !nativeTarget && h.isMod(call.owner) && h.declaredIn(call.owner, call.name, call.desc) == Origin.MOD) return false;
        // a super call row is meant for the class it names, also when that native library class still declares the method (Curios' empty default)
        if (special && (specialRow ? h.declaredBelow(call.owner, rule.owner(), call.name, call.desc) : h.declaredIn(call.owner, call.name, call.desc)) == Origin.MOD) return false;
        String hd = rule.helperDesc();
        if (rule.helper().startsWith("=")) {
            Type before = Type.getReturnType(call.desc);
            inPlace(m, call, rule);
            keepNarrowedReturn(m, call, before, h);
            return true;
        }
        if (hd == null) hd = call.getOpcode() == Opcodes.INVOKESTATIC ? call.desc : "(L" + rule.owner() + ";" + call.desc.substring(1);
        // a plain row whose helper takes only the method's parameters was written for the static method of an older version; this call has a receiver
        boolean unusedReceiver = call.getOpcode() != Opcodes.INVOKESTATIC && !specialRow && !virtualRow && takesNoReceiver(rule, call.desc);
        if (unusedReceiver && hostHasInstanceMethod(rule, call.name, call.desc)) return false;
        Type oldReturn = Type.getReturnType(call.desc);
        Type helperReturn = Type.getReturnType(hd);
        if (oldReturn.getSort() != Type.VOID && helperReturn.getSort() == Type.VOID) {
            // A return-type change from value to void is safe only when the old value is immediately discarded.
            // If the caller observes it, leave the call untouched so SoftLink1201 reports the unsupported behavior
            // instead of fabricating a result with different semantics.
            AbstractInsnNode discarded = call.getNext();
            while (discarded != null && discarded.getOpcode() < 0) discarded = discarded.getNext();
            int popOpcode = oldReturn.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP;
            if (discarded == null || discarded.getOpcode() != popOpcode) return false;
            m.instructions.remove(discarded);
        }
        if (call.getOpcode() != Opcodes.INVOKESTATIC && !special && call.owner.startsWith("net/minecraft/client/") && hd.startsWith("(L" + rule.owner() + ";")) {
            castClientReceiver(m, call, rule.owner());
        }
        if (call.getOpcode() != Opcodes.INVOKESTATIC && hd.startsWith("(Ljava/lang/Object;")) dropReceiverCast(m, call);
        if (unusedReceiver) dropReceiver(m, call);
        MethodInsnNode replaced = new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), rule.helperName(), hd, false);
        m.instructions.set(call, replaced);
        // a helper that cannot name the library type it returns (the layer does not compile against it) answers Object: the caller gets its own type back
        if (helperReturn.getSort() == Type.OBJECT && helperReturn.getInternalName().equals("java/lang/Object")
                && oldReturn.getSort() == Type.OBJECT && !oldReturn.getInternalName().equals("java/lang/Object")) {
            m.instructions.insert(replaced, new TypeInsnNode(Opcodes.CHECKCAST, oldReturn.getInternalName()));
        }
        return true;
    }

    /**
     * An {@code @own} row: the mod's own override of the method is called as it is, and the helper gets the receiver, the argument and the override's answer,
     * and answers instead. For what the game's part of the old method did and the 1.21.1 method the override now calls no longer does. Only for a method
     * with one argument of one slot, so that receiver and argument can be doubled as they lie on the stack.
     */
    private static boolean ownAnswer(MethodNode m, MethodInsnNode call, Call own) {
        if (own == null) return false;
        Type[] args = Type.getArgumentTypes(call.desc);
        Type answer = Type.getReturnType(call.desc);
        if (args.length != 1 || args[0].getSize() != 1 || answer.getSize() != 1 || answer.getSort() == Type.VOID) {
            throw new IllegalStateException("an @own row needs one argument of one slot and an answer: " + call.name + call.desc);
        }
        m.instructions.insertBefore(call, new InsnNode(Opcodes.DUP2));
        m.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, own.helper(), own.helperName(), own.helperDesc(), false));
        m.maxStack += 2;
        return true;
    }

    /** A row with a helper of its own that has a parameter for each of the method's (maybe of a wider type, as LevelReader for LevelAccessor): no place for a receiver. */
    private static boolean takesNoReceiver(Call rule, String desc) {
        if (rule.helperDesc() == null) return false;
        Type[] takes = Type.getArgumentTypes(rule.helperDesc()), given = Type.getArgumentTypes(desc);
        if (takes.length != given.length) return false;
        for (int i = 0; i < takes.length; i++) {
            if (!takes[i].equals(given[i]) && (takes[i].getSort() != Type.OBJECT || given[i].getSort() < Type.ARRAY)) return false;
        }
        return true;
    }

    /**
     * Whether 1.21.1 still declares the method as the instance method the mod's call was compiled against ({@code HttpTexture.processLegacySkin}: static
     * until 1.16, an instance method since). Such a call is left as it is: the row is for the older static form.
     */
    private static boolean hostHasInstanceMethod(Call rule, String name, String desc) {
        return Boolean.FALSE.equals(McMembers1201.isStatic(rule.owner(), name + desc));
    }

    /**
     * Takes the receiver from under the arguments of a call that is about to go to a helper without one. Left on the stack it stays under the helper's
     * result, and the next instruction that looks deeper (a {@code putfield} storing that result) fails verification.
     */
    private static void dropReceiver(MethodNode m, MethodInsnNode call) {
        Type[] args = Type.getArgumentTypes(call.desc);
        int[] slots = new int[args.length];
        InsnList out = new InsnList();
        for (int i = args.length - 1; i >= 0; i--) {
            slots[i] = m.maxLocals;
            m.maxLocals += args[i].getSize();
            out.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slots[i]));
        }
        out.add(new InsnNode(Opcodes.POP));
        for (int i = 0; i < args.length; i++) out.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slots[i]));
        m.instructions.insertBefore(call, out);
    }

    /**
     * A helper that takes the receiver as Object makes the receiver's own type unnecessary: {@code ((SomeAccessor) Minecraft.getInstance()).getX()}
     * with a row for {@code SomeAccessor.getX} keeps its {@code CHECKCAST SomeAccessor} otherwise, and the JVM links that class when the cast runs
     * (NoClassDefFoundError when the library class is absent, as Better Combat's mixin accessor is: a mixin interface is never loadable), and a
     * stand-in interface the value does not implement fails the cast (Scala casts {@code feature.squared()} to 1.16's {@code Decoratable} before
     * {@code .count(n)}; the value is a 1.21.1 configured feature). The cast in front of the call is dropped when each argument after the receiver
     * is pushed by one plain instruction (a local, a constant), so the receiver is right under them.
     */
    private static void dropReceiverCast(MethodNode m, MethodInsnNode call) {
        int args = Type.getArgumentTypes(call.desc).length;
        AbstractInsnNode prev = call.getPrevious();
        for (int i = 0; ; i++) {
            while (prev != null && prev.getOpcode() < 0) prev = prev.getPrevious();
            if (i == args || prev == null) break;
            if (!plainPush(prev)) return;
            prev = prev.getPrevious();
        }
        if (prev instanceof TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST && cast.desc.equals(call.owner)) m.instructions.remove(cast);
    }

    /** One instruction that pushes one value and reads nothing from the stack: a local or a constant. */
    private static boolean plainPush(AbstractInsnNode in) {
        int op = in.getOpcode();
        return (op >= Opcodes.ACONST_NULL && op <= Opcodes.LDC) || (op >= Opcodes.ILOAD && op <= Opcodes.ALOAD);
    }

    /**
     * The receiver of a call that becomes a static helper call is a client class ({@code Minecraft.player} is a LocalPlayer) passed where the helper wants a
     * supertype: the verifier loads the client class to check that, and a dedicated server refuses to load it (RuntimeDistCleaner) while the class is
     * linked. A CHECKCAST in front of the call (after parking the arguments) types the value as the supertype without loading anything.
     */
    static void castClientReceiver(MethodNode m, MethodInsnNode call, String target) {
        // the call's own owner is the helper's receiver type: the old call made the verifier check the same assignment, so the cast links nothing new.
        // Leaving it out keeps big methods (1.16 model constructors with thousands of part calls) under the JVM's 64 KB code limit
        if (call.owner.equals(target)) return;
        Type[] args = Type.getArgumentTypes(call.desc);
        int need = 0;
        for (Type a : args) need += a.getSize();
        int base = spillBase(m, need);
        int[] slot = new int[args.length];
        int next = base;
        for (int i = 0; i < args.length; i++) {
            slot[i] = next;
            next += args[i].getSize();
        }
        org.objectweb.asm.tree.InsnList il = new org.objectweb.asm.tree.InsnList();
        for (int i = args.length - 1; i >= 0; i--) il.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slot[i]));
        il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, target));
        for (int i = 0; i < args.length; i++) il.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot[i]));
        m.instructions.insertBefore(call, il);
    }

    /** Spill areas handed out per method: {base, end}. Weak keys: a method node is dropped with its class. */
    private static final java.util.Map<MethodNode, int[]> SPILLS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * First local of a spill area of {@code need} slots for arguments parked around one call. The values live only between their store and their load
     * right in front of the call (straight-line code), so every call site of a method shares one area, as long as nothing else took locals after it
     * (then a new area starts at the end). A fresh area per call site pushed big methods past local 255, where every load and store takes the four-byte
     * wide form.
     */
    static int spillBase(MethodNode m, int need) {
        int[] area = SPILLS.get(m);
        if (area == null || area[1] != m.maxLocals) {
            area = new int[] {m.maxLocals, m.maxLocals};
            SPILLS.put(m, area);
        }
        area[1] = Math.max(area[1], area[0] + need);
        m.maxLocals = area[1];
        return area[0];
    }

    /**
     * A rule that keeps the call but changes it: {@code =} renames and/or re-describes it (opcode and receiver stay), {@code =swap} also swaps the
     * last two arguments (both one slot wide: constructors that exchanged two parameters), {@code =pop} drops the last argument (one slot), {@code =retarg} answers the
     * only (one slot) argument of a method that returns void now, {@code =ret} discards
     * the result of a method that used to return void.
     */
    /**
     * A row that keeps the call and gives the 1.21.1 descriptor may narrow a Minecraft return type to a subclass ({@code TerrainParticle.updateSprite}
     * answered {@code Particle}, now {@code TerrainParticle}). The code after the call was verified with the old type; with the narrower one the verifier must
     * load both classes to check that the value fits where the old type was passed ({@code ParticleEngine.add(Particle)}), which loads a client class when
     * the common class holding that code (a lambda run on the client only) is linked on a dedicated server. A {@code CHECKCAST} to the old type restores the
     * type the code was compiled against; it is never false (the new type is a subclass) and costs no class loading at verification.
     * A row may also widen it to a supertype the old type extends or implements (1.16's {@code Screen.addButton} answered the widget, 1.17's
     * {@code addRenderableWidget} answers a {@code GuiEventListener}): the same cast gives the code back the type it uses, as javac casts a generic result.
     */
    /**
     * A trampoline for an in-place row may change the return type only where the direct call's rewrite casts it back ({@link #keepNarrowedReturn}):
     * {@code this::addButton} (1.16 {@code addButton(AbstractWidget)AbstractWidget}, 1.17 {@code addRenderableWidget(GuiEventListener)GuiEventListener}).
     */
    private static boolean sameOrCastBack(Type before, Type after, Mc1201Hierarchy h) {
        if (before.equals(after)) return true;
        if (before.getSort() != Type.OBJECT || after.getSort() != Type.OBJECT) return false;
        String old = before.getInternalName();
        return h.isMinecraft(old) && (h.isSubclassOf(after.getInternalName(), old) || h.isSubclassOf(old, after.getInternalName()));
    }

    static void keepNarrowedReturn(MethodNode m, MethodInsnNode call, Type before, Mc1201Hierarchy h) {
        Type after = Type.getReturnType(call.desc);
        if (before.getSort() != Type.OBJECT || after.getSort() != Type.OBJECT || before.equals(after)) return;
        String old = before.getInternalName();
        if (!h.isMinecraft(old) || !(h.isSubclassOf(after.getInternalName(), old) || h.isSubclassOf(old, after.getInternalName()))) return;
        m.instructions.insert(call, new TypeInsnNode(Opcodes.CHECKCAST, old));
    }

    /** {@code new X(...)} (NEW, DUP, the arguments, the constructor call) built by the static factory a call row names instead. */
    private static void toFactory(MethodNode m, MethodInsnNode call, TypeInsnNode made, Call rule) {
        m.instructions.remove(made.getNext());
        m.instructions.remove(made);
        String hd = rule.helperDesc() != null ? rule.helperDesc() : call.desc.substring(0, call.desc.length() - 1) + "L" + call.owner + ";";
        // "factory@this": the factory also gets the object whose method builds the value (null in a static method or a constructor, where
        // this may not be initialised yet), as a last Object argument (a 1.17 block entity data packet takes the type of the block entity building it)
        boolean withCaller = rule.helperName().endsWith("@this");
        String factory = withCaller ? rule.helperName().substring(0, rule.helperName().length() - "@this".length()) : rule.helperName();
        MethodInsnNode made2 = new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), factory, hd, false);
        m.instructions.set(call, made2);
        if (withCaller) {
            boolean noThis = (m.access & Opcodes.ACC_STATIC) != 0 || m.name.equals("<init>");
            m.instructions.insertBefore(made2, noThis ? new InsnNode(Opcodes.ACONST_NULL) : new VarInsnNode(Opcodes.ALOAD, 0));
            m.maxStack++;
        }
    }

    /**
     * The in-place rewrite of one call by a {@code =} row ({@code =args}, {@code =swap}, {@code =pop}, ...), exactly as {@code rewriteBody} applies it, for code
     * generated after the class was migrated (a constructor invoker stood in by {@code Mixin1201}). {@code =args} spills to fresh locals from
     * {@code m.maxLocals} and raises it; the caller sets {@code maxStack}.
     */
    static void rewriteInPlace(MethodNode m, MethodInsnNode call, Call rule) {
        inPlace(m, call, rule);
    }

    private static void inPlace(MethodNode m, MethodInsnNode call, Call rule) {
        if (rule.helper().equals("=args") || rule.helper().startsWith("=args:")) {
            rewriteArgs(m, call, rule);
            // "=args:newName" also renames the call (1.19.2 super.renderButton(poseStack, ...) is super.renderWidget(graphics, ...) in 1.20.1)
            if (rule.helper().startsWith("=args:")) call.name = rule.helper().substring("=args:".length());
            return;
        }
        if (rule.helper().startsWith("=post:")) {
            // "=post:Class.method": the call takes the new descriptor, and its new result goes through a static helper (new return type to Object) whose
            // answer is cast to the old return type (1.21.1 trigger factories answer a Criterion where 1.20.1's answered the condition inside it)
            String token = rule.helper().substring("=post:".length());
            Type oldReturn = Type.getReturnType(call.desc);
            if (!rule.helperName().equals("-")) call.name = rule.helperName();
            call.desc = rule.helperDesc();
            int dot = token.lastIndexOf('.');
            String cls = token.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            InsnList after = new InsnList();
            // an old primitive result (1.15's interactions answered a boolean, 1.16's an InteractionResult): the helper answers that primitive, no cast
            boolean primitive = oldReturn.getSort() != Type.OBJECT && oldReturn.getSort() != Type.ARRAY;
            after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1),
                    "(" + Type.getReturnType(call.desc).getDescriptor() + ")" + (primitive ? oldReturn.getDescriptor() : "Ljava/lang/Object;"), false));
            if (!primitive) after.add(new TypeInsnNode(Opcodes.CHECKCAST, oldReturn.getInternalName()));
            m.instructions.insert(call, after);
            m.maxStack += 1;
            return;
        }
        if (rule.helper().startsWith("=ret:")) {
            returnAfter(m, call, rule.helper().substring("=ret:".length()));
            if (!rule.helperName().equals("-")) call.name = rule.helperName();
            if (rule.helperDesc() != null) call.desc = rule.helperDesc();
            return;
        }
        if (rule.helper().startsWith("=around:")) {
            around(m, call, rule);
            return;
        }
        if (rule.helper().equals("=swap")) m.instructions.insertBefore(call, new InsnNode(Opcodes.SWAP));
        else if (rule.helper().equals("=pop")) m.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
        // the method returns void now and the old one answered its (only) argument: the caller gets that argument (1.17 super.save(tag) is super.saveAdditional(tag))
        else if (rule.helper().equals("=retarg")) {
            m.instructions.insertBefore(call, new InsnNode(Opcodes.DUP_X1));
            m.maxStack++;
        }
        else if (rule.helper().equals("=swappop")) {
            // drops the second to last argument (a constructor that lost its id parameter: CustomRecipe)
            m.instructions.insertBefore(call, new InsnNode(Opcodes.SWAP));
            m.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
        }
        // four colour floats on the stack become one packed ARGB int (GeckoLib 4.9; lib-calls.tsv)
        else if (rule.helper().equals("=colour")) m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, Mc1201Tables.HELPER_PACKAGE + "GeckoCompat", "pack", "(FFFF)I", false));
        else if (rule.helper().equals("=ret")) m.instructions.insert(call, new InsnNode(Type.getReturnType(rule.helperDesc()).getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        if (!rule.helperName().equals("-")) call.name = rule.helperName();
        if (rule.helperDesc() != null) call.desc = rule.helperDesc();
    }

    /**
     * {@code =around:Class}: the call lost its return value, and the old one depended on how things stood before the call (1.16's {@code clicked} answered
     * the stack the slot had held). {@code Class.start(receiver, arguments)} is called first and answers a token, {@code Class.finish(token)} after the
     * call answers the old value. For super calls too, which a static helper cannot make.
     */
    private static void around(MethodNode m, MethodInsnNode call, Call rule) {
        String cls = rule.helper().substring("=around:".length());
        if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
        Type[] args = Type.getArgumentTypes(call.desc);
        int[] slot = new int[args.length];
        int next = m.maxLocals;
        for (int i = 0; i < args.length; i++) {
            slot[i] = next;
            next += args[i].getSize();
        }
        int token = next++;
        m.maxLocals = next;
        InsnList before = new InsnList();
        for (int i = args.length - 1; i >= 0; i--) before.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slot[i]));
        before.add(new InsnNode(Opcodes.DUP));
        StringBuilder start = new StringBuilder("(L" + rule.owner() + ";");
        for (int i = 0; i < args.length; i++) {
            before.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot[i]));
            start.append(args[i].getDescriptor());
        }
        before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, "start", start.append(")Ljava/lang/Object;").toString(), false));
        before.add(new VarInsnNode(Opcodes.ASTORE, token));
        for (int i = 0; i < args.length; i++) before.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot[i]));
        m.instructions.insertBefore(call, before);
        InsnList after = new InsnList();
        after.add(new VarInsnNode(Opcodes.ALOAD, token));
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, "finish", "(Ljava/lang/Object;)" + Type.getReturnType(call.desc).getDescriptor(), false));
        m.instructions.insert(call, after);
        m.maxStack += 2;
        if (!rule.helperName().equals("-")) call.name = rule.helperName();
        if (rule.helperDesc() != null) call.desc = rule.helperDesc();
    }

    /**
     * {@code =ret:N} / {@code =ret:Class.method}: the call lost its return value (1.16's {@code Slot.onTake} returned the stack it was given, 1.17's is
     * void); after the call the old value is pushed again: old argument N (the arguments are spilled to fresh locals first), or what a static no-argument
     * helper answers. Needed for super calls, which a static helper cannot make.
     */
    private static void returnAfter(MethodNode m, MethodInsnNode call, String token) {
        Type oldReturn = Type.getReturnType(call.desc);
        InsnList after = new InsnList();
        if (token.matches("\\d+")) {
            Type[] old = Type.getArgumentTypes(call.desc);
            int[] slot = new int[old.length];
            int next = m.maxLocals;
            for (int i = 0; i < old.length; i++) {
                slot[i] = next;
                next += old[i].getSize();
            }
            m.maxLocals = next;
            InsnList before = new InsnList();
            for (int i = old.length - 1; i >= 0; i--) before.add(new VarInsnNode(old[i].getOpcode(Opcodes.ISTORE), slot[i]));
            for (int i = 0; i < old.length; i++) before.add(new VarInsnNode(old[i].getOpcode(Opcodes.ILOAD), slot[i]));
            m.instructions.insertBefore(call, before);
            int n = Integer.parseInt(token);
            after.add(new VarInsnNode(old[n].getOpcode(Opcodes.ILOAD), slot[n]));
        } else {
            int dot = token.lastIndexOf('.');
            String cls = token.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1), "()" + oldReturn.getDescriptor(), false));
        }
        m.instructions.insert(call, after);
        m.maxStack += 2;
    }

    /**
     * {@code =args}: the call keeps its name and receiver, its arguments are produced again from the old ones. The helper-name column lists one token per
     * new parameter: {@code N} (old argument N unchanged), {@code true}/{@code false} (a new boolean constant), {@code 8.0F} (a new float constant), {@code N>getter} (a getter of old argument N), {@code this>getter} (a getter of the receiver), or {@code Class.method@a+b} (a static helper taking old arguments a and b, returning the new parameter; {@code Class.method@} takes none),
     * and the helper-descriptor column is the new descriptor. On a method call {@code ;Class.method} at the end converts the new result to the old one. The old arguments are spilled to fresh locals first, so any argument can be dropped, reordered or
     * converted (super constructors that lost an id, took a {@code Holder}...).
     */
    private static void rewriteArgs(MethodNode m, MethodInsnNode call, Call rule) {
        Type[] old = Type.getArgumentTypes(call.desc);
        Type[] now = Type.getArgumentTypes(rule.helperDesc());
        String spec = rule.helperName();
        String post = null;
        int semi = spec.indexOf(';');
        if (semi >= 0) {
            post = spec.substring(semi + 1).strip();
            spec = spec.substring(0, semi);
            if (call.name.equals("<init>") != post.indexOf('@') >= 0) {
                throw new IllegalStateException("=args post hook needs arguments for a constructor, none for a method: " + call.owner + "." + call.name + call.desc + " ;" + post);
            }
        }
        // no tokens: the new descriptor has no parameters (a constructor that lost its only one; a post hook may still take the old ones)
        String[] tokens = spec.isBlank() ? new String[0] : spec.split(",");
        if (tokens.length != now.length) throw new IllegalStateException("=args row for " + call.owner + "." + call.name + call.desc + ": " + tokens.length + " tokens for " + now.length + " parameters");
        int[] slot = new int[old.length];
        int next = m.maxLocals;
        for (int i = 0; i < old.length; i++) {
            slot[i] = next;
            next += old[i].getSize();
        }
        InsnList il = new InsnList();
        for (int i = old.length - 1; i >= 0; i--) il.add(new VarInsnNode(old[i].getOpcode(Opcodes.ISTORE), slot[i]));
        // a post hook gets the constructed object: the receiver (on top once the arguments are stored) is duplicated; an uninitialized reference may be,
        // and the constructor initializes both copies
        boolean constructor = call.name.equals("<init>");
        if (post != null && constructor) il.add(new InsnNode(Opcodes.DUP));
        // a receiver helper for a later parameter ("Class.method@this+1" as the third new parameter) reads the receiver from a local: it is buried under
        // the new parameters already pushed by then (not for a constructor: its receiver is uninitialized)
        int receiver = -1;
        for (int j = 1; j < tokens.length; j++) {
            if ((tokens[j].contains("@this") || tokens[j].strip().startsWith("this>")) && !call.name.equals("<init>")) {
                receiver = next++;
                il.add(new InsnNode(Opcodes.DUP));
                il.add(new VarInsnNode(Opcodes.ASTORE, receiver));
                break;
            }
        }
        for (int j = 0; j < now.length; j++) {
            String tok = tokens[j].strip();
            if (tok.equals("true") || tok.equals("false")) {
                if (now[j].getSort() != Type.BOOLEAN) {
                    throw new IllegalStateException("=args boolean constant for non-boolean parameter " + j + " in "
                            + call.owner + "." + call.name + call.desc);
                }
                il.add(new InsnNode(tok.equals("true") ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                continue;
            }
            if (tok.equals("null")) {
                // a new reference parameter the old call had no value for (the campfire's placing entity, added in 1.19)
                if (now[j].getSort() != Type.OBJECT && now[j].getSort() != Type.ARRAY) {
                    throw new IllegalStateException("=args null for primitive parameter " + j + " in " + call.owner + "." + call.name + call.desc);
                }
                il.add(new InsnNode(Opcodes.ACONST_NULL));
                continue;
            }
            if (tok.matches("-?\\d+(\\.\\d+)?[Ff]")) {
                // a new float parameter with a constant value ("8.0F": the wither rose's effect seconds that used to be hard-wired in the super call)
                if (now[j].getSort() != Type.FLOAT) {
                    throw new IllegalStateException("=args float constant for non-float parameter " + j + " in " + call.owner + "." + call.name + call.desc);
                }
                il.add(new org.objectweb.asm.tree.LdcInsnNode(Float.parseFloat(tok.substring(0, tok.length() - 1))));
                continue;
            }
            if (tok.startsWith("this>")) {
                // "this>getter": what a getter of the receiver answers (GeckoLib 4.9's armor bone getters take the renderer's own model,
                // getLeftArmBone() is getLeftArmBone(getGeoModel())); as the first new parameter the receiver is the value below the spilled arguments
                if (call.name.equals("<init>")) throw new IllegalStateException("=args receiver getter in a constructor call: " + call.owner + "." + call.desc);
                if (receiver >= 0) il.add(new VarInsnNode(Opcodes.ALOAD, receiver));
                else if (j == 0) il.add(new InsnNode(Opcodes.DUP));
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, call.owner, tok.substring("this>".length()), "()" + now[j].getDescriptor(), false));
                continue;
            }
            int getter = tok.indexOf('>');
            if (getter > 0) {
                // "N>getter": what a getter of old argument N answers
                int i = Integer.parseInt(tok.substring(0, getter));
                il.add(new VarInsnNode(Opcodes.ALOAD, slot[i]));
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, old[i].getInternalName(), tok.substring(getter + 1), "()" + now[j].getDescriptor(), false));
                continue;
            }
            int at = tok.indexOf('@');
            if (at < 0) {
                int i = Integer.parseInt(tok);
                il.add(new VarInsnNode(old[i].getOpcode(Opcodes.ILOAD), slot[i]));
                continue;
            }
            String helper = tok.substring(0, at);
            if (tok.substring(at + 1).startsWith("this")) {
                // the receiver goes to the helper first: "Class.method@this[:the/helper/ParameterType][+a+b]", then old arguments a and b. As the first new
                // parameter it is the value below the spilled arguments; later, the local saved above
                String[] parts = tok.substring(at + 1).split("\\+");
                String type = parts[0].contains(":") ? parts[0].substring(parts[0].indexOf(':') + 1) : call.owner;
                if (receiver >= 0) il.add(new VarInsnNode(Opcodes.ALOAD, receiver));
                else if (j == 0) il.add(new InsnNode(Opcodes.DUP));
                else throw new IllegalStateException("=args receiver helper of a constructor must be the first new parameter: " + call.owner + "." + call.name + call.desc);
                StringBuilder desc = new StringBuilder("(L" + type + ";");
                for (int k = 1; k < parts.length; k++) {
                    int i = Integer.parseInt(parts[k].strip());
                    il.add(new VarInsnNode(old[i].getOpcode(Opcodes.ILOAD), slot[i]));
                    desc.append(old[i].getDescriptor());
                }
                int dot = helper.lastIndexOf('.');
                String cls = helper.substring(0, dot);
                if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), desc.append(')').append(now[j].getDescriptor()).toString(), false));
                continue;
            }
            StringBuilder desc = new StringBuilder("(");
            // "Class.method@" with nothing after the @: a helper without arguments (a constructor that gained parameters it had none of)
            for (String a : tok.substring(at + 1).isEmpty() ? new String[0] : tok.substring(at + 1).split("\\+")) {
                int i = Integer.parseInt(a);
                il.add(new VarInsnNode(old[i].getOpcode(Opcodes.ILOAD), slot[i]));
                desc.append(old[i].getDescriptor());
            }
            desc.append(')').append(now[j].getDescriptor());
            int dot = helper.lastIndexOf('.');
            String cls = helper.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), desc.toString(), false));
        }
        if (post != null && !constructor) {
            // ";Class.method" on a method: its new result goes through the static helper, which answers the old type (a super call cannot be a helper call)
            int dot = post.lastIndexOf('.');
            String cls = post.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            m.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, cls, post.substring(dot + 1),
                    "(" + Type.getReturnType(rule.helperDesc()).getDescriptor() + ")" + Type.getReturnType(call.desc).getDescriptor(), false));
        } else if (post != null) {
            // ";Class.method@a+b": after the constructor a static hook takes the new object and old arguments a and b (an old argument the constructor lost,
            // such as a burn time); reference arguments go as Object, the layer cannot name library types
            int at = post.indexOf('@');
            InsnList after = new InsnList();
            StringBuilder desc = new StringBuilder("(Ljava/lang/Object;");
            for (String a : post.substring(at + 1).split("\\+")) {
                int i = Integer.parseInt(a.strip());
                after.add(new VarInsnNode(old[i].getOpcode(Opcodes.ILOAD), slot[i]));
                desc.append(old[i].getSort() >= Type.ARRAY ? "Ljava/lang/Object;" : old[i].getDescriptor());
            }
            desc.append(")V");
            String helper = post.substring(0, at);
            int dot = helper.lastIndexOf('.');
            String cls = helper.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), desc.toString(), false));
            m.instructions.insert(call, after);
        }
        m.instructions.insertBefore(call, il);
        call.desc = rule.helperDesc();
        m.maxLocals = next;
        m.maxStack += 4;
    }

    static void rewriteField(MethodNode m, FieldInsnNode f, Field rule) {
        String newName = rule.newName().equals("-") ? f.name : rule.newName();
        String newOwner = f.owner;
        int ownerDot = newName.lastIndexOf('.');
        if (ownerDot > 0) {   // "Owner.NAME": the field moved to another class (PuzzlesLib's ItemTossCallback.EVENT is ItemEntityEvents.TOSS)
            newOwner = newName.substring(0, ownerDot);
            newName = newName.substring(ownerDot + 1);
        }
        String newDesc = rule.newDesc().equals("-") ? f.desc : rule.newDesc();
        InsnList after = new InsnList();
        String post = rule.post();
        if (rule.newDesc().equals("none-name")) {
            // the field is gone and its value derives from its name: a helper taking the field name produces it
            int dot = post.lastIndexOf('.');
            String cls = post.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            InsnList call = new InsnList();
            call.add(new org.objectweb.asm.tree.LdcInsnNode(f.name));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, post.substring(dot + 1), "(Ljava/lang/String;)" + f.desc, false));
            m.instructions.insert(f, call);
            m.instructions.remove(f);
            m.maxStack = Math.max(m.maxStack, 2);
            return;
        }
        if (rule.newDesc().equals("none")) {
            // the field is gone: a helper without arguments produces the value
            int dot = post.lastIndexOf('.');
            String cls = post.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, cls, post.substring(dot + 1), "()" + f.desc, false));
            return;
        }
        if (post.equals("value")) {
            after.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, HOLDER, "value", "()Ljava/lang/Object;", true));
            after.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(f.desc).getInternalName()));
        } else if (post.equals("location")) {
            after.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/resources/ResourceKey", "location", "()Lnet/minecraft/resources/ResourceLocation;", false));
        } else if (!post.equals("-")) {
            int dot = post.lastIndexOf('.');
            String cls = post.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, post.substring(dot + 1), "(" + newDesc + ")" + f.desc, false));
        }
        f.owner = newOwner;
        f.name = newName;
        f.desc = newDesc;
        if (after.size() > 0) m.instructions.insert(f, after);
        m.maxStack = Math.max(m.maxStack, 2);
    }

    private static final String CHANGE_DIMENSION_OLD = "(Lnet/minecraft/server/level/ServerLevel;)Lnet/minecraft/world/entity/Entity;";
    private static final String CHANGE_DIMENSION_NEW = "(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;";

    /**
     * A legacy override's super call {@code super.changeDimension(level)} (1.20.1) where Minecraft implements the method: 1.21.1 has only
     * {@code changeDimension(DimensionTransition)}, and the call row's helper would call that virtually, through the bridge, back into the override.
     * The super call gets the transition the bridge was entered with ({@code MigrateContext.transition(entity, level)}) and stays a super call.
     */
    private static boolean superChangeDimension(MethodNode m, MethodInsnNode call, Mc1201Hierarchy h) {
        if (call.getOpcode() != Opcodes.INVOKESPECIAL || !call.name.equals("changeDimension") || !call.desc.equals(CHANGE_DIMENSION_OLD)) return false;
        if (!h.isSubclassOf(call.owner, "net/minecraft/world/entity/Entity") || h.declaredIn(call.owner, call.name, call.desc) == Origin.MOD) return false;
        InsnList il = new InsnList();
        il.add(new InsnNode(Opcodes.DUP2));   // entity, level
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONTEXT, "transition",
                "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/server/level/ServerLevel;)Lnet/minecraft/world/level/portal/DimensionTransition;", false));
        il.add(new InsnNode(Opcodes.SWAP));
        il.add(new InsnNode(Opcodes.POP));    // entity, transition
        m.instructions.insertBefore(call, il);
        call.desc = CHANGE_DIMENSION_NEW;
        m.maxStack += 2;
        return true;
    }

    /** Context carried by an extra trailing parameter of the 1.21.1 method: the type to the {@link MigrateContext} getter that returns it. */
    private static final java.util.Map<String, String[]> EXTRAS = java.util.Map.of(
            PROVIDER, new String[] {"provider", "()L" + PROVIDER + ";"},
            "net/minecraft/network/syncher/SynchedEntityData$Builder", new String[] {"builder", "()Lnet/minecraft/network/syncher/SynchedEntityData$Builder;"},
            "net/minecraft/server/level/ServerEntity", new String[] {"serverEntity", "()Lnet/minecraft/server/level/ServerEntity;"});

    /** A call of a bridged method that Minecraft implements: appends the registry provider (or entity data builder, or tracker entry) the 1.21.1 method needs. */
    private static boolean addProvider(MethodNode m, MethodInsnNode call, Mc1201Hierarchy h, Mc1201Tables t) {
        for (Bridge b : t.bridges) {
            if (!b.oldName().equals(call.name) || !b.oldDesc().equals(call.desc)) continue;
            if (call.getOpcode() == Opcodes.INVOKESTATIC) continue;
            // a marker row ("-" as the new name and descriptor, "mark:" as its result) is no provider bridge; parsing it threw and failed the whole jar
            if (!b.oldDesc().startsWith("(") || !b.newDesc().startsWith("(")) continue;
            Type[] oldArgs = Type.getArgumentTypes(b.oldDesc());
            Type[] newArgs = Type.getArgumentTypes(b.newDesc());
            if (newArgs.length != oldArgs.length + 1 || !b.args().isEmpty() || b.ret() != null) continue;
            String[] getter = EXTRAS.get(newArgs[newArgs.length - 1].getInternalName());
            if (getter == null) continue;
            if (!b.newDesc().equals(b.oldDesc().substring(0, b.oldDesc().indexOf(')')) + newArgs[newArgs.length - 1].getDescriptor() + b.oldDesc().substring(b.oldDesc().indexOf(')')))) continue;
            if (!h.isSubclassOf(call.owner, b.owner())) continue;
            if (h.declaredIn(call.owner, call.name, call.desc) == Origin.MOD) continue;
            m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, CONTEXT, getter[0], getter[1], false));
            call.name = b.newName();
            call.desc = b.newDesc();
            m.maxStack += 1;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ bridge methods

    private static final String TICK_DESC = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V";

    /**
     * A mod item's own {@code inventoryTick} gets the slot number its version passed (runtime {@code core.CompartmentSlots}): turned back at the start of the
     * method. A super call passes a number that is turned back already, which the helper leaves alone.
     */
    static void compartmentSlots(ClassNode node, Mc1201Hierarchy h, Counts c) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return;
        MethodNode m = declared(node, "inventoryTick", TICK_DESC);
        if (m == null || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) != 0 || !h.mayInherit(node.name, "net/minecraft/world/item/Item")) return;
        String helper = "org/kylebeep/legacyconnector/core/CompartmentSlots", args = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;I";
        var head = new org.objectweb.asm.tree.InsnList();
        for (boolean selected : new boolean[] {true, false}) {
            head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 3));
            head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ILOAD, 4));
            if (selected) head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ILOAD, 5));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, selected ? "selected" : "slot", args + (selected ? "Z)Z" : ")I"), false));
            head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ISTORE, selected ? 5 : 4));
        }
        m.instructions.insert(head);
        m.maxStack = Math.max(m.maxStack, 4);
        c.calls++;
    }

    private static void addBridges(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
        for (Bridge b : t.bridges) {
            // A mod interface can supply the implementation as a default method to classes in other jars (a recipe interface; an armor material
            // interface whose default getDefenseForSlot calls the mod's own abstract method). Bridge the default on its declaring interface so those
            // classes inherit it normally. Only for an interface that extends the row's owner (an interface owner then), and only plain bridges.
            if (isInterface && !h.isSubclassOf(node.name, b.owner())) continue;
            // A self: row bridges the interface's default too: the helper calls the old method through the marker interface, which the interface then
            // extends (a mod model interface whose default getQuads(state, side, rand, data) picks the model's key from the data; without it the game's
            // 1.21.1 call fell to NeoForge's default with empty data). mark: rows stay with classes.
            if (isInterface && !b.owner().equals(RECIPE) && b.ret() != null && b.ret().startsWith("mark:")) continue;
            if (isMobFinalizeSpawnBridge(b)
                    && (h.isSubclassOf(node.name, b.owner()) || h.reachesUnknown(node.name))
                    && h.hasNonSyntheticModDeclaration(node.name, b.newName(), b.newDesc())) {
                throw new IllegalStateException(
                        "Cannot migrate Mob.finalizeSpawn in " + node.name
                                + ": a non-synthetic four-argument finalizeSpawn declaration with the target "
                                + "descriptor exists in this Mob hierarchy. In Forge 1.20.1 that descriptor "
                                + "was only an overload, not an override point; on NeoForge 1.21.1 it would "
                                + "become the Mob override and alter vanilla/legacy dispatch.");
            }
            MethodNode old = declared(node, b.oldName(), b.oldDesc());
            if (old == null || (old.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            // a private method overrides nothing: 1.20.1 never called it in place of the vanilla one (an override of a private vanilla method, such as
            // AbstractWidget.updateTooltip, was widened by the mod's access transformer)
            if ((old.access & Opcodes.ACC_PRIVATE) != 0) continue;
            if (isInterface && (old.access & Opcodes.ACC_PUBLIC) == 0) continue;
            if (b.ret() != null && b.ret().startsWith("own:")) {
                if (!h.isSubclassOf(node.name, b.owner())) continue;
                adaptResults(old, b.ret().substring("own:".length()));
                c.bridges++;
                continue;
            }
            if (b.ret() != null && (b.ret().startsWith("mark:") || b.ret().startsWith("self:"))) {
                if (!h.mayInherit(node.name, b.owner())) continue;
                MethodNode self = viaInterface(node, old, b);
                if (self != null) onTheSideOf(old, self);
                // as for the other bridges: a mod's super call of the old method, redirected to a helper that calls the 1.21.1 one on the object, passes
                // this bridge on to the superclass's 1.21.1 method instead of running the mod's old override again (a 1.18.2 model wrapper's super.getQuads)
                if (self != null && !isInterface && t.superCallNeedsMark(b.owner(), b.oldName(), b.oldDesc(), h) && !node.superName.startsWith("java/")
                        && h.mayInherit(node.superName, b.owner())) forwardMarkedSuper(node, self, b, h);
                c.bridges++;
                continue;
            }
            if (declared(node, b.newName(), b.newDesc()) != null) continue;
            if (!h.mayInherit(node.name, b.owner())) continue;
            // a row of a nearer owner for the same old method wins (Mob.getLootTable is final in 1.21.1: a Mob subclass bridges getDefaultLootTable instead)
            if (moreSpecificBridge(node, h, t, b)) continue;
            // a mod ancestor that already declares the 1.21.1-shaped method (same signature in both versions: inventoryTick) keeps running: the bridge calls it first
            // Not when an ancestor declares the old method too: its 1.21.1-shaped method is then the bridge generated for it, which dispatches
            // back into this class's old override (the override's own super call already runs the ancestor's code), so every line a
            // tooltip or similar collector method adds came out twice.
            boolean callSuper = !isInterface && h.declaredInLegacyJars(node.superName, b.newName(), b.newDesc()) == Origin.MOD
                    && h.declaredIn(node.superName, b.oldName(), b.oldDesc()) != Origin.MOD;
            MethodNode bridge = bridge(node, old, b, callSuper);
            if (bridge == null) continue;
            // Object, Enum, Record (tool tier enums, recipe records) never declare it
            // and only when the superclass can have the method: an interface owner (BucketPickup) the superclass does not implement has none
            if (!isInterface && t.superCallNeedsMark(b.owner(), b.oldName(), b.oldDesc(), h) && !node.superName.startsWith("java/")
                    && h.mayInherit(node.superName, b.owner())) forwardMarkedSuper(node, bridge, b, h);
            onTheSideOf(old, bridge);
            node.methods.add(bridge);
            c.bridges++;
        }
    }

    /**
     * A bridge calls the mod's old method, so it is there only where that one is: the dist cleaner removes an {@code @OnlyIn(CLIENT)} method on a dedicated
     * server, and a bridge left behind failed there with {@code NoSuchMethodError} when the game called it. Without it the game's own method runs, as in the
     * mod's version, where its method was not there either.
     */
    private static void onTheSideOf(MethodNode old, MethodNode bridge) {
        if (old.visibleAnnotations == null) return;
        for (var a : old.visibleAnnotations) {
            if (!a.desc.equals("Lnet/neoforged/api/distmarker/OnlyIn;")) continue;
            if (bridge.visibleAnnotations == null) bridge.visibleAnnotations = new ArrayList<>();
            bridge.visibleAnnotations.add(a);
        }
    }

    /**
     * {@code own:Class.method} rows: the method kept its signature, but what a generic result holds changed (an {@code Optional<Supplier>} holds a holder
     * now). The mod's own method answers through the static helper, which takes and returns that type.
     */
    private static void adaptResults(MethodNode m, String helper) {
        int dot = helper.lastIndexOf('.');
        String cls = helper.substring(0, dot), type = Type.getReturnType(m.desc).getDescriptor();
        if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
        for (AbstractInsnNode in : m.instructions.toArray()) {
            if (in.getOpcode() != Opcodes.ARETURN) continue;
            m.instructions.insertBefore(in, new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), "(" + type + ")" + type, false));
        }
    }

    /**
     * {@code mc-defaults.tsv}: a concrete class that inherits a method 1.21.1 declares abstract (or that the 1.21.1 superclass no longer implements, as
     * 1.20.1's did) gets it, answered by the row's static helper with the receiver (as Object) and the parameters. Only when no ancestor between the class
     * and the row's owner implements it (mod, other jar, native library or game class), the class's chain is fully known, and the method the helper
     * relies on ({@code requires}) is there; never over a final method. Bridged methods are not in this table: a class that has the 1.20.1 form gets a bridge instead.
     */
    static void addDefaults(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        if ((node.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) != 0 || t.defaults.isEmpty()) return;
        for (Mc1201Tables.Default d : t.defaults) {
            if (declared(node, d.name(), d.desc()) != null) continue;
            if (!h.isSubclassOf(node.name, d.owner()) || d.except() != null && h.isSubclassOf(node.name, d.except())) continue;
            if (Boolean.FALSE.equals(h.isInterface(d.owner()))) {
                // a class owner: only the superclass chain can implement it (an interface default never answers a superclass's abstract method)
                Boolean below = h.implementedBelowInClasses(node.name, d.owner(), d.name() + d.desc());
                if (below == null || below) continue;
            } else if (h.reachesUnknown(node.name) || h.implementedBelow(node.name, d.owner(), d.name() + d.desc())) continue;
            if (d.requires() != null && !declaresConcrete(node, d.requires()) && !h.implementedBelow(node.name, d.owner(), d.requires())) continue;
            if (d.also() != null) {
                // a second ancestor class that inherits a default of the same method from its own interfaces: the class would inherit two
                if (!h.isSubclassOf(node.name, d.also())) continue;
                Boolean alsoBelow = h.implementedBelowInClasses(node.name, d.also(), d.name() + d.desc());
                if (alsoBelow == null || alsoBelow) continue;
            }
            if (bridgedAbove(node, h, t, d)) continue;
            if (h.finalAbove(node.name, d.name() + d.desc())) continue;   // whatever was found above: the JVM would refuse the class
            MethodNode added = defaultMethod(d);
            node.methods.add(added);
            h.layerDefaults.add(added);
            c.bridges++;
        }
    }

    /**
     * A super call of an {@code mc-defaults.tsv} method (a mod's {@code super.isFood(stack)}, {@code super.defineSynchedData()} in a hanging entity): the game
     * class the call reaches had a body in the mod's version and has none in 1.21.1 ({@code AbstractMethodError}). The row's helper, that body, answers. A call
     * that reaches an ancestor with its own method, in the new form or in one that gets a bridge, stays; an ancestor that only got the default is none: its
     * helper would ask the object, which made the call, again (and whether it has the default yet depends on the order of the classes).
     */
    static void defaultSuperCalls(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Counts c) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || t.defaults.isEmpty()) return;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL || call.name.equals("<init>")) continue;
                for (Mc1201Tables.Default d : t.defaults) {
                    if (d.also() != null || "none".equals(d.superHelper()) || !d.name().equals(call.name) || !d.desc().equals(call.desc) || call.owner.equals(node.name)) continue;
                    if (!Boolean.FALSE.equals(h.isInterface(d.owner())) || !h.isSubclassOf(node.name, d.owner())) continue;
                    if (d.except() != null && h.isSubclassOf(node.name, d.except())) continue;
                    if (!Boolean.FALSE.equals(h.implementedBelowInClasses(node.name, d.owner(), d.name() + d.desc(), false))) continue;
                    if (d.requires() != null && !declaresConcrete(node, d.requires()) && !h.implementedBelow(node.name, d.owner(), d.requires())) continue;
                    if (oldFormAbove(node, h, t, d)) continue;
                    m.instructions.insertBefore(call, defaultCall(d, d.superHelper() != null ? d.superHelper() : d.helper()));
                    m.instructions.remove(call);
                    c.calls++;
                    break;
                }
            }
        }
    }

    /** A class between {@code node} and the row's owner declares the old form of the method, which a bridge row turns into the new one. */
    private static boolean oldFormAbove(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Mc1201Tables.Default d) {
        for (Bridge b : t.bridges) {
            if (b.newName().equals(d.name()) && b.newDesc().equals(d.desc()) && (b.owner().equals(d.owner()) || h.isSubclassOf(d.owner(), b.owner()))
                    && !Boolean.FALSE.equals(h.implementedBelowInClasses(node.name, d.owner(), b.oldName() + b.oldDesc()))) return true;
        }
        return false;
    }

    /** The call of the row's helper with the receiver and the parameters on the stack. */
    private static org.objectweb.asm.tree.InsnList defaultCall(Mc1201Tables.Default d, String helper) {
        StringBuilder desc = new StringBuilder("(Ljava/lang/Object;");
        for (Type a : Type.getArgumentTypes(d.desc())) desc.append(knownType(a) ? a.getDescriptor() : "Ljava/lang/Object;");
        Type ret = Type.getReturnType(d.desc());
        boolean known = knownType(ret) || ret.getSort() == Type.VOID;
        int dot = helper.lastIndexOf('.');
        org.objectweb.asm.tree.InsnList out = new org.objectweb.asm.tree.InsnList();
        out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helperClass(helper.substring(0, dot)), helper.substring(dot + 1),
                desc.append(')').append(known ? ret.getDescriptor() : "Ljava/lang/Object;").toString(), false));
        if (!known) out.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        return out;
    }

    /** An ancestor overrides a legacy method that a bridge row turns into this very method: it has the bridge, or gets it when its own turn comes. */
    private static boolean bridgedAbove(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Mc1201Tables.Default d) {
        for (Bridge b : t.bridges) {
            if (b.newName().equals(d.name()) && b.newDesc().equals(d.desc()) && b.owner().equals(d.owner())
                    && h.implementedBelow(node.name, d.owner(), b.oldName() + b.oldDesc())) return true;
        }
        return false;
    }

    private static boolean declaresConcrete(ClassNode node, String key) {
        for (MethodNode m : node.methods) if ((m.name + m.desc).equals(key) && (m.access & Opcodes.ACC_ABSTRACT) == 0) return true;
        return false;
    }

    /** {@code helper(this, parameters...)} as the method {@code d.name+d.desc} (types outside the game and the JDK passed as Object). */
    static MethodNode defaultMethod(Mc1201Tables.Default d) {
        MethodNode out = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, d.name(), d.desc(), null, null);
        out.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 1;
        for (Type a : Type.getArgumentTypes(d.desc())) {
            out.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
            slot += a.getSize();
        }
        Type ret = Type.getReturnType(d.desc());
        out.instructions.add(defaultCall(d, d.helper()));
        out.visitInsn(ret.getOpcode(Opcodes.IRETURN));
        out.maxStack = Math.max(slot, 2) + 1;
        out.maxLocals = slot;
        return out;
    }

    private static boolean knownType(Type a) {
        return a.getSort() != Type.OBJECT && a.getSort() != Type.ARRAY || a.getSort() == Type.OBJECT && (a.getInternalName().startsWith("net/minecraft/")
                || a.getInternalName().startsWith("com/mojang/") || a.getInternalName().startsWith("java/") || a.getInternalName().startsWith("net/neoforged/"));
    }

    /**
     * {@code mark:Interface} and {@code self:Helper.method:Interface} rows: the old method has no 1.21.1 counterpart it could be called from with converted
     * arguments, so the layer calls it through an interface of the migrate package (its method must be public for that). With {@code self:} the 1.21.1 method is
     * answered by the static helper, which gets the receiver and all new parameters (types of the library itself as Object: the layer does not compile against it).
     * Returns the {@code self:} bridge it added, else null.
     */
    private static MethodNode viaInterface(ClassNode node, MethodNode old, Bridge b) {
        String[] parts = b.ret().split(":");
        String itf = helperClass(parts[parts.length - 1]);
        if (!node.interfaces.contains(itf)) node.interfaces.add(itf);
        old.access = old.access & ~(Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC;
        if (parts[0].equals("mark") || declared(node, b.newName(), b.newDesc()) != null) return null;   // the helper asks for every interface of the class
        MethodNode out = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, b.newName(), b.newDesc(), null, null);
        out.visitVarInsn(Opcodes.ALOAD, 0);
        StringBuilder desc = new StringBuilder("(Ljava/lang/Object;");
        int slot = 1;
        for (Type a : Type.getArgumentTypes(b.newDesc())) {
            boolean known = a.getSort() != Type.OBJECT || a.getInternalName().startsWith("net/minecraft/") || a.getInternalName().startsWith("com/mojang/")
                    || a.getInternalName().startsWith("java/");
            desc.append(known ? a.getDescriptor() : "Ljava/lang/Object;");
            out.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
            slot += a.getSize();
        }
        int dot = parts[1].lastIndexOf('.');
        out.visitMethodInsn(Opcodes.INVOKESTATIC, helperClass(parts[1].substring(0, dot)), parts[1].substring(dot + 1),
                desc.append(')').append(Type.getReturnType(b.newDesc()).getDescriptor()).toString(), false);
        out.visitInsn(Type.getReturnType(b.newDesc()).getOpcode(Opcodes.IRETURN));
        out.maxStack = Math.max(slot, 2);
        out.maxLocals = slot;
        node.methods.add(out);
        return out;
    }

    /** A helper or interface name of a table: a bare name is in the 1.20.1 helper package, a name with '/' is a full internal name (a later stage's own package). */
    static String helperClass(String name) {
        return name.contains("/") ? name : Mc1201Tables.HELPER_PACKAGE + name;
    }

    /**
     * Whether {@code owner} has the bridge's new method: a mod class above declares it (or the old one, which gets the same bridge), or the 1.21.1 class does.
     * True as well when the class tree leaves what the index knows.
     */
    private static boolean superHas(String owner, Bridge b, Mc1201Hierarchy h) {
        if (h.declaredIn(owner, b.newName(), b.newDesc()) == Origin.MOD || h.declaredIn(owner, b.oldName(), b.oldDesc()) == Origin.MOD) return true;
        return hostHas(owner, b.newName(), b.newDesc(), h, new java.util.HashSet<>());
    }

    private static boolean hostHas(String owner, String name, String desc, Mc1201Hierarchy h, java.util.Set<String> seen) {
        if (owner == null || !seen.add(owner) || owner.equals("java/lang/Object")) return false;
        if (McMembers1201.hasClass(owner)) {
            var found = new McHostIndex1201(h).methods(owner, name);
            return found == null || !found.chainComplete() || found.chain().contains(desc);
        }
        if (h.supers(owner).isEmpty()) return true;
        for (String s : h.supers(owner)) if (hostHas(s, name, desc, h, seen)) return true;
        return false;
    }

    /** A marked super call passing through this bridge goes on to the superclass instead of back into the old method. */
    private static void forwardMarkedSuper(ClassNode node, MethodNode bridge, Bridge b, Mc1201Hierarchy h) {
        // a shape between two stages (use(...)Z of 1.14), with an answer to give: no class above has it. Super calls of such a method have a row of their own
        // (ForwardedSuperTargetTest), whose helper does not come back here
        if (!b.newDesc().endsWith(")V") && !superHas(node.superName, b, h)) return;
        InsnList il = new InsnList();
        org.objectweb.asm.tree.LabelNode run = new org.objectweb.asm.tree.LabelNode();
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new org.objectweb.asm.tree.LdcInsnNode(b.oldName() + b.oldDesc()));
        superCallsWithClass(il, "forward", node, "Z");
        il.add(new org.objectweb.asm.tree.JumpInsnNode(Opcodes.IFEQ, run));
        int slot = 1;
        for (Type a : Type.getArgumentTypes(b.newDesc())) slot += a.getSize();
        if (b.newDesc().endsWith(")V") && !superHas(node.superName, b, h)) {
            // the bridged shape is one only translated classes have (renderToolTip(PoseStack, int, int)): the game's class has nothing left to run
            il.add(new InsnNode(Opcodes.RETURN));
        } else {
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int arg = 1;
            for (Type a : Type.getArgumentTypes(b.newDesc())) {
                il.add(new VarInsnNode(a.getOpcode(Opcodes.ILOAD), arg));
                arg += a.getSize();
            }
            il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, b.newName(), b.newDesc(), false));
            il.add(new InsnNode(Type.getReturnType(b.newDesc()).getOpcode(Opcodes.IRETURN)));
        }
        il.add(run);
        il.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        bridge.instructions.insert(il);
        bridge.maxStack = Math.max(bridge.maxStack, Math.max(3, slot));
    }

    private static boolean isMobFinalizeSpawnBridge(Bridge bridge) {
        return bridge.owner().equals("net/minecraft/world/entity/Mob")
                && bridge.oldName().equals("finalizeSpawn")
                && bridge.newName().equals("finalizeSpawn");
    }

    private static boolean moreSpecificBridge(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t, Bridge b) {
        for (Bridge o : t.bridges) {
            if (o == b || !o.oldName().equals(b.oldName()) || !o.oldDesc().equals(b.oldDesc())) continue;
            if (o.owner().equals(b.owner()) || !h.isSubclassOf(o.owner(), b.owner())) continue;
            if (h.isSubclassOf(node.name, o.owner())) return true;
        }
        return false;
    }

    private static MethodNode declared(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static MethodNode bridge(ClassNode node, MethodNode old, Bridge b, boolean callSuper) {
        Type[] newArgs = Type.getArgumentTypes(b.newDesc());
        int[] slots = new int[newArgs.length];
        int slot = 1;
        for (int i = 0; i < newArgs.length; i++) {
            slots[i] = slot;
            slot += newArgs[i].getSize();
        }
        Type[] oldArgs = Type.getArgumentTypes(b.oldDesc());
        List<String> tokens = b.args().isEmpty() ? identity(oldArgs.length) : b.args();
        if (tokens.size() != oldArgs.length) return null;
        InsnList il = new InsnList();
        if (callSuper) {
            Type superRet = Type.getReturnType(b.newDesc());
            if (superRet.getSort() != Type.VOID) return null;
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            for (int i = 0; i < newArgs.length; i++) il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
            il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, b.newName(), b.newDesc(), false));
        }
        if (b.remember() >= 0) {
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[b.remember()]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONTEXT, "remember", "(Ljava/lang/Object;)V", false));
        }
        // guarded tokens ("?Class.method@a+b": the helper answers null when the old method must not run, then the bridge returns): evaluated first
        int[] guardSlot = new int[oldArgs.length];
        org.objectweb.asm.tree.LabelNode skip = null;
        for (int p = 0; p < oldArgs.length; p++) {
            String tok = tokens.get(p);
            if (!tok.startsWith("?")) continue;
            if (Type.getReturnType(b.newDesc()).getSort() != Type.VOID) return null;
            if (skip == null) skip = new org.objectweb.asm.tree.LabelNode();
            String helper = tok.substring(1, tok.indexOf('@'));
            StringBuilder hd = new StringBuilder("(");
            for (String a : tok.substring(tok.indexOf('@') + 1).split("\\+")) {
                int i = Integer.parseInt(a);
                il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
                hd.append(newArgs[i].getDescriptor());
            }
            hd.append(')').append(oldArgs[p].getDescriptor());
            int dot = helper.lastIndexOf('.');
            String cls = helper.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), hd.toString(), false));
            guardSlot[p] = slot++;
            il.add(new VarInsnNode(Opcodes.ASTORE, guardSlot[p]));
            il.add(new VarInsnNode(Opcodes.ALOAD, guardSlot[p]));
            il.add(new org.objectweb.asm.tree.JumpInsnNode(Opcodes.IFNULL, skip));
        }
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int stack = 1;
        for (int p = 0; p < oldArgs.length; p++) {
            String tok = tokens.get(p);
            if (tok.startsWith("?")) {
                il.add(new VarInsnNode(Opcodes.ALOAD, guardSlot[p]));
                stack += 1;
                continue;
            }
            int getter = tok.indexOf('>');
            if (getter > 0) {
                // "N>getter": what a getter of new parameter N answers (the old parameter became a part of the new one)
                int k = Integer.parseInt(tok.substring(0, getter));
                il.add(new VarInsnNode(Opcodes.ALOAD, slots[k]));
                // the getter's return type is the bound of its generic: the old parameter's own type
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, newArgs[k].getInternalName(), tok.substring(getter + 1), "()" + oldArgs[p].getDescriptor(), false));
                stack += oldArgs[p].getSize();
                continue;
            }
            String helper = null;
            int at = tok.indexOf('@');
            if (at > 0) {
                helper = tok.substring(0, at);
                tok = tok.substring(at + 1);
            }
            if (helper != null && tok.contains("+")) {
                // a helper taking several new parameters (in the order listed) and answering the old parameter; "this" passes the receiver as Object
                StringBuilder hd = new StringBuilder("(");
                for (String a : tok.split("\\+")) {
                    if (a.equals("this")) {
                        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hd.append("Ljava/lang/Object;");
                        continue;
                    }
                    int k = Integer.parseInt(a);
                    il.add(new VarInsnNode(newArgs[k].getOpcode(Opcodes.ILOAD), slots[k]));
                    hd.append(newArgs[k].getDescriptor());
                }
                hd.append(')').append(oldArgs[p].getDescriptor());
                int dot = helper.lastIndexOf('.');
                String cls = helper.substring(0, dot);
                if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), hd.toString(), false));
                stack += oldArgs[p].getSize() + 4;
                continue;
            }
            if (tok.equals("this")) {
                il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                if (helper != null) {
                    int dot = helper.lastIndexOf('.');
                    String cls = helper.substring(0, dot);
                    if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
                    il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1),
                            "(Ljava/lang/Object;)" + oldArgs[p].getDescriptor(), false));
                }
                stack += oldArgs[p].getSize();
                continue;
            }
            if (tok.equals("null")) {
                if (helper != null) return null;
                il.add(new InsnNode(Opcodes.ACONST_NULL));
                stack += 1;
                continue;
            }
            int i = Integer.parseInt(tok);
            il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
            if (helper != null) {
                int dot = helper.lastIndexOf('.');
                String cls = helper.substring(0, dot);
                if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), "(" + newArgs[i].getDescriptor() + ")" + oldArgs[p].getDescriptor(), false));
            } else if (!newArgs[i].equals(oldArgs[p]) && newArgs[i].getSort() >= Type.ARRAY && oldArgs[p].getSort() >= Type.ARRAY) {
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, oldArgs[p].getInternalName()));
            } else if (!newArgs[i].equals(oldArgs[p])) {
                return null;
            }
            stack += Math.max(newArgs[i].getSize(), oldArgs[p].getSize());
        }
        boolean priv = (old.access & Opcodes.ACC_PRIVATE) != 0;
        boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
        // A mixin's bridge is merged into a game class, and a mod subclass of that game class calls super in the 1.21.1 form (the in-place @special
        // rows): a virtual call back to the old method would land in the subclass's own override again (StackOverflowError). The bridge runs the
        // mixin's own method there, as the subclass's super call did on 1.20.1. A mod class's bridge stays virtual: its subclasses' super calls keep
        // the old form, and dispatch must reach the most-derived legacy override.
        int invoke = priv || !isInterface && isMixinClass(node) ? Opcodes.INVOKESPECIAL : (isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL);
        il.add(new MethodInsnNode(invoke, node.name, b.oldName(), b.oldDesc(), isInterface));
        Type oldRet = Type.getReturnType(b.oldDesc());
        Type newRet = Type.getReturnType(b.newDesc());
        if (b.ret() != null && b.ret().startsWith("arg:")) {
            // the 1.21.1 method returns one of its parameters that the old method had no result for (playerWillDestroy returns the state)
            if (oldRet.getSort() != Type.VOID) il.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            int i = Integer.parseInt(b.ret().substring(4));
            il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
        } else if (b.ret() != null && b.ret().startsWith("call:")) {
            // the 1.21.1 method answers what the old (void) method left behind: a static helper of the migrate package takes new parameter N and returns the new result
            // (ParticleRenderType.begin: the builder the mod's begin(builder, textureManager) started on the tesselator)
            if (oldRet.getSort() != Type.VOID) il.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            String spec = b.ret().substring(5);
            int at = spec.indexOf('@');
            String which = spec.substring(at + 1);
            // "this+N": the helper also takes the bridge receiver (as Object) before the new parameter N (ParticleRenderType.begin needs the type to run its end)
            boolean withThis = which.startsWith("this+");
            int i = Integer.parseInt(withThis ? which.substring(5) : which);
            String helper = spec.substring(0, at);
            int dot = helper.lastIndexOf('.');
            String cls = helper.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            if (withThis) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1),
                    "(" + (withThis ? "Ljava/lang/Object;" : "") + newArgs[i].getDescriptor() + ")" + newRet.getDescriptor(), false));
        } else if (b.ret() != null && (b.ret().equals("const:true") || b.ret().equals("const:false"))) {
            // the 1.21.1 method returns a boolean the old (void or other) method had no answer for: the constant, after the old result is dropped
            if (oldRet.getSort() != Type.VOID) il.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            il.add(new InsnNode(b.ret().equals("const:true") ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
        } else if (b.ret() != null && b.ret().startsWith("this:")) {
            // a static helper taking the old result and the bridge receiver (as Object): Particle.shouldCull() answered false -> an unbounded render box
            String h = b.ret().substring(5);
            int dot = h.lastIndexOf('.');
            String cls = h.substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, h.substring(dot + 1), "(" + oldRet.getDescriptor() + "Ljava/lang/Object;)" + newRet.getDescriptor(), false));
        } else if (b.ret() != null) {
            int dot = b.ret().lastIndexOf('.');
            String cls = b.ret().substring(0, dot);
            if (!cls.contains("/")) cls = Mc1201Tables.HELPER_PACKAGE + cls;
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, b.ret().substring(dot + 1), "(" + oldRet.getDescriptor() + ")" + newRet.getDescriptor(), false));
        } else if (newRet.getSort() == Type.VOID && oldRet.getSort() != Type.VOID) {
            il.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        } else if (!oldRet.equals(newRet)) {
            if (oldRet.getSort() >= Type.ARRAY && newRet.getSort() >= Type.ARRAY) il.add(new TypeInsnNode(Opcodes.CHECKCAST, newRet.getInternalName()));
            else return null;
        }
        il.add(new InsnNode(newRet.getOpcode(Opcodes.IRETURN)));
        if (skip != null) {
            il.add(skip);
            il.add(new InsnNode(Opcodes.RETURN));
        }
        MethodNode out = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, b.newName(), b.newDesc(), null, null);
        out.instructions = il;
        out.maxLocals = slot;
        out.maxStack = Math.max(stack + 1, 3) + Math.max(newRet.getSize(), oldRet.getSize()) + (callSuper ? slot : 0);
        return out;
    }

    private static List<String> identity(int n) {
        String[] t = new String[n];
        for (int i = 0; i < n; i++) t[i] = Integer.toString(i);
        return List.of(t);
    }
}
