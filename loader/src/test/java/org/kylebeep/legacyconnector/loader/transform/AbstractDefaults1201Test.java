package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code mc-defaults.tsv} (methods 1.21.1 declares abstract that a 1.20.1 class never wrote) and the group A bridge rows of the 2026-12-15 linkage audit:
 * fake levels, animals, hanging entities, single-item containers, recipe holders.
 */
class AbstractDefaults1201Test implements Opcodes {
    private static final String GAPS = "org/kylebeep/legacyconnector/v1_20_1/migrate/AbstractGaps1201";
    private static final String LEVEL = "net/minecraft/world/level/Level";
    private static final String MAP_DATA = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;";
    private static final String MAP_ID = "Lnet/minecraft/world/level/saveddata/maps/MapId;";

    private static ClassNode cls(String name, String sup, int access, String... itfs) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | access;
        c.name = name;
        c.superName = sup;
        c.interfaces = new java.util.ArrayList<>(List.of(itfs));
        return c;
    }

    private static void method(ClassNode c, String name, String desc, int ret) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        if (ret == RETURN) {
            m.instructions.add(new InsnNode(RETURN));
        } else {
            m.instructions.add(new InsnNode(ret == IRETURN ? ICONST_0 : ACONST_NULL));
            m.instructions.add(new InsnNode(ret));
        }
        c.methods.add(m);
    }

    private static MethodNode find(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static MethodInsnNode onlyCall(MethodNode m) {
        MethodInsnNode found = null;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode call) {
                if (found != null) throw new AssertionError("more than one call in " + m.name);
                found = call;
            }
        }
        assertNotNull(found, m.name);
        return found;
    }

    private static void migrate(ClassNode... classes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode c : classes) h.add(c);
        for (ClassNode c : classes) Mc1201Migration.apply(c, h);
    }

    /**
     * Hex Casting 1.19.2's wall scroll: its own entity data calls super.defineSynchedData, which 1.20.1's HangingEntity had (empty) and 1.21.1's has not. A class
     * whose mod ancestor has the method keeps its super call.
     */
    @Test
    void aSuperCallOfAMethodTheGameNoLongerImplementsAsksTheDefault() {
        String hanging = "net/minecraft/world/entity/decoration/HangingEntity", name = "defineSynchedData";
        String desc = "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V";
        ClassNode scroll = cls("test/WallScroll", hanging, 0), child = cls("test/ChildScroll", scroll.name, 0);
        for (ClassNode c : List.of(scroll, child)) {
            MethodNode m = new MethodNode(ACC_PROTECTED, name, desc, null, null);
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitMethodInsn(INVOKESPECIAL, c.superName, name, desc, false);
            m.visitInsn(RETURN);
            c.methods.add(m);
        }
        migrate(scroll, child);
        MethodInsnNode call = onlyCall(find(scroll, name, desc));
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals(GAPS + ".defineSynchedData(Ljava/lang/Object;Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V", call.owner + "." + call.name + call.desc);
        call = onlyCall(find(child, name, desc));
        assertEquals(INVOKESPECIAL, call.getOpcode());
        assertEquals(scroll.name, call.owner);
    }

    /**
     * An item that is also a Container (its own inventory) inherits two defaults of getMaxStackSize(ItemStack) in 1.21.1 (Container's is new, the item
     * extension's was the only one in 1.20.1): the class gets the item's answer. A plain Container and an item whose ancestor answers it get nothing.
     */
    /** 1.14.4 to 1.20.1: {@code randomTick} was {@code tick} unless a class said otherwise. */
    @Test
    void aBlockThatWritesOnlyTickIsTickedByRandomTicks() {
        String desc = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/util/RandomSource;)V", block = "net/minecraft/world/level/block/Block";
        ClassNode foam = cls("test/Foam", block, 0), child = cls("test/HardFoam", "test/Foam", 0), quiet = cls("test/Quiet", block, 0), both = cls("test/Both", block, 0),
                crop = cls("test/Crop", "net/minecraft/world/level/block/CropBlock", 0);
        method(foam, "tick", desc, RETURN);
        method(both, "tick", desc, RETURN);
        method(both, "randomTick", desc, RETURN);
        method(crop, "tick", desc, RETURN);
        migrate(foam, child, quiet, both, crop);
        MethodInsnNode call = onlyCall(find(foam, "randomTick", desc));
        assertEquals("randomTick", call.name);
        assertTrue(call.owner.endsWith("/BlockTicks1201"));
        assertNull(find(child, "randomTick", desc), "its parent has it");
        assertNull(find(quiet, "randomTick", desc), "nothing to tick");
        assertEquals(1, find(both, "randomTick", desc).instructions.size(), "its own stays");
        assertNull(find(crop, "randomTick", desc), "the game's crops grow by themselves");
    }

    @Test
    void anItemThatIsAContainerGetsOneMaxStackSize() {
        String desc = "(Lnet/minecraft/world/item/ItemStack;)I";
        ClassNode flute = cls("test/FluteItem", "net/minecraft/world/item/Item", 0, "net/minecraft/world/Container");
        ClassNode plain = cls("test/Box", "java/lang/Object", 0, "net/minecraft/world/Container");
        ClassNode base = cls("test/BaseItem", "net/minecraft/world/item/Item", 0);
        method(base, "getMaxStackSize", desc, IRETURN);
        ClassNode sub = cls("test/SubItem", "test/BaseItem", 0, "net/minecraft/world/Container");
        migrate(flute, plain, base, sub);

        MethodInsnNode call = onlyCall(find(flute, "getMaxStackSize", desc));
        assertEquals(GAPS, call.owner);
        assertEquals("itemMaxStackSize", call.name);
        assertNull(find(plain, "getMaxStackSize", desc), "a plain container keeps Container's default");
        assertNull(find(sub, "getMaxStackSize", desc), "an ancestor item answers it");
    }

    /** A mod's fake level: the new abstract Level methods are answered by the helpers, its 1.20.1 map methods are bridged. */
    @Test
    void aFakeLevelGetsTheNewLevelMethodsAndItsMapMethodsBridged() {
        ClassNode level = cls("test/FakeLevel", LEVEL, 0);
        method(level, "getMapData", "(Ljava/lang/String;)" + MAP_DATA, ARETURN);
        method(level, "getFreeMapId", "()I", IRETURN);
        migrate(level);

        MethodInsnNode tick = onlyCall(find(level, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
        assertEquals(GAPS, tick.owner);
        assertEquals("(Ljava/lang/Object;)Lnet/minecraft/world/TickRateManager;", tick.desc);
        assertNotNull(find(level, "potionBrewing", "()Lnet/minecraft/world/item/alchemy/PotionBrewing;"));
        assertEquals("(Ljava/lang/Object;F)V", onlyCall(find(level, "setDayTimePerTick", "(F)V")).desc);

        MethodNode getMap = find(level, "getMapData", "(" + MAP_ID + ")" + MAP_DATA);
        assertNotNull(getMap, "getMapData(MapId) bridges the String form");
        List<String> calls = new java.util.ArrayList<>();
        for (AbstractInsnNode in : getMap.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        // (a marked-super prelude may come first: other rows send getMapData(String) calls to helpers)
        assertEquals(List.of(GAPS + ".mapKey(" + MAP_ID + ")Ljava/lang/String;", "test/FakeLevel.getMapData(Ljava/lang/String;)" + MAP_DATA),
                calls.subList(calls.size() - 2, calls.size()));
        assertNotNull(find(level, "getFreeMapId", "()" + MAP_ID));
        // no default for the bridged ones, and the 1.20.1 methods stay
        assertNotNull(find(level, "getMapData", "(Ljava/lang/String;)" + MAP_DATA));
    }

    /** A subclass of a concrete game level (ServerLevel implements the methods) and an abstract mod class get nothing. */
    @Test
    void noDefaultWhereTheGameOrTheClassItselfCannotNeedOne() {
        ClassNode server = cls("test/ModServerLevel", "net/minecraft/server/level/ServerLevel", 0);
        ClassNode abstractLevel = cls("test/AbstractLevel", LEVEL, ACC_ABSTRACT);
        migrate(server, abstractLevel);
        assertNull(find(server, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
        assertNull(find(abstractLevel, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
    }

    private static MethodInsnNode superCall(ClassNode c, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        if (!desc.startsWith("()")) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        MethodInsnNode call = new MethodInsnNode(INVOKESPECIAL, c.superName, name, desc, false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(desc.endsWith("V") ? RETURN : IRETURN));
        c.methods.add(m);
        return call;
    }

    /** An override that asks super: 1.20.1's Animal answered (wheat), 1.21.1's is abstract. A mod ancestor with its own answer is still asked. */
    @Test
    void aSuperCallOfAMethodThatLostItsBodyReachesTheOldBody() {
        String isFood = "(Lnet/minecraft/world/item/ItemStack;)Z";
        ClassNode goat = cls("test/Goat", "net/minecraft/world/entity/animal/Animal", 0);
        superCall(goat, "isFood", isFood);
        ClassNode base = cls("test/AbstractBase", "net/minecraft/world/entity/animal/Animal", ACC_ABSTRACT);
        ClassNode overBase = cls("test/OverBase", "test/AbstractBase", 0);
        superCall(overBase, "isFood", isFood);
        ClassNode fed = cls("test/Fed", "net/minecraft/world/entity/animal/Animal", 0);
        method(fed, "isFood", isFood, IRETURN);
        ClassNode child = cls("test/FedChild", "test/Fed", 0);
        superCall(child, "isFood", isFood);
        ClassNode cow = cls("test/BigCow", "net/minecraft/world/entity/animal/Cow", 0);
        superCall(cow, "isFood", isFood);
        migrate(goat, base, overBase, fed, child, cow);
        for (ClassNode c : List.of(goat, overBase)) {
            MethodInsnNode call = onlyCall(find(c, "isFood", isFood));
            assertEquals(INVOKESTATIC, call.getOpcode(), c.name);
            assertEquals(GAPS + ".isFood(Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;)Z", call.owner + "." + call.name + call.desc);
        }
        for (ClassNode c : List.of(child, cow)) assertEquals(INVOKESPECIAL, onlyCall(find(c, "isFood", isFood)).getOpcode(), c.name + ": its super class has the method");
    }

    /** A hanging entity of 1.14.4 to 1.20.1 calls super.defineSynchedData(), which was empty in HangingEntity. */
    @Test
    void aHangingEntityMayCallItsEmptySuperMethod() {
        for (String version : new String[] {"1.14.4", "1.16.5", "1.18.2", "1.20.1"}) {
            ClassNode wall = cls("test/WallItem", "net/minecraft/world/entity/decoration/HangingEntity", 0);
            superCall(wall, "defineSynchedData", "()V");
            ClassNode framed = cls("test/Framed", "test/WallItem", 0);
            superCall(framed, "defineSynchedData", "()V");
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(wall);
            h.add(framed);
            for (ClassNode c : List.of(wall, framed)) Mc1201Migration.apply(c, h, Mc1201Tables.forSource(version));
            List<String> calls = new java.util.ArrayList<>();
            for (AbstractInsnNode in : find(wall, "defineSynchedData", "()V").instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.getOpcode() + " " + mi.owner + "." + mi.name);
            assertEquals(INVOKESTATIC + " " + GAPS + ".defineSynchedData", calls.get(calls.size() - 1), version);
            calls.clear();
            for (AbstractInsnNode in : find(framed, "defineSynchedData", "()V").instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.getOpcode() + " " + mi.owner + "." + mi.name);
            assertEquals(INVOKESPECIAL + " test/WallItem.defineSynchedData", calls.get(calls.size() - 1), version + ": the mod's own parent is asked");
        }
    }

    /** An animal without isFood gets 1.20.1's wheat check; one that has it, and the subclass of a mod animal that has it, keep the mod's. */
    @Test
    void animalsGetIsFoodOnlyWhereNoAncestorHasIt() {
        String isFood = "(Lnet/minecraft/world/item/ItemStack;)Z";
        ClassNode bare = cls("test/Bare", "net/minecraft/world/entity/TamableAnimal", 0);
        ClassNode fed = cls("test/Fed", "net/minecraft/world/entity/animal/Animal", 0);
        method(fed, "isFood", isFood, IRETURN);
        ClassNode child = cls("test/FedChild", "test/Fed", 0);
        migrate(bare, fed, child);
        assertEquals(GAPS, onlyCall(find(bare, "isFood", isFood)).owner);
        assertEquals(1, fed.methods.stream().filter(m -> m.name.equals("isFood")).count());
        assertNull(find(child, "isFood", isFood));
    }

    /** A hanging entity gets the empty 1.20.1 entity data and the box from its size; a single-item container only when it has getItem(int). */
    @Test
    void hangingEntitiesAndSingleItemContainers() {
        ClassNode hanging = cls("test/Mount", "net/minecraft/world/entity/decoration/HangingEntity", 0);
        migrate(hanging);
        assertNotNull(find(hanging, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"));
        MethodInsnNode box = onlyCall(find(hanging, "calculateBoundingBox",
                "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/phys/AABB;"));
        assertEquals("(Ljava/lang/Object;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/phys/AABB;", box.desc);

        String single = "net/minecraft/world/ticks/ContainerSingleItem";
        ClassNode with = cls("test/WithItem", "net/minecraft/world/level/block/entity/BlockEntity", 0, single);
        method(with, "getItem", "(I)Lnet/minecraft/world/item/ItemStack;", ARETURN);
        ClassNode without = cls("test/WithoutItem", "net/minecraft/world/level/block/entity/BlockEntity", 0, single);
        migrate(with, without);
        assertNotNull(find(with, "getTheItem", "()Lnet/minecraft/world/item/ItemStack;"));
        assertNull(find(without, "getTheItem", "()Lnet/minecraft/world/item/ItemStack;"), "the helper would call getItem(0) back into getTheItem");
    }

    /** Create's BlueprintEntity: a hanging entity with Forge and API interfaces (known or not) still gets the method 1.21.1 made abstract. */
    @Test
    void aHangingEntityWithInterfacesStillGetsTheEntityData() {
        String[] itfs = {"legacyconnector/v1_20_1/net/minecraftforge/entity/IEntityAdditionalSpawnData", "test/missing/Itf"};
        for (String itf : itfs) {
            ClassNode c = cls("test/Blueprint" + itf.length(), "net/minecraft/world/entity/decoration/HangingEntity", 0, itf);
            migrate(c);
            assertNotNull(find(c, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"), itf);
        }
        ClassNode unknownParent = cls("test/UnknownParent", "test/missing/Base", 0);
        migrate(unknownParent);
        assertNull(find(unknownParent, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"),
                "a class whose superclass chain is not known gets nothing");
    }

    /** A furnace-like block entity's 1.20.1 recipe methods answer the holder forms. */
    @Test
    void recipeCraftingHolderMethodsAreBridged() {
        ClassNode be = cls("test/Furnace", "net/minecraft/world/level/block/entity/BlockEntity", 0, "net/minecraft/world/inventory/RecipeCraftingHolder");
        method(be, "setRecipeUsed", "(Lnet/minecraft/world/item/crafting/Recipe;)V", RETURN);
        method(be, "getRecipeUsed", "()Lnet/minecraft/world/item/crafting/Recipe;", ARETURN);
        migrate(be);
        MethodNode set = find(be, "setRecipeUsed", "(Lnet/minecraft/world/item/crafting/RecipeHolder;)V");
        assertNotNull(set);
        MethodNode get = find(be, "getRecipeUsed", "()Lnet/minecraft/world/item/crafting/RecipeHolder;");
        assertNotNull(get);
        boolean wraps = false;
        for (AbstractInsnNode in : get.instructions) wraps |= in instanceof MethodInsnNode mi && mi.owner.equals(GAPS) && mi.name.equals("recipeHolder");
        assertTrue(wraps, "the old result is wrapped in a holder");
    }

    /** A row whose super column says none: the helper is no old body, so the class's own super call stays. */
    @Test
    void aSuperCallOfARowThatSaysNoneStays() {
        Mc1201Tables t = Mc1201Tables.forSource("1.14.4");
        int seen = 0;
        for (Mc1201Tables.Default d : t.defaults) {
            if (!"none".equals(d.superHelper())) continue;
            seen++;
            ClassNode own = cls("test/None" + seen, d.owner(), 0);
            MethodNode m = new MethodNode(ACC_PUBLIC, d.name(), d.desc(), null, null);
            m.visitVarInsn(ALOAD, 0);
            int slot = 1;
            for (org.objectweb.asm.Type a : org.objectweb.asm.Type.getArgumentTypes(d.desc())) {
                m.visitVarInsn(a.getOpcode(ILOAD), slot);
                slot += a.getSize();
            }
            m.visitMethodInsn(INVOKESPECIAL, d.owner(), d.name(), d.desc(), false);
            m.visitInsn(org.objectweb.asm.Type.getReturnType(d.desc()).getOpcode(IRETURN));
            own.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(own);
            Mc1201Migration.defaultSuperCalls(own, h, t, new Mc1201Migration.Counts());
            MethodInsnNode call = onlyCall(m);
            assertEquals(INVOKESPECIAL, call.getOpcode(), d.owner() + "." + d.name());
            assertEquals(d.owner(), call.owner);
        }
        assertTrue(seen > 0, "no row says none");
    }

    /** The parent has no shift-click of its own and gets the default first; the child's super call reaches the old body all the same. */
    @Test
    void aDefaultTheParentGotIsNoBodyForASuperCall() {
        String desc = "(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;";
        for (String version : new String[] {"1.16.5", "1.18.2"}) {
            ClassNode parent = cls("test/ParentMenu", "net/minecraft/world/inventory/AbstractContainerMenu", 0);
            ClassNode child = cls("test/ChildMenu", parent.name, 0);
            MethodNode m = new MethodNode(ACC_PUBLIC, "quickMoveStack", desc, null, null);
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitVarInsn(ILOAD, 2);
            m.visitMethodInsn(INVOKESPECIAL, parent.name, "quickMoveStack", desc, false);
            m.visitInsn(ARETURN);
            child.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(parent);
            h.add(child);
            for (ClassNode c : List.of(parent, child)) Mc1201Migration.apply(c, h, Mc1201Tables.forSource(version));
            assertEquals("quickMoveStack", onlyCall(find(parent, "quickMoveStack", desc)).name, "a menu that never wrote it moves nothing");
            MethodInsnNode call = onlyCall(m);
            assertEquals(INVOKESTATIC, call.getOpcode(), version);
            assertEquals("superQuickMoveStack", call.name);
        }
    }

    /** A mod's tank with Forge's one-argument save methods: NeoForge's callers (and the layer's, through FluidTank) reach them. */
    @Test
    void aTanksOwnSaveMethodsAreReachedInNeoForgesShape() {
        String tank = "net/neoforged/neoforge/fluids/capability/templates/FluidTank", tag = "Lnet/minecraft/nbt/CompoundTag;";
        String provider = "Lnet/minecraft/core/HolderLookup$Provider;";
        ClassNode scaled = cls("test/ScaledTank", tank, 0), reader = cls("test/ReaderTank", tank, 0);
        method(scaled, "writeToNBT", "(" + tag + ")" + tag, ARETURN);
        method(scaled, "readFromNBT", "(" + tag + ")L" + tank + ";", ARETURN);
        method(reader, "readFromNBT", "(" + tag + ")L" + tank + ";", ARETURN);
        migrate(scaled, reader);
        for (ClassNode c : List.of(scaled, reader)) {
            MethodNode read = find(c, "readFromNBT", "(" + provider + tag + ")L" + tank + ";");
            assertNotNull(read, c.name);
            assertTrue(calls(read).contains(c.name + ".readFromNBT(" + tag + ")L" + tank + ";"), calls(read).toString());
        }
        MethodNode write = find(scaled, "writeToNBT", "(" + provider + tag + ")" + tag);
        assertTrue(calls(write).contains("test/ScaledTank.writeToNBT(" + tag + ")" + tag), calls(write).toString());
        assertNull(find(reader, "writeToNBT", "(" + provider + tag + ")" + tag), "it never wrote one");
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new java.util.ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi) out.add(mi.owner + "." + mi.name + mi.desc);
        return out;
    }

    /** A humanoid renderer of 1.19.2 or older that asks its super class for the texture: steve, which the class answered until 1.19.3. */
    @Test
    void aHumanoidRenderersSuperTextureIsTheOldOne() {
        String owner = "net/minecraft/client/renderer/entity/HumanoidMobRenderer", desc = "(Lnet/minecraft/world/entity/Mob;)Lnet/minecraft/resources/ResourceLocation;";
        ClassNode own = cls("test/OwnRenderer", owner, 0);
        MethodNode m = new MethodNode(ACC_PUBLIC, "getTextureLocation", desc, null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, owner, "getTextureLocation", desc, false);
        m.visitInsn(ARETURN);
        own.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(own);
        Mc1201Migration.apply(own, h, Mc1201Tables.forSource("1.19.2"));
        // (between the marks of a super call: SuperCalls)
        assertTrue(calls(m).stream().anyMatch(c -> c.contains("ClientGaps1192.humanoidTexture(")), calls(m).toString());
        for (AbstractInsnNode in : m.instructions) assertTrue(!(in instanceof MethodInsnNode mi) || mi.getOpcode() != INVOKESPECIAL, "a super call is left");
    }

    /** The point of interest registries had a default until 1.18.2: older jars read those that still answer it, 1.19.2 jars the plain one. */
    @Test
    void thePoiRegistriesOfOlderJarsKeepTheirDefault() {
        String forge = "legacyconnector/v1_20_1/net/minecraftforge/registries/";
        for (String version : new String[] {"1.16.5", "1.18.2", "1.19.2"}) {
            ClassNode c = cls("test/Pois", "java/lang/Object", 0);
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "()V", null, null);
            m.visitFieldInsn(GETSTATIC, forge + "ForgeRegistries", "POI_TYPES", "L" + forge + "IForgeRegistry;");
            m.visitInsn(POP);
            boolean older = !version.equals("1.19.2");
            if (older) {
                m.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "POINT_OF_INTEREST_TYPE", "Lnet/minecraft/core/DefaultedRegistry;");
                m.visitInsn(POP);
            }
            m.visitInsn(RETURN);
            c.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(c);
            Mc1201Migration.apply(c, h, Mc1201Tables.forSource(version));
            String helper = "org/kylebeep/legacyconnector/v1_18_2/migrate/PoiTypes1182.";
            assertEquals(older ? List.of(helper + "forgeRegistry()L" + forge + "IForgeRegistry;", helper + "registry()Lnet/minecraft/core/DefaultedRegistry;") : List.of(),
                    calls(m), version);
        }
    }

    /** What a 1.19.2 screen, list and slot class overrode and 1.21.1 asks under another name or not at all; their super calls get the game's own. */
    @Test
    void screensListsAndSlotsOf1192AreAskedAgain() {
        String stack = "Lnet/minecraft/world/item/ItemStack;", screens = "net/minecraft/client/gui/screens/", list = "net/minecraft/client/gui/components/AbstractSelectionList",
                migrate = "org/kylebeep/legacyconnector/v1_19_2/migrate/";
        ClassNode screen = overriding("test/PotScreen", screens + "inventory/AbstractContainerScreen", "getTooltipFromItem", "(" + stack + ")Ljava/util/List;", 1);
        MethodNode asked = find(screen, "getTooltipFromContainerItem", "(" + stack + ")Ljava/util/List;");
        assertNotNull(asked);
        assertTrue(calls(asked).containsAll(List.of("test/PotScreen.getTooltipFromItem(" + stack + ")Ljava/util/List;",
                migrate + "Gui1192.tooltipLines(Ljava/util/List;)Ljava/util/List;")), calls(asked).toString());
        assertTrue(calls(find(screen, "getTooltipFromItem", "(" + stack + ")Ljava/util/List;")).contains(
                migrate + "Gui1192.getTooltipFromItem(L" + screens + "Screen;" + stack + ")Ljava/util/List;"), "the super call");

        String pose = "(Lcom/mojang/blaze3d/vertex/PoseStack;II)V", graphics = "(Lnet/minecraft/client/gui/GuiGraphics;II)V";
        ClassNode rows = overriding("test/Rows", list, "renderDecorations", pose, 3);
        assertNotNull(find(rows, "renderDecorations", graphics));
        assertTrue(calls(find(rows, "renderDecorations", graphics)).contains("test/Rows.renderDecorations" + pose));

        ClassNode item = overriding("test/PotItem", "net/minecraft/world/item/Item", "verifyTagAfterLoad", "(Lnet/minecraft/nbt/CompoundTag;)V", 1);
        assertTrue(item.interfaces.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyTagVerify"));
        assertTrue(calls(find(item, "verifyTagAfterLoad", "(Lnet/minecraft/nbt/CompoundTag;)V")).contains(
                "org/kylebeep/legacyconnector/v1_20_1/migrate/MiddleCompat.superVerifyTagAfterLoad(Lnet/minecraft/world/item/Item;Lnet/minecraft/nbt/CompoundTag;)V"), "the super call");

        ClassNode tool = overriding("test/PotTool", "net/minecraft/world/item/Item", "canBeDepleted", "()Z", 0);
        assertTrue(tool.interfaces.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDepletable"));
        assertTrue(calls(find(tool, "canBeDepleted", "()Z")).contains(
                "org/kylebeep/legacyconnector/v1_20_1/migrate/MiddleCompat.superCanBeDepleted(Lnet/minecraft/world/item/Item;)Z"), "the super call does not ask the item again");

        ClassNode slot = overriding("test/PotSlot", "net/minecraft/world/inventory/Slot", "initialize", "(" + stack + ")V", 1);
        assertTrue(slot.interfaces.contains(migrate + "SlotInitialize1192"));
        assertTrue(calls(find(slot, "initialize", "(" + stack + ")V")).contains(
                migrate + "SlotInitialize1192.initializeDefault(Lnet/minecraft/world/inventory/Slot;" + stack + ")V"), "the super call");
    }

    /** 1.18.2's Slot has no {@code initialize(stack)}: a slot class of an older jar with a method of that name keeps it to itself. */
    @Test
    void aRowForOneVersionOnlyLeavesOlderJarsAlone() {
        String slot = "net/minecraft/world/inventory/Slot", desc = "(Lnet/minecraft/world/item/ItemStack;)V", marker = "org/kylebeep/legacyconnector/v1_19_2/migrate/SlotInitialize1192";
        for (String version : List.of("1.19.2", "1.18.2", "1.16.5")) {
            ClassNode own = cls("test/OwnSlot", slot, 0);
            own.methods.add(new MethodNode(ACC_PUBLIC, "initialize", desc, null, null));
            find(own, "initialize", desc).visitInsn(RETURN);
            MethodNode caller = new MethodNode(ACC_PUBLIC, "fill", desc, null, null);
            caller.visitVarInsn(ALOAD, 0);
            caller.visitVarInsn(ALOAD, 1);
            caller.visitMethodInsn(INVOKEVIRTUAL, "test/OwnSlot", "initialize", desc, false);
            caller.visitInsn(RETURN);
            own.methods.add(caller);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(own);
            Mc1201Tables t = Mc1201Tables.forSource(version);
            Mc1201Migration.apply(own, h, t);
            boolean first = version.equals("1.19.2");
            assertEquals(first, own.interfaces.contains(marker), version);
            assertEquals(first, t.calls.containsKey(slot + ".initialize" + desc), version);
            assertEquals(first, t.calls.containsKey(slot + ".initialize" + desc + "@special"), version);
            if (!first) assertEquals(List.of("test/OwnSlot.initialize" + desc), calls(find(own, "fill", desc)), version);
        }
    }

    /** A list's own background and a screen's own item tooltip: the list is marked, and the tooltip's super call runs the method the layer puts back on Screen. */
    @Test
    void listBackgroundsAndItemTooltipsOf1192AreAskedAgain() {
        String pose = "Lcom/mojang/blaze3d/vertex/PoseStack;", list = "net/minecraft/client/gui/components/ObjectSelectionList", migrate = "org/kylebeep/legacyconnector/v1_19_2/migrate/";
        for (String version : List.of("1.18.2", "1.19.2")) {
            ClassNode rows = overriding(version, "test/Backed", list, "renderBackground", "(" + pose + ")V", 1);
            assertTrue(rows.interfaces.contains(migrate + "LegacyListBackground1192"), version);
            assertTrue(calls(find(rows, "renderBackground", "(" + pose + ")V")).toString().contains("GuiCalls1192.listBackgroundHook"), "the super call");

            String desc = "(" + pose + "Lnet/minecraft/world/item/ItemStack;II)V";
            for (String sup : List.of("Screen", "inventory/AbstractContainerScreen")) {
                ClassNode screen = overriding(version, "test/Manual", "net/minecraft/client/gui/screens/" + sup, "renderTooltip", desc, 4);
                List<String> made = calls(find(screen, "renderTooltip", desc));
                assertEquals(1, made.size(), made.toString());
                assertTrue(made.get(0).startsWith("net/minecraft/client/gui/screens/") && made.get(0).endsWith(".renderTooltip" + desc), made.toString());
            }
        }
    }

    /** A list's own background and strips keep their old methods, which the layer asks: they were drawn before the dirt, not in its place. */
    @Test
    void aListsOwnBackgroundAndStripsAreAsked() {
        String list = "net/minecraft/client/gui/components/ObjectSelectionList", hosted = "org/kylebeep/legacyconnector/";
        String graphics = "(Lnet/minecraft/client/gui/GuiGraphics;)V";
        ClassNode now = overriding("1.20.1", "test/Backed1201", list, "renderBackground", graphics, 1);
        assertTrue(now.interfaces.contains(hosted + "v1_20_1/migrate/LegacyListBackground1201"), now.interfaces.toString());
        assertNull(find(now, "renderListBackground", graphics), "the dirt is still drawn");
        assertTrue(calls(find(now, "renderBackground", graphics)).toString().contains("Round12ClientCompat.listBackgroundHook"), "the super call");
        for (String version : List.of("1.14.4", "1.15.2")) {
            ClassNode back = overriding(version, "test/Backed", list, "renderBackground", "()V", 0);
            assertTrue(back.interfaces.contains(hosted + "v1_15_2/migrate/LegacyListBackground1152"), version + back.interfaces);
            ClassNode holes = overriding(version, "test/Holes", list, "renderHoleBackground", "(IIII)V", 4);
            assertTrue(holes.interfaces.contains(hosted + "v1_15_2/migrate/LegacyListHoles1152"), version + holes.interfaces);
            assertTrue(calls(find(holes, "renderHoleBackground", "(IIII)V")).toString().contains("Gui1152.renderHoleBackground"), "the super call");
        }
    }

    /** A 1.18.2 block's listener for its block entity, and the listener itself. */
    @Test
    void listenersOf1182AreAsked() {
        String at = "net/minecraft/world/level/", listener = "L" + at + "gameevent/GameEventListener;", entity = "L" + at + "block/entity/BlockEntity;", events = "org/kylebeep/legacyconnector/v1_18_2/migrate/GameEvents1182.";
        String old = "(L" + at + "Level;" + entity + ")" + listener, now = "(Lnet/minecraft/server/level/ServerLevel;" + entity + ")" + listener;
        ClassNode block = cls("test/Bell", at + "block/Block", 0);
        block.interfaces.add(at + "block/EntityBlock");
        MethodNode m = new MethodNode(ACC_PUBLIC, "getListener", old, null, null);
        for (int i = 0; i < 3; i++) m.visitVarInsn(ALOAD, i);
        m.visitMethodInsn(INVOKESPECIAL, at + "block/EntityBlock", "getListener", old, true);
        m.visitInsn(ARETURN);
        block.methods.add(m);
        translate(block, "1.18.2");
        assertEquals(List.of("test/Bell.getListener" + old), calls(find(block, "getListener", now)));
        assertEquals(List.of(events + "noListener(L" + at + "block/EntityBlock;L" + at + "Level;" + entity + ")" + listener), calls(m), "the super call");

        String heard = "(L" + at + "Level;L" + at + "gameevent/GameEvent;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)Z";
        ClassNode ear = cls("test/Ear", "java/lang/Object", 0);
        ear.interfaces.add(at + "gameevent/GameEventListener");
        MethodNode hear = new MethodNode(ACC_PUBLIC, "handleGameEvent", heard, null, null);
        hear.visitInsn(ICONST_1);
        hear.visitInsn(IRETURN);
        ear.methods.add(hear);
        translate(ear, "1.18.2");
        MethodNode bridge = find(ear, "handleGameEvent", "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/Holder;L" + at + "gameevent/GameEvent$Context;Lnet/minecraft/world/phys/Vec3;)Z");
        assertNotNull(bridge);
        assertTrue(calls(bridge).toString().contains(events + "source(") && calls(bridge).toString().contains(events + "position("), calls(bridge).toString());
        assertTrue(calls(bridge).contains("test/Ear.handleGameEvent" + heard), calls(bridge).toString());
    }

    /** A storage terminal's recipe placer: its own clearGrid(flag) and moveItemToGrid(slot, stack). */
    @Test
    void aRecipePlacersOwnGridIsAsked() {
        String placer = "net/minecraft/recipebook/ServerPlaceRecipe", item = "(Lnet/minecraft/world/inventory/Slot;Lnet/minecraft/world/item/ItemStack;";
        for (String version : List.of("1.18.2", "1.19.2")) {
            ClassNode c = overriding(version, "test/Placer", placer, "clearGrid", "(Z)V", 1);
            assertEquals(List.of("test/Placer.clearGrid(Z)V"), calls(find(c, "clearGrid", "()V")).stream().filter(s -> s.startsWith("test/")).toList(), version);
            assertEquals(List.of(placer + ".clearGrid()V"), calls(find(c, "clearGrid", "(Z)V")), "the super call, " + version);
        }
        for (String version : List.of("1.18.2", "1.19.2", "1.20.1")) {
            ClassNode c = overriding(version, "test/Placer", placer, "moveItemToGrid", item + ")V", 2);
            String helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/RecipePlacement1201";
            assertTrue(calls(find(c, "moveItemToGrid", item + "I)I")).toString().contains(helper + ".moveItems("), version);
            assertTrue(c.interfaces.contains(helper + "$OneItem"), version);
            assertTrue(calls(find(c, "moveItemToGrid", item + ")V")).toString().contains(helper + ".moveItemToGrid("), "the super call, " + version);
        }
    }

    /** A recipe's own getRemainingItems(container) answers for the whole grid; the game gets the part it asks about. */
    @Test
    void aRecipesOwnLeftoversAreCutToTheInput() {
        String list = "Lnet/minecraft/core/NonNullList;", old = "(Lnet/minecraft/world/Container;)" + list;
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            ClassNode c = overriding(version, "test/Shape", "net/minecraft/world/item/crafting/ShapedRecipe", "getRemainingItems", old, 1);
            String helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
            assertTrue(calls(find(c, "getRemainingItems", "(Lnet/minecraft/world/item/crafting/RecipeInput;)" + list)).toString().contains(helper + "RecipeCompat.remainders("), version);
            assertTrue(c.interfaces.contains(helper + "OldRemainders1201"), version);
            assertTrue(calls(find(c, "getRemainingItems", old)).toString().contains("wholeInput("), "the super call, " + version);
        }
    }

    /** A recipe holder's own awardUsedRecipes(player); its super call reaches the game's method of the superclass and never the override again. */
    @Test
    void aRecipeHoldersOwnAwardIsAsked() {
        String player = "(Lnet/minecraft/world/entity/player/Player;", now = player + "Ljava/util/List;)V";
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2")) {
            for (String sup : List.of("net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity", "net/minecraft/world/inventory/ResultContainer")) {
                ClassNode c = overriding(version, "test/Oven", sup, "awardUsedRecipes", player + ")V", 1);
                assertEquals(List.of("test/Oven.awardUsedRecipes" + player + ")V"), calls(find(c, "awardUsedRecipes", now)), version);
                List<String> made = calls(find(c, "awardUsedRecipes", player + ")V"));
                assertEquals(sup + ".awardUsedRecipes" + now, made.get(made.size() - 1), version + " " + made);
            }
        }
    }

    /** Source versions, the game's class, the old method, the one 1.21.1 asks, and what the override's super call reaches (null: a helper). */
    private static final String[][] ASKED_IN_ANOTHER_SHAPE = {
            {"1.16.5 1.18.2 1.19.2 1.20.1", "net/minecraft/world/entity/LivingEntity", "dropExperience", "()V", "dropExperience", "(Lnet/minecraft/world/entity/Entity;)V", "net/minecraft/world/entity/LivingEntity.dropExperience(Lnet/minecraft/world/entity/Entity;)V"},
            {"1.18.2", "net/minecraft/world/entity/Mob", "enchantSpawnedWeapon", "(F)V", "enchantSpawnedWeapon", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/DifficultyInstance;)V", null},
            {"1.19.2 1.20.1", "net/minecraft/world/entity/Mob", "enchantSpawnedWeapon", "(Lnet/minecraft/util/RandomSource;F)V", "enchantSpawnedWeapon", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/DifficultyInstance;)V", null},
            {"1.18.2", "net/minecraft/world/entity/Mob", "enchantSpawnedArmor", "(FLnet/minecraft/world/entity/EquipmentSlot;)V", "enchantSpawnedArmor", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/DifficultyInstance;)V", null},
            {"1.19.2 1.20.1", "net/minecraft/world/entity/Mob", "enchantSpawnedArmor", "(Lnet/minecraft/util/RandomSource;FLnet/minecraft/world/entity/EquipmentSlot;)V", "enchantSpawnedArmor", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/DifficultyInstance;)V", null},
            {"1.20.1", "net/minecraft/world/level/BaseSpawner", "getOrCreateDisplayEntity", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/entity/Entity;", "getOrCreateDisplayEntity", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/entity/Entity;", "net/minecraft/world/level/BaseSpawner.getOrCreateDisplayEntity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/entity/Entity;"},
            {"1.18.2 1.19.2", "net/minecraft/world/level/material/FlowingFluid", "getNewLiquid", "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;", "getNewLiquid", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;", "net/minecraft/world/level/material/FlowingFluid.getNewLiquid(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;"},
            {"1.18.2 1.19.2", "net/minecraft/world/level/block/DiodeBlock", "getAlternateSignal", "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I", "getAlternateSignal", "(Lnet/minecraft/world/level/SignalGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I", "net/minecraft/world/level/block/DiodeBlock.getAlternateSignal(Lnet/minecraft/world/level/SignalGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I"},
            {"1.18.2 1.19.2", "net/minecraft/world/level/BaseSpawner", "setEntityId", "(Lnet/minecraft/world/entity/EntityType;)V", "setEntityId", "(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)V", "net/minecraft/world/level/BaseSpawner.setEntityId(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)V"},
            {"1.18.2 1.19.2", "net/minecraft/client/gui/components/EditBox", "renderHighlight", "(IIII)V", "renderHighlight", "(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", "net/minecraft/client/gui/components/EditBox.renderHighlight(Lnet/minecraft/client/gui/GuiGraphics;IIII)V"},
            {"1.16.5 1.18.2 1.19.2", "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen", "renderFloatingItem", "(Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", "renderFloatingItem", "(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.renderFloatingItem(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"},
            {"1.18.2 1.19.2", "net/minecraft/client/gui/components/EditBox", "setFocus", "(Z)V", "setFocused", "(Z)V", "net/minecraft/client/gui/components/EditBox.setFocused(Z)V"},
            {"1.18.2", "net/minecraft/world/level/block/entity/DispenserBlockEntity", "getRandomSlot", "()I", "getRandomSlot", "(Lnet/minecraft/util/RandomSource;)I", "net/minecraft/world/level/block/entity/DispenserBlockEntity.getRandomSlot(Lnet/minecraft/util/RandomSource;)I"}
    };

    /** An override of the old shape is asked through the new one, and its super call reaches the game's method, never the override again. */
    @Test
    void anOverrideIsAskedThroughTheNewShape() {
        for (String[] row : ASKED_IN_ANOTHER_SHAPE) {
            for (String version : row[0].split(" ")) {
                String what = version + " " + row[1] + "." + row[2] + row[3];
                ClassNode c = overriding(version, "test/Own", row[1], row[2], row[3], Type.getArgumentTypes(row[3]).length);
                MethodNode asked = find(c, row[4], row[5]);
                org.junit.jupiter.api.Assertions.assertNotNull(asked, what);
                assertTrue(calls(asked).stream().anyMatch(s -> s.startsWith("test/Own." + row[2] + "(")), what + " " + calls(asked));
                List<String> own = calls(find(c, row[2], row[3]));
                String last = own.get(own.size() - 1);
                if (row[6] != null) assertEquals(row[6], last, what + " " + own);
                else assertTrue(last.startsWith("org/kylebeep/legacyconnector/"), what + " " + own);
            }
        }
    }

    /** The damage a mod's falling block deals (a default method of an interface). */
    @Test
    void aFallingBlocksOwnDamageIsAsked() {
        String source = "Lnet/minecraft/world/damagesource/DamageSource;";
        ClassNode c = cls("test/Spike", "net/minecraft/world/level/block/Block", 0, "net/minecraft/world/level/block/Fallable");
        method(c, "getFallDamageSource", "()" + source, ARETURN);
        translate(c, "1.19.2");
        assertEquals(List.of("test/Spike.getFallDamageSource()" + source),
                calls(find(c, "getFallDamageSource", "(Lnet/minecraft/world/entity/Entity;)" + source)));
    }

    /** A container minecart's own loot rule answers under the name 1.19 gave it. */
    @Test
    void aContainerMinecartsOwnLootRuleIsAsked() {
        String cart = "net/minecraft/world/entity/vehicle/AbstractMinecartContainer", player = "(Lnet/minecraft/world/entity/player/Player;)V";
        ClassNode c = overriding("1.18.2", "test/Cart", cart, "unpackLootTable", player, 1);
        assertEquals(List.of(cart + ".unpackChestVehicleLootTable" + player), calls(find(c, "unpackChestVehicleLootTable", player)));
    }

    /** An arrow's own setKnockback: its super call stores the number, a bow's call asks the arrow. */
    @Test
    void anArrowsOwnKnockbackIsAsked() {
        String arrow = "net/minecraft/world/entity/projectile/AbstractArrow", helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/EntityCompat.";
        ClassNode c = overriding("1.18.2", "test/Arrow", arrow, "setKnockback", "(I)V", 1);
        List<String> own = calls(find(c, "setKnockback", "(I)V"));   // between the marks every super call of a helper gets (SuperCalls)
        assertTrue(own.contains(helper + "arrowStoreKnockback(L" + arrow + ";I)V"), own.toString());
        assertTrue(own.stream().noneMatch(x -> x.contains("arrowSetKnockback")), "that would ask this method again: " + own);
        ClassNode bow = cls("test/Bow", "java/lang/Object", 0);
        MethodNode m = new MethodNode(ACC_PUBLIC, "shoot", "(L" + arrow + ";)V", null, null);
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL, arrow, "setKnockback", "(I)V", false);
        m.visitInsn(RETURN);
        bow.methods.add(m);
        translate(bow, "1.18.2");
        assertEquals(List.of(helper + "arrowSetKnockback(L" + arrow + ";I)V"), calls(m));
    }

    private static final String STAIRS = "net/minecraft/world/level/block/StairBlock", TICK = "(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V";
    /** Vanilla's stairs had no {@code randomTick} of their own, then one that asked the base block. */
    private static final List<String> STAIRS_TICK = List.of("1.13.2", "1.14.4", "1.15.2"), STAIRS_ASK_THE_BASE = List.of("1.16.1", "1.16.5", "1.17.1", "1.18.1",
            "1.18.2", "1.19.2", "1.19.3", "1.19.4", "1.20.1", "fabric-1.16.5", "fabric-1.18.2", "fabric-1.19.2", "fabric-1.20.1");

    /** A stair with its own tick: random ticks came to it until 1.15.2, and to its base block from 1.16 on (StairBlock.randomTick, StairBaseCalls1201Mixin). */
    @Test
    void aStairsOwnTickTakesRandomTicksOnlyUntil115() {
        for (String version : STAIRS_TICK) {
            ClassNode stair = cls("test/Stair", STAIRS, 0);
            method(stair, "tick", TICK, RETURN);
            translate(stair, version);
            MethodNode added = find(stair, "randomTick", TICK);
            assertNotNull(added, version);
            assertEquals("BlockTicks1201.randomTick", helper(onlyCall(added)), version);
        }
        for (String version : STAIRS_ASK_THE_BASE) {
            ClassNode stair = cls("test/Stair", STAIRS, 0), child = cls("test/ChildStair", stair.name, 0), foam = cls("test/Foam", "net/minecraft/world/level/block/Block", 0);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            for (ClassNode c : List.of(stair, child, foam)) {
                method(c, "tick", TICK, RETURN);
                h.add(c);
            }
            for (ClassNode c : List.of(stair, child, foam)) Mc1201Migration.apply(c, h, Mc1201Tables.forSource(version));
            assertNull(find(stair, "randomTick", TICK), version);
            assertNull(find(child, "randomTick", TICK), version);
            assertNotNull(find(foam, "randomTick", TICK), version + ": any other block's still is its tick");
        }
    }

    /** The super call of a stair's own randomTick was its tick until 1.15.2 and reached the base block from 1.16 on, whether it writes a tick or not. */
    @Test
    void theSuperRandomTickOfAStairIsVanillasOfItsVersion() {
        for (String version : STAIRS_TICK) {
            MethodInsnNode call = onlyCall(find(tickingStair(version), "randomTick", TICK));
            assertEquals(INVOKESTATIC, call.getOpcode(), version);
            assertEquals("BlockTicks1201.randomTick", helper(call), version);
        }
        for (String version : STAIRS_ASK_THE_BASE) {
            MethodInsnNode call = onlyCall(find(tickingStair(version), "randomTick", TICK));
            assertEquals(INVOKESPECIAL, call.getOpcode(), version);
            assertEquals(STAIRS + ".randomTick" + TICK, call.owner + "." + call.name + call.desc, version);
        }
    }

    private static final String BLOCKS = "net/minecraft/world/level/block/", OLD_TICK = "(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/util/Random;)V", FLAG = "(Lnet/minecraft/world/level/block/state/BlockState;)Z";

    /** Until 1.15.2 the game's crops and ice acted in their tick, so a mod's class below them got its own at random; since 1.16 they have a randomTick. */
    @Test
    void aTickBelowTheGamesCropsTakesRandomTicksUntil115() {
        for (String version : STAIRS_TICK) {
            for (String game : List.of("CropBlock", "BeetrootBlock", "IceBlock", "FrostedIceBlock", "SaplingBlock", "GrassBlock", "KelpBlock", "BambooStalkBlock", "VineBlock")) {
                // 1.13.2's and 1.14.4's took a Level; the bridge of that form makes the new one
                String tick = version.equals("1.15.2") ? TICK : OLD_TICK;
                ClassNode mods = cls("test/Mods", BLOCKS + game, 0);
                method(mods, "tick", tick, RETURN);
                translate(mods, version);
                assertNotNull(find(mods, "tick", TICK), version + " " + game);
                assertNotNull(find(mods, "randomTick", TICK), version + " " + game);
                assertEquals("BlockTicks1201.randomTick", helper(onlyCall(find(mods, "randomTick", TICK))), version + " " + game);
            }
            ClassNode plain = cls("test/Plain", BLOCKS + "CropBlock", 0);
            translate(plain, version);
            assertNull(find(plain, "randomTick", TICK), version + ": the game's own does it");
            assertEquals("Ticks1152.ticksRandomly", helper(onlyCall(find(plain, "isRandomlyTicking", FLAG))), version);
        }
        for (String version : STAIRS_ASK_THE_BASE) {
            ClassNode crop = cls("test/Crop", BLOCKS + "CropBlock", 0);
            method(crop, "tick", TICK, RETURN);
            translate(crop, version);
            assertNull(find(crop, "randomTick", TICK), version);
            assertNull(find(crop, "isRandomlyTicking", FLAG), version);
        }
    }

    /** {@code super.tick} and {@code state.tick}: what the game's blocks did there is split in two since 1.16. */
    @Test
    void aCallOfTheGamesTickIsTheOldOneUntil115() {
        for (String version : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.20.1")) {
            boolean levels = version.equals("1.13.2") || version.equals("1.14.4"), old = levels || version.equals("1.15.2");
            String tick = levels ? OLD_TICK : TICK, state = "net/minecraft/world/level/block/state/BlockState", helpers = levels ? "Ticks1144." : "Ticks1152.";
            ClassNode crop = cls("test/Crop", BLOCKS + "CropBlock", 0);
            MethodNode m = new MethodNode(ACC_PUBLIC, "tick", tick, null, null);
            for (int i = 0; i <= 4; i++) m.visitVarInsn(ALOAD, i);
            m.visitMethodInsn(INVOKESPECIAL, BLOCKS + "CropBlock", "tick", tick, false);
            m.visitInsn(RETURN);
            crop.methods.add(m);
            MethodNode s = new MethodNode(ACC_PUBLIC, "grow", tick, null, null);
            for (int i = 1; i <= 4; i++) s.visitVarInsn(ALOAD, i);
            s.visitMethodInsn(INVOKEVIRTUAL, state, "tick", tick.replace("L" + state + ";", ""), false);
            s.visitInsn(RETURN);
            crop.methods.add(s);
            translate(crop, version);
            assertEquals(old ? helpers + "superTick" : "CropBlock.tick", ownCall(find(crop, "tick", tick)), version);
            assertEquals(old ? helpers + "stateTick" : "BlockState.tick", ownCall(find(crop, "grow", tick)), version);
        }
    }

    /** {@code MagmaBlock} had a randomTick of its own, the fizz, from 1.13.2 to 1.19.4; 1.20.1's random tick was its tick. */
    @Test
    void theRandomTickOfAMagmaBlockIsItsFizzUntil1194() {
        List<String> versions = new java.util.ArrayList<>(STAIRS_TICK);
        versions.addAll(STAIRS_ASK_THE_BASE);
        for (String version : versions) {
            String expected = version.endsWith("1.20.1") ? "BlockTicks1201.randomTick" : "BlockTicks1201.magmaRandomTick";
            ClassNode magma = cls("test/Magma", BLOCKS + "MagmaBlock", 0);
            translate(magma, version);
            assertEquals(expected, helper(onlyCall(find(magma, "randomTick", TICK))), version);
            ClassNode own = cls("test/OwnMagma", BLOCKS + "MagmaBlock", 0);
            MethodNode m = new MethodNode(ACC_PUBLIC, "randomTick", TICK, null, null);
            for (int i = 0; i <= 4; i++) m.visitVarInsn(ALOAD, i);
            m.visitMethodInsn(INVOKESPECIAL, BLOCKS + "MagmaBlock", "randomTick", TICK, false);
            m.visitInsn(RETURN);
            own.methods.add(m);
            translate(own, version);
            assertEquals(expected, helper(onlyCall(find(own, "randomTick", TICK))), version);
        }
    }

    /** A stair with a tick of its own and a randomTick that calls super, translated. */
    private static ClassNode tickingStair(String version) {
        ClassNode c = cls("test/Stair", STAIRS, 0);
        method(c, "tick", TICK, RETURN);
        MethodNode m = new MethodNode(ACC_PUBLIC, "randomTick", TICK, null, null);
        for (int i = 0; i <= 4; i++) m.visitVarInsn(ALOAD, i);
        m.visitMethodInsn(INVOKESPECIAL, STAIRS, "randomTick", TICK, false);
        m.visitInsn(RETURN);
        c.methods.add(m);
        translate(c, version);
        return c;
    }

    /** The one call besides the marks of a super call. */
    private static String ownCall(MethodNode m) {
        List<String> out = new java.util.ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode call && !call.owner.endsWith("/SuperCalls")) out.add(helper(call));
        assertEquals(1, out.size(), out.toString());
        return out.get(0);
    }

    private static String helper(MethodInsnNode call) {
        return call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name;
    }

    private static void translate(ClassNode c, String version) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h, Mc1201Tables.forSource(version));
    }

    /** A 1.19.2 class whose method only calls super, translated. */
    private static ClassNode overriding(String name, String sup, String method, String desc, int parameters) {
        return overriding("1.19.2", name, sup, method, desc, parameters);
    }

    private static ClassNode overriding(String version, String name, String sup, String method, String desc, int parameters) {
        ClassNode c = cls(name, sup, 0);
        MethodNode m = new MethodNode(ACC_PUBLIC, method, desc, null, null);
        m.visitVarInsn(ALOAD, 0);
        Type[] types = Type.getArgumentTypes(desc);
        for (int i = 1; i <= parameters; i++) m.visitVarInsn(types[i - 1].getOpcode(ILOAD), i);
        m.visitMethodInsn(INVOKESPECIAL, sup, method, desc, false);
        m.visitInsn(Type.getReturnType(desc).getOpcode(IRETURN));
        c.methods.add(m);
        translate(c, version);
        return c;
    }
}
