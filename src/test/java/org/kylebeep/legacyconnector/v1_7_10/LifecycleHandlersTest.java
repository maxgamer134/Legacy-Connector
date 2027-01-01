package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInitializationEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPreInitializationEvent;
import org.junit.jupiter.api.Test;

/** Which methods get a mod's lifecycle events: FML asked the mod class only, not its superclasses. */
class LifecycleHandlersTest {
    static class Base {
        @Mod.EventHandler public final void _preinit(FMLPreInitializationEvent event) {}
        @Mod.EventHandler public void inherited(FMLInitializationEvent event) {}
    }
    static class Main extends Base {
        @Mod.EventHandler public void preinit(FMLPreInitializationEvent event) { _preinit(event); }
        @Mod.PreInit public void old(FMLPreInitializationEvent event) {}
        public void plain(FMLPreInitializationEvent event) {}
    }
    abstract static class LoaderMod extends legacyconnector.v1_6_4.net.minecraft.src.BaseMod {}

    private static List<String> names(List<Method> methods) {
        return methods.stream().map(Method::getName).sorted().toList();
    }

    @Test void aSuperclassHandlerRunsOnlyWhenTheModCallsIt() {
        assertEquals(List.of("old", "preinit"), names(Platform1710.handlers(Main.class)));
    }

    @Test void modLoaderPhasesOfTheLayersBaseModStillRun() {
        assertEquals(List.of("mcc$modLoaderInit", "mcc$modLoaderPostInit"), names(Platform1710.handlers(LoaderMod.class)));
    }

    static class Messaged {
        @Mod.IMCCallback public void messages(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms.IMCEvent event) {}
    }

    @Test void theMessageCallbackOf147To164IsAHandler() {
        assertEquals(List.of("messages"), names(Platform1710.handlers(Messaged.class)));
    }

    static class OverrideBase {
        @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) {}
    }
    static class Overriding extends OverrideBase {
        @Override @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) { super.preInit(event); }
    }

    @Test void anOverrideAnnotatedInBothClassesIsOneHandler() {
        List<Method> found = Platform1710.handlers(Overriding.class);
        assertEquals(1, found.size());
        assertEquals(Overriding.class, found.get(0).getDeclaringClass());
    }

    /** What scalac writes for {@code object Module extends OverrideBase}. */
    static class Module {
        @Mod.EventHandler public static void preInit(FMLPreInitializationEvent event) { Module$.MODULE$.preInit(event); }
        @Mod.EventHandler public static void own(FMLPreInitializationEvent event) { Module$.MODULE$.own(event); }
    }
    static class Module$ extends OverrideBase {
        public static final Module$ MODULE$ = new Module$();
        @Mod.EventHandler public void own(FMLPreInitializationEvent event) {}
    }

    @Test void aHandlerAScalaObjectInheritsRunsThroughItsForwarder() {
        List<Method> found = Platform1710.handlers(Module$.class);
        assertEquals(List.of("own", "preInit"), found.stream().map(Method::getName).sorted().toList());
        for (Method m : found) assertEquals(m.getName().equals("own") ? Module$.class : Module.class, m.getDeclaringClass());
    }
}
