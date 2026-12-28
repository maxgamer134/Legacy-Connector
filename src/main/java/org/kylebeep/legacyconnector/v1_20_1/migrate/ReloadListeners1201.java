package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;

/**
 * {@code ReloadableResourceManager.registerReloadListener} called by a translated mod. Forge 1.16 to 1.20 mods often registered their client
 * loaders on the game's resource manager from {@code FMLClientSetupEvent}, which runs on a resource-reload worker thread while the first reload
 * runs; two such calls at once can corrupt the manager's listener list (ModernFix reports it as "registerReloadListener called on wrong thread").
 * Off the render thread while a reload runs, the registration is handed to the game thread, which is where it happened in effect before (the
 * listener joins the next reload either way, since the running one has already taken its list). Before the first reload, from a mod's constructor
 * (NeoForge constructs mods on loading workers before the game starts its initial reload), the listener is added at once, as Forge did: it must
 * join that initial reload, which a hand-off to the game thread would miss (the game thread runs its queue only after the reload has started).
 * The manager's list is a copy-on-write list ({@code ReloadableResourceManagerConcurrentMixin}), so adding from a worker is safe.
 */
public final class ReloadListeners1201 {
    private ReloadListeners1201() {}

    public static void register(ReloadableResourceManager manager, PreparableReloadListener listener) {
        if (CLIENT && Client.offRenderThread()) {
            Client.later(() -> manager.registerReloadListener(listener));
            return;
        }
        manager.registerReloadListener(listener);
    }

    private static final boolean CLIENT = client();

    private static boolean client() {
        try {
            return net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.CLIENT;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Client classes, loaded only on the client. */
    private static final class Client {
        /** Off the render thread while a resource reload runs (its loading overlay is up from the start of the initial reload). */
        static boolean offRenderThread() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null && !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() && mc.getOverlay() != null;
        }

        static void later(Runnable task) {
            net.minecraft.client.Minecraft.getInstance().execute(task);
        }
    }
}
