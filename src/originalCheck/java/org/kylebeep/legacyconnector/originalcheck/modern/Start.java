package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The bare start on both sides: the version, the registries, nothing else. No world, no window, no mod loading. */
final class Start {
    private Start() {}

    private interface Step {
        void run() throws Exception;
    }

    static void side(String side, String version) throws Exception {
        if (side.equals("ours")) {
            org.kylebeep.legacyconnector.originalcheck.Boot.today();
            // the original makes blocks and items at any time
            net.neoforged.neoforge.registries.GameData.unfreezeData();
            step("fluid types", Start::fluidTypes);
            return;
        }
        Path here = Path.of("").toAbsolutePath();
        Files.createDirectories(here.resolve("config"));
        String fml = "net.minecraftforge.fml.loading.";
        set(fml + "FMLLoader", "dist", constant("net.minecraftforge.api.distmarker.Dist", "DEDICATED_SERVER"));
        set(fml + "FMLLoader", "naming", "srg");
        set(fml + "FMLLoader", "production", true);
        set(fml + "FMLLoader", "gamePath", here);
        step("folders", () -> type(fml + "FMLPaths").getMethod("loadAbsolutePaths", Path.class).invoke(null, here));
        step("config", () -> type(fml + "FMLConfig").getMethod("load").invoke(null));
        step("mods", () -> {
            for (Method m : type(fml + "LoadingModList").getMethods()) {
                if (m.getName().equals("of")) set(fml + "FMLLoader", "loadingModList", m.invoke(null, java.util.Arrays.stream(m.getParameterTypes()).map(t -> t == List.class ? new java.util.ArrayList<>() : null).toArray()));
            }
        });
        if (version.equals("1.20.1")) {
            step("version", () -> set(fml + "FMLLoader", "versionInfo", made(type(fml + "VersionInfo"), "47.4.0", version, "20230612.114412", "net.minecraftforge")));
            type("net.minecraft.SharedConstants").getMethod("m_142977_").invoke(null);
            type("net.minecraft.server.Bootstrap").getMethod("m_135870_").invoke(null);
        } else {
            type("net.minecraft.util.registry.Bootstrap").getMethod("func_151354_b").invoke(null);
        }
    }

    /** The types of water, lava and no fluid: NeoForge registers them as a mod does, the original had them as attributes of the fluids. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fluidTypes() throws ReflectiveOperationException {
        var types = net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES;
        var all = (net.minecraft.core.WritableRegistry) net.minecraft.core.registries.BuiltInRegistries.REGISTRY;
        if (!all.containsKey(types.key().location())) net.minecraft.core.Registry.register(all, types.key().location(), types);
        Field register = net.neoforged.neoforge.common.NeoForgeMod.class.getDeclaredField("VANILLA_FLUID_TYPES");
        register.setAccessible(true);
        Field entries = net.neoforged.neoforge.registries.DeferredRegister.class.getDeclaredField("entries");
        entries.setAccessible(true);
        for (var e : ((java.util.Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, java.util.function.Supplier<?>>) entries.get(register.get(null))).entrySet()) {
            net.minecraft.core.Registry.register((net.minecraft.core.Registry) types, e.getKey().getId(), e.getValue().get());
        }
    }

    private static Object made(Class<?> type, Object... with) throws ReflectiveOperationException {
        for (var c : type.getDeclaredConstructors()) {
            if (c.getParameterCount() != with.length) continue;
            c.setAccessible(true);
            return c.newInstance(with);
        }
        throw new NoSuchMethodException(type + " with " + with.length);
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, true, Start.class.getClassLoader());
    }

    private static Object constant(String type, String name) throws ReflectiveOperationException {
        return type(type).getField(name).get(null);
    }

    private static void set(String type, String name, Object value) throws ReflectiveOperationException {
        try {
            Field f = type(type).getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
        } catch (NoSuchFieldException e) {
            System.out.println("start: no " + type + "." + name);
        }
    }

    private static void step(String what, Step step) {
        try {
            step.run();
        } catch (Exception | LinkageError e) {
            Throwable t = e;
            while (t.getCause() != null) t = t.getCause();
            System.out.println("start: " + what + ": " + t);
        }
    }
}
