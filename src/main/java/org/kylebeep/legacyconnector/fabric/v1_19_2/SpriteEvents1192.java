package org.kylebeep.legacyconnector.fabric.v1_19_2;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_18_2.client.Client1182;

/** The events of {@link LegacySpriteRegistryCallback}, asked where the layer asks Forge mods of that time: when an atlas reads which sprites it holds. */
final class SpriteEvents1192 {
    private static final Map<Identifier, Event<LegacySpriteRegistryCallback>> EVENTS = new ConcurrentHashMap<>();

    static {
        Client1182.registerPreStitch(SpriteEvents1192::collect);
    }

    private SpriteEvents1192() {}

    static Event<LegacySpriteRegistryCallback> of(Identifier atlas) {
        return EVENTS.computeIfAbsent(atlas, k -> EventFactory.createArrayBacked(LegacySpriteRegistryCallback.class, listeners -> (texture, registry) -> {
            for (LegacySpriteRegistryCallback l : listeners) l.registerSprites(texture, registry);
        }));
    }

    static void collect(TextureAtlas atlas, Consumer<Identifier> names) {
        Event<LegacySpriteRegistryCallback> event = EVENTS.get(atlas.location());
        if (event != null) event.invoker().registerSprites(atlas, new LegacySpriteRegistry(new HashMap<>(), names));
    }
}
