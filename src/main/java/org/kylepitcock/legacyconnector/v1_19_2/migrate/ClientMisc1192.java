package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Map;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;

/**
 * Other client API of Minecraft 1.19.2 that changed shape by 1.20 ({@code forward/1.19.2/mc-calls.tsv}, stage 3): keyboard and language.
 */
public final class ClientMisc1192 {
    private ClientMisc1192() {}

    // --- ATM8 client gaps
    /** The private constructor, looked up on first use (the holder keeps the client model class out of this class's initialisation). */
    private static final class FluidContainerModelCtor {
        static final java.lang.invoke.MethodHandle HANDLE;
        static {
            java.lang.invoke.MethodHandle h = null;
            try {
                var c = net.neoforged.neoforge.client.model.DynamicFluidContainerModel.class.getDeclaredConstructor(
                        net.minecraft.world.level.material.Fluid.class, boolean.class, boolean.class, boolean.class);
                c.setAccessible(true);
                h = java.lang.invoke.MethodHandles.lookup().unreflectConstructor(c);
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.19.2").warn("DynamicFluidContainerModel constructor not reachable: {}", e.toString());
            }
            HANDLE = h;
        }
    }

    /**
     * {@code new DynamicFluidContainerModel(fluid, flipGas, coverIsMask, applyFluidLuminosity)}: public in Forge 1.19.2 (a mod's own geometry loader
     * builds one), private in NeoForge 21.1 with the same parameters. The model's own loader builds it from JSON only, so the constructor is called
     * reflectively; an IllegalAccessError here failed the whole first resource reload.
     */
    public static net.neoforged.neoforge.client.model.DynamicFluidContainerModel newDynamicFluidContainerModel(net.minecraft.world.level.material.Fluid fluid,
            boolean flipGas, boolean coverIsMask, boolean applyFluidLuminosity) {
        java.lang.invoke.MethodHandle ctor = FluidContainerModelCtor.HANDLE;
        if (ctor == null) throw new IllegalStateException("DynamicFluidContainerModel constructor not reachable");
        try {
            return (net.neoforged.neoforge.client.model.DynamicFluidContainerModel) ctor.invoke(fluid, flipGas, coverIsMask, applyFluidLuminosity);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
    // --- END ATM8 client gaps

    /** {@code KeyboardHandler.setSendRepeatsToGui(boolean)}: removed in 1.19.4, key repeats always reach screens now. */
    public static void setSendRepeatsToGui(KeyboardHandler handler, boolean repeat) {}

    /** {@code LanguageManager.getSelected()} answered a {@code LanguageInfo} in 1.19.2 (now the code). */
    public static LanguageInfo getSelected(LanguageManager manager) {
        String code = manager.getSelected();
        LanguageInfo info = manager.getLanguage(code);
        return info != null ? info : new LanguageInfo("US", code, false);
    }

    /**
     * The language list a 1.19.2 mixin of {@code ClientLanguage.loadFrom} captured: the {@code LanguageInfo}s of the codes 1.19.3+ passes (HandlerArgs,
     * mixin-handler-args.tsv). An element that is no code is kept.
     */
    public static java.util.List<?> languageInfos(java.util.List<?> codes) {
        if (codes == null) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        LanguageManager manager = mc == null ? null : mc.getLanguageManager();
        java.util.List<Object> out = new java.util.ArrayList<>(codes.size());
        for (Object o : codes) {
            if (o instanceof String code) {
                LanguageInfo info = manager == null ? null : manager.getLanguage(code);
                out.add(info != null ? info : new LanguageInfo("US", code, false));
            } else {
                out.add(o);
            }
        }
        return out;
    }

    /** {@code LanguageInfo.getCode()}: the info no longer carries its code; it is the key it is listed under. */
    public static String getCode(LanguageInfo info) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        LanguageManager manager = mc == null ? null : mc.getLanguageManager();
        if (manager != null) {
            for (Map.Entry<String, LanguageInfo> e : manager.getLanguages().entrySet()) if (e.getValue().equals(info)) return e.getKey();
            return manager.getSelected();
        }
        return "en_us";
    }

    /** {@code LanguageInfo.getJavaLocale()}: 1.19.2 built it from the code, split once at "_" (language, country). */
    public static java.util.Locale javaLocale(LanguageInfo info) {
        String code = getCode(info);
        String[] parts = code.split("_", 2);
        return parts.length == 1 ? new java.util.Locale(code) : new java.util.Locale(parts[0], parts[1]);
    }

    /** {@code LanguageInfo.getName()} (also {@code com.mojang.bridge.game.Language.getName()}): the record's {@code name()}. */
    public static String languageName(LanguageInfo info) {
        return info.name();
    }

    /** {@code LanguageInfo.getRegion()} (also {@code com.mojang.bridge.game.Language.getRegion()}): the record's {@code region()}. */
    public static String languageRegion(LanguageInfo info) {
        return info.region();
    }

    private static net.minecraft.resources.ResourceLocation[] parrotLocations;

    /**
     * {@code ParrotRenderer.PARROT_LOCATIONS} (forward/1.19.2/mc-fields.tsv): the textures indexed by parrot variant id in 1.19.2; since
     * 1.19.3 {@code ParrotRenderer.getVariantTexture(Parrot.Variant)} answers them. One array, as the 1.19.2 field was one.
     */
    public static net.minecraft.resources.ResourceLocation[] parrotLocations() {
        var a = parrotLocations;
        if (a == null) {
            var variants = net.minecraft.world.entity.animal.Parrot.Variant.values();
            int size = 0;
            for (var v : variants) size = Math.max(size, v.getId() + 1);
            a = new net.minecraft.resources.ResourceLocation[size];
            for (var v : variants) a[v.getId()] = net.minecraft.client.renderer.entity.ParrotRenderer.getVariantTexture(v);
            parrotLocations = a;
        }
        return a;
    }
}
