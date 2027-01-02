package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation;

/** Fabric API 1.16's model appender: what it names is asked for as extra models, an inventory model location as its item model file. */
class FabricModelsTest {
    @Test
    void theAppendersModelsBecomeExtraModels() {
        List<LegacyExtraModelProvider> registered = new ArrayList<>();
        LegacyModelLoadingRegistry registry = registered::add;
        registry.registerAppender((manager, out) -> {
            out.accept(new LegacyModelResourceLocation("mod", "gear", "inventory"));
            out.accept(ResourceLocation.fromNamespaceAndPath("mod", "block/machine_part"));
        });
        assertEquals(1, registered.size());
        List<Object> added = new ArrayList<>();
        var context = (ModelLoadingPlugin.Context) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ModelLoadingPlugin.Context.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("addModels") && args[0] instanceof Collection<?> ids) added.addAll(ids);
                    return null;
                });
        FabricModels.extraModels(registered.get(0), null, context);
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("mod", "item/gear"), ResourceLocation.fromNamespaceAndPath("mod", "block/machine_part")), added);
    }
}
