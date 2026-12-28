package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * {@code EntityRenderDispatcher.playerRenderers} as a mixin of 1.17 to 1.20.1 shadows it: keyed by the skin model's name ("default", "slim"), where 1.21.1
 * keys it by {@link PlayerSkin.Model}. A mod that adds its player layer at the end of a reload asked for "default", got null and stopped the reload.
 * Unmodifiable, as {@code EntityRenderers.createPlayerRenderers} built it then (an ImmutableMap, new with every reload).
 */
public final class SkinMapView1201 {
    private SkinMapView1201() {}

    /** The renderers by name, with those the mods added by a name of their own ({@link NamedPlayerRenderers}). */
    public static Map<String, Object> of(Map<?, ?> real) {
        if (real == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : real.entrySet()) out.put(e.getKey() instanceof PlayerSkin.Model m ? m.id() : String.valueOf(e.getKey()), e.getValue());
        out.putAll(NamedPlayerRenderers.all());
        return Collections.unmodifiableMap(out);
    }
}
