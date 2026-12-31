package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * What a legacy class's {@code super.method(...)} reaches when its parent is a class of the game that does something there: classes written as the old
 * compilers wrote them go through the loader's pass and run over the real classes of the game.
 */
class SuperCallTargets1201Test implements Opcodes {
    private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;", LEVEL = "Lnet/minecraft/world/level/Level;", POS = "Lnet/minecraft/core/BlockPos;",
            PLAYER = "Lnet/minecraft/world/entity/player/Player;", HAND = "Lnet/minecraft/world/InteractionHand;", HIT = "Lnet/minecraft/world/phys/BlockHitResult;",
            RESULT = "Lnet/minecraft/world/InteractionResult;", STACK = "Lnet/minecraft/world/item/ItemStack;", FLAG = "Lnet/minecraft/world/item/TooltipFlag;",
            BLOCK = "net/minecraft/world/level/block/";
    private static final String USE = "(" + STATE + LEVEL + POS + PLAYER + HAND + HIT + ")";
    private static final String ITEM_HOVER = "(" + STACK + LEVEL + "Ljava/util/List;" + FLAG + ")V";
    private static final String BLOCK_HOVER = "(" + STACK + "Lnet/minecraft/world/level/BlockGetter;Ljava/util/List;" + FLAG + ")V";
    private static final BlockPos AT = new BlockPos(1, 64, 1);
    private static int made;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    // ------------------------------------------------------------------ the legacy classes

    /** Defines classes that went through the pass. */
    private static final class Mods extends ClassLoader {
        private Mods() {
            super(SuperCallTargets1201Test.class.getClassLoader());
        }

        private Class<?> define(ClassNode node) {
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
                @Override
                protected String getCommonSuperClass(String a, String b) {
                    return "java/lang/Object";
                }
            };
            node.accept(w);
            byte[] b = w.toByteArray();
            return defineClass(node.name.replace('/', '.'), b, 0, b.length);
        }
    }

    /** A class {@code extends parent} of a mod for {@code version}, translated and loaded. */
    private static Class<?> legacy(String version, String parent, Consumer<ClassNode> body) {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/Legacy" + ++made;
        node.superName = parent;
        body.accept(node);
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource(version));
        InterfaceFlags.apply(node, owner -> {
            if (!owner.startsWith("org/kylebeep/")) return null;
            try {
                return Class.forName(owner.replace('/', '.'), false, SuperCallTargets1201Test.class.getClassLoader()).isInterface();
            } catch (ClassNotFoundException e) {
                return null;
            }
        });
        return new Mods().define(node);
    }

    /** {@code name(args) { return super.name(args); }}. */
    private static MethodNode callsSuper(ClassNode node, String name, String desc) {
        return callsSuper(node, name, name, desc);
    }

    private static MethodNode callsSuper(ClassNode node, String name, String parents, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, parents, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = m.maxLocals = slot + 1;
        node.methods.add(m);
        return m;
    }

    private static MethodNode answers(ClassNode node, String name, String desc, org.objectweb.asm.tree.AbstractInsnNode... value) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        for (var in : value) m.instructions.add(in);
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = 2;
        m.maxLocals = 12;
        node.methods.add(m);
        return m;
    }

    private static Object call(Object on, String name, int parameters, Class<?> result, Object... args) {
        for (Class<?> c = on.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != parameters || m.getReturnType() != result || m.isBridge()) continue;
                m.setAccessible(true);
                try {
                    return m.invoke(on, args);
                } catch (InvocationTargetException e) {
                    if (e.getCause() instanceof Error x) throw x;
                    throw new AssertionError(e.getCause());
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        throw new AssertionError(on.getClass() + " has no " + name + " of " + parameters + " answering " + result);
    }

    // ------------------------------------------------------------------ tooltips

    /** A block with a line of its own, asked by the game's {@code BlockItem}. */
    public static class SaysItsName extends Block {
        List<Item.TooltipContext> asked;

        SaysItsName() {
            super(Properties.of());
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
            asked.add(context);
            lines.add(Component.literal("block"));
        }
    }

    private static List<String> hover(Object of, Item.TooltipContext context) {
        List<Component> lines = new ArrayList<>();
        if (of instanceof Item i) i.appendHoverText(new ItemStack(Items.STICK), context, lines, TooltipFlag.NORMAL);
        else ((Block) of).appendHoverText(new ItemStack(Items.STICK), context, lines, TooltipFlag.NORMAL);
        return lines.stream().map(Component::getString).toList();
    }

    @Test
    void aBlockItemsSuperShowsItsBlocksLines() throws ReflectiveOperationException {
        for (String version : List.of("1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.14.4")) {
            Object item = Allocated.of(legacy(version, "net/minecraft/world/item/BlockItem", n -> callsSuper(n, "appendHoverText", ITEM_HOVER)));
            var block = Allocated.of(SaysItsName.class);
            block.asked = new ArrayList<>();
            Allocated.set(item, net.minecraft.world.item.BlockItem.class, "block", block);
            var level = BlocksLevel.of(Map.of());
            var context = Item.TooltipContext.of(level);
            assertEquals(List.of("block"), hover(item, context), version);
            assertSame(context, block.asked.get(0), "the context the game asked with, not one made of its level");
            assertEquals(List.of("block"), hover(item, Item.TooltipContext.EMPTY), version);
            assertSame(Item.TooltipContext.EMPTY, block.asked.get(1));
        }
    }

    @Test
    void theParentsLinesComeWhereTheModAskedForThem() throws ReflectiveOperationException {
        Object disc = Allocated.of(legacy("1.20.1", "net/minecraft/world/item/DiscFragmentItem", n -> {
            callsSuper(n, "appendHoverText", ITEM_HOVER);
            answers(n, "getDescriptionId", "()Ljava/lang/String;", new LdcInsnNode("item.testmod.disc"));
        }));
        assertEquals(1, hover(disc, Item.TooltipContext.EMPTY).size());
        Object plain = Allocated.of(legacy("1.20.1", "net/minecraft/world/item/Item", n -> callsSuper(n, "appendHoverText", ITEM_HOVER)));
        assertEquals(List.of(), hover(plain, Item.TooltipContext.EMPTY));
    }

    @Test
    void aSpawnerBlocksSuperShowsTheGamesLines() throws ReflectiveOperationException {
        var game = hover(Blocks.SPAWNER, Item.TooltipContext.EMPTY);
        assertFalse(game.isEmpty());
        Object spawner = Allocated.of(legacy("1.20.1", BLOCK + "SpawnerBlock", n -> callsSuper(n, "appendHoverText", BLOCK_HOVER)));
        assertEquals(game, hover(spawner, Item.TooltipContext.EMPTY));
        Object plain = Allocated.of(legacy("1.20.1", BLOCK + "Block", n -> callsSuper(n, "appendHoverText", BLOCK_HOVER)));
        assertEquals(List.of(), hover(plain, Item.TooltipContext.EMPTY));
    }

    // ------------------------------------------------------------------ a click on a block

    /** Holds nothing, or a stick in the off hand. */
    public static class Clicker extends Player {
        private Clicker() {
            super(null, null, 0, null);
        }

        @Override
        public ItemStack getItemInHand(InteractionHand hand) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private static final BlockHitResult CLICK = new BlockHitResult(new Vec3(1.5, 64.5, 1.25), Direction.UP, AT, false);

    /** A trapdoor of a mod, and what the game's own click on it does. */
    private static Object trapdoor(String version, Consumer<ClassNode> body) throws ReflectiveOperationException {
        Object door = Allocated.of(legacy(version, BLOCK + "TrapDoorBlock", body));
        Allocated.set(door, TrapDoorBlock.class, "type", BlockSetType.OAK);
        return door;
    }

    private static ItemInteractionResult click(Object block, BlocksLevel level, InteractionHand hand) throws ReflectiveOperationException {
        return (ItemInteractionResult) call(block, "useItemOn", 7, ItemInteractionResult.class, ItemStack.EMPTY, level.getBlockState(AT), level, AT,
                Allocated.of(Clicker.class), hand, CLICK);
    }

    private static BlocksLevel with(BlockState state) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, state)).writable();
    }

    private static boolean open(BlocksLevel level) {
        return level.getBlockState(AT).getValue(TrapDoorBlock.OPEN);
    }

    @Test
    void aTrapdoorsSuperOpensIt() throws ReflectiveOperationException {
        for (String version : List.of("1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.15.2")) {
            Object door = trapdoor(version, n -> callsSuper(n, "use", USE + RESULT));
            var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
            assertTrue(click(door, level, InteractionHand.MAIN_HAND).consumesAction(), version);
            assertTrue(open(level), version);
            click(door, level, InteractionHand.MAIN_HAND);
            assertFalse(open(level), version + ": and closes it, once per click");
        }
    }

    /** 1.20.1's trapdoor did not ask which hand it was: the main hand's click never got as far as the other. */
    @Test
    void theOffHandsSuperOpensItToo() throws ReflectiveOperationException {
        Object door = trapdoor("1.20.1", n -> callsSuper(n, "use", USE + RESULT));
        var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
        assertTrue(click(door, level, InteractionHand.OFF_HAND).consumesAction());
        assertTrue(open(level));
    }

    /** Before 1.15 the answer was a yes or no. */
    @Test
    void olderShapesOfTheClickReachTheParentToo() throws ReflectiveOperationException {
        Object door = trapdoor("1.14.4", n -> callsSuper(n, "use", USE + "Z"));
        var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
        assertEquals(ItemInteractionResult.SUCCESS, click(door, level, InteractionHand.MAIN_HAND));
        assertTrue(open(level));

        String activated = "(" + STATE + LEVEL + POS + PLAYER + HAND + "Lnet/minecraft/core/Direction;FFF)Z";
        Object older = trapdoor("1.13.2", n -> callsSuper(n, "func_196250_a", activated));
        assertTrue((boolean) call(older, "func_196250_a", 9, boolean.class, level.getBlockState(AT), level, AT, Allocated.of(Clicker.class), InteractionHand.MAIN_HAND,
                Direction.UP, 0.5F, 0.5F, 0.25F));
        assertFalse(open(level));
    }

    /** Two classes of the mod, the older one with nothing of its own or with its own override: one opening, no loop. */
    @Test
    void aSuperCallThroughAModsOwnParent() throws ReflectiveOperationException {
        for (boolean both : new boolean[] {false, true}) {
            ClassNode parent = new ClassNode(), child = new ClassNode();
            parent.version = child.version = V17;
            parent.access = child.access = ACC_PUBLIC;
            parent.name = "testmod/Parent" + ++made;
            parent.superName = BLOCK + "TrapDoorBlock";
            child.name = "testmod/Child" + made;
            child.superName = parent.name;
            if (both) callsSuper(parent, "use", USE + RESULT);
            callsSuper(child, "use", USE + RESULT);
            var h = new Mc1201Hierarchy().add(parent).add(child);
            Mc1201Migration.apply(parent, h, Mc1201Tables.forSource("1.20.1"));
            Mc1201Migration.apply(child, h, Mc1201Tables.forSource("1.20.1"));
            Mods mods = new Mods();
            mods.define(parent);
            Object door = Allocated.of(mods.define(child));
            Allocated.set(door, TrapDoorBlock.class, "type", BlockSetType.OAK);
            var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
            assertTrue(click(door, level, InteractionHand.MAIN_HAND).consumesAction());
            assertTrue(open(level));
        }
    }

    /** The parent is a class the loader has not read (a native library's): the super call still has 1.21.1's shape. */
    @Test
    void aSuperCallIntoAClassTheLoaderDoesNotKnow() {
        for (String[] c : new String[][] {{"appendHoverText", ITEM_HOVER, "Lnet/minecraft/world/item/Item$TooltipContext;"}, {"appendHoverText", BLOCK_HOVER,
                "Lnet/minecraft/world/item/Item$TooltipContext;"}, {"getUpdateTag", "()Lnet/minecraft/nbt/CompoundTag;", "Lnet/minecraft/core/HolderLookup$Provider;"}}) {
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "testmod/Unknown" + ++made;
            node.superName = "somelib/Unread";
            MethodNode m = callsSuper(node, c[0], c[1]);
            Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource("1.20.1"));
            boolean parents = false;
            for (var in : m.instructions) parents |= in instanceof MethodInsnNode i && i.getOpcode() == INVOKESPECIAL && i.owner.equals("somelib/Unread") && i.desc.contains(c[2]);
            assertTrue(parents, c[0] + c[1]);
        }
    }

    /** A second method of the class, not the override, makes the super call. */
    @Test
    void aSuperCallFromAnotherMethod() throws ReflectiveOperationException {
        Object door = trapdoor("1.20.1", n -> {
            callsSuper(n, "asTheGameDoes", "use", USE + RESULT);
            answers(n, "use", USE + RESULT, new FieldInsnNode(GETSTATIC, "net/minecraft/world/InteractionResult", "PASS", RESULT));
        });
        var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
        assertEquals(InteractionResult.CONSUME, call(door, "asTheGameDoes", 6, InteractionResult.class, level.getBlockState(AT), level, AT,
                Allocated.of(Clicker.class), InteractionHand.MAIN_HAND, CLICK));
        assertTrue(open(level));
    }

    /** What the item in hand decides is 1.21.1's other method: redstone ore lights up in it, and an empty hand is a success. */
    @Test
    void theItemHalfOfTheParentRuns() throws ReflectiveOperationException {
        Object ore = Allocated.of(legacy("1.20.1", BLOCK + "RedStoneOreBlock", n -> callsSuper(n, "use", USE + RESULT)));
        var level = with(Blocks.REDSTONE_ORE.defaultBlockState());
        assertEquals(ItemInteractionResult.SUCCESS, click(ore, level, InteractionHand.MAIN_HAND));
        assertTrue(level.getBlockState(AT).getValue(net.minecraft.world.level.block.RedStoneOreBlock.LIT));
    }

    /** A plain block's {@code use} did nothing in 1.20.1 either. */
    @Test
    void aPlainBlocksSuperPasses() throws ReflectiveOperationException {
        Object block = Allocated.of(legacy("1.20.1", BLOCK + "Block", n -> callsSuper(n, "use", USE + RESULT)));
        assertFalse(click(block, with(Blocks.STONE.defaultBlockState()), InteractionHand.MAIN_HAND).consumesAction());
    }

    /** The mod's PASS ended the block's part of a click in 1.20.1; 1.21.1 opens the parent's trapdoor after a {@code PASS_TO_DEFAULT_BLOCK_INTERACTION}. */
    @Test
    void aPassOfTheModIsNotFollowedByTheParentsClick() throws ReflectiveOperationException {
        Object door = trapdoor("1.20.1", n -> answers(n, "use", USE + RESULT, new FieldInsnNode(GETSTATIC, "net/minecraft/world/InteractionResult", "PASS", RESULT)));
        assertEquals(ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, click(door, with(Blocks.OAK_TRAPDOOR.defaultBlockState()), InteractionHand.MAIN_HAND));
        Object old = trapdoor("1.14.4", n -> answers(n, "use", USE + "Z", new InsnNode(ICONST_0)));
        assertEquals(ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, click(old, with(Blocks.OAK_TRAPDOOR.defaultBlockState()), InteractionHand.MAIN_HAND));
    }

    /** {@code otherBlock.use(...)}: not a super call; the block asked is the one named, whatever the state's block is. */
    @Test
    void anotherBlocksUseRuns() throws ReflectiveOperationException {
        for (String version : List.of("1.20.1", "1.14.4")) {
            String desc = USE + (version.equals("1.20.1") ? RESULT : "Z");
            Object caller = legacy(version, "java/lang/Object", n -> {
                n.methods.add(new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null));
                var init = n.methods.get(0);
                init.instructions.add(new VarInsnNode(ALOAD, 0));
                init.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
                init.instructions.add(new InsnNode(RETURN));
                MethodNode m = new MethodNode(ACC_PUBLIC, "ask", "(L" + BLOCK + "Block;" + desc.substring(1), null, null);
                for (int i = 1; i <= 7; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
                m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BLOCK + "Block", "use", desc, false));
                m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
                m.maxStack = m.maxLocals = 8;
                n.methods.add(m);
            }).getDeclaredConstructor().newInstance();
            var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
            Object answer = call(caller, "ask", 7, version.equals("1.20.1") ? InteractionResult.class : boolean.class, Blocks.OAK_TRAPDOOR, level.getBlockState(AT), level, AT,
                    Allocated.of(Clicker.class), InteractionHand.MAIN_HAND, CLICK);
            assertTrue(open(level), version);
            assertTrue(answer instanceof InteractionResult r ? r.consumesAction() : (Boolean) answer, version);
        }
    }

    // ------------------------------------------------------------------ the other super calls

    @Test
    void aPotionsAndABottlesOwnGravity() throws ReflectiveOperationException {
        for (Object[] c : new Object[][] {{"ThrownPotion", 0.05F}, {"ThrownExperienceBottle", 0.07F}, {"Snowball", 0.03F}}) {
            Object thrown = Allocated.of(legacy("1.20.1", "net/minecraft/world/entity/projectile/" + c[0], n -> callsSuper(n, "getGravity", "()F")));
            assertEquals((Float) c[1], (Float) call(thrown, "getGravity", 0, float.class), 1.0E-6F, (String) c[0]);
        }
    }

    /** A class of a library the translator cannot read, and a mod's class below it. */
    private static Object belowUnread(String parent, Consumer<ClassNode> library, Consumer<ClassNode> body) throws ReflectiveOperationException {
        ClassNode lib = new ClassNode(), mod = new ClassNode();
        lib.version = mod.version = V17;
        lib.access = mod.access = ACC_PUBLIC;
        lib.name = "absent/library/Base" + ++made;
        lib.superName = parent;
        library.accept(lib);
        mod.name = "testmod/BelowUnread" + made;
        mod.superName = lib.name;
        body.accept(mod);
        Mc1201Migration.apply(mod, new Mc1201Hierarchy().add(mod), Mc1201Tables.forSource("1.20.1"));
        Mods mods = new Mods();
        mods.define(lib);
        return Allocated.of(mods.define(mod));
    }

    /** The parent's own gravity, whatever the parent is, also from a method of another name. */
    @Test
    void theGravityOfAnUnreadLibrarysClass() throws ReflectiveOperationException {
        for (String from : List.of("getGravity", "ask")) {
            Object thrown = belowUnread("net/minecraft/world/entity/projectile/Snowball",
                    n -> answers(n, "getDefaultGravity", "()D", new LdcInsnNode(0.11D)), n -> callsSuper(n, from, "getGravity", "()F"));
            assertEquals(0.11F, (Float) call(thrown, from, 0, float.class), 1.0E-6F, from);
            Object other = belowUnread("java/lang/Object",
                    n -> answers(n, "getGravity", "()F", new LdcInsnNode(0.25F)), n -> callsSuper(n, from, "getGravity", "()F"));
            assertEquals(0.25F, (Float) call(other, from, 0, float.class), 1.0E-6F, from);
        }
    }

    @Test
    void anUnreadLibrarysOwnUseIsAsked() throws ReflectiveOperationException {
        for (String from : List.of("use", "ask")) {
            Object block = belowUnread("java/lang/Object", n -> answers(n, "use", USE + RESULT, new FieldInsnNode(GETSTATIC, "net/minecraft/world/InteractionResult",
                    "CONSUME", RESULT)), n -> callsSuper(n, from, "use", USE + RESULT));
            assertEquals(InteractionResult.CONSUME, call(block, from, 6, InteractionResult.class, null, null, null, null, null, null), from);
        }
    }

    @Test
    void aSheepsDefaultTableIsItsColours() throws ReflectiveOperationException {
        String id = "Lnet/minecraft/resources/ResourceLocation;";
        Object sheep = Allocated.of(legacy("1.20.1", "net/minecraft/world/entity/animal/Sheep", n -> {
            callsSuper(n, "getDefaultLootTable", "()" + id);
            answers(n, "isSheared", "()Z", new InsnNode(ICONST_0));
            answers(n, "getColor", "()Lnet/minecraft/world/item/DyeColor;", new FieldInsnNode(GETSTATIC, "net/minecraft/world/item/DyeColor", "RED",
                    "Lnet/minecraft/world/item/DyeColor;"));
        }));
        assertEquals("minecraft:entities/sheep/" + DyeColor.RED.getName(), call(sheep, "getDefaultLootTable", 0, net.minecraft.resources.ResourceLocation.class).toString());
    }

    @Test
    void whoMayBeLeashedIsTheParentsAnswer() throws ReflectiveOperationException {
        for (Object[] c : new Object[][] {{"monster/Zoglin", true}, {"monster/Zombie", false}, {"animal/Dolphin", true}, {"npc/Villager", false}, {"animal/Turtle", false},
                {"animal/Cod", false}, {"animal/Panda", false}, {"ambient/Bat", false}, {"animal/Squid", true}, {"monster/hoglin/Hoglin", true}, {"animal/axolotl/Axolotl", true},
                {"animal/Cat", true}}) {
            Object mob = Allocated.of(legacy("1.20.1", "net/minecraft/world/entity/" + c[0], n -> callsSuper(n, "canBeLeashed", "(" + PLAYER + ")Z")));
            assertEquals(c[1], call(mob, "canBeLeashed", 1, boolean.class, (Object) null), (String) c[0]);
        }
    }

    @Test
    void aStriderStandsOnLava() throws ReflectiveOperationException {
        Object strider = Allocated.of(legacy("1.17.1", "net/minecraft/world/entity/monster/Strider", n -> callsSuper(n, "canStandOnFluid", "(Lnet/minecraft/world/level/material/Fluid;)Z")));
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        try {
            bind.invoke(Fluids.LAVA.builtInRegistryHolder(), List.of(net.minecraft.tags.FluidTags.LAVA));
            bind.invoke(Fluids.WATER.builtInRegistryHolder(), List.of(net.minecraft.tags.FluidTags.WATER));
            assertTrue((boolean) call(strider, "canStandOnFluid", 1, boolean.class, Fluids.LAVA));
            assertFalse((boolean) call(strider, "canStandOnFluid", 1, boolean.class, Fluids.WATER));
        } finally {
            for (var fluid : List.of(Fluids.LAVA, Fluids.WATER)) bind.invoke(fluid.builtInRegistryHolder(), List.of());
        }
    }

    @Test
    void aBlockEntitysFirstDataIsItsParents() throws ReflectiveOperationException {
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        // 1.20.1's BlockEntity answered an empty tag
        Object plain = Allocated.of(legacy("1.20.1", "net/minecraft/world/level/block/entity/BlockEntity", n -> {
            callsSuper(n, "getUpdateTag", "()" + tag);
            MethodNode save = answers(n, "saveAdditional", "(" + tag + ")V", new VarInsnNode(ALOAD, 1), new LdcInsnNode("secret"), new InsnNode(ICONST_1),
                    new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/nbt/CompoundTag", "putInt", "(Ljava/lang/String;I)V", false));
            save.maxStack = 4;
        }));
        assertEquals(new CompoundTag(), call(plain, "getUpdateTag", 0, CompoundTag.class));
        // a skull's said everything it saves
        var skull = Allocated.of(legacy("1.20.1", "net/minecraft/world/level/block/entity/SkullBlockEntity", n -> callsSuper(n, "getUpdateTag", "()" + tag)));
        Allocated.set(skull, net.minecraft.world.level.block.entity.SkullBlockEntity.class, "noteBlockSound", BuiltInRegistries.ITEM.getKey(Items.STICK));
        Allocated.set(skull, net.minecraft.world.level.block.entity.BlockEntity.class, "level", BlocksLevel.of(Map.of()));
        assertEquals("minecraft:stick", ((CompoundTag) call(skull, "getUpdateTag", 0, CompoundTag.class)).getString("note_block_sound"));
    }

    /** Up to 1.17.1 every block entity's first data named its kind and place. */
    @Test
    void beforeTheEighteenTheFirstDataNamedThePlace() throws ReflectiveOperationException {
        String tag = "Lnet/minecraft/nbt/CompoundTag;", be = "net/minecraft/world/level/block/entity/";
        for (String version : List.of("1.17.1", "1.16.5", "1.15.2", "1.14.4", "1.18.1", "1.18.2")) {
            boolean named = !version.startsWith("1.18");
            for (String parent : List.of("BlockEntity", "SkullBlockEntity")) {
                Object entity = Allocated.of(legacy(version, be + parent, n -> callsSuper(n, "getUpdateTag", "()" + tag)));
                var base = net.minecraft.world.level.block.entity.BlockEntity.class;
                Allocated.set(entity, base, "type", net.minecraft.world.level.block.entity.BlockEntityType.SKULL);
                Allocated.set(entity, base, "worldPosition", new BlockPos(3, -4, 5));
                Allocated.set(entity, base, "level", BlocksLevel.of(Map.of()));
                var said = (CompoundTag) call(entity, "getUpdateTag", 0, CompoundTag.class);
                assertEquals(named ? "minecraft:skull 3 -4 5" : " 0 0 0", said.getString("id") + " " + said.getInt("x") + " " + said.getInt("y") + " " + said.getInt("z"),
                        version + " " + parent);
            }
        }
    }

    /** A machine that clicks has no player to hand on; 1.20.1 did not ask for one. */
    @Test
    void aClickWithoutAPlayerIsAnswered() throws ReflectiveOperationException {
        var result = net.minecraft.world.InteractionResult.class;
        for (String version : List.of("1.20.1", "1.16.5")) {
            Object door = trapdoor(version, n -> callsSuper(n, "use", USE + RESULT));
            var level = with(Blocks.OAK_TRAPDOOR.defaultBlockState());
            assertTrue(((net.minecraft.world.InteractionResult) call(door, "use", 6, result, level.getBlockState(AT), level, AT, null, InteractionHand.MAIN_HAND, CLICK))
                    .consumesAction(), version);
            assertTrue(open(level), version);
        }
        var level = with(Blocks.STONE.defaultBlockState());
        var pass = net.minecraft.world.InteractionResult.PASS;
        assertEquals(pass, org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers.blockUse(Blocks.STONE, level.getBlockState(AT), level, AT, null, InteractionHand.MAIN_HAND, CLICK));
        assertEquals(pass, org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers.use(level.getBlockState(AT), level, null, InteractionHand.MAIN_HAND, CLICK));
    }

    @Test
    void aCampfiresPacketIsNotLost() throws ReflectiveOperationException {
        String packet = "Lnet/minecraft/network/protocol/game/ClientboundBlockEntityDataPacket;";
        for (String version : List.of("1.17.1", "1.18.1")) {
            Object fire = Allocated.of(legacy(version, "net/minecraft/world/level/block/entity/SkullBlockEntity", n -> callsSuper(n, "getUpdatePacket", "()" + packet)));
            Allocated.set(fire, net.minecraft.world.level.block.entity.BlockEntity.class, "worldPosition", AT);
            Allocated.set(fire, net.minecraft.world.level.block.entity.BlockEntity.class, "type", net.minecraft.world.level.block.entity.BlockEntityType.SKULL);
            Allocated.set(fire, net.minecraft.world.level.block.entity.BlockEntity.class, "level", BlocksLevel.of(Map.of()));
            assertNotNull(call(fire, "getUpdatePacket", 0, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.class), version);
            Object plain = Allocated.of(legacy(version, "net/minecraft/world/level/block/entity/BlockEntity", n -> callsSuper(n, "getUpdatePacket", "()" + packet)));
            assertEquals(null, call(plain, "getUpdatePacket", 0, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.class), version);
        }
    }

    @Test
    void anItemHandlersSlotIsFilledThroughItsHandler() throws ReflectiveOperationException {
        Object slot = Allocated.of(legacy("1.19.2", "net/neoforged/neoforge/items/SlotItemHandler", n -> callsSuper(n, "initialize", "(" + STACK + ")V")));
        var handler = new net.neoforged.neoforge.items.ItemStackHandler(2);
        Allocated.set(slot, net.neoforged.neoforge.items.SlotItemHandler.class, "itemHandler", handler);
        Allocated.set(slot, net.neoforged.neoforge.items.SlotItemHandler.class, "index", 1);
        Allocated.set(slot, net.minecraft.world.inventory.Slot.class, "container", new net.minecraft.world.SimpleContainer(0));
        call(slot, "initialize", 1, void.class, new ItemStack(Items.STICK));
        assertTrue(handler.getStackInSlot(1).is(Items.STICK));
    }

    @Test
    void howFarTheGamesOwnBlockEntitiesWereDrawn() throws ReflectiveOperationException {
        for (Object[] c : new Object[][] {{"BeaconBlockEntity", 256.0}, {"StructureBlockEntity", 96.0}, {"TheEndGatewayBlockEntity", 256.0}, {"ChestBlockEntity", 64.0}}) {
            Object tile = Allocated.of(legacy("1.16.5", "net/minecraft/world/level/block/entity/" + c[0], n -> callsSuper(n, "getViewDistance", "()D")));
            assertEquals(c[1], call(tile, "getViewDistance", 0, double.class), (String) c[0]);
        }
    }

    @Test
    void aStrongholdPieceIsBuried() throws ReflectiveOperationException {
        String effect = "Lorg/kylebeep/legacyconnector/v1_18_2/world/structure/NoiseEffect1182;";
        for (String[] c : new String[][] {{"structures/StrongholdPieces$Library", "BURY"}, {"structures/IglooPieces$IglooPiece", "BEARD"}}) {
            Object piece = Allocated.of(legacy("1.18.2", "net/minecraft/world/level/levelgen/structure/" + c[0], n -> callsSuper(n, "getNoiseEffect", "()" + effect)));
            assertEquals(c[1], call(piece, "getNoiseEffect", 0, org.kylebeep.legacyconnector.v1_18_2.world.structure.NoiseEffect1182.class).toString(), c[0]);
        }
    }

    /** A target tells how well it was hit in its own {@code onProjectileHit}. */
    @Test
    void aTargetNoticesTheHit() throws ReflectiveOperationException {
        String desc = "(" + LEVEL + STATE + HIT + "Lnet/minecraft/world/entity/Entity;)V";
        Object target = Allocated.of(legacy("1.15.2", BLOCK + "TargetBlock", n -> callsSuper(n, "onProjectileHit", desc)));
        var level = with(Blocks.TARGET.defaultBlockState());
        var reached = new boolean[1];
        try {
            call(target, "onProjectileHit", 4, void.class, level, level.getBlockState(AT), CLICK, Allocated.of(net.minecraft.world.entity.projectile.Snowball.class));
        } catch (AssertionError e) {
            reached[0] = e.getCause() instanceof NullPointerException; // the level of this test keeps no list of scheduled ticks
        }
        assertTrue(reached[0] || level.getBlockState(AT) != Blocks.TARGET.defaultBlockState(), "the target block noticed");
    }

    /** Only that the block's own method runs: it stops at the tool's enchantments, whose registry this test's game does not have. */
    @Test
    void anInfestedBlocksOwnMethodRuns() throws ReflectiveOperationException {
        String desc = "(" + STATE + LEVEL + POS + STACK + ")V";
        Object block = Allocated.of(legacy("1.15.2", BLOCK + "InfestedBlock", n -> callsSuper(n, "spawnAfterBreak", desc)));
        var level = with(Blocks.STONE.defaultBlockState()).withServer().withWorldData();
        boolean reached = false;
        try {
            call(block, "spawnAfterBreak", 4, void.class, Blocks.INFESTED_STONE.defaultBlockState(), level, AT, ItemStack.EMPTY);
            reached = level.added.size() == 1;
        } catch (AssertionError e) {
            if (e.getCause() == null) throw e;
            for (var at : e.getCause().getStackTrace()) reached |= at.getClassName().equals("net.minecraft.world.level.block.InfestedBlock");
        }
        assertTrue(reached);
    }

    /** 1.16's cauldron block has its water level itself; the rain raises it one by one and never puts another block there. */
    @Test
    void rainFillsACauldronWithALevel() throws ReflectiveOperationException {
        String desc = "(" + LEVEL + POS + ")V";
        Object cauldron = Allocated.of(legacy("1.16.5", BLOCK + "CauldronBlock", n -> callsSuper(n, "handleRain", desc)));
        Object plain = Allocated.of(legacy("1.16.5", BLOCK + "Block", n -> callsSuper(n, "handleRain", desc)));
        var water = net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL;
        var level = with(Blocks.WATER_CAULDRON.defaultBlockState().setValue(water, 1));
        for (int i = 0; i < 200; i++) call(plain, "handleRain", 2, void.class, level, AT);
        assertEquals(1, level.getBlockState(AT).getValue(water));
        for (float temperature : new float[] {0.0F, 0.8F}) {
            var biome = new net.minecraft.world.level.biome.Biome.BiomeBuilder().temperature(temperature).downfall(0.5F).hasPrecipitation(true)
                    .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                    .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
            Allocated.set(level, net.minecraft.world.level.Level.class, "biomeManager",
                    new net.minecraft.world.level.biome.BiomeManager((x, y, z) -> net.minecraft.core.Holder.direct(biome), 0L));
            for (int i = 0; i < 400; i++) call(cauldron, "handleRain", 2, void.class, level, AT);
            assertEquals(temperature == 0.0F ? 1 : 3, level.getBlockState(AT).getValue(water), "at " + temperature);
        }
        assertSame(Blocks.WATER_CAULDRON, level.getBlockState(AT).getBlock());
    }

    @Test
    void aSensorsBlockAnswersItsListener() throws ReflectiveOperationException {
        String listener = "Lnet/minecraft/world/level/gameevent/GameEventListener;", desc = "(" + LEVEL + "Lnet/minecraft/world/level/block/entity/BlockEntity;)" + listener;
        Object block = Allocated.of(legacy("1.18.2", BLOCK + "SculkSensorBlock", n -> callsSuper(n, "getListener", desc)));
        var sensor = new net.minecraft.world.level.block.entity.SculkSensorBlockEntity(AT, Blocks.SCULK_SENSOR.defaultBlockState());
        assertSame(sensor.getListener(), call(block, "getListener", 2, net.minecraft.world.level.gameevent.GameEventListener.class, BlocksLevel.of(Map.of()), sensor));
        Object chest = Allocated.of(legacy("1.18.2", BLOCK + "ChestBlock", n -> callsSuper(n, "getListener", desc)));
        assertEquals(null, call(chest, "getListener", 2, net.minecraft.world.level.gameevent.GameEventListener.class, BlocksLevel.of(Map.of()), sensor));
    }

    @Test
    void whatAFallingAnvilHurtsWith() throws ReflectiveOperationException {
        String source = "Lnet/minecraft/world/damagesource/DamageSource;";
        var level = BlocksLevel.of(Map.of()).withServer().withDamage();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "levels", Map.of(net.minecraft.world.level.Level.OVERWORLD, level));
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        Object before = current.get(null);
        current.set(null, level.getServer());
        try {
            for (String[] c : new String[][] {{"AnvilBlock", "anvil"}, {"PointedDripstoneBlock", "fallingStalactite"}, {"SandBlock", "fallingBlock"}}) {
                String parent = c[0].equals("SandBlock") ? "ColoredFallingBlock" : c[0];
                Object block = Allocated.of(legacy("1.19.2", BLOCK + parent, n -> callsSuper(n, "getFallDamageSource", "()" + source)));
                assertEquals(c[1], ((net.minecraft.world.damagesource.DamageSource) call(block, "getFallDamageSource", 0,
                        net.minecraft.world.damagesource.DamageSource.class)).getMsgId(), parent);
            }
        } finally {
            current.set(null, before);
        }
    }

    @Test
    void aPiglinRenderersOwnTexture() throws ReflectiveOperationException {
        Object renderer = Allocated.of(legacy("1.19.2", "net/minecraft/client/renderer/entity/PiglinRenderer",
                n -> callsSuper(n, "getTextureLocation", "(Lnet/minecraft/world/entity/Mob;)Lnet/minecraft/resources/ResourceLocation;")));
        var piglin = Allocated.of(net.minecraft.world.entity.monster.piglin.Piglin.class);
        Allocated.set(piglin, net.minecraft.world.entity.Entity.class, "type", net.minecraft.world.entity.EntityType.PIGLIN);
        for (Method m : renderer.getClass().getDeclaredMethods()) {
            if (!m.getName().equals("getTextureLocation") || m.getParameterTypes()[0] != net.minecraft.world.entity.Mob.class) continue;
            assertEquals("minecraft:textures/entity/piglin/piglin.png", m.invoke(renderer, piglin).toString());
            return;
        }
        throw new AssertionError("no getTextureLocation(Mob)");
    }

    /** A slim player's hand is half a pixel further in: 1.14's {@code PlayerModel} moved the arm before it asked for its place. */
    @Test
    void aSlimPlayersHandIsWhereThePlayerModelPutsIt() throws ReflectiveOperationException {
        Object model = Allocated.of(legacy("1.14.4", "net/minecraft/client/model/PlayerModel", n -> callsSuper(n, "translateToHand", "(FLnet/minecraft/world/entity/HumanoidArm;)V")));
        Allocated.set(model, net.minecraft.client.model.HumanoidModel.class, "rightArm", new net.minecraft.client.model.geom.ModelPart(List.of(), Map.of()));
        Allocated.set(model, net.minecraft.client.model.PlayerModel.class, "slim", true);
        var stack = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            stack.identity();
            call(model, "translateToHand", 2, void.class, 0.0625F, net.minecraft.world.entity.HumanoidArm.RIGHT);
            assertEquals(0.5F / 16.0F, stack.m30(), 1.0E-6F);
        } finally {
            stack.popMatrix();
        }
    }

    @Test
    void theListsOfPotionsAndHorns() throws ReflectiveOperationException {
        String tab = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyCreativeModeTab1192;";
        String fill = "(" + tab + "Lnet/minecraft/core/NonNullList;)V";
        for (String parent : List.of("PotionItem", "TippedArrowItem")) {
            Object item = Allocated.of(legacy("1.19.2", "net/minecraft/world/item/" + parent, n -> {
                callsSuper(n, "fillItemCategory", fill);
                answers(n, "allowedIn", "(" + tab + ")Z", new InsnNode(ICONST_1));
                answers(n, "asItem", "()Lnet/minecraft/world/item/Item;", new FieldInsnNode(GETSTATIC, "net/minecraft/world/item/Items", "POTION", "Lnet/minecraft/world/item/Item;"));
            }));
            net.minecraft.core.NonNullList<ItemStack> all = net.minecraft.core.NonNullList.create();
            call(item, "fillItemCategory", 2, void.class, org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192.TAB_BREWING, all);
            long expected = BuiltInRegistries.POTION.stream().filter(p -> parent.equals("PotionItem") || !p.getEffects().isEmpty()).count();
            assertEquals(expected, all.size(), parent);
        }
        // the tag has no members before a world is loaded: no plain stack of the item either, and no failure
        Object horn = Allocated.of(legacy("1.19.2", "net/minecraft/world/item/InstrumentItem", n -> {
            callsSuper(n, "fillItemCategory", fill);
            answers(n, "allowedIn", "(" + tab + ")Z", new InsnNode(ICONST_1));
        }));
        Allocated.set(horn, net.minecraft.world.item.InstrumentItem.class, "instruments", net.minecraft.tags.InstrumentTags.GOAT_HORNS);
        net.minecraft.core.NonNullList<ItemStack> horns = net.minecraft.core.NonNullList.create();
        call(horn, "fillItemCategory", 2, void.class, org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192.TAB_MISC, horns);
        long goats = java.util.stream.StreamSupport.stream(BuiltInRegistries.INSTRUMENT.getTagOrEmpty(net.minecraft.tags.InstrumentTags.GOAT_HORNS).spliterator(), false).count();
        assertEquals(goats, horns.size());
    }

    @Test
    void aButtonsSuperShowsItsTooltip() throws ReflectiveOperationException {
        String pose = "(Lcom/mojang/blaze3d/vertex/PoseStack;II)V";
        for (String version : List.of("1.19.2", "1.16.5")) {
            Object button = Allocated.of(legacy(version, "net/minecraft/client/gui/components/Button", n -> {
                callsSuper(n, "renderToolTip", pose);
            }));
            var shown = new int[1];
            org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192Widgets.setOnTooltip(button, (b, p, x, y) -> shown[0]++);
            call(button, "renderToolTip", 3, void.class, null, 1, 2);
            assertEquals(1, shown[0], version);
        }
    }
}
