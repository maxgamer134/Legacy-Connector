package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_16_5.migrate.IRenderFactory1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.LateRenderers1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.RenderingRegistry1165;

/**
 * Forge 28's {@code RenderingRegistry.registerEntityRenderingHandler(Class, IRenderFactory)}: 1.14 kept entity renderers by entity class and asked the
 * superclasses for a class without one; 1.15 keeps them by entity type, and a type does not know its class before an entity exists. The factory is
 * bound to the type of the first entity of the class (or a subclass) that enters the client's level, before it is drawn.
 */
public final class ClassRenderers1144 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.14.4");

    private ClassRenderers1144() {}

    private static final Map<Class<?>, IRenderFactory1165<?>> BY_CLASS = new ConcurrentHashMap<>();
    private static final Set<EntityType<?>> SEEN = ConcurrentHashMap.newKeySet();
    private static boolean listening;

    public static synchronized void register(Class<?> entityClass, IRenderFactory1165<?> factory) {
        BY_CLASS.put(entityClass, factory);
        SEEN.clear();
        listen();
    }

    /** A renderer a mod put into the dispatcher's own map under the entity's class, without a factory. */
    private record Given(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) implements IRenderFactory1165<Entity> {
        @Override
        @SuppressWarnings("unchecked")
        public net.minecraft.client.renderer.entity.EntityRenderer<? super Entity> createRenderFor(net.minecraft.client.renderer.entity.EntityRenderDispatcher manager) {
            return (net.minecraft.client.renderer.entity.EntityRenderer<? super Entity>) renderer;
        }
    }

    /** {@code renderers.put(entityClass, renderer)}; the renderer a mod had put there before, or null. */
    public static net.minecraft.client.renderer.entity.EntityRenderer<?> give(Class<?> entityClass, net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) {
        var before = given(entityClass);
        register(entityClass, new Given(renderer));
        return before;
    }

    /** The renderer {@link #give} was called with for exactly that class, or null. */
    public static net.minecraft.client.renderer.entity.EntityRenderer<?> given(Class<?> entityClass) {
        return BY_CLASS.get(entityClass) instanceof Given g ? g.renderer() : null;
    }

    /** Whether a mod of that version found the renderer of an entity by its class: 1.15 keeps them by type and had none for a type without one. */
    static boolean byClass(String version) {
        return version.startsWith("1.14") || version.startsWith("1.13");
    }

    /** Whether the type is of such a mod. */
    public static boolean byClass(EntityType<?> type) {
        return byClass(LegacyCallers.registeredBy(EntityType.getKey(type).getNamespace()));
    }

    public static void nothingDrawn(java.util.List<String> types) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Legacy entities without a renderer (their mod registered none, often because its client"
                + " setup failed earlier in the log); they render nothing: {}", types);
    }

    /** Some entity types have no renderer: those of a mod of 1.13.2 or 1.14.4 get one when their first entity comes, also when no mod registered any by class. */
    public static void missing(java.util.Collection<EntityType<?>> types) {
        for (EntityType<?> type : types) {
            if (!byClass(type)) continue;
            listen();
            return;
        }
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, EntityJoinLevelEvent.class, ClassRenderers1144::joined);
    }

    private static final Map<Class<?>, EntityType<?>> TYPES = new ConcurrentHashMap<>();

    /** The type of the entities of exactly that class: the game's own by the declarations in {@code EntityType}, a mod's once one was in the client's level; or null. */
    static EntityType<?> typeOf(Class<?> entityClass) {
        if (!TYPES.containsKey(entityClass)) declared();
        return TYPES.get(entityClass);
    }

    /** {@code public static final EntityType<Pig> PIG}: the class is in the field's generic signature. */
    private static synchronized void declared() {
        if (TYPES.containsKey(net.minecraft.world.entity.animal.Pig.class)) return;
        for (java.lang.reflect.Field f : EntityType.class.getFields()) {
            if (f.getType() != EntityType.class || !(f.getGenericType() instanceof java.lang.reflect.ParameterizedType t)
                    || !(t.getActualTypeArguments()[0] instanceof Class<?> c)) continue;
            try {
                TYPES.putIfAbsent(c, (EntityType<?>) f.get(null));
            } catch (IllegalAccessException e) {
                // public fields only
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void joined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        if (!SEEN.add(entity.getType())) return;
        TYPES.put(entity.getClass(), entity.getType());
        IRenderFactory1165<?> factory = find(BY_CLASS, entity.getClass());
        if (factory != null) RenderingRegistry1165.registerEntityRenderingHandler((EntityType) entity.getType(), (IRenderFactory1165) factory);
        else if (byClass(LegacyCallers.writtenFor(entity.getClass()))) inherit(entity);
    }

    /**
     * A mod's entity without a renderer (a zombie subclass its mod registered none for): 1.14's {@code EntityRendererManager} went on to the superclass, so it
     * was drawn as the game's zombie. An entity with no such superclass stayed invisible.
     */
    private static void inherit(Entity entity) {
        EntityType<?> type = entity.getType();
        var now = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().renderers.get(type);
        if (now != null && now.getClass() != net.minecraft.client.renderer.entity.NoopRenderer.class) return;
        var provider = nearestOfTheGame(entity.getClass(), c -> Renderers1144.provider(typeOf(c)));
        if (provider == null) {
            nothingDrawn(java.util.List.of(EntityType.getKey(type).toString()));
            return;
        }
        LOG.info("Entity {} has no renderer of its own; it is drawn as its superclass, as in 1.14", EntityType.getKey(type));
        LateRenderers1165.bind(type, provider);
    }

    /** What {@code of} answers for the nearest superclass of the game's that has something; null when none has. */
    static <V> V nearestOfTheGame(Class<?> entityClass, java.util.function.Function<Class<?>, V> of) {
        for (Class<?> c = entityClass.getSuperclass(); c != null && c != Entity.class && c != Object.class; c = c.getSuperclass()) {
            V found = c.getName().startsWith("net.minecraft.") ? of.apply(c) : null;
            if (found != null) return found;
        }
        return null;
    }

    /**
     * The value of the class or of its nearest superclass that has one. A game class counts only for its own entities: a mod's zombie subclass of another
     * mod has its own type and renderer, which 1.14 found first.
     */
    static <V> V find(Map<Class<?>, V> byClass, Class<?> entityClass) {
        for (Class<?> c = entityClass; c != null && c != Object.class; c = c.getSuperclass()) {
            V found = byClass.get(c);
            if (found != null && (c == entityClass || !c.getName().startsWith("net.minecraft."))) return found;
        }
        return null;
    }
}
