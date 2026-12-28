package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.DeltaTracker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;

/** The client-only half of {@link ApiCompat} (a separate class so that a dedicated server never needs the client classes to verify the common helpers). */
public final class ApiCompatClient {
    private ApiCompatClient() {}

    /** {@code ModelEvent.RegisterGeometryLoaders.register(String, loader)}: the loader's name is in the namespace of the registering mod. */
    public static void registerGeometryLoader(ModelEvent.RegisterGeometryLoaders event, String name, IGeometryLoader<?> loader) {
        event.register(Identifier.fromNamespaceAndPath(legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name), loader);
    }

    /**
     * {@code ModelEvent.RegisterAdditional.register(Identifier)}, reached through a method reference ({@code event::register}); direct calls take
     * the Forge tail. Both answer as {@link ModelLocationCompat#registerAdditional}: a legacy {@code ns:path#inventory} side-loads {@code ns:item/path}
     * (1.20.1 read that file), a plain location is a standalone model.
     */
    public static void registerAdditionalModel(ModelEvent.RegisterAdditional event, Identifier model) {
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

    /** {@code ModelManager.getModel(Identifier)}: standalone models are looked up by {@code ModelResourceLocation.standalone}. */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel getModel(net.minecraft.client.resources.model.ModelManager manager, Identifier id) {
        return manager.getModel(ModelResourceLocation.standalone(id));
    }

    /** {@code Item.getRenderPropertiesInternal()}: the client extensions the item's {@code initializeClient} registered, null when it registered none. */
    public static Object itemRenderProperties(net.minecraft.world.item.Item item) {
        var ext = net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(item);
        return ext == net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.DEFAULT ? null : ext;
    }

    /**
     * A write of Forge 1.20.1's {@code Item.renderProperties} (the item's client extensions, which Forge's {@code initializeClient} consumer set and a mod's
     * mixin on {@code Item} may set later, at client setup): NeoForge 1.21.1 keeps an item's client extensions in {@code ClientExtensionsManager}'s map,
     * which {@code IClientItemExtensions.of(item)} reads, so the value goes there (null takes the item's entry out).
     */
    public static void setItemRenderProperties(net.minecraft.world.item.Item item, Object properties) {
        java.util.Map<net.minecraft.world.item.Item, Object> map = itemExtensions();
        if (map == null) return;
        if (properties == null) map.remove(item);
        else if (properties instanceof net.neoforged.neoforge.client.extensions.common.IClientItemExtensions) map.put(item, properties);
    }

    private static volatile java.util.Map<net.minecraft.world.item.Item, Object> itemExtensions;

    @SuppressWarnings("unchecked")
    private static java.util.Map<net.minecraft.world.item.Item, Object> itemExtensions() {
        java.util.Map<net.minecraft.world.item.Item, Object> map = itemExtensions;
        if (map != null) return map;
        try {
            java.lang.reflect.Field f = net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager.class.getDeclaredField("ITEM_EXTENSIONS");
            f.setAccessible(true);
            return itemExtensions = (java.util.Map<net.minecraft.world.item.Item, Object>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("NeoForge's item client extensions map is not reachable: Item.renderProperties writes are dropped", e);
            return null;
        }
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
