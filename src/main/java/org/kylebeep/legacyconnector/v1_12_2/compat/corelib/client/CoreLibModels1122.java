package org.kylebeep.legacyconnector.v1_12_2.compat.corelib.client;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (keyed by mod id {@code supermartijn642corelib}; remove when mods' Mixins run on Forge's model loader).
 * SuperMartijn642's CoreLib adds the model files its mods name (the rings of Wireless Chargers and of Wormhole's ender generator) to
 * {@code ModelLoader} with a Mixin into {@code setupModelRegistry}. Mixins cannot apply there, so the list is asked for as that Mixin does.
 */
public final class CoreLibModels1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models1122");
    private static final String MOD = "supermartijn642corelib";

    private CoreLibModels1122() {}

    /** The model files, none without the library. */
    public static List<ResourceLocation> files() {
        var mod = LegacyMods.byLegacyId(MOD);
        if (mod == null || mod.instance == null || !"1.12.2".equals(mod.version)) return List.of();
        try {
            return of(Class.forName("com.supermartijn642.core.registry.ClientRegistrationHandler", true, mod.instance.getClass().getClassLoader()));
        } catch (InvocationTargetException e) {
            LOG.error("CoreLib's list of models failed", e.getCause());
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.error("CoreLib's list of models is unusable: {}", e.toString());
        }
        return List.of();
    }

    public static List<ResourceLocation> of(Class<?> handler) throws ReflectiveOperationException {
        List<ResourceLocation> files = new ArrayList<>();
        Consumer<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> models = model -> files.add(model.mcc$modern());
        handler.getMethod("registerAllSpecialModels", Consumer.class).invoke(null, models);
        return files;
    }
}
