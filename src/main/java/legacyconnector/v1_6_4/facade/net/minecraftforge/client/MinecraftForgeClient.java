package legacyconnector.v1_6_4.facade.net.minecraftforge.client;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.item.Item;

/** Facade of the 1.7.10 shim's {@code MinecraftForgeClient} for 1.6.4 mods: registrations keyed by item id. See {@code Hierarchy.facadeOf}. */
public final class MinecraftForgeClient {
    private MinecraftForgeClient() {}

    public static void registerItemRenderer(int itemId, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer renderer) {
        Item item = Ids.item(itemId);
        if (item == null) return;
        String version = renderer == null ? null : Ids.versionOf(renderer.getClass());
        legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(item, renderer);
        legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$heldForms(item, "1.4.7".equals(version), "1.5.2".equals(version));
    }

    /** Forge 1.4.7: the handler of a sheet and sub id ({@code ForgeHooksClient.bindTexture(sheet, id)}); see {@code ForgeHooksClient.mcc$renderContext}. */
    public static void registerRenderContextHandler(String texture, int subId, legacyconnector.v1_6_4.net.minecraftforge.client.IRenderContextHandler handler) {
        legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$renderContext(texture, subId,
                handler == null ? null : handler::beforeRenderContext, handler == null ? null : handler::afterRenderContext);
    }
}
