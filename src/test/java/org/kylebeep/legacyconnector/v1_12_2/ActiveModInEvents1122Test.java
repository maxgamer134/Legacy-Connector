package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ModelRegistryEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Which mod FML calls the active one while listeners run (Forge's {@code EventBus$1}): the listener's own for registry and model events, in all
 * others the one that was active before, during play none. The field is one for the game, and listeners run on several threads at once.
 */
class ActiveModInEvents1122Test {
    static final String MOD_CLASS = "example/activemod/ExampleMod";

    public static class Tick extends Event {}

    public static class Seen {
        final List<String> mods = new ArrayList<>();

        @SubscribeEvent public void tick(Tick event) { mods.add("tick " + active()); }

        @SubscribeEvent public void models(ModelRegistryEvent event) { mods.add("models " + active()); }

        @SubscribeEvent public void any(Event event) { mods.add("any " + active()); }
    }

    public static class Waits {
        final CountDownLatch in = new CountDownLatch(1), go = new CountDownLatch(1);

        @SubscribeEvent public void tick(Tick event) throws InterruptedException {
            in.countDown();
            assertTrue(go.await(20, TimeUnit.SECONDS));
        }
    }

    public static class Mappings {
        final List<String> keys = new ArrayList<>();

        @SubscribeEvent public void missing(RegistryEvent.MissingMappings<Item> event) {
            event.getMappings().forEach(m -> keys.add(m.key.toString()));
        }
    }

    static LegacyModContainer1122 container(String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("version", "1.0");
        var record = new LegacyModRecord("1.12.2", id, "example.Main", null, null, meta);
        var container = new LegacyModContainer1122(record);
        record.platformData = container;
        return container;
    }

    private static String active() {
        var mod = LegacyModContainer1122.active();
        return mod == null ? "none" : mod.getModId();
    }

    private static void registerAs(EventBus bus, String mod, Object listener) {
        LegacyModContainer1122.setActive(container(mod));
        bus.register(listener);
        LegacyModContainer1122.setActive(null);
    }

    @AfterEach
    void nobodyActive() {
        LegacyModContainer1122.setActive(null);
    }

    @Test
    void onlyRegistryAndModelEventsMakeTheListenersModActive() {
        var bus = new EventBus("active-mod");
        var seen = new Seen();
        registerAs(bus, "own", seen);
        bus.post(new Tick());
        assertEquals(List.of("any none", "tick none"), seen.mods.stream().sorted().toList());
        assertEquals("none", active());

        seen.mods.clear();
        bus.post(new ModelRegistryEvent());
        // Forge asks the class the listener takes: one for every event is not run for its mod
        assertEquals(List.of("any none", "models own"), seen.mods.stream().sorted().toList());
        assertEquals("none", active());
    }

    @Test
    void anEventPostedByAModKeepsThatModActive() {
        var bus = new EventBus("active-poster");
        var seen = new Seen();
        registerAs(bus, "own", seen);
        LegacyModContainer1122.setActive(container("poster"));
        bus.post(new Tick());
        assertEquals(List.of("any poster", "tick poster"), seen.mods.stream().sorted().toList());
        bus.post(new ModelRegistryEvent());
        assertEquals("poster", active());
    }

    /** The render thread's listener begins, the server thread's begins, the first ends, the second ends. */
    @Test
    void listenersThatOverlapOnTwoThreadsLeaveNoModActive() throws Exception {
        var first = new EventBus("active-first");
        var second = new EventBus("active-second");
        var a = new Waits();
        var b = new Waits();
        registerAs(first, "drawing", a);
        registerAs(second, "ticking", b);
        var failed = new ArrayList<Throwable>();
        var one = new Thread(() -> first.post(new Tick()));
        var two = new Thread(() -> second.post(new Tick()));
        for (Thread t : new Thread[] {one, two}) t.setUncaughtExceptionHandler((x, e) -> failed.add(e));
        one.start();
        assertTrue(a.in.await(20, TimeUnit.SECONDS));
        two.start();
        assertTrue(b.in.await(20, TimeUnit.SECONDS));
        assertEquals("none", active());
        a.go.countDown();
        one.join(20000);
        b.go.countDown();
        two.join(20000);
        assertEquals(List.of(), failed);
        assertEquals("none", active());
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingMappingsAreThoseOfTheListenersMod() {
        var registry = (IForgeRegistry<Item>) Proxy.newProxyInstance(IForgeRegistry.class.getClassLoader(), new Class<?>[] {IForgeRegistry.class},
                (p, m, args) -> m.getName().equals("getRegistrySuperType") ? Item.class : null);
        var bus = new EventBus("active-mappings");
        var one = new Mappings();
        var two = new Mappings();
        var nobodys = new Mappings();
        registerAs(bus, "one", one);
        registerAs(bus, "two", two);
        bus.register(nobodys);
        bus.post(new RegistryEvent.MissingMappings<>(new ResourceLocation("minecraft", "items"), registry, List.of(
                new RegistryEvent.MissingMappings.Mapping<>(registry, new ResourceLocation("one", "gone"), 1),
                new RegistryEvent.MissingMappings.Mapping<>(registry, new ResourceLocation("two", "gone"), 2))));
        assertEquals(List.of("one:gone"), one.keys);
        assertEquals(List.of("two:gone"), two.keys);
        assertEquals(List.of("one:gone", "two:gone"), nobodys.keys, "a listener of no mod sees them all");
    }

    /** During play no mod is active: a listener registered then belongs to the mod its class is from. */
    @Test
    void aListenerRegisteredDuringPlayBelongsToItsClasssMod() throws Exception {
        var container = container("late");
        withMod(container.record(), type -> {
            var bus = new EventBus("active-late");
            bus.register(type);
            bus.post(new ModelRegistryEvent());
            assertSame(container, type.getField("seen").get(null));
            assertNull(LegacyModContainer1122.active());
        });
    }

    public interface Check {
        void with(Class<?> modClass) throws Exception;
    }

    /** Runs a check with a mod whose main class is a generated one, from a class loader of its own as a mod jar's. */
    @SuppressWarnings("unchecked")
    public static void withMod(LegacyModRecord record, Check check) throws Exception {
        var type = new ClassLoader(ActiveModInEvents1122Test.class.getClassLoader()) {
            Class<?> define(byte[] code) { return defineClass(MOD_CLASS.replace('/', '.'), code, 0, code.length); }
        }.define(modClass());
        var field = LegacyMods.class.getDeclaredField("MODS");
        field.setAccessible(true);
        var mods = (List<LegacyModRecord>) field.get(null);
        record.mainClass = type;
        mods.add(record);
        try {
            check.with(type);
        } finally {
            mods.remove(record);
        }
    }

    /** {@code registerDimension(int, int)} calls 1.7.10 Forge's; {@code models(ModelRegistryEvent)} is a 1.12.2 listener that notes the active mod. */
    private static byte[] modClass() {
        var w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, MOD_CLASS, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "seen", "Ljava/lang/Object;", null, null).visitEnd();
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "registerDimension", "(II)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ILOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "legacyconnector/v1_7_10/net/minecraftforge/common/DimensionManager", "registerDimension", "(II)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "isRegistered", "(I)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ILOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "legacyconnector/v1_7_10/net/minecraftforge/common/DimensionManager", "isDimensionRegistered", "(I)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "models", "(" + Type.getDescriptor(ModelRegistryEvent.class) + ")V", null, null);
        m.visitAnnotation(Type.getDescriptor(SubscribeEvent.class), true).visitEnd();
        m.visitCode();
        String owner = Type.getInternalName(LegacyModContainer1122.class);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "active", "()L" + owner + ";", false);
        m.visitFieldInsn(Opcodes.PUTSTATIC, MOD_CLASS, "seen", "Ljava/lang/Object;");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }
}
