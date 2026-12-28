package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's {@code EntityRenderDispatcher.playerRenderers} (MCP {@code skinMap}): a mutable map of the player renderers by skin name ("default",
 * "slim") that lived for the whole game, so a mod replaced the player renderer by putting its own into it in a setup event. 1.21.1 keeps an
 * immutable map keyed by {@code PlayerSkin.Model}, built again on every resource reload (empty before the first). The mod gets this view: reads
 * answer the renderer in use (a stand-in that keeps layers before the game built any, {@code PendingSkinRenderersClient}), and a renderer a mod puts
 * in replaces the game's for that skin after every reload, as it did for the rest of a 1.16 game. Layers other mods' {@code AddLayers} listeners add
 * to the game's renderer move onto the replacement, so they still draw.
 */
public final class SkinRenderers1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    /** The renderers mods put in, by skin name; null value = removed (1.16 then had no renderer for that skin). */
    private static final Map<String, EntityRenderer<? extends Player>> REPLACED = new LinkedHashMap<>();
    /** Per reload: how many layers the game's renderer had before the {@code AddLayers} listeners ran. */
    private static final Map<Object, Integer> BUILT_LAYERS = new HashMap<>();
    private static Field playerRenderers;
    private static boolean warned;

    private SkinRenderers1165() {}

    public static void install(IEventBus modBus) {
        modBus.addListener(EventPriority.HIGHEST, SkinRenderers1165::noteBuilt);
        modBus.addListener(EventPriority.LOWEST, SkinRenderers1165::applyReplacements);
    }

    /** The {@code playerRenderers} field of a 1.16 mod's dispatcher. */
    public static Map<String, EntityRenderer<? extends Player>> playerRenderers(EntityRenderDispatcher dispatcher) {
        return new View(dispatcher);
    }

    static String name(PlayerSkin.Model model) {
        return model == PlayerSkin.Model.SLIM ? "slim" : "default";
    }

    static PlayerSkin.Model model(String name) {
        return "slim".equals(name) ? PlayerSkin.Model.SLIM : "default".equals(name) ? PlayerSkin.Model.WIDE : null;
    }

    /** The renderer the game uses for a skin name now (stand-ins before the first build), ignoring the mods' replacements. */
    private static EntityRenderer<? extends Player> game(EntityRenderDispatcher dispatcher, String name) {
        if (dispatcher == null) return null;
        Map<PlayerSkin.Model, EntityRenderer<? extends Player>> built = dispatcher.getPlayerRenderers();
        if (built.isEmpty()) return org.kylebeep.legacyconnector.v1_20_1.migrate.PendingSkinRenderersClient.skinMap().get(name);
        PlayerSkin.Model model = model(name);
        return model == null ? null : built.get(model);
    }

    private static synchronized EntityRenderer<? extends Player> current(EntityRenderDispatcher dispatcher, String name) {
        if (REPLACED.containsKey(name)) return REPLACED.get(name);
        return game(dispatcher, name);
    }

    private static synchronized EntityRenderer<? extends Player> replaceRenderer(EntityRenderDispatcher dispatcher, String name, EntityRenderer<? extends Player> renderer) {
        EntityRenderer<? extends Player> before = current(dispatcher, name);
        REPLACED.put(name, renderer);
        if (renderer != null && dispatcher != null && !dispatcher.getPlayerRenderers().isEmpty()) install(dispatcher);
        return before;
    }

    /** A view of the renderers by skin name, the 1.16 field's contents. */
    private static final class View extends AbstractMap<String, EntityRenderer<? extends Player>> {
        private final EntityRenderDispatcher dispatcher;

        View(EntityRenderDispatcher dispatcher) {
            this.dispatcher = dispatcher;
        }

        @Override
        public EntityRenderer<? extends Player> get(Object key) {
            return key instanceof String name ? current(dispatcher, name) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public EntityRenderer<? extends Player> put(String key, EntityRenderer<? extends Player> value) {
            return replaceRenderer(dispatcher, key, value);
        }

        @Override
        public EntityRenderer<? extends Player> remove(Object key) {
            return key instanceof String name ? replaceRenderer(dispatcher, name, null) : null;
        }

        @Override
        public Set<Entry<String, EntityRenderer<? extends Player>>> entrySet() {
            Set<String> names = new LinkedHashSet<>(List.of("default", "slim"));
            synchronized (SkinRenderers1165.class) {
                names.addAll(REPLACED.keySet());
            }
            Map<String, EntityRenderer<? extends Player>> out = new LinkedHashMap<>();
            for (String name : names) {
                EntityRenderer<? extends Player> r = current(dispatcher, name);
                if (r != null) out.put(name, r);
            }
            return java.util.Collections.unmodifiableMap(out).entrySet();
        }
    }

    private static synchronized void noteBuilt(EntityRenderersEvent.AddLayers event) {
        BUILT_LAYERS.clear();
        for (PlayerSkin.Model model : event.getSkins()) {
            if (event.getSkin(model) instanceof LivingEntityRenderer<?, ?> living) BUILT_LAYERS.put(living, layers(living).size());
        }
    }

    /** After the other listeners: the mods' renderers take the place of the game's, with the layers those listeners added. */
    private static synchronized void applyReplacements(EntityRenderersEvent.AddLayers event) {
        if (REPLACED.isEmpty()) return;
        for (PlayerSkin.Model model : event.getSkins()) {
            EntityRenderer<? extends Player> own = REPLACED.get(name(model));
            if (own == null || !(event.getSkin(model) instanceof LivingEntityRenderer<?, ?> built) || own == built) continue;
            if (!(own instanceof LivingEntityRenderer<?, ?> living)) continue;
            List<Object> from = layers(built);
            List<Object> to = layers(living);
            Integer before = BUILT_LAYERS.get(built);
            for (int i = before == null ? from.size() : before; i < from.size(); i++) {
                if (!to.contains(from.get(i))) to.add(from.get(i));
            }
        }
        install(gameDispatcher());
    }

    /** Puts the replacements into the dispatcher's map. */
    private static void install(EntityRenderDispatcher dispatcher) {
        if (dispatcher == null) return;
        Map<PlayerSkin.Model, EntityRenderer<? extends Player>> built = dispatcher.getPlayerRenderers();
        Map<PlayerSkin.Model, EntityRenderer<? extends Player>> next = new LinkedHashMap<>(built);
        boolean changed = false;
        for (Map.Entry<String, EntityRenderer<? extends Player>> e : REPLACED.entrySet()) {
            PlayerSkin.Model model = model(e.getKey());
            if (model == null || e.getValue() == null || next.get(model) == e.getValue()) continue;
            next.put(model, e.getValue());
            changed = true;
        }
        if (!changed) return;
        try {
            if (playerRenderers == null) {
                Field f = EntityRenderDispatcher.class.getDeclaredField("playerRenderers");
                f.setAccessible(true);
                playerRenderers = f;
            }
            playerRenderers.set(dispatcher, java.util.Collections.unmodifiableMap(next));
            org.kylebeep.legacyconnector.client.LiveRenderers.playersChanged();
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                LOG.warn("Could not put a mod's player renderer in place: {}", e.toString());
            }
        }
    }

    private static Field layersField;

    /** {@code LivingEntityRenderer.layers} (protected); an empty list when it cannot be read. */
    @SuppressWarnings("unchecked")
    private static List<Object> layers(LivingEntityRenderer<?, ?> renderer) {
        try {
            if (layersField == null) {
                Field f = LivingEntityRenderer.class.getDeclaredField("layers");
                f.setAccessible(true);
                layersField = f;
            }
            Object list = layersField.get(renderer);
            return list instanceof List<?> l ? (List<Object>) l : new java.util.ArrayList<>();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new java.util.ArrayList<>();
        }
    }

    /** The game's dispatcher, or null without a game (unit tests). */
    private static EntityRenderDispatcher gameDispatcher() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null ? null : mc.getEntityRenderDispatcher();
    }
}
