package org.kylebeep.legacyconnector.v1_12_2;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Mod;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;

import static org.junit.jupiter.api.Assertions.*;

class LegacyModInstances1122Test {
    static class SingletonMod {
        static int constructions;
        static final SingletonMod INSTANCE = new SingletonMod();
        private SingletonMod() { constructions++; }
        @Mod.InstanceFactory private static SingletonMod instance() { return INSTANCE; }
    }

    static class NormalMod { private NormalMod() {} }
    enum EnumMod { INSTANCE }
    static class InvalidFactoryMod {
        @Mod.InstanceFactory Object instance() { throw new AssertionError(); }
        @Mod.InstanceFactory static Object withArgument(int ignored) { throw new AssertionError(); }
    }
    static class FactoryParent {
        @Mod.InstanceFactory static FactoryParent parentFactory() { throw new AssertionError("inherited factory called"); }
    }
    static class FactoryChild extends FactoryParent { private FactoryChild() {} }
    static class DuplicateFactoryMod {
        static int calls;
        @Mod.InstanceFactory static DuplicateFactoryMod first() { calls++; return new DuplicateFactoryMod(); }
        @Mod.InstanceFactory static DuplicateFactoryMod second() { calls++; return new DuplicateFactoryMod(); }
    }
    static class NullFactoryMod { @Mod.InstanceFactory static NullFactoryMod instance() { return null; } }
    static class WrongFactoryMod { @Mod.InstanceFactory static Object instance() { return new Object(); } }
    static class NoDefaultConstructorMod { NoDefaultConstructorMod(int ignored) {} }
    static class ThrowingFactoryMod {
        @Mod.InstanceFactory static ThrowingFactoryMod instance() { throw new IllegalArgumentException("factory failed"); }
    }

    public static class Words implements legacyconnector.v1_12_2.net.minecraftforge.fml.common.ILanguageAdapter {
        static java.lang.reflect.Method factory;

        public Object getNewInstance(legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLModContainer container, Class<?> type, ClassLoader loader,
                java.lang.reflect.Method marked) throws Exception {
            factory = marked;
            return type.getField("ONLY").get(null);
        }

        public boolean supportsStatics() {
            return false;
        }

        public void setProxy(java.lang.reflect.Field target, Class<?> owner, Object proxy) throws IllegalAccessException {
            target.set(ObjectMod.ONLY, proxy + " set by the adapter");
        }

        public void setInternalProxies(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod,
                legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side, ClassLoader loader) {}
    }

    /** As a Kotlin object: one instance, no constructor anybody else may call. */
    @Mod(modid = "objectmod", modLanguageAdapter = "org.kylebeep.legacyconnector.v1_12_2.LegacyModInstances1122Test$Words")
    public static class ObjectMod {
        public static final ObjectMod ONLY = new ObjectMod(1);
        public Object proxy;

        private ObjectMod(int ignored) {}
    }

    @Mod(modid = "lostadapter", modLanguageAdapter = "not.there.Adapter")
    static class LostAdapterMod {}

    public static class JavaProxies {
        public static Object shared;
        public Object own;
        public static Integer number;
    }

    @Test void aModsLanguageAdapterMakesItAndSetsItsProxies() throws Exception {
        var loader = getClass().getClassLoader();
        var adapter = LegacyModInstances1122.adapter(ObjectMod.class, "objectmod", loader);
        assertInstanceOf(Words.class, adapter);
        assertSame(ObjectMod.ONLY, adapter.getNewInstance(null, ObjectMod.class, loader, LegacyModInstances1122.factory(ObjectMod.class)));
        assertNull(Words.factory);
        LegacyModInstances1122.setProxy(adapter, ObjectMod.class.getField("proxy"), ObjectMod.class, "client");
        assertEquals("client set by the adapter", ObjectMod.ONLY.proxy);
        assertNull(LegacyModInstances1122.adapter(NormalMod.class, "normal", loader));
        assertNull(LegacyModInstances1122.adapter(LostAdapterMod.class, "lostadapter", loader), "built as a Java mod then");
    }

    @Test void theJavaAdapterWantsStaticFieldsOfTheProxysType() throws Exception {
        var java = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.ILanguageAdapter.JavaAdapter();
        LegacyModInstances1122.setProxy(java, JavaProxies.class.getField("shared"), JavaProxies.class, "client");
        assertEquals("client", JavaProxies.shared);
        var error = legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderException.class;
        assertThrows(error, () -> LegacyModInstances1122.setProxy(java, JavaProxies.class.getField("own"), JavaProxies.class, "client"));
        assertThrows(error, () -> LegacyModInstances1122.setProxy(java, JavaProxies.class.getField("number"), JavaProxies.class, "client"));
        assertSame(SingletonMod.INSTANCE, java.getNewInstance(null, SingletonMod.class, getClass().getClassLoader(), LegacyModInstances1122.factory(SingletonMod.class)));
    }

    @Test void callsFactoryInsteadOfConstructingSecondInstance() throws Exception {
        assertSame(SingletonMod.INSTANCE, LegacyModInstances1122.create(SingletonMod.class));
        assertEquals(1, SingletonMod.constructions);
    }

    @Test void keepsConstructorAndEnumFallbacks() throws Exception {
        assertInstanceOf(NormalMod.class, LegacyModInstances1122.create(NormalMod.class));
        assertSame(EnumMod.INSTANCE, LegacyModInstances1122.create(EnumMod.class));
        assertInstanceOf(InvalidFactoryMod.class, LegacyModInstances1122.create(InvalidFactoryMod.class));
    }

    @Test void ignoresInheritedFactoriesAndInvokesOnlyOneDuplicate() throws Exception {
        assertInstanceOf(FactoryChild.class, LegacyModInstances1122.create(FactoryChild.class));
        DuplicateFactoryMod.calls = 0;
        assertInstanceOf(DuplicateFactoryMod.class, LegacyModInstances1122.create(DuplicateFactoryMod.class));
        assertEquals(1, DuplicateFactoryMod.calls);
    }

    @Test void rejectsUnusableFactoryResultsAndMissingConstructor() {
        assertThrows(IllegalStateException.class, () -> LegacyModInstances1122.create(NullFactoryMod.class));
        assertThrows(IllegalStateException.class, () -> LegacyModInstances1122.create(WrongFactoryMod.class));
        assertThrows(NoSuchMethodException.class, () -> LegacyModInstances1122.create(NoDefaultConstructorMod.class));
    }

    @Test void preservesFactoryFailures() {
        var failure = assertThrows(InvocationTargetException.class, () -> LegacyModInstances1122.create(ThrowingFactoryMod.class));
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }
}
