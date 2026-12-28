package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.v1_16_5.client.KeptRenderers1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36's {@code net.minecraftforge.fml.client.registry.RenderingRegistry} (removed in Forge 37; the loader renames it to this class): an entity renderer
 * factory taking the dispatcher becomes a 1.17+ provider in vanilla's {@code EntityRenderers}, the dispatcher taken from the provider context. The factory
 * is called once, as in Forge 36, and its renderer kept across resource reloads ({@link KeptRenderers1165}).
 * Failures in a legacy renderer factory are logged once and replaced with a no-op renderer so they never abort {@code EntityRenderDispatcher}'s reload.
 * A handler registered after the dispatcher built its renderers also goes into the live dispatcher ({@link LateRenderers1165}).
 */
public final class RenderingRegistry1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    /** Forge 36's instance, which mods reach through an accessor mixin ({@code INSTANCE}) to read the factories registered so far. */
    private static final RenderingRegistry1165 INSTANCE = new RenderingRegistry1165();

    /** Forge 36's {@code entityRenderers}: each entity type's factory as the mod registered it, the last one per type. */
    private final java.util.Map<EntityType<?>, IRenderFactory1165<?>> entityRenderers = new ConcurrentHashMap<>();

    private RenderingRegistry1165() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends Entity> void registerEntityRenderingHandler(EntityType<T> type, IRenderFactory1165<? super T> factory) {
        INSTANCE.entityRenderers.put(type, factory);
        KeptRenderers1165.Slot<EntityRenderer> kept = new KeptRenderers1165.Slot<>();
        EntityRendererProvider<Entity> provider = context -> {
            try {
                EntityRenderer renderer = kept.get(() -> (EntityRenderer) factory.createRenderFor(context.getEntityRenderDispatcher()));
                if (renderer != null) {
                    KeptRenderers1165.handedOut(renderer);
                    return renderer;
                }
            } catch (Throwable t) {
                String key = type + ":" + t.getClass().getName();
                if (LOGGED.add(key)) {
                    LOG.error("Legacy 1.16.5 entity renderer factory for {} failed; using empty fallback so resource reload can finish", type, t);
                }
            }
            return new NoopEntityRenderer(context);
        };
        legacyconnector.v1_20_1.ForgeApiTailClient1201.registerEntityProvider(type, provider);
        LateRenderers1165.entity(type, provider);
    }

    private static final class NoopEntityRenderer extends EntityRenderer<Entity> {
        private static final Identifier MISSING = Identifier.withDefaultNamespace("missingno");

        NoopEntityRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public Identifier getTextureLocation(Entity entity) {
            return MISSING;
        }
    }
}
