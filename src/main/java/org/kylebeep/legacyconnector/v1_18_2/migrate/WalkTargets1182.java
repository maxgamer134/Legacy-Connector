package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.SetWalkTargetFromBlockMemory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The 1.18.2 behavior object of {@code SetWalkTargetFromBlockMemory} (see {@code SetWalkTargetFromBlockMemoryLegacy1182Mixin}): its fields, read by
 * mods' shadows through mc-calls $get$ rows, and the wrapper that runs the put-back {@code start} before 1.21.1's behavior.
 */
public final class WalkTargets1182 {
    private WalkTargets1182() {}

    private record Fields(MemoryModuleType<GlobalPos> memory, float speed, int closeEnough, int tooFar, int tooLongUnreachable) {}

    private static final Map<Object, Fields> FIELDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> PROCEED = new ThreadLocal<>();
    private static volatile MethodHandle start;

    public static OneShot<Villager> wrap(OneShot<Villager> behavior, MemoryModuleType<GlobalPos> memory, float speed, int closeEnough, int tooFar,
            int tooLongUnreachable) {
        Object legacy;
        try {
            legacy = SetWalkTargetFromBlockMemory.class.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return behavior;
        }
        FIELDS.put(legacy, new Fields(memory, speed, closeEnough, tooFar, tooLongUnreachable));
        return new OneShot<>() {
            @Override
            public boolean trigger(ServerLevel level, Villager villager, long time) {
                // 1.18.2 ran start after the behavior's memory checks passed (the 1.21.1 trigger only runs then too); a mod that cancels it keeps the
                // villager's walk target unset, and the behavior still counts as run
                if (!legacyStart(legacy, level, villager, time)) return true;
                return behavior.trigger(level, villager, time);
            }
        };
    }

    private static boolean legacyStart(Object legacy, ServerLevel level, Villager villager, long time) {
        PROCEED.set(Boolean.FALSE);
        try {
            startHandle().invoke(legacy, level, villager, time);
            return Boolean.TRUE.equals(PROCEED.get());
        } catch (Throwable t) {
            return true;   // the put-back is missing: 1.21.1's behavior alone, as without the layer
        } finally {
            PROCEED.remove();
        }
    }

    private static MethodHandle startHandle() throws ReflectiveOperationException {
        MethodHandle h = start;
        if (h == null) {
            Method m = SetWalkTargetFromBlockMemory.class.getDeclaredMethod("start", ServerLevel.class, Villager.class, long.class);
            m.setAccessible(true);
            start = h = MethodHandles.lookup().unreflect(m);
        }
        return h;
    }

    /** The put-back {@code start} ran to its end: no mod cancelled it. */
    public static void proceed(Object legacy) {
        PROCEED.set(Boolean.TRUE);
    }

    private static Fields fields(Object legacy) {
        Fields f = FIELDS.get(legacy);
        return f != null ? f : new Fields(MemoryModuleType.JOB_SITE, 1.0F, 1, 100, 1200);
    }

    public static MemoryModuleType<GlobalPos> memoryType(Object legacy) {
        return fields(legacy).memory();
    }

    public static float speedModifier(Object legacy) {
        return fields(legacy).speed();
    }

    public static int closeEnoughDist(Object legacy) {
        return fields(legacy).closeEnough();
    }

    public static int tooFarDistance(Object legacy) {
        return fields(legacy).tooFar();
    }

    public static int tooLongUnreachableDuration(Object legacy) {
        return fields(legacy).tooLongUnreachable();
    }
}
