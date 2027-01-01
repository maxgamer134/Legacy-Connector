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
            step("registries", Ours::registries);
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
            step("fluid types", Start::fluidTypes);
        } else {
            type("net.minecraft.util.registry.Bootstrap").getMethod("func_151354_b").invoke(null);
        }
    }

    /** Forge registers the types of water, lava and no fluid when its own mod starts, which it does not here: a fluid's name asks that registry. */
    private static void fluidTypes() throws ReflectiveOperationException {
        String registries = "net.minecraftforge.registries.";
        Object builder = type(registries + "RegistryBuilder").getConstructor().newInstance();
        Object key = type(registries + "ForgeRegistries$Keys").getField("FLUID_TYPES").get(null);
        Object name = key.getClass().getMethod("m_135782_").invoke(key);
        builder.getClass().getMethod("setName", name.getClass()).invoke(builder, name);
        Method create = builder.getClass().getDeclaredMethod("create");
        create.setAccessible(true);
        Object registry = create.invoke(builder);
        Class<?> forgeRegistry = type(registries + "IForgeRegistry"), object = type(registries + "RegistryObject");
        Field register = type("net.minecraftforge.common.ForgeMod").getDeclaredField("VANILLA_FLUID_TYPES"), entries = type(registries + "DeferredRegister").getDeclaredField("entries");
        register.setAccessible(true);
        entries.setAccessible(true);
        Method reference = object.getDeclaredMethod("updateReference", forgeRegistry);
        reference.setAccessible(true);
        for (var e : ((java.util.Map<?, ?>) entries.get(register.get(null))).entrySet()) {
            Object id = object.getMethod("getId").invoke(e.getKey());
            forgeRegistry.getMethod("register", id.getClass(), Object.class).invoke(registry, id, ((java.util.function.Supplier<?>) e.getValue()).get());
            reference.invoke(e.getKey(), registry);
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
