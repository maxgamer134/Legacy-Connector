package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The 1.16.5 block and item members of gap round 10 (stage A1 rows of BlockItem1165): what a 1.16 call, field use or override becomes. */
class BlockItem1165RowsTest {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/BlockItem1165";

    private static ClassNode modClass(String name, String superName) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = superName;
        return node;
    }

    private static List<MethodInsnNode> calls(MethodNode m) {
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
    }

    private static void migrate(ClassNode node) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        // the chain, as a 1.16.5 jar gets it: a row stands in the newest stage whose source still has the member
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));
    }

    @Test
    void staticBlockHelpersReachBlockItem1165() {
        ClassNode node = modClass("mod/Lighter", "java/lang/Object");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "fire", "(Lnet/minecraft/world/level/block/Block;)Z", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/world/level/block/SoulFireBlock", "canSurviveOnBlock",
                "(Lnet/minecraft/world/level/block/Block;)Z", false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        migrate(node);
        MethodInsnNode c = calls(m).get(0);
        assertEquals(HELPER + ".soulFireBase(Lnet/minecraft/world/level/block/Block;)Z", c.owner + "." + c.name + c.desc);
    }

    @Test
    void aStackAwareHarvestOverrideAnswersTheCorrectToolCheck() {
        String state = "Lnet/minecraft/world/level/block/state/BlockState;", aware = "(Lnet/minecraft/world/item/ItemStack;" + state + ")Z";
        ClassNode node = modClass("mod/HeadedTool", "net/minecraft/world/item/Item");
        for (String desc : List.of("(" + state + ")Z", aware)) {   // the stackless override is declared first
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, desc.equals(aware) ? "canHarvestBlock" : "isCorrectToolForDrops", desc, null, null);
            m.instructions.add(new InsnNode(Opcodes.ICONST_1));
            m.instructions.add(new InsnNode(Opcodes.IRETURN));
            m.maxStack = 1;
            m.maxLocals = 3;
            node.methods.add(m);
        }
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.loadChain(ForwardStage.chainFrom("1.16.5")));
        List<MethodNode> bridges = node.methods.stream().filter(m -> m.name.equals("isCorrectToolForDrops") && m.desc.equals(aware)).toList();
        assertEquals(1, bridges.size(), "one method answers 1.21.1's check");
        assertEquals("mod/HeadedTool.canHarvestBlock" + aware, calls(bridges.get(0)).stream().map(c -> c.owner + "." + c.name + c.desc).reduce("", String::concat));
    }

    @Test
    void craftingGridMenuFieldIsReadThroughTheHelper() {
        ClassNode node = modClass("mod/GridReader", "java/lang/Object");
        String grid = "net/minecraft/world/inventory/CraftingContainer";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "menu", "(L" + grid + ";)Lnet/minecraft/world/inventory/AbstractContainerMenu;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, grid, "menu", "Lnet/minecraft/world/inventory/AbstractContainerMenu;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        migrate(node);
        assertTrue(Arrays.stream(m.instructions.toArray()).noneMatch(i -> i instanceof FieldInsnNode), "no field read is left");
        MethodInsnNode c = calls(m).get(0);
        assertEquals(HELPER + ".craftingMenu", c.owner + "." + c.name);
    }

    @Test
    void stemSuperCallGetsTheKeysAndTheSeedAfterwards() {
        String stem = "net/minecraft/world/level/block/StemBlock";
        String props = "net/minecraft/world/level/block/state/BlockBehaviour$Properties";
        ClassNode node = modClass("mod/ModStem", stem);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(L" + props + ";)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/world/level/block/Blocks", "MELON", "Lnet/minecraft/world/level/block/Block;"));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, stem, "<init>", "(Lnet/minecraft/world/level/block/Block;L" + props + ";)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 2;
        node.methods.add(m);
        migrate(node);
        List<String> c = calls(m).stream().map(x -> x.owner + "." + x.name).toList();
        int init = c.indexOf(stem + ".<init>");
        assertTrue(init >= 0, c.toString());
        MethodInsnNode sup = calls(m).get(init);
        assertEquals("(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;L" + props + ";)V", sup.desc);
        assertTrue(c.subList(0, init).contains(HELPER + ".stemSeedOf"), c.toString());
        assertTrue(c.subList(init, c.size()).contains(HELPER + ".stemSeedLater"), c.toString());
    }

    @Test
    void merchantOfferTagSuperCallBuildsTheFullConstructor() {
        String offer = "net/minecraft/world/item/trading/MerchantOffer";
        ClassNode node = modClass("mod/TraderRecipe", offer);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/nbt/CompoundTag;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, offer, "<init>", "(Lnet/minecraft/nbt/CompoundTag;)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        node.methods.add(m);
        migrate(node);
        MethodInsnNode sup = calls(m).stream().filter(x -> x.name.equals("<init>")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/world/item/trading/ItemCost;Ljava/util/Optional;Lnet/minecraft/world/item/ItemStack;IIZIIFI)V", sup.desc);
        long tagReads = calls(m).stream().filter(x -> x.owner.equals(HELPER) && x.name.startsWith("offerTag")).count();
        assertEquals(10, tagReads);
    }

    @Test
    void furnaceSubclassOverridingTickIsALegacyTicker() {
        String furnace = "net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity";
        ClassNode node = modClass("mod/FastFurnace", furnace);
        node.access |= Opcodes.ACC_ABSTRACT;
        MethodNode tick = new MethodNode(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        tick.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        tick.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, furnace, "tick", "()V", false));
        tick.instructions.add(new InsnNode(Opcodes.RETURN));
        tick.maxStack = 1;
        tick.maxLocals = 1;
        node.methods.add(tick);
        MethodNode cook = new MethodNode(Opcodes.ACC_PROTECTED, "getTotalCookTime", "()I", null, null);
        cook.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        cook.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, furnace, "getTotalCookTime", "()I", false));
        cook.instructions.add(new InsnNode(Opcodes.IRETURN));
        cook.maxStack = 1;
        cook.maxLocals = 1;
        node.methods.add(cook);
        migrate(node);
        assertTrue(node.interfaces.contains("org/kylebeep/legacyconnector/v1_16_5/migrate/TickableBlockEntity1165"), node.interfaces.toString());
        assertTrue(node.interfaces.contains(HELPER + "$OwnCookTime"), node.interfaces.toString());
        List<String> tickCalls = calls(tick).stream().map(x -> x.owner + "." + x.name).toList();
        assertTrue(tickCalls.contains(HELPER + ".tickFurnaceDefault"), tickCalls.toString());
        assertTrue(tickCalls.stream().noneMatch(x -> x.startsWith("net/minecraft/")), "no call of the removed method is left: " + tickCalls);
        List<String> cookCalls = calls(cook).stream().map(x -> x.owner + "." + x.name).toList();
        assertTrue(cookCalls.contains(HELPER + ".furnaceCookTimeDefault"), cookCalls.toString());
        assertTrue((cook.access & Opcodes.ACC_PUBLIC) != 0, "the interface method is public");
    }

    /** The other block entities that ticked themselves up to 1.16: an override is asked, its super call and a call from outside reach the helper. */
    @Test
    void ownTicksOfTheOtherTickingBlockEntities() {
        for (String n : List.of("Beacon", "Bell", "BrewingStand", "Campfire", "Conduit", "EnchantingTable", "EnderChest", "Hopper", "ShulkerBox", "Spawner", "TheEndGateway")) {
            String owner = "net/minecraft/world/level/block/entity/" + n + "BlockEntity";
            ClassNode node = modClass("mod/My" + n, owner);
            node.access |= Opcodes.ACC_ABSTRACT;
            MethodNode tick = new MethodNode(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
            tick.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            tick.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, "tick", "()V", false));
            tick.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            tick.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "tick", "()V", false));
            tick.instructions.add(new InsnNode(Opcodes.RETURN));
            tick.maxStack = 1;
            tick.maxLocals = 1;
            node.methods.add(tick);
            migrate(node);
            assertTrue(node.interfaces.contains("org/kylebeep/legacyconnector/v1_16_5/migrate/TickableBlockEntity1165"), n + node.interfaces);
            assertEquals(List.of("org/kylebeep/legacyconnector/v1_16_5/migrate/GameTicks1165.tickDefault", "org/kylebeep/legacyconnector/v1_16_5/migrate/GameTicks1165.tick"),
                    calls(tick).stream().map(x -> x.owner + "." + x.name).filter(x -> !x.contains("SuperCalls.")).toList(), n);
        }
    }

    @Test
    void growersAndStaticFieldsCompose() {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        for (String n : List.of("Oak", "Birch", "Spruce", "Jungle", "Acacia", "DarkOak")) {
            assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/" + n + "TreeGrower1165", t.classes.get("net/minecraft/world/level/block/grower/" + n + "TreeGrower"));
        }
        assertEquals(HELPER + ".axeMaterials", t.fields.get("net/minecraft/world/item/AxeItem.DIGGABLE_MATERIALS:Ljava/util/Set;").post());
        assertEquals("Lnet/minecraft/world/item/crafting/RecipeSerializer;", t.fields.get("net/minecraft/world/item/crafting/RecipeSerializer.BANNER_DUPLICATE:"
                + "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacySimpleRecipeSerializer1192;").newDesc());
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("net/minecraft/world/level/block/entity/ChestBlockEntity") && b.oldName().equals("signalOpenCount")
                && b.newDesc().startsWith("(Lnet/minecraft/world/level/Level;")));
    }

    private static final String STACK = "(Lnet/minecraft/world/item/ItemStack;)";

    private static MethodNode constant(String name, String ret, int constant, int returns) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, STACK + ret, null, null);
        m.instructions.add(new InsnNode(constant));
        m.instructions.add(new InsnNode(returns));
        m.maxStack = 2;
        m.maxLocals = 2;
        return m;
    }

    private static List<MethodInsnNode> barColor(ClassNode node) {
        MethodNode found = null;
        for (MethodNode m : node.methods) if (m.name.equals("getBarColor")) found = m;
        return found == null ? null : calls(found);
    }

    /** #708: Forge 36's default bar colour followed getDurabilityForDisplay, also for a subclass of the item; an item's own colour stays. */
    @Test
    void theBarColourFollowsTheItemsOwnDurability() {
        ClassNode charged = modClass("mod/Charged", "net/minecraft/world/item/Item");
        charged.methods.add(constant("getDurabilityForDisplay", "D", Opcodes.DCONST_0, Opcodes.DRETURN));
        ClassNode coloured = modClass("mod/Coloured", "mod/Charged");
        coloured.methods.add(constant("getRGBDurabilityForDisplay", "I", Opcodes.ICONST_1, Opcodes.IRETURN));
        ClassNode child = modClass("mod/ColouredChild", "mod/Coloured");
        ClassNode plain = modClass("mod/Plain", "net/minecraft/world/item/Item");
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        List<ClassNode> all = List.of(child, coloured, charged, plain);
        for (ClassNode n : all) h.add(n);
        // the child first: its parent has no bridge yet
        for (ClassNode n : all) Mc1201Migration.apply(n, h, Mc1201Tables.load(ForwardStage.A2_1171));
        assertEquals("barColor", barColor(charged).get(0).name);
        assertTrue(barColor(coloured).stream().anyMatch(i -> i.name.equals("getRGBDurabilityForDisplay")));
        assertEquals(null, barColor(child));
        assertEquals(null, barColor(plain));
    }

    /** 1.16.5 had no category MOUNTAIN: its mods' three ways to ask reach their own answer, a 1.18.2 mod's stay. */
    @Test
    void theBiomesCategoryIsAskedForTheModsVersion() {
        String biome = "net/minecraft/world/level/biome/Biome", world = "org/kylebeep/legacyconnector/v1_18_2/world/", desc = "()L" + world + "BiomeCategory1182;";
        String own = "org/kylebeep/legacyconnector/v1_16_5/world/BiomeMembers1165.";
        for (String source : List.of("1.16.5", "1.15.2", "1.18.2")) {
            ClassNode node = modClass("mod/Asks", "java/lang/Object");
            MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "ask", "(L" + biome + ";L" + world + "BiomeLoading1182;)V", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, biome, "getBiomeCategory", desc, false));
            m.instructions.add(new InsnNode(Opcodes.POP));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, biome, "biomeCategory", desc.substring(2)));
            m.instructions.add(new InsnNode(Opcodes.POP));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, world + "BiomeLoading1182", "getCategory", desc, false));
            m.instructions.add(new InsnNode(Opcodes.POP));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 1;
            m.maxLocals = 2;
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            assertEquals(source.equals("1.18.2") ? List.of(world + "BiomeCategory1182.of", world + "BiomeCategory1182.of", world + "BiomeLoading1182.getCategory")
                    : List.of(own + "categoryOf1165", own + "categoryOf1165", own + "loadingCategory1165"), calls(m).stream().map(c -> c.owner + "." + c.name).toList(), source);
        }
    }
}
