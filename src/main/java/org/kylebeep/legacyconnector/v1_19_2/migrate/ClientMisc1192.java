package org.kylebeep.legacyconnector.v1_19_2.migrate;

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
                var c = net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel.class.getDeclaredConstructor(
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
    public static net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel newDynamicFluidContainerModel(net.minecraft.world.level.material.Fluid fluid,
            boolean flipGas, boolean coverIsMask, boolean applyFluidLuminosity) {
        java.lang.invoke.MethodHandle ctor = FluidContainerModelCtor.HANDLE;
        if (ctor == null) throw new IllegalStateException("DynamicFluidContainerModel constructor not reachable");
        try {
            return (net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel) ctor.invoke(fluid, flipGas, coverIsMask, applyFluidLuminosity);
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
        Selected selected = SELECTED.get(manager);
        if (selected != null && selected.code.equals(code) && selected.english == manager.getLanguage("en_us")) return selected.info;
        if (info != null) return info;
        LanguageInfo english = manager.getLanguage("en_us");
        return english != null ? english : new LanguageInfo("US", "English", false);
    }

    /**
     * What a mod passed to {@link #setSelected}: 1.19.2 answered that very object until a reload took the listed one of its code, or
     * the default (American English) for a code that is not listed. A reload reads new infos from the packs, so {@code english} is another one then.
     */
    private record Selected(String code, LanguageInfo english, LanguageInfo info) {}

    private static final Map<LanguageManager, Selected> SELECTED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static void select(LanguageManager manager, String code, LanguageInfo info) {
        manager.setSelected(code);
        SELECTED.put(manager, new Selected(code, manager.getLanguage("en_us"), info));
    }

    /**
     * The codes of languages mods made, by identity: two infos with the same names are equal records. 1.19.2 compared infos by their code; a mod's own
     * {@code equals}, {@code hashCode} or collection of infos compares names here (no known mod does).
     */
    private static final Map<LanguageInfo, String> CODES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The code a mod made this info with, or null. */
    public static String ownCode(LanguageInfo info) {
        return info == null ? null : CODES.get(info);
    }

    /** {@code new LanguageInfo(code, region, name, bidirectional)}: the record lost the code, {@link #getCode} and {@link #setSelected} find it here. */
    public static LanguageInfo newLanguage(String code, String region, String name, boolean bidirectional) {
        LanguageInfo info = new LanguageInfo(region, name, bidirectional);
        if (code != null) CODES.put(info, code);
        return info;
    }

    /**
     * {@code LanguageManager.setSelected(LanguageInfo)}: takes the code since 1.19.4, the one a mod made the info with or the key it is listed under. An info
     * with neither (null for an unknown code) leaves the language as it is; 1.19.2 stored it and the next {@code getSelected()} answered it.
     */
    public static void setSelected(LanguageManager manager, LanguageInfo info) {
        String own = info == null ? null : CODES.get(info);
        if (own != null) {
            select(manager, own, info);
            return;
        }
        for (Map.Entry<String, LanguageInfo> e : manager.getLanguages().entrySet()) {
            if (e.getValue().equals(info)) {
                select(manager, e.getKey(), info);
                return;
            }
        }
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

    /** {@code LanguageInfo.getCode()}: the info no longer carries its code; it is the key it is listed under, or the one a mod made it with. */
    public static String getCode(LanguageInfo info) {
        String own = CODES.get(info);
        if (own != null) return own;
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

    private static net.minecraft.resources.Identifier[] parrotLocations;

    /**
     * {@code ParrotRenderer.PARROT_LOCATIONS} (forward/1.19.2/mc-fields.tsv): the textures indexed by parrot variant id in 1.19.2; since
     * 1.19.3 {@code ParrotRenderer.getVariantTexture(Parrot.Variant)} answers them. One array, as the 1.19.2 field was one.
     */
    public static net.minecraft.resources.Identifier[] parrotLocations() {
        var a = parrotLocations;
        if (a == null) {
            var variants = net.minecraft.world.entity.animal.parrot.Parrot.Variant.values();
            int size = 0;
            for (var v : variants) size = Math.max(size, v.getId() + 1);
            a = new net.minecraft.resources.Identifier[size];
            for (var v : variants) a[v.getId()] = net.minecraft.client.renderer.entity.ParrotRenderer.getVariantTexture(v);
            parrotLocations = a;
        }
        return a;
    }
}
