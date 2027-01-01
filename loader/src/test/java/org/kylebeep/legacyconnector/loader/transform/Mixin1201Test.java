package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Mixin handling of the 1.20.1 translation: names in annotation strings, relaxed requirements, dropped mixins, harmless configs. */
class Mixin1201Test implements Opcodes {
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

    private static AnnotationNode inject(MethodNode m, String desc, String method, String at, int require) {
        AnnotationNode a = new AnnotationNode(desc);
        AnnotationNode atNode = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        atNode.values = new ArrayList<>(List.of("value", "INVOKE", "target", at));
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(method)), "at", new ArrayList<Object>(List.of(atNode)), "require", require));
        if (m.invisibleAnnotations == null) m.invisibleAnnotations = new ArrayList<>();
        m.invisibleAnnotations.add(a);
        return a;
    }

    @Test
    void aStaticAccessorOfARemovedConstantCallsTheHelperWithItsOwnReturnType() {
        // Cumulus: @Accessor("TEXTURE_LOCATION") static ResourceLocation getTextureLocation() { throw new AssertionError(); } on TabButton
        ClassNode n = mixin("m/TabButtonAccessor", "net/minecraft/client/gui/components/TabButton");
        n.access |= ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$getTextureLocation", "()Lnet/minecraft/resources/ResourceLocation;", null, null);
        m.visitTypeInsn(NEW, "java/lang/AssertionError");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
        m.visitInsn(ATHROW);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "TEXTURE_LOCATION"));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        Mixin1201.Stats st = new Mixin1201.Stats();
        assertTrue(Mixin1201.standInRemovedStaticMember(m, "net/minecraft/client/gui/components/TabButton", n.name, st));
        org.objectweb.asm.tree.MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c) call = c;
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/TabButtonCompat", call.owner);
        assertEquals("textureLocation", call.name);
        assertEquals("()Lnet/minecraft/resources/ResourceLocation;", call.desc);
        assertTrue(m.invisibleAnnotations.isEmpty(), "the accessor annotation is gone");
    }

    @Test
    void aStaticSetterOfARemovedMenuTextureStoresItForTheMenuDrawing() {
        // a menu theme: @Mutable @Accessor("HEADER_SEPERATOR") static void setHeaderSeparator(ResourceLocation) on CreateWorldScreen (gone in 1.21.1)
        for (String[] c : new String[][] {
                {"net/minecraft/client/gui/screens/worldselection/CreateWorldScreen", "HEADER_SEPERATOR", "headerSeparator"},
                {"net/minecraft/client/gui/screens/worldselection/CreateWorldScreen", "FOOTER_SEPERATOR", "footerSeparator"},
                {"net/minecraft/client/gui/screens/worldselection/CreateWorldScreen", "LIGHT_DIRT_BACKGROUND", "lightDirtBackground"},
                {"net/minecraft/client/gui/screens/Screen", "BACKGROUND_LOCATION", "menuBackgroundLocation"}}) {
            ClassNode n = mixin("m/MenuAccessor", c[0]);
            n.access |= ACC_INTERFACE | ACC_ABSTRACT;
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$set", "(Lnet/minecraft/resources/ResourceLocation;)V", null, null);
            m.visitTypeInsn(NEW, "java/lang/AssertionError");
            m.visitInsn(DUP);
            m.visitMethodInsn(INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
            m.visitInsn(ATHROW);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            a.values = new ArrayList<>(List.of("value", c[1]));
            m.invisibleAnnotations = new ArrayList<>(List.of(a, new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;")));
            n.methods.add(m);
            assertTrue(Mixin1201.standInRemovedStaticMember(m, c[0], n.name, new Mixin1201.Stats()), c[1]);
            org.objectweb.asm.tree.MethodInsnNode call = null;
            for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode k && k.getOpcode() == INVOKESTATIC) call = k;
            assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201", call.owner, c[1]);
            assertEquals(c[2], call.name, c[1]);
            assertEquals("(Lnet/minecraft/resources/ResourceLocation;)V", call.desc, c[1]);
        }
    }

    @Test
    void theTitleScreensCubeMapAndEditionAreReadAndWrittenThroughAccessors() {
        // a 1.16 mod's own main menu: static @Accessor pairs of TitleScreen.CUBE_MAP and MINECRAFT_EDITION, which 1.21.1 keeps in other classes
        String map = "Lnet/minecraft/client/renderer/CubeMap;", place = "Lnet/minecraft/resources/ResourceLocation;";
        String[][] cases = {{"CUBE_MAP", "()" + map, "titleCubeMap"}, {"CUBE_MAP", "(" + map + ")V", "setPanorama"},
                {"MINECRAFT_EDITION", "()" + place, "titleEdition"}, {"MINECRAFT_EDITION", "(" + place + ")V", "setTitleEdition"}};
        for (String[] c : cases) {
            ClassNode n = mixin("m/TitleAccessor", "net/minecraft/client/gui/screens/TitleScreen");
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "own", c[1], null, null);
            m.visitInsn(ACONST_NULL);
            m.visitInsn(ATHROW);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            a.values = new ArrayList<>(List.of("value", c[0]));
            m.visibleAnnotations = new ArrayList<>(List.of(a));
            n.methods.add(m);
            assertTrue(Mixin1201.standInRemovedStaticMember(m, "net/minecraft/client/gui/screens/TitleScreen", n.name, new Mixin1201.Stats(), Mc1201Tables.get()), c[2]);
            org.objectweb.asm.tree.MethodInsnNode call = null;
            for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode k && k.getOpcode() == INVOKESTATIC) call = k;
            assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201." + c[2] + c[1], call.owner + "." + call.name + call.desc);
        }
    }

    @Test
    void aStaticSetterAccessorOfARemovedFieldWithAPutRowCallsItsHelper() {
        // a 1.16 mod adding its seeds to the chicken and horse food: @Accessor("FOOD_ITEMS") @Mutable static void setFoodItems(Ingredient); 1.21.1 reads
        // item tags, and a plain write of the field already goes to AnimalFood1201 (mc-calls.tsv $put$ rows)
        String[][] cases = {{"net/minecraft/world/entity/animal/Chicken", "setChicken"}, {"net/minecraft/world/entity/animal/horse/AbstractHorse", "setHorse"}};
        for (String[] c : cases) {
            ClassNode n = mixin("m/FoodAccessor", c[0]);
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "setFoodItems", "(Lnet/minecraft/world/item/crafting/Ingredient;)V", null, null);
            m.visitInsn(ACONST_NULL);
            m.visitInsn(ATHROW);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            a.values = new ArrayList<>(List.of("value", "FOOD_ITEMS"));
            m.invisibleAnnotations = new ArrayList<>(List.of(a, new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;")));
            n.methods.add(m);
            assertTrue(Mixin1201.standInRemovedStaticMember(m, c[0], n.name, new Mixin1201.Stats(), Mc1201Tables.get()), c[0]);
            org.objectweb.asm.tree.MethodInsnNode call = null;
            for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) call = mi;
            assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/AnimalFood1201." + c[1] + "(Lnet/minecraft/world/item/crafting/Ingredient;)V",
                    call.owner + "." + call.name + call.desc);
            assertTrue(m.invisibleAnnotations.isEmpty(), "the @Accessor and its @Mutable leave the method");
        }
    }

    /** 1.21.1 has a map of that name and type too, with other values: a mod's accessors reach the layer's, in both directions. */
    @Test
    void theHoesTableThroughAccessors() {
        String hoe = "net/minecraft/world/item/HoeItem";
        for (String[] c : new String[][] {{"getTILLABLES", "()Ljava/util/Map;", "tillables"}, {"setTILLABLES", "(Ljava/util/Map;)V", "setTillables"}}) {
            for (String version : new String[] {"1.16.5", "1.18.2"}) {
                ClassNode n = mixin("m/HoeAccessor", hoe);
                MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, c[0], c[1], null, null);
                m.visitInsn(ACONST_NULL);
                m.visitInsn(ATHROW);
                m.visibleAnnotations = new ArrayList<>(List.of(accessor("TILLABLES")));
                n.methods.add(m);
                boolean old = version.equals("1.16.5");
                assertEquals(old, Mixin1201.standInRemovedStaticMember(m, hoe, n.name, new Mixin1201.Stats(), Mc1201Tables.forSource(version)), c[0] + " " + version);
                org.objectweb.asm.tree.MethodInsnNode call = null;
                for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode k) call = k;
                if (old) assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/Harvest1165." + c[2] + c[1], call.owner + "." + call.name + call.desc);
            }
        }
    }

    @Test
    void anUppercaseAccessorWithoutAValueNamesTheConstantAndReadsItsFieldRow() {
        // Platform 1.16.5: @Accessor static Map getBY_NAME() on Direction (no value: Mixin keeps an all-uppercase name as is); 1.19 dropped the map,
        // stage B's mc-fields row reads it from Misc1182
        assertEquals("BY_NAME", Mixin1201.accessorTargetName("getBY_NAME"));
        assertEquals("entries", Mixin1201.accessorTargetName("getEntries"));
        String direction = "net/minecraft/core/Direction";
        ClassNode n = mixin("m/DirectionAccessor", direction);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "getBY_NAME", "()Ljava/util/Map;", null, null);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ARETURN);
        m.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        n.methods.add(m);
        assertTrue(Mixin1201.standInRemovedStaticMember(m, direction, n.name, new Mixin1201.Stats(), Mc1201Tables.forSource("1.16.5")));
        org.objectweb.asm.tree.MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) call = mi;
        assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/Misc1182.directionsByName()Ljava/util/Map;", call.owner + "." + call.name + call.desc);
    }

    @Test
    void aStaticSetterAccessorOfASettableRemovedConstantCallsTheSetHelper() {
        // Cumulus: @Accessor("TEXTURE_LOCATION") static void setTextureLocation(ResourceLocation) on TabButton (a menu theme's tab sheet)
        ClassNode n = mixin("m/TabButtonAccessor", "net/minecraft/client/gui/components/TabButton");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$setTextureLocation", "(Lnet/minecraft/resources/ResourceLocation;)V", null, null);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ATHROW);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "TEXTURE_LOCATION"));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        assertTrue(Mixin1201.standInRemovedStaticMember(m, "net/minecraft/client/gui/components/TabButton", n.name, new Mixin1201.Stats()));
        org.objectweb.asm.tree.MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c) call = c;
        assertEquals("textureLocation", call.name);
        assertEquals("(Lnet/minecraft/resources/ResourceLocation;)V", call.desc);

        // a setter of a constant without a set helper is left alone
        MethodNode other = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$setCriteria", "(Ljava/util/Map;)V", null, null);
        other.visitInsn(RETURN);
        AnnotationNode b = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        b.values = new ArrayList<>(List.of("value", "CRITERIA"));
        other.invisibleAnnotations = new ArrayList<>(List.of(b));
        assertFalse(Mixin1201.standInRemovedStaticMember(other, "net/minecraft/advancements/CriteriaTriggers", n.name, new Mixin1201.Stats()));
    }

    @Test
    void theRealmsOptionsBackgroundSetterCallsItsSetHelper() {
        // Cumulus: @Accessor("OPTIONS_BACKGROUND") static void cumulus$setOptionsBackground(ResourceLocation) on RealmsPlayerScreen (removed in 1.21.1)
        String screen = "com/mojang/realmsclient/gui/screens/RealmsPlayerScreen";
        ClassNode n = mixin("m/RealmsPlayerScreenAccessor", screen);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "cumulus$setOptionsBackground", "(Lnet/minecraft/resources/ResourceLocation;)V", null, null);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ATHROW);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "OPTIONS_BACKGROUND"));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        assertTrue(Mixin1201.standInRemovedStaticMember(m, screen, n.name, new Mixin1201.Stats()));
        org.objectweb.asm.tree.MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c) call = c;
        assertEquals("setRealmsOptionsBackground", call.name);
        assertEquals("(Lnet/minecraft/resources/ResourceLocation;)V", call.desc);
    }

    @Test
    void srgAndRenamedNamesInAnnotationsAreMoved() {
        ClassNode n = mixin("m/FooMixin", "net/minecraft/world/level/chunk/status/ChunkStatus");
        MethodNode m = new MethodNode(ACC_PRIVATE, "handler", "()V", null, null);
        n.methods.add(m);
        // an SRG method name, a renamed class in the @At owner, and a member of the renames table
        AnnotationNode a = inject(m, "Lorg/spongepowered/asm/mixin/injection/Inject;", "m_6075_(Lnet/minecraft/core/BlockSource;)V",
                "Lnet/minecraft/world/level/chunk/ChunkStatus;foo()V", 1);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of("m_6075_", "tick"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        List<?> methods = (List<?>) a.values.get(1);
        assertEquals("tick(Lnet/minecraft/core/dispenser/BlockSource;)V", methods.get(0));
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(3)).get(0);
        assertEquals("Lnet/minecraft/world/level/chunk/status/ChunkStatus;foo()V", at.values.get(3));
        assertEquals(0, a.values.get(5), "require is relaxed");
        assertEquals(1, st.requireRemoved);
    }

    @Test
    void dottedAtTargetWithWhitespaceMovesItsForgeOwner() {
        // AE2's early start-up hook: Mixin drops whitespace of a member spec, so "GameData. vanillaSnapshot()V" is a valid target
        ClassNode n = mixin("m/EarlyMixin", "net/minecraft/server/Bootstrap");
        MethodNode m = new MethodNode(ACC_PRIVATE, "handler", "()V", null, null);
        n.methods.add(m);
        AnnotationNode a = inject(m, "Lorg/spongepowered/asm/mixin/injection/Inject;", "bootStrap", "net/minecraftforge/registries/GameData. vanillaSnapshot()V", 0);
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats());
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(3)).get(0);
        assertEquals("Lnet/neoforged/neoforge/registries/GameData;vanillaSnapshot()V", at.values.get(3));
    }

    @Test
    void failHardLocalCaptureBecomesFailSoft() {
        ClassNode n = mixin("m/SkelMixin", "net/minecraft/world/entity/monster/AbstractSkeleton");
        MethodNode m = new MethodNode(ACC_PRIVATE, "handler", "()V", null, null);
        n.methods.add(m);
        AnnotationNode a = inject(m, "Lorg/spongepowered/asm/mixin/injection/Inject;", "performRangedAttack", "Lfoo;bar()V", 1);
        String cap = "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;";
        a.values.add("locals");
        a.values.add(new String[] {cap, "CAPTURE_FAILHARD"});
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals("CAPTURE_FAILSOFT", ((String[]) a.values.get(7))[1]);
        assertEquals(1, st.localsRelaxed);
    }

    @Test
    void unusedShadowOfAGoneMemberDoesNotCostTheMixin() {
        ClassNode n = mixin("m/RegionMixin", "net/minecraft/server/level/WorldGenRegion");
        org.objectweb.asm.tree.FieldNode leftOver = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "cache", "Ljava/util/List;", null, null);
        leftOver.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(leftOver);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(Set.of(), st.droppedClasses);
        assertEquals(1, st.unusedShadowsRemoved);
        assertEquals(0, n.fields.size());
    }

    @Test
    void injectorUsingAGoneShadowGoesAloneAndTheOthersStay() {
        ClassNode n = mixin("m/RegionMixin", "net/minecraft/server/level/WorldGenRegion");
        org.objectweb.asm.tree.FieldNode gone = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "goneField", "Ljava/util/List;", null, null);
        gone.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(gone);
        MethodNode user = new MethodNode(ACC_PRIVATE, "usesCache", "()V", null, null);
        inject(user, "Lorg/spongepowered/asm/mixin/injection/Inject;", "getChunk", "Lfoo;bar()V", 1);
        user.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        user.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "goneField", "Ljava/util/List;"));
        MethodNode other = new MethodNode(ACC_PRIVATE, "other", "()V", null, null);
        n.methods.add(user);
        n.methods.add(other);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(Set.of(), st.droppedClasses);
        assertEquals(List.of("other"), n.methods.stream().map(m -> m.name).toList());
        assertEquals(1, st.repair.dropped);
    }

    @Test
    void uniqueHelperOfAGoneShadowGoesWithItsHandlerAndPlainMethodsAnswerADefault() {
        ClassNode n = mixin("m/RegionMixin", "net/minecraft/server/level/WorldGenRegion");
        org.objectweb.asm.tree.FieldNode gone = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "goneField", "Ljava/util/List;", null, null);
        gone.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(gone);
        MethodNode helper = new MethodNode(ACC_PRIVATE, "helper", "()V", null, null);
        helper.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Unique;")));
        helper.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        helper.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "goneField", "Ljava/util/List;"));
        helper.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        helper.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        MethodNode handler = new MethodNode(ACC_PRIVATE, "handler", "()V", null, null);
        inject(handler, "Lorg/spongepowered/asm/mixin/injection/Inject;", "getChunk", "Lfoo;bar()V", 1);
        handler.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        handler.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, n.name, "helper", "()V", false));
        handler.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        MethodNode other = new MethodNode(ACC_PRIVATE, "other", "()V", null, null);
        n.methods.add(helper);
        n.methods.add(handler);
        n.methods.add(other);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(Set.of(), st.droppedClasses);
        assertEquals(List.of("other"), n.methods.stream().map(m -> m.name).toList());
    }

    @Test
    void mixinWithMissingMinecraftTargetIsDropped() {
        ClassNode gone = mixin("m/GoneMixin", "net/minecraft/world/item/alchemy/PotionUtils");
        ClassNode there = mixin("m/ThereMixin", "net/minecraft/world/item/ItemStack");
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        Mixin1201.apply(gone, Map.of(), h, Mc1201Tables.get(), st);
        Mixin1201.apply(there, Map.of(), h, Mc1201Tables.get(), st);
        assertEquals(Set.of("m/GoneMixin"), st.droppedClasses);
        assertEquals(2, st.mixinClasses);
    }

    @Test
    void configIsNotRequiredAndDropsTheMissingMixins() {
        String json = "{\"required\":true,\"package\":\"m\",\"plugin\":\"example.MixinPlugin\",\"refmap\":\"x.refmap.json\",\"compatibilityLevel\":\"JAVA_17\",\"mixins\":[\"GoneMixin\",\"ThereMixin\"],\"client\":[\"sub.ClientMixin\"],\"injectors\":{\"defaultRequire\":1}}";
        List<String> notes = new ArrayList<>();
        String out = Mixin1201.config(json, Set.of("m/GoneMixin"), notes);
        JsonObject o = JsonParser.parseString(out).getAsJsonObject();
        assertFalse(o.get("required").getAsBoolean());
        assertFalse(o.has("refmap"));
        assertEquals("example.MixinPlugin", o.get("plugin").getAsString(), "conditional optional-integration gates must survive config normalization");
        assertEquals("JAVA_17", o.get("compatibilityLevel").getAsString());
        assertEquals(0, o.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals(1, o.getAsJsonArray("mixins").size());
        assertEquals("ThereMixin", o.getAsJsonArray("mixins").get(0).getAsString());
        assertEquals(1, o.getAsJsonArray("client").size());
        assertEquals(1, notes.size());
    }

    @Test
    void invokerOfAMethodThe121ShapeLacksCallsTheTableHelper() {
        String mgr = "net/minecraft/world/item/crafting/RecipeManager";
        String type = "Lnet/minecraft/world/item/crafting/RecipeType;";
        ClassNode n = mixin("m/RecipeManagerAccessor", mgr);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode invoker = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "botania_getAll", "(" + type + ")Ljava/util/Map;", null, null);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "byType"));
        invoker.invisibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(invoker);
        ClassNode caller = new ClassNode();
        caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "m/Caller"; caller.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(L" + mgr + ";" + type + ")Ljava/util/Map;", null, null);
        use.visitVarInsn(ALOAD, 0);
        use.visitTypeInsn(CHECKCAST, "m/RecipeManagerAccessor");
        use.visitVarInsn(ALOAD, 1);
        use.visitMethodInsn(INVOKEINTERFACE, "m/RecipeManagerAccessor", "botania_getAll", "(" + type + ")Ljava/util/Map;", true);
        use.visitInsn(ARETURN);
        use.visitMaxs(2, 2);
        caller.methods.add(use);
        // a method typed with the accessor, called with the manager: the verifier would load the interface to check the argument
        MethodNode typed = new MethodNode(ACC_PUBLIC | ACC_STATIC, "inject", "(Lm/RecipeManagerAccessor;)V", null, null);
        typed.visitInsn(RETURN);
        typed.visitMaxs(0, 1);
        caller.methods.add(typed);
        MethodNode passes = new MethodNode(ACC_PUBLIC | ACC_STATIC, "passes", "(L" + mgr + ";)V", null, null);
        passes.visitVarInsn(ALOAD, 0);
        passes.visitMethodInsn(INVOKESTATIC, "m/Caller", "inject", "(Lm/RecipeManagerAccessor;)V", false);
        passes.visitInsn(RETURN);
        passes.visitMaxs(1, 1);
        caller.methods.add(passes);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, caller), st);

        assertTrue(st.droppedClasses.contains("m/RecipeManagerAccessor"), "the interface keeps no annotation: out of the config");
        assertEquals("(Ljava/lang/Object;)V", typed.desc, "a parameter typed with the out-of-config interface takes Object");
        boolean retypedCall = false;
        for (var in : passes.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("inject")) retypedCall = mi.desc.equals("(Ljava/lang/Object;)V");
        assertTrue(retypedCall, "its call sites follow the new descriptor");
        boolean viaBridge = false;
        for (var in : use.instructions) {
            assertFalse(in instanceof org.objectweb.asm.tree.TypeInsnNode, "the cast to the stood-in interface goes");
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.owner.equals("m/Caller")
                    && mi.desc.equals("(Ljava/lang/Object;" + type + ")Ljava/util/Map;")) viaBridge = true;
        }
        assertTrue(viaBridge, "the call site calls a static bridge of the caller that takes the receiver as it is");
        MethodNode bridge = caller.methods.stream().filter(m -> m.name.startsWith("lc$invoker$")).findFirst().orElseThrow();
        boolean cast = false, helper = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.TypeInsnNode ti && ti.getOpcode() == CHECKCAST && ti.desc.equals(mgr)) cast = true;
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.name.equals("byType")
                    && mi.desc.equals("(L" + mgr + ";" + type + ")Ljava/util/Map;")) helper = true;
        }
        assertTrue(cast, "the bridge casts the receiver to the invoker's target (the call site may hold it as a supertype or Object)");
        assertTrue(helper, "the bridge calls the call table's helper with the receiver first");
    }

    /**
     * An add-on calls its base mod's accessor (another jar of the set): the base mod's translation stands the invoker in, so the add-on's call must go to the
     * same helper. The peer scan keeps the stand-ins on the interface's ClassInfo, and the add-on's translation applies them.
     */
    @Test
    void callOfAPeerJarsStoodInInvokerCallsTheTableHelper() {
        String mgr = "net/minecraft/world/item/crafting/RecipeManager";
        String type = "Lnet/minecraft/world/item/crafting/RecipeType;";
        ClassNode n = mixin("base/RecipeManagerAccessor", mgr);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode invoker = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getRecipeMap", "(" + type + ")Ljava/util/Map;", null, null);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "byType"));
        invoker.visibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(invoker);
        var info = org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(n);
        Forge1201Transformer.peerMixinStandIns(n, info, Mc1201Tables.get(), new Mc1201Hierarchy());
        assertTrue(info.instanceStandIns.containsKey("base/RecipeManagerAccessor.getRecipeMap(" + type + ")Ljava/util/Map;"), "the peer scan keeps the stand-in: " + info.instanceStandIns);

        ClassNode caller = new ClassNode();
        caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "addon/Stove"; caller.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(L" + mgr + ";" + type + ")Ljava/util/Map;", null, null);
        use.visitVarInsn(ALOAD, 0);
        use.visitTypeInsn(CHECKCAST, "base/RecipeManagerAccessor");
        use.visitVarInsn(ALOAD, 1);
        use.visitMethodInsn(INVOKEINTERFACE, "base/RecipeManagerAccessor", "getRecipeMap", "(" + type + ")Ljava/util/Map;", true);
        use.visitInsn(ARETURN);
        use.visitMaxs(2, 2);
        caller.methods.add(use);
        MethodNode typed = new MethodNode(ACC_PUBLIC | ACC_STATIC, "typed", "(Lbase/RecipeManagerAccessor;)V", null, null);
        typed.visitInsn(RETURN);
        typed.visitMaxs(0, 1);
        caller.methods.add(typed);
        Mixin1201.Stats st = new Mixin1201.Stats();
        assertTrue(info.accessorsGone, "the peer's interface held nothing else: it leaves its config");

        Forge1201Transformer.peerStandIns(List.of(caller), Set.of("addon/Stove"), Map.of(info.name, info), st);
        Mixin1201.redirectStandIns(List.of(caller), st);

        for (var in : use.instructions) {
            assertFalse(in instanceof org.objectweb.asm.tree.TypeInsnNode, "the cast to the peer's stood-in interface goes");
            assertFalse(in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals("base/RecipeManagerAccessor"), "no call of the removed invoker is left");
        }
        assertEquals("(Ljava/lang/Object;)V", typed.desc, "the verifier would load the interface Mixin refuses");
        MethodNode bridge = caller.methods.stream().filter(m -> m.name.startsWith("lc$invoker$")).findFirst().orElseThrow();
        boolean helper = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.name.equals("byType")
                    && mi.desc.equals("(L" + mgr + ";" + type + ")Ljava/util/Map;")) helper = true;
        }
        assertTrue(helper, "the bridge calls the call table's helper with the receiver first");
    }

    /** A mixin of a slime calls getAttribute(Attribute), which its super mixin (of LivingEntity) shadows: the row of LivingEntity answers it. */
    @Test
    void aCallOfAShadowOfTheSuperMixinGoesToTheRowsHelper() {
        var rows = Mc1201Tables.forSource("1.20.1");
        var row = rows.calls.values().stream().filter(r -> r.owner().equals("net/minecraft/world/entity/LivingEntity") && r.name().equals("getAttribute")).findFirst().orElseThrow();
        for (boolean shadowLeft : new boolean[] {true, false}) {
            ClassNode base = mixin("m/LivingMixin", "net/minecraft/world/entity/LivingEntity");
            if (shadowLeft) {
                MethodNode shadow = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getAttribute", row.desc(), null, null);
                shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
                base.methods.add(shadow);
            }
            ClassNode sub = mixin("m/SlimeMixin", "net/minecraft/world/entity/monster/Slime");
            sub.superName = base.name;
            MethodNode use = new MethodNode(ACC_PUBLIC, "use", row.desc(), null, null);
            use.visitVarInsn(ALOAD, 0);
            use.visitVarInsn(ALOAD, 1);
            use.visitMethodInsn(INVOKEVIRTUAL, sub.name, "getAttribute", row.desc(), false);
            use.visitInsn(ARETURN);
            use.visitMaxs(2, 2);
            sub.methods.add(use);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(base);
            h.add(sub);
            assertEquals(1, Mixin1201.rerouteInheritedShadowCalls(sub, h, rows));
            var call = (org.objectweb.asm.tree.MethodInsnNode) use.instructions.get(2);
            assertEquals(INVOKESTATIC, call.getOpcode());
            assertEquals(row.helperName(), call.name);
            assertEquals("(Lnet/minecraft/world/entity/LivingEntity;" + row.desc().substring(1), call.desc);
        }
    }

    /** An add-on reading its base mod's accessor of a field 1.21.1 kept with another type (TitleScreen.splash: the text until 1.19.2, a SplashRenderer now). */
    @Test
    void anotherJarsAccessorOfARetypedFieldCallsTheHelper() {
        String screen = "net/minecraft/client/gui/screens/TitleScreen";
        for (boolean fading : new boolean[] {false, true}) {   // with a second accessor that still applies the interface stays loadable
            ClassNode n = mixin("base/ScreenAccessor", screen);
            n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
            for (String[] f : fading ? new String[][] {{"splash", "Ljava/lang/String;"}, {"fading", "Z"}} : new String[][] {{"splash", "Ljava/lang/String;"}}) {
                MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "base$" + f[0], "()" + f[1], null, null);
                AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
                acc.values = new ArrayList<>(List.of("value", f[0]));
                get.visibleAnnotations = new ArrayList<>(List.of(acc));
                n.methods.add(get);
            }
            var info = org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(n);
            Forge1201Transformer.peerMixinStandIns(n, info, Mc1201Tables.forSource("1.19.2"), new Mc1201Hierarchy());
            assertEquals(java.util.Set.of("base/ScreenAccessor.base$splash()Ljava/lang/String;"), info.retypedAccessors.keySet());
            assertEquals(!fading, info.accessorsGone);

            ClassNode caller = new ClassNode();
            caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "addon/Menu"; caller.superName = "java/lang/Object";
            MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(L" + screen + ";)Ljava/lang/String;", null, null);
            use.visitVarInsn(ALOAD, 0);
            use.visitTypeInsn(CHECKCAST, "base/ScreenAccessor");
            use.visitMethodInsn(INVOKEINTERFACE, "base/ScreenAccessor", "base$splash", "()Ljava/lang/String;", true);
            use.visitInsn(ARETURN);
            use.visitMaxs(1, 1);
            caller.methods.add(use);
            Mixin1201.Stats st = new Mixin1201.Stats();
            Forge1201Transformer.peerStandIns(List.of(caller), Set.of("addon/Menu"), Map.of(info.name, info), st);
            Mixin1201.redirectStandIns(List.of(caller), st);

            boolean helper = false, cast = false;
            for (var in : use.instructions) {
                assertFalse(in.getOpcode() == INVOKEINTERFACE, "the accessor is off the interface");
                if (in instanceof org.objectweb.asm.tree.TypeInsnNode t && t.desc.equals("base/ScreenAccessor")) cast = true;
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("titleSplash")) helper = true;
            }
            assertTrue(helper, "the field's helper answers");
            assertEquals(fading, cast, "a cast to an interface that left its config goes");
        }
    }

    /** {@code x instanceof} a stood-in accessor interface (out of its config: loading it fails), the accessor of a removed field of the given target. */
    private static org.objectweb.asm.tree.AbstractInsnNode instanceTestOfStoodInAccessor(String target, String field, String fieldDesc) {
        ClassNode n = mixin("m/FieldAccessor", target);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "lc_get", "()" + fieldDesc, null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", field));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        ClassNode caller = new ClassNode();
        caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "m/Caller"; caller.superName = "java/lang/Object";
        MethodNode test = new MethodNode(ACC_PUBLIC | ACC_STATIC, "is", "(Ljava/lang/Object;)Z", null, null);
        test.visitVarInsn(ALOAD, 0);
        test.visitTypeInsn(INSTANCEOF, "m/FieldAccessor");
        test.visitInsn(IRETURN);
        test.visitMaxs(1, 1);
        caller.methods.add(test);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, caller), st);

        assertTrue(st.droppedClasses.contains("m/FieldAccessor"), "the interface keeps no annotation: out of the config");
        return test.instructions.get(1);
    }

    /** GTCEu asks {@code ingredient instanceof StrictNBTIngredientAccessor}; Forge's class maps onto Ingredient, so the test is the strict ingredient's own. */
    @Test
    void instanceofOfAStoodInStrictIngredientAccessorAsksForTheStrictIngredient() {
        var in = instanceTestOfStoodInAccessor("net/minecraft/world/item/crafting/Ingredient", "stack", "Lnet/minecraft/world/item/ItemStack;");
        assertTrue(in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC
                && mi.owner.equals("org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat") && mi.name.equals("isStrictIngredient")
                && mi.desc.equals("(Ljava/lang/Object;)Z"), "instanceof becomes the strict-ingredient test, not a test of Ingredient: " + in);
    }

    /** Elsewhere the interface was mixed into its target and nothing else: {@code instanceof} it is {@code instanceof} the target. */
    @Test
    void instanceofOfAStoodInAccessorTestsItsTarget() {
        var in = instanceTestOfStoodInAccessor("net/minecraft/server/level/WorldGenRegion", "structureManager", "Lnet/minecraft/world/level/StructureManager;");
        assertTrue(in instanceof org.objectweb.asm.tree.TypeInsnNode ti && ti.getOpcode() == INSTANCEOF && ti.desc.equals("net/minecraft/server/level/WorldGenRegion"),
                "instanceof tests the accessor's target: " + in);
    }

    /** An instance {@code @Invoker} of a method that was static in 1.20.1 (an {@code @static} row): the call drops the receiver and calls the helper. */
    @Test
    void instanceInvokerOfAStaticMethodCallsTheHelperWithoutTheReceiver() {
        String brewing = "net/minecraft/world/item/alchemy/PotionBrewing";
        String potion = "Lnet/minecraft/world/item/alchemy/Potion;";
        String desc = "(" + potion + "Lnet/minecraft/world/item/Item;" + potion + ")V";
        ClassNode n = mixin("m/BrewingAccessor", brewing);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode invoker = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "callAddMix", desc, null, null);
        invoker.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;")));
        n.methods.add(invoker);
        ClassNode caller = new ClassNode();
        caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "m/Brewer"; caller.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(L" + brewing + ";" + potion + "Lnet/minecraft/world/item/Item;" + potion + ")V", null, null);
        use.visitVarInsn(ALOAD, 0);
        use.visitTypeInsn(CHECKCAST, "m/BrewingAccessor");
        use.visitVarInsn(ALOAD, 1);
        use.visitVarInsn(ALOAD, 2);
        use.visitVarInsn(ALOAD, 3);
        use.visitMethodInsn(INVOKEINTERFACE, "m/BrewingAccessor", "callAddMix", desc, true);
        use.visitInsn(RETURN);
        use.visitMaxs(4, 4);
        caller.methods.add(use);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, caller), st);

        assertTrue(st.staticInvokers.containsKey("m/BrewingAccessor.callAddMix" + desc), "taken as an invoker of a static method");
        assertFalse(st.instanceStandIns.containsKey("m/BrewingAccessor.callAddMix" + desc), "not as an instance invoker (no receiver-first helper exists)");
        MethodNode bridge = caller.methods.stream().filter(m -> m.name.equals("lc$staticInvoker$callAddMix")).findFirst().orElseThrow();
        assertEquals("(Ljava/lang/Object;" + desc.substring(1), bridge.desc);
        boolean helper = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.name.equals("addPotionMix") && mi.desc.equals(desc)) helper = true;
        }
        assertTrue(helper, "the bridge calls the helper with the invoker's own arguments");
    }

    /**
     * An instance {@code @Invoker} of a protected method whose last parameter 1.21.1 dropped (a bridge row mapping old parameters by position): the
     * invoker takes the 1.21.1 descriptor, so Mixin finds the target, and the call passes the kept arguments through a bridge of the caller.
     */
    @Test
    void anInvokerOfABridgedMethodTakesThe1211ShapeAndItsCallsDropTheGoneArgument() {
        String geometry = "net/neoforged/neoforge/client/model/geometry/SimpleUnbakedGeometry";
        String head = "(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/neoforged/neoforge/client/model/IModelBuilder;"
                + "Lnet/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;";
        String oldDesc = head + "Lnet/minecraft/resources/ResourceLocation;)V";
        String newDesc = head + ")V";
        ClassNode n = mixin("m/ElementsAccess", geometry);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode invoker = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "callAddQuads", oldDesc, "(Lsome/Generic<*>;)V", null);
        invoker.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;")));
        n.methods.add(invoker);
        ClassNode caller = new ClassNode();
        caller.version = V17; caller.access = ACC_PUBLIC; caller.name = "m/Geometry"; caller.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(Lm/ElementsAccess;" + oldDesc.substring(1), null, null);
        for (int i = 0; i <= 6; i++) use.visitVarInsn(ALOAD, i);
        use.visitMethodInsn(INVOKEINTERFACE, "m/ElementsAccess", "callAddQuads", oldDesc, true);
        use.visitInsn(RETURN);
        use.visitMaxs(7, 7);
        caller.methods.add(use);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, caller), st);

        assertEquals(newDesc, invoker.desc, "the invoker has the 1.21.1 descriptor");
        assertNull(invoker.signature);
        assertTrue(n.methods.contains(invoker), "the invoker stays for Mixin to apply");
        MethodNode bridge = caller.methods.stream().filter(m -> m.name.equals("lc$reshapedInvoker$callAddQuads")).findFirst().orElseThrow();
        assertEquals("(Lm/ElementsAccess;" + oldDesc.substring(1), bridge.desc);
        int loads = 0;
        boolean calls = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode) loads++;
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKEINTERFACE && mi.desc.equals(newDesc)) calls = true;
        }
        assertEquals(6, loads, "the receiver and the five kept arguments");
        assertTrue(calls, "the bridge calls the invoker with the 1.21.1 descriptor");
        var call = (org.objectweb.asm.tree.MethodInsnNode) java.util.Arrays.stream(use.instructions.toArray()).filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode).findFirst().orElseThrow();
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("lc$reshapedInvoker$callAddQuads", call.name);
    }

    @Test
    void staticConstructorInvokerOfAConstructorThe121ClassLacksBuildsTheObjectAsTheRowDoes() {
        String wood = "net/minecraft/world/level/block/state/properties/WoodType";
        ClassNode n = mixin("m/WoodTypeAccess", wood);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "mod_create", "(Ljava/lang/String;)L" + wood + ";", null, null);
        create.visitTypeInsn(NEW, "java/lang/AssertionError");
        create.visitInsn(DUP);
        create.visitMethodInsn(INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
        create.visitInsn(ATHROW);
        create.visitMaxs(2, 1);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "<init>"));
        create.invisibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(create);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);

        assertEquals(NEW_WOOD_TYPE, callsOf(create), "the invoker makes the constructor call the row gives a plain new");
        assertTrue(create.invisibleAnnotations.isEmpty(), "the invoker annotation goes");
    }

    @Test
    void invokerAndAccessorSelectorsAreRemappedInsideMethodAnnotations() {
        ClassNode n = mixin("m/InvokerMixin", "net/minecraft/world/entity/Entity");
        MethodNode invoker = new MethodNode(ACC_PUBLIC, "invokeTick", "()V", null, null);
        AnnotationNode invokerAnnotation = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        invokerAnnotation.values = new ArrayList<>(List.of("value", "m_6075_"));
        invoker.invisibleAnnotations = new ArrayList<>(List.of(invokerAnnotation));
        MethodNode accessor = new MethodNode(ACC_PUBLIC, "getLegacyField", "()I", null, null);
        AnnotationNode accessorAnnotation = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        accessorAnnotation.values = new ArrayList<>(List.of("value", "f_12345_"));
        accessor.invisibleAnnotations = new ArrayList<>(List.of(accessorAnnotation));
        n.methods.add(invoker);
        n.methods.add(accessor);

        Mixin1201.apply(n, Map.of("m_6075_", "tick", "f_12345_", "tickCount"),
                new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats());

        assertEquals("tick", invokerAnnotation.values.get(1));
        assertEquals("tickCount", accessorAnnotation.values.get(1));
    }

    @Test
    void mixinExtrasWrapOperationTargetIsRemappedAndRequirementRelaxed() {
        ClassNode n = mixin("m/WrapMixin", "net/minecraft/world/entity/Entity");
        MethodNode handler = new MethodNode(ACC_PRIVATE, "wrapTick", "()V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/entity/Entity;m_6075_()V"));
        AnnotationNode wrap = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
        wrap.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("m_6075_")), "at", new ArrayList<Object>(List.of(at)), "require", 1));
        handler.invisibleAnnotations = new ArrayList<>(List.of(wrap));
        n.methods.add(handler);

        Mixin1201.Stats stats = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of("m_6075_", "tick"), new Mc1201Hierarchy(), Mc1201Tables.get(), stats);

        assertEquals("tick", ((List<?>) wrap.values.get(1)).get(0));
        assertEquals(0, wrap.values.get(5));
        assertEquals("Lnet/minecraft/world/entity/Entity;tick()V", at.values.get(3));
        assertEquals(1, stats.requireRemoved);
    }

    @Test
    void chatRenderInjectionKeepsItsOriginalBodyBehindAnAdapter() {
        String args = "Lnet/minecraft/client/gui/GuiGraphics;III";
        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
        String original = "(" + args + callback + ")V";
        String injectType = "Lorg/spongepowered/asm/mixin/injection/Inject;";
        ClassNode chat = mixin("test/Chat", "net/minecraft/client/gui/components/ChatComponent");
        ClassNode other = mixin("test/Other", "net/minecraft/client/gui/Gui");
        for (ClassNode node : List.of(chat, other)) {
            MethodNode handler = new MethodNode(ACC_PRIVATE, "onRender", original, null, null);
            node.methods.add(handler);
            AnnotationNode annotation = inject(handler, injectType, "render", "", 0);
            ((AnnotationNode) ((List<?>) annotation.values.get(3)).getFirst()).values = List.of("value", "HEAD");
            Mixin1201.apply(node, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats());
        }
        // only ChatComponent gets an adapter (the other target is left to the generic injection repair)
        assertTrue(other.methods.stream().noneMatch(m -> m.name.startsWith("legacyconnector$chat$")));
        assertEquals(2, chat.methods.size());
        MethodNode old = chat.methods.getFirst(), adapter = chat.methods.getLast();
        assertEquals(original, old.desc);
        assertTrue(old.invisibleAnnotations.isEmpty());
        assertEquals("(" + args + "Z" + callback + ")V", adapter.desc);
        assertEquals(List.of("render(" + args + "Z)V"), adapter.invisibleAnnotations.getFirst().values.get(1));
        var call = (org.objectweb.asm.tree.MethodInsnNode) adapter.instructions.getLast().getPrevious();
        assertEquals(old.name, call.name);
        assertEquals(old.desc, call.desc);
    }

    @Test
    void accessorsOfARetypedFieldGoToItsHelpersAndTheInterfaceLeavesItsConfig() {
        // LootPool.entries: LootPoolEntryContainer[] in 1.20.1, a List in 1.21.1; mc-calls.tsv has its $get$ / $set$ rows (Round6Compat)
        String pool = "net/minecraft/world/level/storage/loot/LootPool";
        String array = "[Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer;";
        ClassNode accessor = mixin("m/LootPoolAccessor", pool);
        accessor.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getEntries", "()" + array, null, null);
        AnnotationNode getAcc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        getAcc.values = new ArrayList<>(List.of("value", "entries"));
        get.invisibleAnnotations = new ArrayList<>(List.of(getAcc));
        MethodNode set = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "setEntries", "(" + array + ")V", null, null);
        set.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;"), new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;")));
        accessor.methods.add(get);
        accessor.methods.add(set);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(accessor, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(Set.of("m/LootPoolAccessor"), st.droppedClasses, "an interface with no accessor left is out of its config");
        assertTrue(accessor.methods.isEmpty());
        assertTrue(accessor.invisibleAnnotations.stream().noneMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")));

        // caller: ((LootPoolAccessor) pool).setEntries(((LootPoolAccessor) pool).getEntries())
        ClassNode caller = new ClassNode();
        caller.name = "m/Events";
        MethodNode m = new MethodNode(ACC_STATIC, "onLoad", "(Ljava/lang/Object;)V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/LootPoolAccessor"));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/LootPoolAccessor"));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/LootPoolAccessor", "getEntries", "()" + array, true));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/LootPoolAccessor", "setEntries", "(" + array + ")V", true));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        caller.methods.add(m);
        assertTrue(Mixin1201.redirectStandIns(List.of(caller), st) >= 2);
        List<String> code = new ArrayList<>();
        for (var in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.TypeInsnNode t) code.add("cast " + t.desc);
            else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) code.add((mi.getOpcode() == INVOKESTATIC ? "static " : "call ") + mi.owner.substring(mi.owner.lastIndexOf('/') + 1) + "." + mi.name);
        }
        assertTrue(code.stream().noneMatch(c -> c.contains("LootPoolAccessor")), "nothing may load the interface: " + code);
        // LootPool.entries is also a REMOVED_INSTANCE_FIELDS entry, whose helpers take the instance as Object (no cast) and run first
        assertEquals(List.of("static Round6Compat.lootPoolEntries", "static Round6Compat.setLootPoolEntries"), code);
    }

    /** Create's {@code @Accessor("concrete") BlockState create$getConcrete()}: the field is a Block in 1.21.1; the call goes to the helper (its default state). */
    @Test
    void theConcretePowderAccessorReadsTheSolidStateFromTheBlock() {
        String powder = "net/minecraft/world/level/block/ConcretePowderBlock";
        String state = "Lnet/minecraft/world/level/block/state/BlockState;";
        ClassNode accessor = mixin("m/ConcretePowderBlockAccessor", powder);
        accessor.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "create$getConcrete", "()" + state, null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "concrete"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        accessor.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(accessor, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        ClassNode caller = new ClassNode();
        caller.name = "m/Washing";
        MethodNode m = new MethodNode(ACC_STATIC, "solid", "(Ljava/lang/Object;)" + state, null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/ConcretePowderBlockAccessor"));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/ConcretePowderBlockAccessor", "create$getConcrete", "()" + state, true));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        caller.methods.add(m);
        Mixin1201.redirectStandIns(List.of(caller), st);
        org.objectweb.asm.tree.MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c) call = c;
        assertEquals("concretePowderSolid", call.name);
        assertEquals("(L" + powder + ";)" + state, call.desc);
    }

    @Test
    void nonMixinJsonIsLeftAlone() {
        String json = "{\"package\":\"x\",\"name\":\"y\"}";
        assertEquals(json, Mixin1201.config(json, Set.of(), null));
        assertTrue(Mixin1201.isMixin(mixin("m/A", "java/lang/Object")));
    }
    /**
     * An accessor interface of ArmorItem whose members 1.21.1 removed or retyped (the static UUID map, the instance modifier multimap with getter and setter):
     * it leaves its config, and the calls go to the helpers (a class of a mixin package that no config lists cannot be loaded).
     */
    @Test
    void armorAccessorOfRemovedMembersBecomesHelperCalls() {
        ClassNode n = mixin("m/mixin/ArmorAccessor", "net/minecraft/world/item/ArmorItem");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode uuids = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$uuids", "()Ljava/util/EnumMap;", null, null);
        uuids.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        uuids.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        // as compiled: the accessor annotation is visible, a JetBrains @NotNull stays behind (it must not keep the interface in the config)
        uuids.visibleAnnotations = new ArrayList<>(List.of(accessor("ARMOR_MODIFIER_UUID_PER_TYPE")));
        uuids.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/jetbrains/annotations/NotNull;")));
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "m$getMods", "()Lcom/google/common/collect/Multimap;", null, null);
        get.invisibleAnnotations = new ArrayList<>(List.of(accessor("defaultModifiers")));
        MethodNode set = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "m$setMods", "(Lcom/google/common/collect/Multimap;)V", null, null);
        set.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;"), accessor("defaultModifiers")));
        n.methods.addAll(List.of(uuids, get, set));

        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/item/Armor";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC, "use", "(Ljava/lang/Object;)V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/ArmorAccessor", "m$uuids", "()Ljava/util/EnumMap;", true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/mixin/ArmorAccessor"));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/mixin/ArmorAccessor", "m$getMods", "()Lcom/google/common/collect/Multimap;", true));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ASTORE, 2));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/mixin/ArmorAccessor"));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 2));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/mixin/ArmorAccessor", "m$setMods", "(Lcom/google/common/collect/Multimap;)V", true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertEquals(Set.of("m/mixin/ArmorAccessor"), st.droppedClasses);
        List<String> calls = new ArrayList<>();
        for (var in : use.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
            assertFalse(in instanceof org.objectweb.asm.tree.TypeInsnNode, "no cast to the accessor is left");
        }
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/Round12Compat.armorModifierUuids()Ljava/util/EnumMap;",
                "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat.armorDefaultModifiers(Ljava/lang/Object;)Lcom/google/common/collect/Multimap;",
                "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat.setArmorDefaultModifiers(Ljava/lang/Object;Lcom/google/common/collect/Multimap;)V"), calls);
    }

    /** The colour setter of 1.20.1's common dust base, which is a layer class now: its caller, holding vanilla's redstone dust, goes to the helper without the cast. */
    @Test
    void theDustColourSetterGoesToTheHelper() {
        String base = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDustParticleOptionsBase";
        ClassNode n = mixin("m/mixin/DustAccessor", base);
        n.access = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE;
        MethodNode set = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "setColor", "(Lorg/joml/Vector3f;)V", null, null);
        set.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;"), accessor("color")));
        n.methods.add(set);
        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/Colors";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC, "use", "(Lnet/minecraft/core/particles/DustParticleOptions;Lorg/joml/Vector3f;)V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/mixin/DustAccessor"));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 2));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/mixin/DustAccessor", "setColor", "(Lorg/joml/Vector3f;)V", true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        List<String> calls = new ArrayList<>();
        for (var in : use.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
            assertFalse(in instanceof org.objectweb.asm.tree.TypeInsnNode, "no cast to the accessor is left");
        }
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat.setDustColor(Ljava/lang/Object;Lorg/joml/Vector3f;)V"), calls);
    }

    /**
     * A static {@code @Accessor} getter of a field 1.21.1 removed whose reads the field table gives to a helper without arguments ({@code PotionBrewing.POTION_MIXES}
     * to {@code LegacyBrewing.potionMixes}, Quark's AccessorPotionBrewing): the body calls that helper and the interface leaves the config.
     */
    @Test
    void staticAccessorOfAFieldTableFieldCallsItsHelper() {
        ClassNode n = mixin("m/mixin/PotionBrewingAccessor", "net/minecraft/world/item/alchemy/PotionBrewing");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$getPotionMixes", "()Ljava/util/List;", null, null);
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        get.visibleAnnotations = new ArrayList<>(List.of(accessor("POTION_MIXES")));
        n.methods.add(get);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        assertEquals(Set.of("m/mixin/PotionBrewingAccessor"), st.droppedClasses);
        assertTrue(get.visibleAnnotations.isEmpty(), "the accessor annotation is gone");
        List<String> body = new ArrayList<>();
        for (var in : get.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) body.add(mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyBrewing.potionMixes()Ljava/util/List;"), body);
    }

    /**
     * A class mixin's {@code @Shadow} of Forge's chunk-keyed {@code ModelDataManager.modelDataCache} (NeoForge keys it by section): Mixin cannot find the field
     * with the old type, so the shadow goes and its reads call the helper's lookup view.
     */
    @Test
    void aRetypedShadowFieldIsReadThroughItsHelper() {
        ClassNode n = mixin("m/mixin/MixinModelDataManager", "net/neoforged/neoforge/client/model/data/ModelDataManager");
        FieldNode f = new FieldNode(ACC_PRIVATE, "modelDataCache", "Ljava/util/Map;", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode get = new MethodNode(ACC_PUBLIC, "m$getCache", "()Ljava/util/Map;", null, null);
        get.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        get.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "modelDataCache", "Ljava/util/Map;"));
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        n.methods.add(get);

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats());

        assertTrue(n.fields.stream().noneMatch(x -> x.name.equals("modelDataCache")), "the shadow goes");
        List<String> calls = new ArrayList<>();
        for (var in : get.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name);
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat.modelDataCacheOf"), calls);
    }

    /**
     * A class mixin on {@code Item} that writes and reads Forge's {@code renderProperties} (an item renderer set at client setup): NeoForge 1.21.1 has no such
     * field, so the shadow goes and both accesses call the helpers over NeoForge's item client extensions.
     */
    @Test
    void aShadowOfForgesItemRenderPropertiesGoesToTheClientExtensions() {
        ClassNode n = mixin("m/mixin/client/ItemMixin", "net/minecraft/world/item/Item");
        FieldNode f = new FieldNode(ACC_PRIVATE, "renderProperties", "Ljava/lang/Object;", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode set = new MethodNode(ACC_PUBLIC, "m$setRenderer", "(Ljava/lang/Object;)V", null, null);
        set.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        set.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "renderProperties", "Ljava/lang/Object;"));
        set.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        set.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        set.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        set.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(PUTFIELD, n.name, "renderProperties", "Ljava/lang/Object;"));
        set.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        n.methods.add(set);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        assertTrue(st.droppedClasses.isEmpty(), "the mixin stays");
        assertTrue(n.fields.stream().noneMatch(x -> x.name.equals("renderProperties")), "the shadow goes");
        List<String> calls = new ArrayList<>();
        for (var in : set.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/ApiCompatClient.itemRenderProperties(Lnet/minecraft/world/item/Item;)Ljava/lang/Object;",
                "org/kylebeep/legacyconnector/v1_20_1/migrate/ApiCompatClient.setItemRenderProperties(Lnet/minecraft/world/item/Item;Ljava/lang/Object;)V"), calls);
    }

    /**
     * A static {@code @Accessor} without a value names its field by the getter ({@code getRecipes} reads Forge's static brewing recipe list, which NeoForge keeps
     * per server): the name is inferred as Mixin does and the field table's helper answers.
     */
    @Test
    void staticAccessorWithoutAValueNamesItsFieldByTheGetter() {
        ClassNode n = mixin("m/mixin/BrewingRecipeRegistryAccessor", "net/neoforged/neoforge/common/brewing/BrewingRecipeRegistry");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_STATIC, "getRecipes", "()Ljava/util/List;", null, null);
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        get.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(get);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        assertEquals(Set.of("m/mixin/BrewingRecipeRegistryAccessor"), st.droppedClasses);
        List<String> body = new ArrayList<>();
        for (var in : get.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) body.add(mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyBrewing.recipes()Ljava/util/List;"), body);
    }

    /**
     * A static {@code @Accessor} getter and {@code @Mutable} setter of a field 1.21.1 removed ({@code TabButton.TEXTURE_LOCATION}, Cumulus Menus): both bodies call
     * the helper pair with their own descriptors, the interface leaves the config, and call sites go to the helpers.
     */
    @Test
    void staticAccessorPairOfARemovedFieldCallsTheHelperPair() {
        ClassNode n = mixin("m/mixin/TabButtonAccessor", "net/minecraft/client/gui/components/TabButton");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        String rl = "Lnet/minecraft/resources/ResourceLocation;";
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$getTextureLocation", "()" + rl, null, null);
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        get.visibleAnnotations = new ArrayList<>(List.of(accessor("TEXTURE_LOCATION")));
        MethodNode set = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m$setTextureLocation", "(" + rl + ")V", null, null);
        set.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        set.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Mutable;"), accessor("TEXTURE_LOCATION")));
        n.methods.addAll(List.of(get, set));

        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/client/Menus";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "swap", "()V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/TabButtonAccessor", "m$getTextureLocation", "()" + rl, true));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/TabButtonAccessor", "m$setTextureLocation", "(" + rl + ")V", true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertEquals(Set.of("m/mixin/TabButtonAccessor"), st.droppedClasses);
        String helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/TabButtonCompat.textureLocation";
        for (MethodNode m : List.of(get, set)) {
            assertTrue(m.visibleAnnotations.isEmpty(), "no accessor or @Mutable is left on " + m.name);
            List<String> body = new ArrayList<>();
            for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) body.add(mi.owner + "." + mi.name + mi.desc);
            assertEquals(List.of(helper + m.desc), body);
        }
        List<String> calls = new ArrayList<>();
        for (var in : use.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of(helper + "()" + rl, helper + "(" + rl + ")V"), calls);
    }

    /**
     * BYG's {@code WoodTypeAccess} (1.19.2): a constructor invoker that 1.21.1 lacks (stood in) beside a {@code register} invoker of a public static method
     * 1.21.1 still has. Mixin rejects an accessor interface holding a plain static method ("is invalid"), so the register invoker calls the method
     * directly, the interface leaves the config and both call sites go to their targets.
     */
    /** ATM7 run 88: an instance @Accessor of a field 1.21.1 still has with the same descriptor but other elements (FallbackResourceManager.fallbacks) reads through its $get$ row. */
    @Test
    void instanceAccessorOfARetypedListFieldReadsThroughItsRow() {
        String target = "net/minecraft/server/packs/resources/FallbackResourceManager";
        ClassNode n = mixin("m/mixin/NamespaceAccess", target);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "m_getFallbacks", "()Ljava/util/List;", null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "fallbacks"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/Packs";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "packs", "(Ljava/lang/Object;)Ljava/util/List;", null, null);
        use.visitVarInsn(ALOAD, 0);
        use.visitTypeInsn(CHECKCAST, "m/mixin/NamespaceAccess");
        use.visitMethodInsn(INVOKEINTERFACE, "m/mixin/NamespaceAccess", "m_getFallbacks", "()Ljava/util/List;", true);
        use.visitInsn(ARETURN);
        use.visitMaxs(1, 1);
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(get.invisibleAnnotations.isEmpty(), "the accessor leaves Mixin");
        MethodNode bridge = user.methods.stream().filter(x -> x.name.startsWith("lc$invoker$")).findFirst().orElseThrow();
        boolean helper = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC
                    && mi.owner.equals("org/kylebeep/legacyconnector/v1_19_2/migrate/PackResources1192") && mi.name.equals("fallbacks")) helper = true;
        }
        assertTrue(helper, "the bridge calls the row's helper");
    }

    /** A mod that sorts the chunk sections' translucent quads for a view of its own: its accessors of the state, the free packs and the rain's tick. */
    @Test
    void accessorsOfTheSectionQuadsCallTheirHelpers() {
        String r = "net/minecraft/client/renderer/", state = "()Lorg/kylebeep/legacyconnector/v1_20_1/migrate/CompatBufferBuilder$SortState;";
        String[][] cases = {{r + "chunk/SectionRenderDispatcher$CompiledSection", "transparencyState", state}, {r + "chunk/SectionRenderDispatcher", "freeBuffers", "()Ljava/util/Queue;"},
                {r + "GameRenderer", "tick", "()I"}};
        for (String source : List.of("1.16.5", "1.18.2", "1.20.1")) for (String[] c : cases) {
            ClassNode n = mixin("m/mixin/QuadsAccess", c[0]);
            n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
            MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "m_get", c[2], null, null);
            AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            acc.values = new ArrayList<>(List.of("value", c[1]));
            get.invisibleAnnotations = new ArrayList<>(List.of(acc));
            n.methods.add(get);
            ClassNode user = new ClassNode();
            user.version = V17;
            user.name = "m/Quads";
            user.superName = "java/lang/Object";
            MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "(Ljava/lang/Object;)V", null, null);
            use.visitVarInsn(ALOAD, 0);
            use.visitTypeInsn(CHECKCAST, "m/mixin/QuadsAccess");
            use.visitMethodInsn(INVOKEINTERFACE, "m/mixin/QuadsAccess", "m_get", c[2], true);
            use.visitInsn(POP);
            use.visitInsn(RETURN);
            use.visitMaxs(1, 1);
            user.methods.add(use);
            Mixin1201.Stats st = new Mixin1201.Stats();
            Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource(source), st);
            Mixin1201.redirectStandIns(List.of(n, user), st);
            Mixin1201.redirectRetypedAccessors(List.of(user), st);
            boolean helper = false;
            for (MethodNode m : user.methods) for (var in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC && mi.owner.endsWith("/SectionQuads1201") && mi.name.equals(c[1])) helper = true;
            }
            assertTrue(helper, source + " " + c[1]);
        }
    }

    /** ATM7 run 82: an instance @Accessor of a trade field 1.20.5 folded into an ItemCost (EmeraldForItems.item) calls the $get$ row's helper. */
    @Test
    void instanceAccessorOfAFieldWithAGetRowCallsItsHelper() {
        String trade = "net/minecraft/world/entity/npc/VillagerTrades$EmeraldForItems";
        ClassNode n = mixin("m/mixin/EmeraldForItemsAccess", trade);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "m_getItem", "()Lnet/minecraft/world/item/Item;", null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "item"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/Trades";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "item", "(Ljava/lang/Object;)Lnet/minecraft/world/item/Item;", null, null);
        use.visitVarInsn(ALOAD, 0);
        use.visitTypeInsn(CHECKCAST, "m/mixin/EmeraldForItemsAccess");
        use.visitMethodInsn(INVOKEINTERFACE, "m/mixin/EmeraldForItemsAccess", "m_getItem", "()Lnet/minecraft/world/item/Item;", true);
        use.visitInsn(ARETURN);
        use.visitMaxs(1, 1);
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(get.invisibleAnnotations.isEmpty(), "the accessor leaves Mixin");
        for (var in : use.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals("m/mixin/EmeraldForItemsAccess")) fail("the dropped interface is still called");
        }
        // the call goes to a static bridge of the calling class (it takes the receiver as the code held it), which calls the row's helper
        MethodNode bridge = user.methods.stream().filter(x -> x.name.startsWith("lc$invoker$")).findFirst().orElseThrow();
        boolean helper = false;
        for (var in : bridge.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC
                    && mi.owner.equals("org/kylebeep/legacyconnector/v1_20_1/migrate/VillagerTradeFields1201") && mi.name.equals("emeraldForItemsItem")) helper = true;
        }
        assertTrue(helper, "the bridge calls the row's helper");
    }

    /** A static getter @Accessor of a field a stage's mc-fields row moved (1.18.2 PoiType.ARMORER, 1.19 PoiTypes.ARMORER key): it reads the row's form. */
    @Test
    void staticAccessorOfAMovedFieldReadsItThroughTheFieldRow() {
        String poi = "net/minecraft/world/entity/ai/village/poi/PoiType";
        ClassNode n = mixin("m/mixin/PoiTypeFields", poi);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_getArmorer", "()L" + poi + ";", null, null);
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        get.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "ARMORER"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/Jobs";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "armorer", "()L" + poi + ";", null, null);
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/PoiTypeFields", get.name, get.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(get.invisibleAnnotations.isEmpty(), "the accessor is plain code now");
        List<String> body = new ArrayList<>();
        for (var in : get.instructions) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode f) body.add(f.owner + "." + f.name + ":" + f.desc);
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) body.add(mi.owner + "." + mi.name);
        }
        assertEquals(List.of("net/minecraft/world/entity/ai/village/poi/PoiTypes.ARMORER:Lnet/minecraft/resources/ResourceKey;",
                "org/kylebeep/legacyconnector/v1_18_2/migrate/Villagers1182.poiType"), body);
        for (var in : use.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) assertEquals("m/Jobs", mi.owner, "the caller goes to its own copy, not the dropped interface");
        }
    }

    /** ATM7 run 81: a 1.18.2 static @Invoker of PoiType.getBlockStates (moved to PoiTypes in 1.19) calls the stage B row's helper. */
    @Test
    void staticInvokerOfAMethodMovedIn119CallsTheStageBHelper() {
        String poi = "net/minecraft/world/entity/ai/village/poi/PoiType";
        ClassNode n = mixin("m/mixin/PoiTypeAccess", poi);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode states = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_invokeGetBlockStates", "(Lnet/minecraft/world/level/block/Block;)Ljava/util/Set;", null, null);
        states.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        states.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        states.invisibleAnnotations = new ArrayList<>(List.of(invoker("getBlockStates")));
        n.methods.add(states);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);

        assertTrue(states.invisibleAnnotations.isEmpty(), "the invoker is plain code now");
        List<String> calls = new ArrayList<>();
        for (var in : states.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_18_2/migrate/Villagers1182.blockStates(Lnet/minecraft/world/level/block/Block;)Ljava/util/Set;"), calls);
    }

    /** {@code new WoodType(name)} of 1.19.2 as its row rewrites it: 1.21.1's constructor with the block set as its second argument. */
    private static final List<String> NEW_WOOD_TYPE = List.of("org/kylebeep/legacyconnector/v1_19_2/migrate/Blocks1192.woodSet"
            + "(Ljava/lang/String;)Lnet/minecraft/world/level/block/state/properties/BlockSetType;", "net/minecraft/world/level/block/state/properties/WoodType.<init>"
            + "(Ljava/lang/String;Lnet/minecraft/world/level/block/state/properties/BlockSetType;)V");

    private static List<String> callsOf(MethodNode m) {
        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        return calls;
    }

    @Test
    void remainingStaticInvokerOfAPublicMethodCallsItDirectly() {
        String wood = "net/minecraft/world/level/block/state/properties/WoodType";
        ClassNode n = mixin("m/mixin/WoodTypeAccess", wood);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_create", "(Ljava/lang/String;)L" + wood + ";", null, null);
        create.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        create.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        MethodNode register = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_invokeRegister", "(L" + wood + ";)L" + wood + ";", null, null);
        register.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        register.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        register.invisibleAnnotations = new ArrayList<>(List.of(invoker("register")));
        n.methods.addAll(List.of(create, register));

        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "m/Woods";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "()V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("m:fir"));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/WoodTypeAccess", create.name, create.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/WoodTypeAccess", register.name, register.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertEquals(Set.of("m/mixin/WoodTypeAccess"), st.droppedClasses);
        assertTrue(register.invisibleAnnotations.isEmpty());
        List<String> calls = new ArrayList<>();
        for (var in : use.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.owner + "." + mi.name);
        assertEquals(List.of("m/Woods.lc$ctorInvoker$m_create", wood + ".register"), calls);
        MethodNode made = user.methods.stream().filter(m -> m.name.equals("lc$ctorInvoker$m_create")).findFirst().orElseThrow();
        assertEquals(NEW_WOOD_TYPE, callsOf(made));
    }

    /**
     * 1.16.5's tag appender constructor, which a furniture mod reaches through an invoker: 1.21.1's takes another builder, so the callers go to the
     * layer's factory instead of a mixin class Mixin refuses to load.
     */
    @Test
    void tagAppenderConstructorInvokerOf1165GoesToTheLayersFactory() {
        String appender = "net/minecraft/data/tags/TagsProvider$TagAppender";
        ClassNode n = mixin("m/mixin/AppenderAccess", appender);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "newTagProvider", "(Lorg/kylebeep/legacyconnector/v1_18_2/migrate/TagBuilder1182;"
                + "Lnet/minecraft/core/Registry;Ljava/lang/String;)L" + appender + ";", null, null);
        create.visitInsn(ACONST_NULL);
        create.visitInsn(ARETURN);
        create.visitMaxs(1, 3);
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        n.methods.add(create);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.16.5"), st);
        assertEquals(Set.of("m/mixin/AppenderAccess"), st.droppedClasses);
        assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/TagEntries1182#appender", st.standIns.get("m/mixin/AppenderAccess.newTagProvider" + create.desc));
    }

    /**
     * A 1.19.2 static constructor invoker {@code @Invoker("<init>") static DoorBlock create(Properties)}: 1.21.1 has only {@code DoorBlock(BlockSetType,
     * Properties)} and the stage C row rewrites the call in place ({@code =args}). The invoker builds the door itself with the 1.21.1 constructor, the
     * interface leaves its config, and a caller gets a private static bridge with the same body (the interface cannot be loaded).
     */
    @Test
    void staticConstructorInvokerOfAnInPlaceRowBuildsTheObjectWithThe121Constructor() throws Exception {
        String door = "net/minecraft/world/level/block/DoorBlock";
        String props = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        String newCtor = "(Lnet/minecraft/world/level/block/state/properties/BlockSetType;" + props + ")V";
        String oakSet = "org/kylebeep/legacyconnector/v1_19_2/migrate/Blocks1192.oakSet(" + props + ")Lnet/minecraft/world/level/block/state/properties/BlockSetType;";
        ClassNode n = mixin("m/mixin/DoorAccess", door);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_create", "(" + props + ")L" + door + ";", null, null);
        create.visitTypeInsn(NEW, "java/lang/Error");
        create.visitInsn(DUP);
        create.visitMethodInsn(INVOKESPECIAL, "java/lang/Error", "<init>", "()V", false);
        create.visitInsn(ATHROW);
        create.visitMaxs(2, 1);
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        n.methods.add(create);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.access = ACC_PUBLIC;
        user.name = "m/Doors";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "(" + props + ")L" + door + ";", null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/DoorAccess", create.name, create.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        use.maxStack = 1;
        use.maxLocals = 1;
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(create.invisibleAnnotations.isEmpty(), "the invoker annotation goes");
        assertEquals(Set.of("m/mixin/DoorAccess"), st.droppedClasses, "nothing is left for Mixin: the interface leaves its config");
        assertEquals(List.of(oakSet, door + ".<init>" + newCtor), calls(create), "the invoker builds the door with the 1.21.1 constructor");
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, create);

        List<String> userCalls = calls(use);
        assertEquals(1, userCalls.size());
        assertTrue(userCalls.get(0).startsWith("m/Doors.lc$ctorInvoker$m_create("), "the caller goes to a bridge of its own class: " + userCalls);
        MethodNode bridge = user.methods.stream().filter(m -> m.name.startsWith("lc$ctorInvoker$")).findFirst().orElseThrow();
        assertEquals(create.desc, bridge.desc);
        assertTrue((bridge.access & ACC_STATIC) != 0 && (bridge.access & ACC_PRIVATE) != 0);
        assertEquals(List.of(oakSet, door + ".<init>" + newCtor), calls(bridge));
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(user.name, bridge);
        // the bridge class writes without recomputing anything
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        user.accept(w);
        assertTrue(w.toByteArray().length > 0);
    }

    /**
     * A 1.18.2 constructor invoker of a class the layer hosts with its own stand-in that takes no mixins: no call row, since a plain {@code new} of it names the
     * stand-in's constructor. The interface used to leave its config with its callers still naming it, which Mixin refuses to load.
     */
    @Test
    void constructorInvokerOfAStandInBuildsTheStandInAtItsCallers() throws Exception {
        String disc = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDyeableArmorItem";
        String args = "(ILnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/item/Item$Properties;)";
        ClassNode n = mixin("m/mixin/DiscAccess", disc);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "create", args + "L" + disc + ";", null, null);
        create.visitInsn(ACONST_NULL);
        create.visitInsn(ARETURN);
        create.visitMaxs(1, 3);
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        n.methods.add(create);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.access = ACC_PUBLIC;
        user.name = "m/Discs";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", create.desc, null, null);
        use.visitVarInsn(ILOAD, 0);
        use.visitVarInsn(ALOAD, 1);
        use.visitVarInsn(ALOAD, 2);
        use.visitMethodInsn(INVOKESTATIC, n.name, create.name, create.desc, true);
        use.visitInsn(ARETURN);
        use.visitMaxs(3, 3);
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.18.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertEquals(Set.of(n.name), st.droppedClasses);
        assertEquals(List.of(), List.copyOf(st.dropped), "nothing is lost");
        assertEquals(1, calls(use).size());
        assertTrue(calls(use).get(0).startsWith("m/Discs.lc$ctorInvoker$create("), String.valueOf(calls(use)));
        MethodNode bridge = user.methods.stream().filter(m -> m.name.startsWith("lc$ctorInvoker$")).findFirst().orElseThrow();
        assertEquals(List.of(disc + ".<init>" + args + "V"), calls(bridge));
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(user.name, bridge);
    }

    /** 1.18.2's {@code LightTexture.getBrightness(Level, int)} is a private instance method: its helper takes the texture too, or the call leaves it on the stack. */
    @Test
    void theBrightnessHelperTakesTheTextureItWasCalledOn() {
        Mc1201Tables.Call row = Mc1201Tables.forSource("1.18.2").calls.get("net/minecraft/client/renderer/LightTexture.getBrightness(Lnet/minecraft/world/level/Level;I)F");
        assertEquals("(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/world/level/Level;I)F", row.helperDesc());
    }

    /**
     * The same constructor invoker in an interface that also holds an accessor Mixin still applies (BYG's HoeItemAccess: its TILLABLES accessor): the
     * interface stays in its config, so the stood-in static method leaves it (a plain static method there made Mixin reject the whole class, "is
     * invalid"), and its callers go to a bridge of their own class.
     */
    @Test
    void stoodInConstructorInvokerLeavesAnInterfaceThatKeepsAnAccessor() throws Exception {
        String door = "net/minecraft/world/level/block/DoorBlock";
        String props = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        ClassNode n = mixin("m/mixin/DoorAccess", door);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m_create", "(" + props + ")L" + door + ";", null, null);
        create.visitTypeInsn(NEW, "java/lang/Error");
        create.visitInsn(DUP);
        create.visitMethodInsn(INVOKESPECIAL, "java/lang/Error", "<init>", "()V", false);
        create.visitInsn(ATHROW);
        create.visitMaxs(2, 1);
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        n.methods.add(create);
        MethodNode kept = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getType", "()Lnet/minecraft/world/level/block/state/properties/BlockSetType;", null, null);
        kept.invisibleAnnotations = new ArrayList<>(List.of(accessor("type")));
        n.methods.add(kept);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.access = ACC_PUBLIC;
        user.name = "m/Doors";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "(" + props + ")L" + door + ";", null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/DoorAccess", create.name, create.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        use.maxStack = 1;
        use.maxLocals = 1;
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(st.droppedClasses.isEmpty(), "the accessor keeps the interface in its config");
        assertEquals(List.of(kept), n.methods, "the stood-in static method leaves the interface; the accessor stays");
        List<String> userCalls = calls(use);
        assertEquals(1, userCalls.size());
        assertTrue(userCalls.get(0).startsWith("m/Doors.lc$ctorInvoker$m_create("), "the caller goes to a bridge of its own class: " + userCalls);
    }

    /**
     * A 1.19.2 constructor invoker of a PROTECTED constructor ({@code @Invoker("<init>") static LegacySinglePoolElement construct(Either, Holder,
     * Projection)}): the stage D row adds the liquid settings, and 1.21.1's four-argument constructor is protected too, so the stand-in (and the caller's
     * bridge) cannot NEW it: it is built through {@code ProtectedAccess1201.construct}, the same vanilla class.
     */
    @Test
    void constructorInvokerOfAProtectedConstructorBuildsTheObjectThroughTheHelper() throws Exception {
        String element = "net/minecraft/world/level/levelgen/structure/pools/LegacySinglePoolElement";
        String projection = "Lnet/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool$Projection;";
        String oldArgs = "(Lcom/mojang/datafixers/util/Either;Lnet/minecraft/core/Holder;" + projection + ")";
        ClassNode n = mixin("m/mixin/ElementAccess", element);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_STATIC, "construct", oldArgs + "L" + element + ";", null, null);
        create.visitTypeInsn(NEW, "java/lang/Error");
        create.visitInsn(DUP);
        create.visitMethodInsn(INVOKESPECIAL, "java/lang/Error", "<init>", "()V", false);
        create.visitInsn(ATHROW);
        create.visitMaxs(2, 3);
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker("<init>")));
        n.methods.add(create);

        ClassNode user = new ClassNode();
        user.version = V17;
        user.access = ACC_PUBLIC;
        user.name = "m/Pools";
        user.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", create.desc, null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 2));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "m/mixin/ElementAccess", create.name, create.desc, true));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        use.maxStack = 3;
        use.maxLocals = 3;
        user.methods.add(use);

        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        Mixin1201.redirectStandIns(List.of(n, user), st);

        assertTrue(create.invisibleAnnotations.isEmpty(), "the invoker annotation goes");
        String construct = "org/kylebeep/legacyconnector/v1_20_1/migrate/ProtectedAccess1201.construct(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;";
        List<String> made = calls(create);
        assertEquals(construct, made.get(made.size() - 1), "the element is built through the helper: " + made);
        assertTrue(made.stream().noneMatch(c -> c.startsWith(element + ".<init>")), "no direct call of the protected constructor: " + made);
        for (var in : create.instructions) assertTrue(in.getOpcode() != NEW, "no NEW is left");
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, create);

        MethodNode bridge = user.methods.stream().filter(m -> m.name.startsWith("lc$ctorInvoker$")).findFirst().orElseThrow();
        assertEquals(made, calls(bridge));
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(user.name, bridge);
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        user.accept(w);
        assertTrue(w.toByteArray().length > 0);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) out.add(mi.owner + "." + mi.name + mi.desc);
        return out;
    }

    private static AnnotationNode invoker(String name) {
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        a.values = new ArrayList<>(List.of("value", name));
        return a;
    }

    private static AnnotationNode accessor(String field) {
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", field));
        return a;
    }

    /** ATM9: an accessor of FoodProperties.effects (a mutable list of Forge's Pair form in 1.20.1, same descriptor in 1.21.1) goes to the list view. */
    @Test
    void anAccessorOfTheFoodEffectsListGoesToTheView() {
        ClassNode n = mixin("m/FoodAccessor", "net/minecraft/world/food/FoodProperties");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getEffectSupplierList", "()Ljava/util/List;", null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "effects"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        String helper = st.instanceStandIns.get("m/FoodAccessor.getEffectSupplierList()Ljava/util/List;");
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyFoodFields|effects|(Lnet/minecraft/world/food/FoodProperties;)Ljava/util/List;", helper);
    }

    @Test
    void anAccessorOfTheConfigSpecChildConfigGoesToTheLoadedFile() {
        ClassNode n = mixin("m/SpecAccessor", "net/neoforged/neoforge/common/ModConfigSpec");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getChildConfig", "()Lcom/electronwill/nightconfig/core/Config;", null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "childConfig"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/ForgeConfigInternals1201|childConfig|"
                + "(Lnet/neoforged/neoforge/common/ModConfigSpec;)Lcom/electronwill/nightconfig/core/Config;",
                st.instanceStandIns.get("m/SpecAccessor.getChildConfig()Lcom/electronwill/nightconfig/core/Config;"));
    }

    /** A mod's own title screen reads 1.20.1's TitleScreen.warningLabel (field and class gone in 1.21.1): the accessor answers through the helper (null). */
    @Test
    void anAccessorOfTheGoneTitleWarningLabelGoesToTheHelper() {
        String label = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyWarningLabel1201;";
        ClassNode n = mixin("m/TitleScreenAccessor", "net/minecraft/client/gui/screens/TitleScreen");
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getWarningLabel", "()" + label, null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "warningLabel"));
        get.invisibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();

        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);

        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat|titleWarningLabel|(Lnet/minecraft/client/gui/screens/TitleScreen;)" + label,
                st.instanceStandIns.get("m/TitleScreenAccessor.getWarningLabel()" + label));
    }

    @Test
    void aMixinOfALayerStandInThatKeepsTheOldMembersIsKept() {
        // the loot data manager stand-in keeps elements/typeKeys/apply, so a library's mixin adding loot tables in code still applies
        assertFalse(Mixin1201.isMissing("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData", null));
        // any other stand-in has nothing to mix into
        assertTrue(Mixin1201.isMissing("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPotionUtils", null));
        // the frost walker stand-in is the class of the entry's enchantment view, so its mixins apply
        assertFalse(Mixin1201.isMissing("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyFrostWalkerEnchantment", null));
    }

    /**
     * A peer's accessor interface with a static member stood in and another static invoker its own translation turns into a direct call: nothing is left for
     * Mixin, so the interface leaves its config, and the add-on's call of the second invoker has to go to the method too.
     */
    @Test
    void aPeersOtherStaticInvokerIsADirectCallToo() {
        String item = "net/minecraft/world/item/MapItem", data = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;";
        ClassNode n = mixin("base/MapItemAccessor", item);
        n.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        for (String[] c : new String[][] {{"callCreateAndStoreSavedData", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;IIIZZLnet/minecraft/resources/ResourceKey;)V", "createAndStoreSavedData"}, {"callGetSavedData", data, "getSavedData"}}) {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, c[0], c[1], null, null);
            m.visitInsn(ACONST_NULL);
            m.visitInsn(ATHROW);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
            a.values = new ArrayList<>(List.of("value", c[2]));
            m.visibleAnnotations = new ArrayList<>(List.of(a));
            n.methods.add(m);
        }
        var info = org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(n);
        Forge1201Transformer.peerMixinStandIns(n, info, Mc1201Tables.get(), new Mc1201Hierarchy());
        assertTrue(info.accessorsGone, "nothing is left on the interface");
        assertEquals(1, n.methods.get(1).visibleAnnotations.size(), "the peer's class is only read");
    }
}
