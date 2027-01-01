package org.kylebeep.legacyconnector.core.crossversion;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SuperWrapperCalls;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A mod's class that names a screen, asked for its members on a dedicated server, where the loader refuses the screen: the question fails, and the places
 * that answered "nothing there" for a failed question still do.
 */
public class RefusedClientClassTest {
    /** A category object of a config class. */
    public static class Category {
    }

    public static class Options {
        public static Category first;
        public static int after = 3;
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    /** {@code testmod.Named}: public constructors and a method that take {@code testmod.Screen}, a public field of that type. */
    private static final class Server extends ClassLoader {
        private final String parent;
        private final String[] interfaces;

        Server(String parent, String... interfaces) {
            super(RefusedClientClassTest.class.getClassLoader());
            this.parent = parent;
            this.interfaces = interfaces;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (name.equals("testmod.Screen")) {
                throw new RuntimeException("Attempted to load class testmod/Screen for invalid dist DEDICATED_SERVER");
            }
            if (!name.equals("testmod.Named")) throw new ClassNotFoundException(name);
            ClassWriter cw = new ClassWriter(0);
            cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "testmod/Named", null, parent, interfaces);
            cw.visitField(Opcodes.ACC_PUBLIC, "screen", "Ltestmod/Screen;", null, null).visitEnd();
            constructor(cw, "()V");
            constructor(cw, "(Ltestmod/Screen;)V");
            MethodVisitor open = cw.visitMethod(Opcodes.ACC_PUBLIC, "open", "(Ltestmod/Screen;)V", null, null);
            open.visitCode();
            open.visitInsn(Opcodes.RETURN);
            open.visitMaxs(0, 2);
            open.visitEnd();
            cw.visitEnd();
            byte[] b = cw.toByteArray();
            return defineClass(name, b, 0, b.length);
        }

        private void constructor(ClassWriter cw, String desc) {
            boolean block = parent.endsWith("/Block");
            MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
            init.visitCode();
            init.visitVarInsn(Opcodes.ALOAD, 0);
            if (block) {
                String material = "legacyconnector/v1_12_2/net/minecraft/block/material/Material";
                init.visitFieldInsn(Opcodes.GETSTATIC, material, "ROCK", "L" + material + ";");
                init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "(L" + material + ";)V", false);
            } else {
                init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
            }
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(2, 2);
            init.visitEnd();
        }
    }

    private static Class<?> named(Class<?> parent, Class<?>... interfaces) throws ClassNotFoundException {
        String[] names = new String[interfaces.length];
        for (int i = 0; i < names.length; i++) names[i] = interfaces[i].getName().replace('.', '/');
        return new Server(parent.getName().replace('.', '/'), names).loadClass("testmod.Named");
    }

    private static Object make(Class<?> type) throws Throwable {
        return MethodHandles.lookup().findConstructor(type, MethodType.methodType(void.class)).invoke();
    }

    private static Object call(Class<?> owner, String name, Class<?>[] types, Object... args) throws Throwable {
        var method = owner.getDeclaredMethod(name, types);
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @Test
    void aMemberLookedForByReflectionIsNotThere() throws Exception {
        assertNull(CrossCalls.reflected(named(Object.class), "missing", null));
        assertNull(CrossCalls.reflected(named(Object.class), "<init>", new Class<?>[] {int.class}));
    }

    @Test
    void aCrossVersionCallThatCannotBeAskedFailsAtTheCall() throws Throwable {
        Class<?> named = named(Object.class);
        var caller = MethodHandles.privateLookupIn(named, MethodHandles.lookup());
        var site = CrossCalls.link(caller, "missing", MethodType.methodType(void.class, named), "testmod/Named", "missing", CrossCalls.VIRTUAL);
        Object receiver = make(named);
        assertThrows(NoClassDefFoundError.class, () -> site.getTarget().invoke(receiver));
    }

    @Test
    void aSuperWrapperCallWithoutATargetDoesNothing() throws Throwable {
        Class<?> named = named(Object.class);
        var site = SuperWrapperCalls.bootstrap(MethodHandles.lookup(), "missing", MethodType.methodType(void.class, named), "");
        site.getTarget().invoke(make(named));
    }

    @Test
    void aBlockThatCannotBeAskedCollides() throws Throwable {
        Object block = make(named(legacyconnector.v1_12_2.net.minecraft.block.Block.class));
        assertTrue(org.kylebeep.legacyconnector.compat.botania.BotaniaFills.isGhost(block));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aWorldProviderThatCannotBeAskedIsNotMade() throws Exception {
        Class<?> named = named(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.class);
        var manager = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.class;
        Field providers = manager.getDeclaredField("providers"), dimensions = manager.getDeclaredField("DIMENSIONS");
        providers.setAccessible(true);
        dimensions.setAccessible(true);
        var types = (Map<Integer, Class<?>>) providers.get(null);
        var registered = (Map<Integer, Integer>) dimensions.get(null);
        types.put(7001, named);
        registered.put(7001, 7001);
        try {
            assertNull(legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.createProviderFor(7001));
        } finally {
            types.remove(7001);
            registered.remove(7001);
        }
    }

    @Test
    void anInterModFunctionThatCannotBeAskedIsAbsent() throws Exception {
        Class<?> named = named(Object.class, java.util.function.Function.class);
        var make = legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.IMCMessage.class.getDeclaredConstructor(String.class, Object.class, boolean.class);
        make.setAccessible(true);
        var message = make.newInstance("register_function", named.getName(), true);
        Thread thread = Thread.currentThread();
        ClassLoader before = thread.getContextClassLoader();
        thread.setContextClassLoader(named.getClassLoader());
        try {
            assertTrue(message.getFunctionValue(Object.class, Object.class).isEmpty());
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    @Test
    void foodValuesThatCannotBeAskedAreNotLearned() throws Throwable {
        call(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.class, "learn", new Class<?>[] {Object.class}, make(named(Object.class)));
    }

    @Test
    void aWorldgenConfigurationThatCannotBeAskedIsAnErrorResult() throws Throwable {
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var result = (com.mojang.serialization.DataResult<?>) call(org.kylebeep.legacyconnector.v1_15_2.migrate.Worldgen1152.class, "write",
                new Class<?>[] {Object.class, com.mojang.serialization.DynamicOps.class, Object.class}, make(named(Object.class)), ops, ops.emptyMap());
        assertTrue(result.error().isPresent());
    }

    @Test
    void aTriggersConditionsThatCannotBeAskedAreAnErrorResult() throws Throwable {
        var codec = org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat.directCodec(new Object());
        @SuppressWarnings("unchecked")
        var result = ((com.mojang.serialization.Codec<Object>) codec).encodeStart(com.mojang.serialization.JsonOps.INSTANCE, make(named(Object.class)));
        assertTrue(result.error().isPresent());
    }

    @Test
    void aTriggerThatCannotBeAskedForItsIdIsNamedByItsClass() throws Throwable {
        var trigger = (net.minecraft.advancements.CriterionTrigger<?>) make(named(Object.class, net.minecraft.advancements.CriterionTrigger.class));
        assertSame(trigger, org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerTrigger(trigger));
        assertTrue(net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES
                .containsKey(net.minecraft.resources.ResourceLocation.parse("testmod_named")));
    }

    @Test
    void aConfigClassThatCannotBeAskedIsLeftAlone() throws Throwable {
        var config = new legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration(java.io.File.createTempFile("refused", ".cfg"));
        Class<?>[] signature = {config.getClass(), Class.class, String.class, String.class, boolean.class, Object.class};
        call(legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager.class, "sync", signature, config, named(Object.class), "testmod",
                "general", true, null);
    }

    @Test
    void aConfigCategoryThatCannotBeAskedLeavesTheOthers() throws Throwable {
        var config = new legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration(java.io.File.createTempFile("refused", ".cfg"));
        Options.first = (Category) make(named(Category.class));
        Class<?>[] signature = {config.getClass(), Class.class, String.class, String.class, boolean.class, Object.class};
        try {
            call(legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager.class, "sync", signature, config, Options.class, "testmod",
                    "general", true, null);
            assertTrue(config.getCategory("general").containsKey("after"), "the field after the refused one");
        } finally {
            Options.first = null;
        }
    }
}
