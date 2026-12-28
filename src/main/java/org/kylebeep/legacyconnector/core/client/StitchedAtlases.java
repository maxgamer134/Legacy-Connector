package org.kylebeep.legacyconnector.core.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

/**
 * The texture atlases as they were last stitched, for every legacy layer.
 *
 * <p>{@code ModelManager.getAtlas} throws ("getAtlasTexture called too early!") until the first resource reload has finished, but
 * the atlases are stitched, and {@code TextureAtlasStitchedEvent} fires, inside that reload. Legacy code run from the stitch (1.7.10's
 * {@code TextureStitchEvent.Post}: mods derive sub-icons from their icons' UVs there) asked the model manager for every UV, paid
 * for a thrown exception per call (tens of seconds on the loading screen with connected-texture mods) and got no UVs at all. Each
 * atlas is recorded here as it is stitched (highest priority, before any layer's own listener) and handed out from then on.</p>
 */
public final class StitchedAtlases {
    private static final Map<Identifier, TextureAtlas> STITCHED = new ConcurrentHashMap<>();
    /** The model manager refused before any atlas was stitched: asking again throws again until one is. */
    private static volatile boolean tooEarly;

    private StitchedAtlases() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(EventPriority.HIGHEST, (TextureAtlasStitchedEvent e) -> {
            STITCHED.put(e.getAtlas().location(), e.getAtlas());
            tooEarly = false;
            AtlasSprites.invalidate();
        });
    }

    /** The atlas at {@code location} (the one last stitched, else the model manager's), or null while none exists. Never throws. */
    public static TextureAtlas get(Identifier location) {
        TextureAtlas atlas = STITCHED.get(location);
        if (atlas != null || tooEarly) return atlas;
        try {
            var models = Minecraft.getInstance().getModelManager();
            return models == null ? null : models.getAtlas(location);
        } catch (RuntimeException e) {
            tooEarly = true;
            return null;
        }
    }

    /** The block atlas, see {@link #get}. */
    public static TextureAtlas blocks() {
        return get(InventoryMenu.BLOCK_ATLAS);
    }
}
