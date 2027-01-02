package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Shadows of members 1.21.1 retyped: the mixin's own reads and calls take the way the same access takes in any other class, so its hooks stay. */
class RetypedShadows1201Test {
    private static final String NM = "net/minecraft/";
    private static final String PLACER = NM + "recipebook/ServerPlaceRecipe";
    private static final String RECIPE = "L" + NM + "world/item/crafting/Recipe;", HOLDER = "L" + NM + "world/item/crafting/RecipeHolder;";
    private static final String MARKER = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMapDecorationType;";

    private static String read(String target, String name, String desc, String source, boolean isStatic) {
        ClassNode n = new ClassNode();
        n.name = "mod/ShadowMixin";
        FieldNode f = new FieldNode(isStatic ? Opcodes.ACC_STATIC : 0, name, desc, null, null);
        n.fields.add(f);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        if (!isStatic) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(isStatic ? Opcodes.GETSTATIC : Opcodes.GETFIELD, n.name, name, desc));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertTrue(Mixin1201.rerouteShadowedField(n, f, target, Mc1201Tables.forSource(source)), name + " of " + source);
        for (var in : m.instructions) {
            assertTrue(!(in instanceof FieldInsnNode), "no read of the shadow is left");
            if (in instanceof MethodInsnNode mi) return mi.owner.substring(mi.owner.lastIndexOf('/') + 1) + "." + mi.name;
        }
        return null;
    }

    @Test
    void readsOfRetypedFieldsGoToTheirHelpers() {
        String registries = "L" + NM + "core/RegistryAccess$Frozen;";
        for (String source : List.of("1.18.2", "1.19.2")) assertEquals("ShadowFields1182.registryHolder", read(NM + "server/MinecraftServer", "registryHolder", registries, source, false));
        String loom = NM + "client/gui/screens/inventory/LoomScreen";
        assertEquals("LoomShadows1182.resultBannerPatterns", read(loom, "resultBannerPatterns", "Ljava/util/List;", "1.18.2", false));
        assertEquals("LegacyLoomScreen1201.resultBannerPatterns", read(loom, "resultBannerPatterns", "Ljava/util/List;", "1.19.2", false));
        assertEquals("LegacyShadowFields1201.mapDecoration", read(NM + "world/level/storage/loot/functions/ExplorationMapFunction", "mapDecoration", MARKER, "1.19.2", false));
        assertEquals("DragonFightNbt1201.gateways", read(NM + "world/level/dimension/end/EndDragonFight", "gateways", "Ljava/util/List;", "1.18.2", false));
        assertEquals("RemovedCalls1201.inOpenWater", read(NM + "advancements/critereon/FishingHookPredicate", "inOpenWater", "Z", "1.20.1", false));
        assertEquals("Jukebox1201.items", read(NM + "world/level/block/entity/JukeboxBlockEntity", "items", "Lnet/minecraft/core/NonNullList;", "1.20.1", false));
        assertEquals("Jukebox1201.isPlaying", read(NM + "world/level/block/entity/JukeboxBlockEntity", "isPlaying", "Z", "1.20.1", false));
        String font = "Lnet/minecraft/client/gui/Font;", graphics = NM + "client/gui/GuiGraphics";
        assertEquals("MixinTargetClientCompat.screenFont", read(graphics, "font", font, "1.18.2", false));
        assertEquals("MixinTargetClientCompat.tooltipFont", read(graphics, "tooltipFont", font, "1.18.2", false));
        for (String source : List.of("1.18.2", "1.20.1")) assertEquals("LegacyShadowFields1201.defaultDecoration",
                read(NM + "world/level/storage/loot/functions/ExplorationMapFunction", "DEFAULT_DECORATION", MARKER, source, true));
        assertEquals("Structures1182.getFeature", read(NM + "world/level/levelgen/structure/StructureStart", "feature",
                "Lorg/kylebeep/legacyconnector/v1_18_2/world/structure/ConfiguredStructureFeature1182;", "1.18.2", false));
        assertEquals("ModelBakeryCompat.blockStateResources", read(NM + "client/resources/model/ModelBakery", "blockStateResources", "Ljava/util/Map;", "1.20.1", false));
        assertEquals("ShadowFields1201.syncedEntity", read(NM + "network/syncher/SynchedEntityData", "entity", "L" + NM + "world/entity/Entity;", "1.20.1", false));
        assertEquals("ShadowFields1201.needsTerrainUpdate", read(NM + "client/renderer/LevelRenderer", "needsFullRenderChunkUpdate", "Z", "1.20.1", false));
        // an mc-fields row: a static field whose value a helper without arguments answers
        assertEquals("ClientGaps1192.selectedTabIndex", read(NM + "client/gui/screens/inventory/CreativeModeInventoryScreen", "selectedTab", "I", "1.19.2", true));
    }

    /** porting_lib hands its shadow of findDimensionEntryPoint around as {@code this::findDimensionEntryPoint}: no call instruction to rewrite. */
    @Test
    void aMethodReferenceToARemovedShadowNamesABridgeOfTheMixin() {
        String level = "L" + NM + "server/level/ServerLevel;", info = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPortalInfo;";
        ClassNode n = new ClassNode();
        n.name = "mod/EntityMixin";
        n.version = Opcodes.V17;
        MethodNode shadow = new MethodNode(Opcodes.ACC_ABSTRACT | Opcodes.ACC_PROTECTED, "findDimensionEntryPoint", "(" + level + ")" + info, null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(shadow);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "entry", "()Ljava/util/function/Function;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        var boot = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false);
        var ref = new org.objectweb.asm.Handle(Opcodes.H_INVOKEVIRTUAL, n.name, shadow.name, shadow.desc, false);
        var indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "(Lmod/EntityMixin;)Ljava/util/function/Function;", boot,
                org.objectweb.asm.Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, org.objectweb.asm.Type.getType(shadow.desc));
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        assertEquals(1, Mixin1201.rerouteShadowedCalls(n, List.of(NM + "world/entity/Entity"), new Mc1201Hierarchy(), Mc1201Tables.get()));
        var to = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertTrue(to.getOwner().equals(n.name) && to.getDesc().equals(shadow.desc) && !to.getName().equals(shadow.name), to.toString());
        MethodNode bridge = n.methods.stream().filter(x -> x.name.equals(to.getName())).findFirst().orElseThrow();
        MethodInsnNode call = null;
        for (var in : bridge.instructions) if (in instanceof MethodInsnNode mi) call = mi;
        assertEquals("MissingMembers1201.findDimensionEntryPoint", call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
        assertTrue(n.methods.stream().noneMatch(x -> x.name.equals(shadow.name)), "the shadow is gone");
    }

    /** The method is still there, but its table is keyed in another way: the mixin's call goes to the helper as a call in any other class does. */
    @Test
    void aCallOfARekeyedShadowMethodGoesToItsHelper() {
        ClassNode n = new ClassNode();
        n.name = "mod/StateMixin";
        MethodNode shadow = new MethodNode(Opcodes.ACC_ABSTRACT, "populateNeighbours", "(Ljava/util/Map;)V", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(shadow);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "fill", "(Ljava/util/Map;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, shadow.name, shadow.desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(1, Mixin1201.rerouteShadowedCalls(n, List.of(NM + "world/level/block/state/StateHolder"), new Mc1201Hierarchy(), Mc1201Tables.get()));
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(2);
        assertTrue(call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.endsWith("/MiscCompat"), call.owner);
        assertEquals("(L" + NM + "world/level/block/state/StateHolder;Ljava/util/Map;)V", call.desc);
    }

    /** A static field 1.21.1 renamed and retyped is read under its new name and handed over in the old type (Athena's and Fusion's bakery hooks). */
    @Test
    void aRenamedStaticFieldIsReadAndConverted() {
        String bakery = NM + "client/resources/model/ModelBakery", location = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyModelResourceLocation;";
        ClassNode n = new ClassNode();
        n.name = "mod/BakeryMixin";
        FieldNode f = new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "MISSING_MODEL_LOCATION", location, null, null);
        n.fields.add(f);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, n.name, f.name, f.desc));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertTrue(Mixin1201.rerouteShadowedField(n, f, bakery, Mc1201Tables.forSource("1.20.1")));
        FieldInsnNode read = (FieldInsnNode) m.instructions.get(0);
        assertEquals(bakery + ".MISSING_MODEL_VARIANT:Lnet/minecraft/client/resources/model/ModelResourceLocation;", read.owner + "." + read.name + ":" + read.desc);
        MethodInsnNode convert = (MethodInsnNode) m.instructions.get(1);
        assertEquals("constant(Lnet/minecraft/client/resources/model/ModelResourceLocation;)" + location, convert.name + convert.desc);
    }

    /** AbstractSkeleton.meleeGoal is the game's own goal, not the stand-in mods extend: a hook that only hands it to the goal selector keeps working. */
    @Test
    void aShadowTypedAsAStandInReadsTheGamesFieldWhenItIsOnlyUsedAsThat() {
        String standIn = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMeleeAttackGoal", goal = "L" + NM + "world/entity/ai/goal/MeleeAttackGoal;";
        String selector = NM + "world/entity/ai/goal/GoalSelector", skeleton = NM + "world/entity/monster/AbstractSkeleton";
        for (boolean asStandIn : new boolean[] {false, true}) {
            ClassNode n = new ClassNode();
            n.name = "mod/SkeletonMixin";
            FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, "meleeGoal", "L" + standIn + ";", null, null);
            n.fields.add(f);
            MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "(L" + selector + ";)V", null, null);
            m.maxLocals = 2;
            m.maxStack = 2;
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            FieldInsnNode read = new FieldInsnNode(Opcodes.GETFIELD, n.name, "meleeGoal", f.desc);
            m.instructions.add(read);
            m.instructions.add(asStandIn ? new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Goals", "add", "(L" + selector + ";L" + standIn + ";)V", false)
                    : new MethodInsnNode(Opcodes.INVOKEVIRTUAL, selector, "removeGoal", "(L" + NM + "world/entity/ai/goal/Goal;)V", false));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            n.methods.add(m);
            assertEquals(!asStandIn, Mixin1201.shadowOfReplacedClass(n, f, skeleton, new Mc1201Hierarchy()));
            assertEquals(asStandIn ? "L" + standIn + ";" : goal, f.desc);
            assertEquals(f.desc, read.desc);
        }
    }

    /** What reads {@code this.name} and then runs {@code after}; the field takes the game's type when all of it holds for the wider class. */
    private static boolean widened(String target, String name, String was, String now, org.objectweb.asm.tree.AbstractInsnNode... after) {
        ClassNode n = new ClassNode();
        n.name = "mod/WidenedMixin";
        FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, name, "L" + was + ";", null, null);
        n.fields.add(f);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        m.maxLocals = 1;
        m.maxStack = 2;
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        FieldInsnNode read = new FieldInsnNode(Opcodes.GETFIELD, n.name, name, f.desc);
        m.instructions.add(read);
        for (var in : after) m.instructions.add(in);
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        boolean done = Mixin1201.shadowOfReplacedClass(n, f, NM + target, new Mc1201Hierarchy());
        assertEquals("L" + (done ? now : was) + ";", f.desc);
        assertEquals(f.desc, read.desc);
        return done;
    }

    /** RangedCrossbowAttackGoal.mob was a Monster and is a Mob, ChorusFlowerBlock.plant was a ChorusPlantBlock and is a Block. */
    @Test
    void aShadowOfAFieldWithAWiderTypeNowReadsItWhenTheHookNeedsNoMore() {
        String goal = "world/entity/ai/goal/RangedCrossbowAttackGoal", monster = NM + "world/entity/monster/Monster", mob = NM + "world/entity/Mob";
        assertTrue(widened(goal, "mob", monster, mob, new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, "mod/StandUser")));
        assertTrue(widened(goal, "mob", monster, mob, new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Powers", "of", "(L" + mob + ";)Ljava/lang/Object;", false)));
        assertTrue(!widened(goal, "mob", monster, mob, new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Powers", "of", "(L" + monster + ";)Ljava/lang/Object;", false)));
        String plant = NM + "world/level/block/ChorusPlantBlock", block = NM + "world/level/block/Block";
        MethodInsnNode state = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, plant, "defaultBlockState", "()L" + NM + "world/level/block/state/BlockState;", false);
        assertTrue(widened("world/level/block/ChorusFlowerBlock", "plant", plant, block, state));
        assertEquals(block, state.owner);
    }

    private static MethodNode shadow(ClassNode n, String name, String desc) {
        MethodNode s = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_ABSTRACT, name, desc, null, null);
        s.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(s);
        return s;
    }

    @Test
    void callsOfShadowsWhoseParametersChangedAreRewrittenInPlace() {
        ClassNode n = new ClassNode();
        n.name = "mod/PlacerMixin";
        n.superName = "java/lang/Object";
        MethodNode clicked = shadow(n, "handleRecipeClicked", "(" + RECIPE + "Z)V"), clear = shadow(n, "clearGrid", "(Z)V");
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "(" + RECIPE + ")V", null, null);
        m.maxLocals = 2;
        m.maxStack = 3;
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "handleRecipeClicked", "(" + RECIPE + "Z)V", false));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "clearGrid", "(Z)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        Mixin1201.rerouteShadowedCalls(n, List.of(PLACER), new Mc1201Hierarchy(), Mc1201Tables.get());
        assertEquals("(" + HOLDER + "Z)V", clicked.desc);
        assertEquals("()V", clear.desc);
        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name + mi.desc);
        assertTrue(calls.contains("handleRecipeClicked(" + HOLDER + "Z)V"), calls.toString());
        assertTrue(calls.contains("clearGrid()V"), calls.toString());
        assertTrue(n.methods.containsAll(List.of(clicked, clear)), "the shadows stay, in their new form");
    }

    /** The same for a private static one: ClientRecipeBook.getCategory takes the holder (a mod sorting its own recipes into the book's tabs). */
    @Test
    void aStaticShadowTakesTheHolderToo() {
        ClassNode n = new ClassNode();
        n.name = "mod/BookMixin";
        n.superName = "java/lang/Object";
        String tabs = "Lnet/minecraft/client/RecipeBookCategories;";
        MethodNode category = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "getCategory", "(" + RECIPE + ")" + tabs, null, null);
        category.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.methods.add(category);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "tab", "(" + RECIPE + ")" + tabs, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, n.name, "getCategory", "(" + RECIPE + ")" + tabs, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        Mixin1201.rerouteShadowedCalls(n, List.of(NM + "client/ClientRecipeBook"), new Mc1201Hierarchy(), Mc1201Tables.get());
        assertEquals("(" + HOLDER + ")" + tabs, category.desc);
        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name + mi.desc);
        assertEquals("getCategory(" + HOLDER + ")" + tabs, calls.get(calls.size() - 1));
        assertTrue(calls.get(0).startsWith("recipeHolder("), calls.toString());
    }

    /** ServerGamePacketListenerImpl.updateBookPages is gone: a mod writing its own paper like a book keeps its hook, the helper writes the pages. */
    @Test
    void aGoneShadowMethodGoesToItsHelper() {
        ClassNode n = new ClassNode();
        n.name = "mod/PaperMixin";
        n.superName = "java/lang/Object";
        String desc = "(Ljava/util/List;Ljava/util/function/UnaryOperator;L" + NM + "world/item/ItemStack;)V";
        shadow(n, "updateBookPages", desc);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 0; i < 3; i++) m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "updateBookPages", desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(1, Mixin1201.rerouteShadowedCalls(n, List.of(NM + "server/network/ServerGamePacketListenerImpl"), new Mc1201Hierarchy(), Mc1201Tables.get()));
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(4);
        assertEquals("BookPages1201.updateBookPages", call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
    }

    /** A mixin into a game interface (oωo's remainders hook on Recipe) calls its shadow as an interface method. */
    @Test
    void aShadowCalledByAnInterfaceMixinGoesToItsHelper() {
        ClassNode n = new ClassNode();
        n.name = "mod/RecipeMixin";
        n.superName = "java/lang/Object";
        n.access = Opcodes.ACC_INTERFACE;
        String desc = "()L" + NM + "resources/ResourceLocation;";
        shadow(n, "getId", desc);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, n.name, "getId", desc, true));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(1, Mixin1201.rerouteShadowedCalls(n, List.of(NM + "world/item/crafting/Recipe"), new Mc1201Hierarchy(), Mc1201Tables.get()));
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(1);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("RecipeCompat.getId", call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
    }

    /** Forge's supplier fields, the stack's holder, the picture widget's texture, and the jukebox's two long counters. */
    @Test
    void readsOfFieldsThatWentGoToTheirHelpers() {
        String supplier = "Ljava/util/function/Supplier;", jukebox = NM + "world/level/block/entity/JukeboxBlockEntity";
        assertEquals("ShadowMembers1201.fluidSupplier", read(NM + "world/item/BucketItem", "fluidSupplier", supplier, "1.20.1", false));
        assertEquals("ShadowMembers1201.entityTypeSupplier", read(NM + "world/item/MobBucketItem", "entityTypeSupplier", supplier, "1.20.1", false));
        assertEquals("ItemStackNbt.delegate", read(NM + "world/item/ItemStack", "delegate", "L" + NM + "core/Holder$Reference;", "1.20.1", false));
        assertEquals("CallGapsClient1201.imageLocation", read(NM + "client/gui/components/ImageWidget", "imageLocation", "L" + NM + "resources/ResourceLocation;", "1.20.1", false));
        assertEquals("Jukebox1201.tickCount", read(jukebox, "tickCount", "J", "1.20.1", false));
        assertEquals("Jukebox1201.recordStartedTick", read(jukebox, "recordStartedTick", "J", "1.20.1", false));
    }

    /** A two-slot value cannot be swapped with the receiver below it, which still has to be cast to the target. */
    @Test
    void aWriteOfALongShadowCastsTheReceiverUnderTheValue() {
        String target = NM + "world/level/block/entity/JukeboxBlockEntity";
        Mc1201Tables t = new Mc1201Tables();
        t.calls.put(target + ".$get$count()J", new Mc1201Tables.Call(target, "$get$count", "()J", "mod/Helper", "count", null));
        t.calls.put(target + ".$set$count(J)V", new Mc1201Tables.Call(target, "$set$count", "(J)V", "mod/Helper", "setCount", null));
        ClassNode n = new ClassNode();
        n.name = "mod/LongMixin";
        FieldNode f = new FieldNode(0, "count", "J", null, null);
        n.fields.add(f);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.LCONST_1));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, n.name, "count", "J"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertTrue(Mixin1201.rerouteShadowedField(n, f, target, t));
        List<Integer> ops = new ArrayList<>();
        for (var in : m.instructions) ops.add(in.getOpcode());
        assertEquals(List.of(Opcodes.ALOAD, Opcodes.LCONST_1, Opcodes.DUP2_X1, Opcodes.POP2, Opcodes.CHECKCAST, Opcodes.DUP_X2, Opcodes.POP, Opcodes.INVOKESTATIC, Opcodes.RETURN), ops);
        assertEquals("(L" + target + ";J)V", ((MethodInsnNode) m.instructions.get(7)).desc);
    }

    /** A static shadow (1.20.1's Minecraft.crash(report), which Not Enough Crashes calls) goes to the helper with its arguments alone. */
    @Test
    void aCallOfAStaticShadowGoesToItsHelper() {
        ClassNode n = new ClassNode();
        n.name = "mod/CrashMixin";
        String desc = "(L" + NM + "CrashReport;)V";
        MethodNode shadow = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "crash", desc, null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        shadow.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(shadow);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "hook", desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, n.name, "crash", desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(1, Mixin1201.rerouteShadowedCalls(n, List.of(NM + "client/Minecraft"), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.20.1")));
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(1);
        assertTrue(call.owner.endsWith("/CallGapsClient1201"), call.owner);
        assertEquals("crash" + desc, call.name + call.desc);
    }

    /**
     * The numbered classes of the game: each row names a class 1.21.1 has, no two the same one, and a number whose class went names none (left alone, a mixin
     * of the dispenser's bucket landed on the armadillo's brush).
     */
    @Test
    void numberedClassesFollowTheirCode() {
        String dispenser = NM + "core/dispenser/DispenseItemBehavior$";
        var classes = Mc1201Tables.forSource("1.20.1").classes;
        assertEquals(dispenser + 6, classes.get(dispenser + 16));
        assertEquals(dispenser + 7, classes.get(dispenser + 17));
        assertEquals(dispenser + 14, classes.get(dispenser + 24));
        assertEquals(dispenser + 18, classes.get(dispenser + 27));
        String horse = NM + "world/inventory/HorseInventoryMenu$2";
        assertEquals(horse, classes.getOrDefault(horse, horse), "the armour slot has the same number in both versions");
        java.util.Set<String> taken = new java.util.HashSet<>(), without = new java.util.TreeSet<>();
        int rows = 0;
        for (var e : classes.entrySet()) {
            if (!e.getKey().matches("(net/minecraft|com/mojang)/.*\\$\\d+")) continue;
            rows++;
            assertTrue(taken.add(e.getValue()), e.toString());
            // a class of the layer's own stands in for it (the constants of the enchantment categories): the game's index does not have that one
            if (e.getValue().startsWith("org/kylebeep/")) continue;
            boolean gone = e.getValue().endsWith("$gone");
            if (gone) without.add(e.getKey());
            // the member index leaves the Realms classes out
            if (!e.getKey().startsWith("com/mojang/realmsclient/")) assertEquals(!gone, McMembers1201.get(e.getValue()) != null, e.toString());
        }
        assertTrue(rows > 40, rows + " rows");
        // each of these was looked for in 1.21.1 by its code; a new one needs the same look, or a class that lives on is lost to the mods' mixins
        java.util.Set<String> read = new java.util.TreeSet<>(List.of("com/mojang/realmsclient/RealmsMainScreen$1", "com/mojang/realmsclient/RealmsMainScreen$2",
                NM + "Util$3", NM + "Util$4", NM + "gametest/framework/GameTestHelper$1", NM + "network/protocol/BundlerInfo$1",
                NM + "network/syncher/EntityDataSerializers$3", NM + "network/syncher/EntityDataSerializers$4", NM + "world/entity/animal/Sheep$1"));
        for (int n : new int[] {1, 2, 3, 4, 5, 6, 7, 8, 14, 15}) read.add(dispenser + n);
        assertEquals(read, without);
    }
}
