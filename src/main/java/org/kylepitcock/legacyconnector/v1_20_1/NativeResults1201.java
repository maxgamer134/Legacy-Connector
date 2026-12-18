package org.kylepitcock.legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSpawnPhantomsEvent;

/**
 * Forge 1.20.1's {@code @HasResult} events whose NeoForge 1.21.1 counterpart has its own result enum ({@code SUCCEED/DEFAULT/FAIL},
 * {@code APPLY/DEFAULT/DO_NOT_APPLY}, {@code ALLOW/DEFAULT/DENY}). A translated mod's {@code setResult(Event.Result)} is stored per event
 * ({@code ForgeApi1201.eventSetResult}); this class turns the stored value into the event's own enum after the mods' handlers ran
 * ({@link #apply}, from a LOWEST listener) and answers {@code getResult()} from the native value when the mods stored nothing.
 */
public final class NativeResults1201 {
    private NativeResults1201() {}

    /** The Forge result of the native event's current value, or null for an event this class does not know. */
    public static Event$Result read(Object event) {
        if (event instanceof MobSpawnEvent.PositionCheck e) return spawn(e.getResult());
        if (event instanceof MobSpawnEvent.SpawnPlacementCheck e) return placement(e.getResult());
        if (event instanceof MobDespawnEvent e) return switch (e.getResult()) {
            case ALLOW -> Event$Result.ALLOW;
            case DENY -> Event$Result.DENY;
            default -> Event$Result.DEFAULT;
        };
        if (event instanceof MobEffectEvent.Applicable e) return switch (e.getResult()) {
            case APPLY -> Event$Result.ALLOW;
            case DO_NOT_APPLY -> Event$Result.DENY;
            default -> Event$Result.DEFAULT;
        };
        if (event instanceof PlayerSpawnPhantomsEvent e) return switch (e.getResult()) {
            case ALLOW -> Event$Result.ALLOW;
            case DENY -> Event$Result.DENY;
            default -> Event$Result.DEFAULT;
        };
        return null;
    }

    private static Event$Result spawn(MobSpawnEvent.PositionCheck.Result r) {
        return r == MobSpawnEvent.PositionCheck.Result.SUCCEED ? Event$Result.ALLOW : r == MobSpawnEvent.PositionCheck.Result.FAIL ? Event$Result.DENY : Event$Result.DEFAULT;
    }

    private static Event$Result placement(MobSpawnEvent.SpawnPlacementCheck.Result r) {
        return r == MobSpawnEvent.SpawnPlacementCheck.Result.SUCCEED ? Event$Result.ALLOW : r == MobSpawnEvent.SpawnPlacementCheck.Result.FAIL ? Event$Result.DENY : Event$Result.DEFAULT;
    }

    /**
     * Whether Forge 1.19.2/1.20.1 posted its despawn check for this mob: {@code Mob.checkDespawn} removed a mob that despawns in peaceful first, and
     * asked only about mobs that are neither persistence-required nor kept by their own rule. NeoForge posts {@code MobDespawnEvent} for every mob before
     * those checks, so a legacy ALLOW would discard a name-tagged mob and a legacy DENY would keep a mob peaceful removes: such answers are not applied.
     */
    static boolean forgeAskedAbout(net.minecraft.world.entity.Mob mob) {
        if (mob.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL && despawnsInPeaceful(mob)) return false;
        return !mob.isPersistenceRequired() && !mob.requiresCustomPersistence();
    }

    private static final java.lang.invoke.MethodHandle DESPAWN_IN_PEACEFUL = peacefulHandle();

    private static java.lang.invoke.MethodHandle peacefulHandle() {
        try {
            var m = net.minecraft.world.entity.Mob.class.getDeclaredMethod("shouldDespawnInPeaceful");
            m.setAccessible(true);
            return java.lang.invoke.MethodHandles.lookup().unreflect(m);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code Mob.shouldDespawnInPeaceful()} (protected; a mob class's own override answers). */
    private static boolean despawnsInPeaceful(net.minecraft.world.entity.Mob mob) {
        if (DESPAWN_IN_PEACEFUL == null) return false;
        try {
            return (boolean) DESPAWN_IN_PEACEFUL.invoke(mob);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Copies the result a mod stored with Forge's {@code setResult} into the native event; DEFAULT (or nothing stored) leaves the native value. */
    public static void apply(Object event) {
        Event$Result r = legacyconnector.v1_20_1.ForgeApi1201.storedResult(event);
        if (r == null || r == Event$Result.DEFAULT) return;
        if (event instanceof MobDespawnEvent e && !forgeAskedAbout(e.getEntity())) return;
        boolean allow = r == Event$Result.ALLOW;
        if (event instanceof MobSpawnEvent.PositionCheck e) e.setResult(allow ? MobSpawnEvent.PositionCheck.Result.SUCCEED : MobSpawnEvent.PositionCheck.Result.FAIL);
        else if (event instanceof MobSpawnEvent.SpawnPlacementCheck e) e.setResult(allow ? MobSpawnEvent.SpawnPlacementCheck.Result.SUCCEED : MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        else if (event instanceof MobDespawnEvent e) e.setResult(allow ? MobDespawnEvent.Result.ALLOW : MobDespawnEvent.Result.DENY);
        else if (event instanceof MobEffectEvent.Applicable e) e.setResult(allow ? MobEffectEvent.Applicable.Result.APPLY : MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        else if (event instanceof PlayerSpawnPhantomsEvent e) e.setResult(allow ? PlayerSpawnPhantomsEvent.Result.ALLOW : PlayerSpawnPhantomsEvent.Result.DENY);
    }
}
