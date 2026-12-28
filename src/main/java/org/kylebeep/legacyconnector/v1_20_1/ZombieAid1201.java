package org.kylebeep.legacyconnector.v1_20_1;

import java.lang.reflect.Field;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ZombieEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ZombieEvent$SummonAidEvent;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Forge 1.16-1.20's {@code ZombieEvent.SummonAidEvent}, which NeoForge 1.21.1 dropped: {@code ZombieSummonAid1201Mixin} posts the legacy event where
 * Forge 47's {@code Zombie.hurt} did (the server, after the attacker is known, before the reinforcement roll) and reads its answer as Forge did:
 * DENY ends the hurt without reinforcements, ALLOW summons one whatever the difficulty, chance and game rule say (the listener's own zombie if it
 * set one), DEFAULT leaves the vanilla roll. Posted only while a legacy listener exists, so a game without one runs the vanilla code unchanged.
 */
public final class ZombieAid1201 {
    private ZombieAid1201() {}

    /** The posted event, or null when no legacy listener exists. */
    public static ZombieEvent$SummonAidEvent post(Zombie zombie, Level level, int x, int y, int z, LivingEntity attacker, double chance) {
        if (!Listeners.any(NeoForge.EVENT_BUS, ZombieEvent$SummonAidEvent.class, ZombieEvent.class)) return null;
        ZombieEvent$SummonAidEvent event = new ZombieEvent$SummonAidEvent(zombie, level, x, y, z, attacker, chance);
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    public static boolean deny(Object event) {
        return event != null && ForgeApi1201.eventGetResult(event) == Event$Result.DENY;
    }

    public static boolean allow(Object event) {
        return event != null && ForgeApi1201.eventGetResult(event) == Event$Result.ALLOW;
    }

    /** The zombie to place: the listener's own when it allowed the summon and set one (Forge 47), else the game's. */
    public static Zombie aid(Object event, Zombie vanilla) {
        if (allow(event) && ((ZombieEvent$SummonAidEvent) event).getCustomSummonedAid() != null) {
            return ((ZombieEvent$SummonAidEvent) event).getCustomSummonedAid();
        }
        return vanilla;
    }

    /**
     * Whether a bus has a listener for any of the given event classes. NeoForge's bus does not say; its per-class listener lists are read once by
     * reflection. When that fails (a changed bus), the answer is yes: posting an event nothing native can name changes nothing for native mods.
     */
    public static final class Listeners {
        private static final Field LISTS = field();

        private Listeners() {}

        private static Field field() {
            try {
                Field f = Class.forName("net.neoforged.bus.EventBus").getDeclaredField("listenerLists");
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        public static boolean any(IEventBus bus, Class<?>... types) {
            if (LISTS == null) return true;
            try {
                Object lists = LISTS.get(bus);
                java.lang.reflect.Method get = Declared.publicMethod(lists.getClass(), "get", Object.class);
                for (Class<?> type : types) {
                    Object list = get.invoke(lists, type);
                    if (list != null && ((Object[]) Declared.publicMethod(list.getClass(), "getListeners").invoke(list)).length > 0) return true;
                }
                return false;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return true;
            }
        }
    }
}
