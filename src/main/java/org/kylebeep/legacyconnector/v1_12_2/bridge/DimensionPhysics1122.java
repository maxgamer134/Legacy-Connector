package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Method;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.kylebeep.legacyconnector.core.DimensionGravity;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gravity of a legacy dimension whose provider names a reduction ({@code getGravity()}, the {@code IGalacticraftWorldProvider} method). The mod's coremod put
 * hooks in place of the gravity numbers, and those hooks are replayed ({@code CoremodSites1122.GRAVITY_LIVING}, {@code GRAVITY_ITEM}): then nothing is done here, or the
 * reduction would count twice. Only where no such hook could be bound is the provider asked. Fall damage and the sounds of a vacuum are the mod's own event
 * handlers' work and are not touched.
 */
public final class DimensionPhysics1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Physics1122");
    private static final net.minecraft.resources.ResourceLocation MODIFIER = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "dimension_gravity_1122");
    private static final ClassValue<Methods> METHODS = new ClassValue<>() {
        @Override
        protected Methods computeValue(Class<?> type) {
            return new Methods(Declared.openMethod(type, "getGravity"), Declared.openMethod(type, "getFallDamageModifier"), Declared.openMethod(type, "getSoundVolReductionAmount"));
        }
    };

    private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private record Methods(Method gravity, Method fall, Method sound) {}

    private DimensionPhysics1122() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((EntityJoinLevelEvent e) -> joined(e.getEntity(), e.getLevel()));
        // a player changing dimension keeps the entity
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) -> joined(e.getEntity(), e.getEntity().level()));
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) -> joined(e.getEntity(), e.getEntity().level()));
        // items have no gravity attribute: where no hook stands for their 0.04, the weaker gravity is given back after their tick
        gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item)) return;
            if (item.onGround() || item.isNoGravity() || item.isInWater() || item.isInLava()) return;
            Float reduction = reductionCached(item.level());
            if (reduction == null || reduction <= 0.0F || CoremodSites1122.GRAVITY_ITEM.active() || !coremods()) return;
            item.setDeltaMovement(item.getDeltaMovement().add(0.0D, DimensionGravity.givenToItem(reduction), 0.0D));
        });
    }

    /** An entity is in the level: called on the join event, and by the way in that has none ({@code World.mcc$addWithoutEvent}). */
    public static void joined(net.minecraft.world.entity.Entity entity, Level level) {
        if (!(entity instanceof LivingEntity living) || level.isClientSide) return; // the client gets the attribute from the server
        DimensionGravity.restoreBase(living, l -> number(l, Methods::gravity));
        Float reduction = CoremodSites1122.GRAVITY_LIVING.active() || !coremods() ? null : number(level, Methods::gravity);
        DimensionGravity.apply(living, MODIFIER, reduction);
        if (reduction != null && LOGGED.add(level.dimension().location().toString())) {
            LOG.info("Gravity in {} is {} (provider reduction {})", level.dimension().location(), DimensionGravity.living(reduction), reduction);
        }
    }

    /** Without any coremod nothing changed gravity in the original either, whatever a provider says. */
    private static boolean coremods() {
        return org.kylebeep.legacyconnector.core.flags.Flags.COREMOD_HOOKS.get() != null;
    }

    private static Level cachedLevel;
    private static long cachedTick = Long.MIN_VALUE;
    private static Float cachedReduction;

    static {
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(DimensionPhysics1122::forget);
    }

    /** The level asked last leads to its whole server: it is not kept once it is unloaded. */
    static synchronized void forget(net.minecraft.world.level.LevelAccessor level) {
        if (cachedLevel == level) cachedLevel = null;
    }

    /** The provider's gravity reduction of the level, asked once per level and tick (items tick by the hundred). */
    private static synchronized Float reductionCached(Level level) {
        long tick = level.getGameTime();
        if (level != cachedLevel || tick != cachedTick) {
            cachedLevel = level;
            cachedTick = tick;
            cachedReduction = number(level, Methods::gravity);
        }
        return cachedReduction;
    }

    /** One line for logs: what the dimension's provider says about gravity, fall damage and sound. */
    public static String describe(Level level) {
        return "gravity reduction " + number(level, Methods::gravity) + ", fall " + number(level, Methods::fall) + ", sound " + number(level, Methods::sound);
    }

    private static Float number(Level level, java.util.function.Function<Methods, Method> pick) {
        if (level == null || org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(level.dimension().location()) == null) return null;
        try {
            Object provider = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(WorldBridge1122.wrap(level));
            if (provider == null) return null;
            Method m = pick.apply(METHODS.get(provider.getClass()));
            if (m == null) return null;
            Object value = m.invoke(provider);
            return value instanceof Number n ? n.floatValue() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }
}
