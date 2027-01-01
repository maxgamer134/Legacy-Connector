package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.kylebeep.legacyconnector.v1_14_4.migrate.ClassRenderers1144;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Renderers1144;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's {@code EntityRenderDispatcher.renderers}: a mutable map filled when the game started, so a mod went through it at client setup and added its
 * layers to every mob. Since 1.17 the renderers are built by the resource reload, after client setup, and again by each later one; the field is an empty
 * immutable map until then. The mod gets this view: before the first build each type answers a renderer built early from the type's own provider, and
 * the layers added to it move onto the game's renderer after every build. The early renderer then takes over the game renderer's model, since a layer
 * asks the renderer it was made with for the model it follows.
 */
public final class EntityRenderers1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    /** A renderer built before the game's own; {@code own}: the layers its constructor added. {@code renderer} is null when it could not be built. */
    private record Early(Object provider, EntityRenderer<?> renderer, int own) {}

    private static final Map<EntityType<?>, Early> EARLY = new LinkedHashMap<>();
    /** The game's private fields, looked up on first use: no static initialiser of a helper may touch a game class. */
    private static final Map<String, java.util.Optional<Field>> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    private EntityRenderers1165() {}

    public static void install(IEventBus modBus) {
        // first: 1.16 mods' layers were there before the listeners of an event 1.16 did not have
        modBus.addListener(EventPriority.HIGHEST, EntityRenderers1165::moveLayers);
        KeptRenderers1165.install(modBus);
    }

    /** The {@code renderers} field of a 1.16 mod's dispatcher. */
    public static Map<Object, EntityRenderer<?>> renderers(EntityRenderDispatcher dispatcher) {
        return new View(dispatcher);
    }

    /** {@link #renderers} for a mixin of the dispatcher, whose own class stands for it until it is applied. */
    public static Map<Object, EntityRenderer<?>> ofDispatcher(Object dispatcher) {
        return new View((EntityRenderDispatcher) dispatcher);
    }

    /** Its keys are entity types; 1.13.2 and 1.14.4 had the entities' classes there, which {@link ClassRenderers1144} binds to types. */
    private static final class View extends AbstractMap<Object, EntityRenderer<?>> {
        private final EntityRenderDispatcher dispatcher;

        View(EntityRenderDispatcher dispatcher) {
            this.dispatcher = dispatcher;
        }

        private boolean built() {
            return !dispatcher.renderers.isEmpty();
        }

        @Override
        public EntityRenderer<?> get(Object key) {
            if (key instanceof Class<?> c) {
                EntityRenderer<?> put = ClassRenderers1144.given(c);
                return put != null ? put : Renderers1144.getRenderer(dispatcher, c);
            }
            if (built()) return dispatcher.renderers.get(key);
            return key instanceof EntityType<?> type ? early(dispatcher, type) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public EntityRenderer<?> put(Object key, EntityRenderer<?> renderer) {
            if (key instanceof Class<?> c) return ClassRenderers1144.give(c, renderer);
            EntityType<?> type = (EntityType<?>) key;
            EntityRenderer<?> before = get(type);
            Renderers1165.register(dispatcher, type, renderer);
            return before;
        }

        @Override
        public Set<Entry<Object, EntityRenderer<?>>> entrySet() {
            if (built()) return Collections.<Object, EntityRenderer<?>>unmodifiableMap(dispatcher.renderers).entrySet();
            Map<Object, EntityRenderer<?>> out = new LinkedHashMap<>();
            for (EntityType<?> type : new ArrayList<>(providers().keySet())) {
                EntityRenderer<?> r = early(dispatcher, type);
                if (r != null) out.put(type, r);
            }
            return Collections.unmodifiableMap(out).entrySet();
        }
    }

    /** The renderer a client setup is given before the first build: layers added to it move onto the game's renderer. */
    public static synchronized EntityRenderer<?> early(EntityRenderDispatcher dispatcher, EntityType<?> type) {
        EntityRendererProvider<?> provider = providers().get(type);
        if (provider == null) return null;
        Early known = EARLY.get(type);
        if (known != null && known.provider() == provider) return known.renderer();
        EntityRenderer<?> renderer = null;
        try {
            renderer = provider.create(Render1165.entityContext(dispatcher));
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No early renderer of {} for a 1.16 mod's client setup: {}", type, e.toString());
        }
        EARLY.put(type, new Early(provider, renderer, renderer instanceof LivingEntityRenderer<?, ?> living ? layers(living).size() : 0));
        return renderer;
    }

    private static synchronized void moveLayers(EntityRenderersEvent.AddLayers event) {
        for (Map.Entry<EntityType<?>, Early> e : EARLY.entrySet()) {
            if (!(e.getValue().renderer() instanceof LivingEntityRenderer<?, ?> early)) continue;
            // one instance for both (a 1.16 factory's, KeptRenderers1165, or Renderers1165.register) has its layers already
            if (!(event.getRenderer(e.getKey()) instanceof LivingEntityRenderer<?, ?> game) || game == early) continue;
            if (!addMissing(layers(early), e.getValue().own(), layers(game))) continue;
            try {
                Field model = field(LivingEntityRenderer.class, "model");
                if (model != null) model.set(early, game.getModel());
            } catch (IllegalAccessException | RuntimeException ex) {
                LOG.debug("The layers mods added to {} keep an early model: {}", e.getKey(), ex.toString());
            }
        }
    }

    /** Adds the entries of {@code from} after its first {@code own} ones to {@code to}; false when there are none. */
    static <T> boolean addMissing(List<T> from, int own, List<T> to) {
        if (from.size() <= own) return false;
        for (T added : from.subList(own, from.size())) if (!to.contains(added)) to.add(added);
        return true;
    }

    @SuppressWarnings("unchecked")
    private static Map<EntityType<?>, EntityRendererProvider<?>> providers() {
        try {
            Field providers = field(EntityRenderers.class, "PROVIDERS");
            if (providers != null) return (Map<EntityType<?>, EntityRendererProvider<?>>) providers.get(null);
        } catch (IllegalAccessException | RuntimeException e) {
            LOG.debug("The entity renderer providers cannot be read: {}", e.toString());
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    static List<Object> layers(LivingEntityRenderer<?, ?> renderer) {
        try {
            Field layers = field(LivingEntityRenderer.class, "layers");
            if (layers != null) return (List<Object>) layers.get(renderer);
        } catch (IllegalAccessException | RuntimeException e) {
            LOG.debug("The layers of {} cannot be read: {}", renderer, e.toString());
        }
        return new ArrayList<>();
    }

    private static Field field(Class<?> owner, String name) {
        return FIELDS.computeIfAbsent(name, n -> java.util.Optional.ofNullable(find(owner, n))).orElse(null);
    }

    private static Field find(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("{}.{} is not there: layers 1.16 mods add to mobs at client setup are lost", owner.getSimpleName(), name);
            return null;
        }
    }
}
