package org.kylebeep.legacyconnector.v1_7_10.bridge;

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
 * hooks in place of the gravity numbers, and those hooks are replayed ({@code CoremodSites.GRAVITY_LIVING}, {@code GRAVITY_ITEM}): then nothing is done here, or the
 * reduction would count twice. Only where no such hook could be bound is the provider asked. Fall damage and the sounds of a vacuum are the mod's own event
 * handlers' work and are not touched.
 */
public final class DimensionPhysics1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Physics");
    private static final net.minecraft.resources.ResourceLocation MODIFIER = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "dimension_gravity_1710");
    private static final ClassValue<Methods> METHODS = new ClassValue<>() {
        @Override
        protected Methods computeValue(Class<?> type) {
            return new Methods(Declared.openMethod(type, "getGravity"), Declared.openMethod(type, "getFallDamageModifier"), Declared.openMethod(type, "getSoundVolReductionAmount"));
        }
    };

    private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private record Methods(Method gravity, Method fall, Method sound) {}

    private DimensionPhysics1710() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((EntityJoinLevelEvent e) -> joined(e.getEntity(), e.getLevel()));
        // a player changing dimension keeps the entity
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) -> joined(e.getEntity(), e.getEntity().level()));
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) -> joined(e.getEntity(), e.getEntity().level()));
    }

    static void joined(net.minecraft.world.entity.Entity entity, Level level) {
        if (!(entity instanceof LivingEntity living) || level.isClientSide) return; // the client gets the attribute from the server
        DimensionGravity.restoreBase(living, l -> number(l, Methods::gravity));
        Float reduction = CoremodSites.GRAVITY_LIVING.active() || !coremods() ? null : number(level, Methods::gravity);
        DimensionGravity.apply(living, MODIFIER, reduction);
        if (reduction != null && LOGGED.add(level.dimension().location().toString())) {
            LOG.info("Gravity in {} is {} (provider reduction {})", level.dimension().location(), DimensionGravity.living(reduction), reduction);
        }
    }

    /** Without any coremod nothing changed gravity in the original either, whatever a provider says. */
    private static boolean coremods() {
        return org.kylebeep.legacyconnector.core.flags.Flags.COREMOD_HOOKS.get() != null;
    }

    /** One line for logs: what the dimension's provider says about gravity, fall damage and sound. */
    public static String describe(Level level) {
        return "gravity reduction " + number(level, Methods::gravity) + ", fall " + number(level, Methods::fall) + ", sound " + number(level, Methods::sound);
    }

    private static Float number(Level level, java.util.function.Function<Methods, Method> pick) {
        if (level == null) return null;
        try {
            Object provider = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level));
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
