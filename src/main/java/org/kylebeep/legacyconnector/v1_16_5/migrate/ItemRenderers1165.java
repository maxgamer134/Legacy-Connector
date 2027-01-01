package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.model.ShieldModel;
import net.minecraft.client.model.TridentModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The item renderers mods up to 1.16.5 make themselves ({@code new ItemStackTileEntityRenderer()}, mostly of a class of their own). The constructor made the
 * shield's and the trident's model there, and a mod reads them as soon as it draws. Since 1.17 the game fills them only when its resources are loaded,
 * and only in its own renderer (a mod of 1.17 and newer registers its renderer for that itself). So a renderer made through the old constructor
 * ({@link #models}, a row of {@code mc-calls.tsv}) has its models from the start, and new ones, with the heads' models, after every load of the resources
 * (BlockEntityWithoutLevelRendererOldModels1165Mixin).
 */
public final class ItemRenderers1165 {
    private ItemRenderers1165() {}

    /** What the mixin adds to the game's renderer. */
    public interface Filled {
        void legacyconnector$models(ShieldModel shield, TridentModel trident);

        void legacyconnector$skulls(Map<?, ?> skulls);
    }

    /** The model set of a renderer made through the old constructor: today's set at the time it is asked. */
    public static final class Models extends EntityModelSet {
        private final Supplier<EntityModelSet> now;

        public Models(Supplier<EntityModelSet> now) {
            this.now = now;
        }

        @Override
        public ModelPart bakeLayer(ModelLayerLocation layer) {
            return now.get().bakeLayer(layer);
        }

        @Override
        public void onResourceManagerReload(ResourceManager manager) {}
    }

    private record Made(WeakReference<Filled> renderer, Models models) {}

    private static final List<Made> MADE = new ArrayList<>();
    /** The heads' models of the last load, null before the first. */
    private static Map<?, ?> skulls;

    /** The second argument of today's constructor for a mod that used the one without arguments. */
    public static EntityModelSet models() {
        return new Models(Render1165::entityModels);
    }

    /** The end of the renderer's constructor; a subclass's own fields are not there yet, so nothing of it is called. */
    public static void made(Filled renderer, EntityModelSet set) {
        if (!(set instanceof Models models)) return;
        fill(renderer, models);
        synchronized (MADE) {
            if (skulls != null) renderer.legacyconnector$skulls(skulls);
            MADE.removeIf(m -> m.renderer.get() == null);
            MADE.add(new Made(new WeakReference<>(renderer), models));
        }
    }

    /** The game's renderer took its models from newly loaded resources: the old ones get theirs. */
    public static void reloaded(EntityModelSet set, Map<?, ?> heads) {
        if (set instanceof Models) return;
        List<Made> made;
        synchronized (MADE) {
            skulls = heads;
            made = List.copyOf(MADE);
        }
        for (Made m : made) {
            Filled renderer = m.renderer.get();
            if (renderer == null) continue;
            fill(renderer, m.models);
            renderer.legacyconnector$skulls(heads);
        }
    }

    private static void fill(Filled renderer, Models models) {
        renderer.legacyconnector$models(new ShieldModel(models.bakeLayer(ModelLayers.SHIELD)), new TridentModel(models.bakeLayer(ModelLayers.TRIDENT)));
    }
}
