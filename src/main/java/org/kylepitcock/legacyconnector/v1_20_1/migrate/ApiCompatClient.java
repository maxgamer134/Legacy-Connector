package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;

/** The client-only half of {@link ApiCompat} (a separate class so that a dedicated server never needs the client classes to verify the common helpers). */
public final class ApiCompatClient {
    private ApiCompatClient() {}

    /** {@code ModelEvent.RegisterGeometryLoaders.register(String, loader)}: the loader's name is in the namespace of the registering mod. */
    public static void registerGeometryLoader(ModelEvent.RegisterGeometryLoaders event, String name, IGeometryLoader<?> loader) {
        event.register(ResourceLocation.fromNamespaceAndPath(ModLoadingContext.get().getActiveNamespace(), name), loader);
    }

    /**
     * {@code ModelEvent.RegisterAdditional.register(ResourceLocation)}, reached through a method reference ({@code event::register}); direct calls take
     * the Forge tail. Both answer as {@link ModelLocationCompat#registerAdditional}: a legacy {@code ns:path#inventory} side-loads {@code ns:item/path}
     * (1.20.1 read that file), a plain location is a standalone model.
     */
    public static void registerAdditionalModel(ModelEvent.RegisterAdditional event, ResourceLocation model) {
        ModelLocationCompat.registerAdditional(event, model);
    }

    /** {@code RenderLevelStageEvent.getPartialTick()}: the float of the render partial tick. */
    public static float partialTick(RenderLevelStageEvent event) {
        DeltaTracker tracker = event.getPartialTick();
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /** The float partial tick of a 1.21.1 {@code DeltaTracker} (library callbacks that took the float in 1.20.1). */
    public static float deltaPartial(DeltaTracker tracker) {
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /** {@code ModelManager.getModel(ResourceLocation)}: standalone models are looked up by {@code ModelResourceLocation.standalone}. */
    public static net.minecraft.client.resources.model.BakedModel getModel(net.minecraft.client.resources.model.ModelManager manager, ResourceLocation id) {
        return manager.getModel(ModelResourceLocation.standalone(id));
    }

    /** {@code Item.getRenderPropertiesInternal()}: the client extensions the item's {@code initializeClient} registered, null when it registered none. */
    public static Object itemRenderProperties(net.minecraft.world.item.Item item) {
        var ext = net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(item);
        return ext == net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.DEFAULT ? null : ext;
    }

    /** {@code Block.getRenderPropertiesInternal()}, likewise. */
    public static Object blockRenderProperties(net.minecraft.world.level.block.Block block) {
        var ext = net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions.of(block);
        return ext == net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions.DEFAULT ? null : ext;
    }

    /** 1.20.1 {@code Minecraft.isConnectedToRealms()}: gone in 1.21.1, the connected server's {@code ServerData} knows whether it is a Realm. */
    public static boolean isConnectedToRealms(net.minecraft.client.Minecraft mc) {
        var server = mc.getCurrentServer();
        return server != null && server.isRealm();
    }
}
