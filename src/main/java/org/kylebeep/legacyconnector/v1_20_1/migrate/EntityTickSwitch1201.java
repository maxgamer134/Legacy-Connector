package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * Forge's per-entity tick switch, {@code IForgeEntity.canUpdate(boolean)} and {@code canUpdate()} (1.14 to 1.20.1): an entity switched off stays in its
 * level and is not ticked, on the server and on a client, alone or as a passenger, and the switch is saved with it ({@code CanUpdate}). Mods stop time
 * with it. NeoForge dropped the switch; its cancellable {@code EntityTickEvent.Pre} stands at the same places. Mods also override both methods, so a
 * translated class's own ones are asked first.
 */
public final class EntityTickSwitch1201 {
    /** Implemented on every entity by {@code EntityForgeCapsMixin}: the stored switch. */
    public interface Holder {
        boolean legacyconnector$canUpdate();

        void legacyconnector$canUpdate(boolean value);
    }

    private static final String NAME = "canUpdate", TAG = "CanUpdate";
    private static final MethodType GET = MethodType.methodType(boolean.class), SET = MethodType.methodType(void.class, boolean.class);

    private static final ClassValue<MethodHandle> OWN_GET = own(GET, LegacyCallers::fromTranslatedJar);
    private static final ClassValue<MethodHandle> OWN_SET = own(SET, LegacyCallers::fromTranslatedJar);

    private EntityTickSwitch1201() {}

    /** A type's own method when a class that passes {@code mods} declares it (a modern mod's method of that name means something else), else null. */
    static ClassValue<MethodHandle> own(MethodType desc, Predicate<Class<?>> mods) {
        return new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(Class<?> type) {
                OwnMethods.Found f = OwnMethods.find(type, NAME, desc);
                return f != null && mods.test(f.declaredBy()) ? f.handle().asType(desc.insertParameterTypes(0, Object.class)) : null;
            }
        };
    }

    /** {@code entity.canUpdate()}. */
    public static boolean get(Entity entity) {
        return get(entity, (Holder) entity, OWN_GET);
    }

    /** {@code entity.canUpdate(value)}. */
    public static void set(Entity entity, boolean value) {
        set(entity, (Holder) entity, value, OWN_SET);
    }

    static boolean get(Object self, Holder stored, ClassValue<MethodHandle> own) {
        String caller = SuperCalls.consume(self, NAME + "()Z");
        try {
            // a super call: the next override above the caller, or Forge's own body
            MethodHandle h = caller == null ? own.get(self.getClass()) : SuperCalls.superMethod(self, caller, NAME, GET);
            if (h == null) return stored.legacyconnector$canUpdate();
            return caller == null ? (boolean) h.invokeExact(self) : (boolean) h.invokeExact();
        } catch (Throwable t) {
            throw GapSneaky.sneaky(t);
        }
    }

    static void set(Object self, Holder stored, boolean value, ClassValue<MethodHandle> own) {
        String caller = SuperCalls.consume(self, NAME + "(Z)V");
        try {
            MethodHandle h = caller == null ? own.get(self.getClass()) : SuperCalls.superMethod(self, caller, NAME, SET);
            if (h == null) stored.legacyconnector$canUpdate(value);
            else if (caller == null) h.invokeExact(self, value);
            else h.invokeExact(value);
        } catch (Throwable t) {
            throw GapSneaky.sneaky(t);
        }
    }

    /** Before every other listener: Forge asked the switch before the entity's tick, so nothing of a stopped entity's tick is reported to mods. */
    public static void onTick(EntityTickEvent.Pre e) {
        if (!get(e.getEntity())) e.setCanceled(true);
    }

    /** Forge wrote the switch with every entity; only the answer that differs from the default is written here. */
    public static void save(Holder stored, CompoundTag tag) {
        if (!stored.legacyconnector$canUpdate()) tag.putBoolean(TAG, false);
    }

    /** Forge read it before the capabilities, whose own loading may switch the entity on again. */
    public static void load(Entity entity, CompoundTag tag) {
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag, TAG, Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) set(entity, tag.getBooleanOr(TAG, false));
    }

    private static final class GapSneaky {
        @SuppressWarnings("unchecked")
        private static <E extends Throwable> RuntimeException sneaky(Throwable t) throws E {
            throw (E) t;
        }
    }
}
