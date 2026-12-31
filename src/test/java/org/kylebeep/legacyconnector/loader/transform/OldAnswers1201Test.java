package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.CustomCommandExecutor;
import net.minecraft.commands.execution.tasks.CallFunction;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.commands.functions.InstantiatedFunction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.CommandEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySensitivity;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What calls written for 1.20.1 and before answer once the loader's pass went over them, against the real classes of the game. */
class OldAnswers1201Test implements Opcodes {
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static int made;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze(); // a block is made
    }

    private static final class Mods extends ClassLoader {
        private Mods() {
            super(OldAnswers1201Test.class.getClassLoader());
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

    private static Class<?> legacy(String version, String parent, Consumer<ClassNode> body) {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/Asks" + ++made;
        node.superName = parent;
        body.accept(node);
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource(version));
        return new Mods().define(node);
    }

    /** Runs {@code static run(self, args) { return self.name(args); }} of a mod. */
    private static Object run(String version, String owner, String name, String desc, Object... args) {
        String all = "(L" + owner + ";" + desc.substring(1);
        Class<?> c = legacy(version, "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", all, null, null);
            int slot = 0;
            for (Type t : Type.getArgumentTypes(all)) {
                m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
                slot += t.getSize();
            }
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner, name, desc, false));
            m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
            m.maxStack = m.maxLocals = slot + 1;
            n.methods.add(m);
        });
        return invoke(c, args);
    }

    private static Object invoke(Class<?> c, Object... args) {
        try {
            for (var m : c.getDeclaredMethods()) if (m.getName().equals("run")) return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Error x) throw x;
            throw new AssertionError(e.getCause());
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("no run");
    }

    // ------------------------------------------------------------------ pressure plates

    private static BlockSetType plate(LegacySensitivity sensitivity, BlockSetType set) throws ReflectiveOperationException {
        String plate = "net/minecraft/world/level/block/PressurePlateBlock", s = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacySensitivity;",
                p = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;", t = "Lnet/minecraft/world/level/block/state/properties/BlockSetType;";
        Class<?> c = legacy("1.20.1", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(" + s + p + t + ")Ljava/lang/Object;", null, null);
            m.instructions.add(new TypeInsnNode(NEW, plate));
            m.instructions.add(new InsnNode(DUP));
            for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, plate, "<init>", "(" + s + p + t + ")V", false));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = 5;
            m.maxLocals = 3;
            n.methods.add(m);
        });
        Object block = invoke(c, sensitivity, BlockBehaviour.Properties.of(), set);
        var type = BasePressurePlateBlock.class.getDeclaredField("type");
        type.setAccessible(true);
        return (BlockSetType) type.get(block);
    }

    @Test
    void aPlateKeepsWhatItWasToldBesideItsSet() throws ReflectiveOperationException {
        var all = BlockSetType.PressurePlateSensitivity.EVERYTHING;
        var mobs = BlockSetType.PressurePlateSensitivity.MOBS;
        assertEquals(all, BlockSetType.OAK.pressurePlateSensitivity());
        assertEquals(mobs, BlockSetType.STONE.pressurePlateSensitivity());
        assertSame(BlockSetType.OAK, plate(LegacySensitivity.EVERYTHING, BlockSetType.OAK));
        assertSame(BlockSetType.STONE, plate(LegacySensitivity.MOBS, BlockSetType.STONE));
        var stone = plate(LegacySensitivity.EVERYTHING, BlockSetType.STONE);
        assertEquals(all, stone.pressurePlateSensitivity());
        assertEquals("stone", stone.name());
        assertSame(BlockSetType.STONE.pressurePlateClickOn(), stone.pressurePlateClickOn());
        assertSame(BlockSetType.STONE.pressurePlateClickOff(), stone.pressurePlateClickOff());
        assertEquals(mobs, plate(LegacySensitivity.MOBS, BlockSetType.OAK).pressurePlateSensitivity());
        assertSame(stone, plate(LegacySensitivity.EVERYTHING, BlockSetType.STONE));
        assertEquals(mobs, BlockSetType.STONE.pressurePlateSensitivity(), "the game's own set stays");
    }

    // ------------------------------------------------------------------ item colours

    private static final String COLORS = "net/minecraft/client/color/item/ItemColors";

    private static int ask(ItemColors colors, ItemStack stack, int tint) {
        return (int) run("1.20.1", COLORS, "getColor", "(" + STACK + "I)I", colors, stack, tint);
    }

    private static void register(ItemColors colors, ItemColor handler, net.minecraft.world.level.ItemLike... items) {
        run("1.20.1", COLORS, "register", "(Lnet/minecraft/client/color/item/ItemColor;[Lnet/minecraft/world/level/ItemLike;)V", colors, handler, items);
    }

    @Test
    void aModGetsTheColourItsHandlerSaid() {
        ItemColors colors = new ItemColors();
        register(colors, (stack, tint) -> tint == 0 ? 0x123456 : -1, Items.STICK);
        colors.register((stack, tint) -> 0xFF654321, Items.DIRT);
        assertEquals(0x123456, ask(colors, new ItemStack(Items.STICK), 0));
        assertEquals(-1, ask(colors, new ItemStack(Items.STICK), 1));
        assertEquals(0xFF123456, colors.getColor(new ItemStack(Items.STICK), 0), "the game draws with the alpha");
        assertEquals(0xFF654321, ask(colors, new ItemStack(Items.DIRT), 0));
        assertEquals(-1, ask(colors, new ItemStack(Items.STONE), 0));
    }

    @Test
    void theMapOfHandlersHoldsTheModsOwn() {
        ItemColors colors = new ItemColors();
        ItemColor handler = (stack, tint) -> 0x123456, other = (stack, tint) -> 0x00ABCD;
        register(colors, handler, Items.STICK);
        var map = org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat.itemColorsByHolder(colors);
        var stick = Items.STICK.builtInRegistryHolder();
        assertSame(handler, map.get(stick));
        assertSame(handler, map.put(stick, other));
        assertEquals(0xFF00ABCD, colors.getColor(new ItemStack(Items.STICK), 0));
        for (var e : map.entrySet()) {
            assertSame(other, e.getValue());
            e.setValue(handler);
        }
        assertEquals(0xFF123456, colors.getColor(new ItemStack(Items.STICK), 0));
        assertSame(handler, map.remove(stick));
        assertTrue(map.isEmpty());
    }

    // ------------------------------------------------------------------ what a command answers

    private static final String COMMANDS = "net/minecraft/commands/Commands";
    private Commands commands;
    private CommandSourceStack source;
    private final List<String> ran = new ArrayList<>();
    private InstantiatedFunction<CommandSourceStack> function;

    /** The command event says how a command was parsed: without the bus it never comes. */
    private GameEvents events;

    @AfterEach
    void close() throws Exception {
        if (events != null) events.close();
    }

    private void server() throws Exception {
        events = new GameEvents();
        MinecraftServer server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "profiler", InactiveProfiler.INSTANCE);
        GameRules rules = new GameRules();
        var level = Allocated.of(net.minecraft.server.level.ServerLevel.class);
        Allocated.set(level, Level.class, "levelData", java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {WritableLevelData.class},
                (p, m, a) -> m.getName().equals("getGameRules") ? rules : null));
        Allocated.set(server, MinecraftServer.class, "levels", java.util.Map.of(Level.OVERWORLD, level));
        source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 4, "test", Component.literal("test"), server, null);
        var d = new CommandDispatcher<CommandSourceStack>();
        d.register(Commands.literal("seven").executes(c -> {
            ran.add("seven");
            return 7;
        }));
        d.register(Commands.literal("fails").executes(c -> {
            throw new SimpleCommandExceptionType(() -> "no").create();
        }));
        d.register(Commands.literal("breaks").executes(c -> {
            throw new IllegalStateException("broken");
        }));
        for (int targets = 0; targets < 3; targets++) {
            int n = targets;
            d.register(Commands.literal("as" + n).fork(d.getRoot(), c -> java.util.Collections.nCopies(n, c.getSource())));
        }
        d.register(Commands.literal("at").redirect(d.getRoot(), c -> c.getSource()));
        d.register(Commands.literal("outer").executes(c -> {
            ran.add("before");
            int inner = perform("seven");
            ran.add("after");
            return inner + 1;
        }));
        d.register(Commands.literal("call").executes((CustomCommandExecutor.CommandAdapter<CommandSourceStack>) (src, chain, modifiers, control) ->
                control.queueNext(new CallFunction<>(function, src.callback(), false).bind(src.clearCallbacks()))));
        function = CommandFunction.fromLines(ResourceLocation.fromNamespaceAndPath("test", "two"), d, source, List.of("seven", "seven")).instantiate(null, d);
        commands = Allocated.of(Commands.class);
        Allocated.set(commands, Commands.class, "dispatcher", d);
    }

    private int perform(String line) {
        return (int) run("1.20.1", COMMANDS, "performPrefixedCommand", "(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)I", commands, source, line);
    }

    @AfterEach
    void nothingIsLeftRunning() throws ReflectiveOperationException {
        var field = Commands.class.getDeclaredField("CURRENT_EXECUTION_CONTEXT");
        field.setAccessible(true);
        assertEquals(null, ((ThreadLocal<?>) field.get(null)).get());
    }

    @Test
    void aCommandAnswersItsResult() throws Exception {
        server();
        assertEquals(7, perform("seven"));
        assertEquals(7, perform("/seven"));
        assertEquals(7, perform("at seven"));
        assertEquals(0, perform("fails"));
        assertEquals(0, perform("breaks"));
        assertEquals(0, perform("unknown"));
    }

    @Test
    void aParsedCommandAnswersItsResult() throws Exception {
        server();
        var parsed = commands.getDispatcher().parse("seven", source);
        for (int i = 0; i < 2; i++) {
            assertEquals(7, run("1.20.1", COMMANDS, "performCommand", "(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)I", commands, parsed, "seven"));
            assertEquals(source, parsed.getContext().getSource(), "the caller's is as it was");
        }
    }

    /** Brigadier counted the runs that succeeded as soon as a redirect might split the command. */
    @Test
    void aForkedCommandAnswersHowManySucceeded() throws Exception {
        server();
        assertEquals(0, perform("as0 seven"));
        assertEquals(1, perform("as1 seven"));
        assertEquals(2, perform("as2 seven"));
        assertEquals(4, perform("as2 as2 seven"));
        assertEquals(0, perform("as2 fails"));
    }

    @Test
    void aCommandInsideAnotherRunsAtOnce() throws Exception {
        server();
        assertEquals(8, perform("outer"));
        assertEquals(List.of("before", "seven", "after"), ran);
    }

    @Test
    void aFunctionAnswersHowManyCommandsItRan() throws Exception {
        server();
        assertEquals(2, perform("call"));
        assertEquals(List.of("seven", "seven"), ran);
        assertEquals(2, perform("as2 call"));
    }

    @Test
    void theSourcesOwnListenerStillHears() throws Exception {
        server();
        List<Integer> heard = new ArrayList<>();
        CommandResultCallback listener = (success, result) -> heard.add(result);
        source = source.withCallback(listener);
        assertEquals(7, perform("seven"));
        assertEquals(List.of(7), heard);
    }

    /** Forge answered 1 for a command an event handler took over. */
    @Test
    void aCancelledCommandAnswersOne() throws Exception {
        server();
        events.on(CommandEvent.class, cancels -> cancels.setCanceled(true));
        assertEquals(1, perform("seven"));
        assertEquals(List.of(), ran);
        events.close(); // its listener too
        events = new GameEvents();
        assertEquals(7, perform("seven"));
    }
}
