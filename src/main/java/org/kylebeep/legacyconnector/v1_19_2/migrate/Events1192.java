package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/**
 * Forge 1.19.2 events that Forge 1.20 replaced, for the members that have no same-named counterpart (rows in {@code forward/1.19.2/mc-calls.tsv}).
 * {@code LivingSpawnEvent.CheckSpawn} is {@code MobSpawnEvent.PositionCheck} now (the check whether a mob may spawn at a position, with the same
 * ALLOW/DENY result), {@code SpecialSpawn} is {@code FinalizeSpawnEvent} and {@code AllowDespawn} is {@code MobDespawnEvent} (mc-classes.tsv).
 */
public final class Events1192 {
    private Events1192() {
    }

    /** {@code PlayLevelSoundEvent.getSound()}: the sound itself; 1.20.5 hands its holder (null stays null: a cancelled or emptied sound). */
    public static net.minecraft.sounds.SoundEvent sound(net.neoforged.neoforge.event.PlayLevelSoundEvent event) {
        var holder = event.getSound();
        return holder == null ? null : holder.value();
    }

    /** {@code CheckSpawn.isSpawner()}: the spawn comes from a spawner block or minecart. */
    public static boolean isSpawner(MobSpawnEvent.PositionCheck event) {
        return event.getSpawner() != null;
    }

    /**
     * {@code new CheckSpawn(mob, level, x, y, z, spawner, reason)}: a mod that asks the other mods whether its own spawn may happen. The position is the mob's
     * own (PositionCheck reads it from the mob, which the 1.19.2 callers had placed there); a level that is not a server level has no spawn checks.
     */
    public static MobSpawnEvent.PositionCheck newPositionCheck(Mob mob, LevelAccessor level, double x, double y, double z, BaseSpawner spawner, EntitySpawnReason reason) {
        ServerLevelAccessor server = level instanceof ServerLevelAccessor s ? s : mob.level() instanceof ServerLevelAccessor s2 ? s2 : null;
        if (server == null) throw new IllegalArgumentException("a spawn check needs a server level, got " + level);
        return new MobSpawnEvent.PositionCheck(mob, server, reason, spawner);
    }

    /**
     * {@code ForgeEventFactory.doSpecialSpawn(mob, level, x, y, z, spawner, reason)}: Forge 1.19.2 posted {@code SpecialSpawn} (now
     * {@code FinalizeSpawnEvent}) and answered whether it was cancelled; the caller finalized the mob itself when it was not. Only the event is posted
     * here too (NeoForge finalizes in {@code EventHooks.finalizeMobSpawn}, which this does not call), so nothing is finalized twice. A level that is
     * no server level posts nothing, as the spawn event needs one.
     */
    public static boolean doSpecialSpawn(Mob mob, LevelAccessor level, float x, float y, float z, BaseSpawner spawner, EntitySpawnReason reason) {
        if (!(level instanceof ServerLevelAccessor server)) return false;
        net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event = new net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent(mob, server, x, y, z,
                server.getCurrentDifficultyAt(mob.blockPosition()), reason, null,
                spawner instanceof net.neoforged.neoforge.common.extensions.IOwnedSpawner owned ? owned.getOwner() : null);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    /** {@code PlayLevelSoundEvent.setSound(sound)}: 1.20.5 takes its holder (null: no sound). */
    public static void setSound(net.neoforged.neoforge.event.PlayLevelSoundEvent event, net.minecraft.sounds.SoundEvent sound) {
        event.setSound(sound == null ? null : net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound));
    }
}
