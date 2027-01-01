package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IOwnedSpawner;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * Forge 36's {@code ForgeEventFactory} hooks whose arguments NeoForge changed (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}), and the install
 * of the Forge 36 events posted from NeoForge's ({@link #install}, with the layer's 1.20.1 runtime).
 */
public final class Events1165 {
    private Events1165() {}

    public static void install() {
        ProjectileImpact1165.install();
        PlaySoundAtEntity1165.install();
        EnteringChunk1165.install();
        org.kylebeep.legacyconnector.core.ChatLines.listen();
    }

    /**
     * {@code doSpecialSpawn(mob, level, x, y, z, spawner, reason)}: Forge 36's {@code LivingSpawnEvent.SpecialSpawn}, now NeoForge's
     * {@code FinalizeSpawnEvent}. True when it was cancelled: the caller then skips the mob's own spawn finalization.
     */
    public static boolean doSpecialSpawn(Mob mob, Level level, float x, float y, float z, BaseSpawner spawner, MobSpawnType type) {
        if (!(level instanceof ServerLevelAccessor server)) return false;
        FinalizeSpawnEvent event = new FinalizeSpawnEvent(mob, server, x, y, z, server.getCurrentDifficultyAt(mob.blockPosition()), type, null,
                spawner instanceof IOwnedSpawner owned ? owned.getOwner() : null);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    /** {@code canEntitySpawn(mob, level, x, y, z, spawner, reason)}: NeoForge's position check event, its result as Forge's. */
    public static Event$Result canEntitySpawn(Mob mob, LevelAccessor level, double x, double y, double z, BaseSpawner spawner, MobSpawnType type) {
        if (!(level instanceof ServerLevelAccessor server)) return Event$Result.DEFAULT;
        MobSpawnEvent.PositionCheck event = new MobSpawnEvent.PositionCheck(mob, server, type, spawner);
        NeoForge.EVENT_BUS.post(event);
        return switch (event.getResult()) {
            case SUCCEED -> Event$Result.ALLOW;
            case FAIL -> Event$Result.DENY;
            default -> Event$Result.DEFAULT;
        };
    }

    /** {@code canEntitySpawnSpawner(mob, level, x, y, z, spawner)}: the event's answer, else the mob's own spawn rules and room (Forge 36's default). */
    public static boolean canEntitySpawnSpawner(Mob mob, Level level, float x, float y, float z, BaseSpawner spawner) {
        Event$Result result = canEntitySpawn(mob, level, x, y, z, spawner, MobSpawnType.SPAWNER);
        if (result == Event$Result.DEFAULT) return mob.checkSpawnRules(level, MobSpawnType.SPAWNER) && mob.checkSpawnObstruction(level);
        return result == Event$Result.ALLOW;
    }

    /** {@code saplingGrowTree(level, random, pos)}: NeoForge's grow feature event; false when it was cancelled (Forge 36: denied). */
    public static boolean saplingGrowTree(LevelAccessor level, Random random, BlockPos pos) {
        return !EventHooks.fireBlockGrowFeature(level, Random1182.source(random), pos, null).isCanceled();
    }

    /**
     * {@code ForgeEventFactory.onPlaySoundAtEntity(entity, sound, category, volume, pitch)}: Forge 36 posted {@code PlaySoundAtEntityEvent} and returned
     * it, and the mod played what it ended with (or nothing when it was cancelled). NeoForge's own event is posted, which native listeners see and
     * from which the legacy event is posted to legacy listeners ({@link PlaySoundAtEntity1165}); the legacy event returned carries the result.
     * <p>
     * Forge 36's event only stored the entity, and vanilla itself passed none for a sound at a position ({@code Level.playSound(player, x, y, z, ..)}
     * without a player), so mods do too. NeoForge's event reads the entity's level: without an entity (or a sound) only the legacy event is posted.
     */
    public static PlaySoundAtEntity1165 onPlaySoundAtEntity(net.minecraft.world.entity.Entity entity, net.minecraft.sounds.SoundEvent sound,
            net.minecraft.sounds.SoundSource category, float volume, float pitch) {
        if (entity == null || sound == null) {
            PlaySoundAtEntity1165 legacy = new PlaySoundAtEntity1165(entity, sound, category, volume, pitch);
            NeoForge.EVENT_BUS.post(legacy);
            return legacy;
        }
        net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity event = EventHooks.onPlaySoundAtEntity(entity,
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), category, volume, pitch);
        PlaySoundAtEntity1165 result = new PlaySoundAtEntity1165(entity, event.getSound() == null ? null : event.getSound().value(), event.getSource(),
                volume, pitch);
        result.setVolume(event.getNewVolume());
        result.setPitch(event.getNewPitch());
        if (event.isCanceled()) result.setCanceled(true);
        return result;
    }

    /** {@code getItemBurnTime(stack, burnTime)}: the fuel burn time event with no recipe type (Forge 36 had none). */
    public static int getItemBurnTime(ItemStack stack, int burnTime) {
        return EventHooks.getItemBurnTime(stack, burnTime, null);
    }

    /** {@code onItemTooltip(stack, player, lines, flag)}: the tooltip event in the player's level. */
    public static ItemTooltipEvent onItemTooltip(ItemStack stack, Player player, List<Component> lines, TooltipFlag flag) {
        return EventHooks.onItemTooltip(stack, player, lines, flag, Item.TooltipContext.of(player == null ? null : player.level()));
    }

    /** {@code getPotentialSpawns(level, category, pos, spawns)}: the list form of NeoForge's weighted list. */
    public static List<MobSpawnSettings.SpawnerData> getPotentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos,
            List<MobSpawnSettings.SpawnerData> spawns) {
        return EventHooks.getPotentialSpawns(level, category, pos, WeightedRandomList.create(spawns)).unwrap();
    }

    /** {@code onEnderPearlLand(player, x, y, z, pearl, damage)}: NeoForge's form, with no hit (1.16 passed none). */
    public static EntityTeleportEvent.EnderPearl onEnderPearlLand(ServerPlayer player, double x, double y, double z, ThrownEnderpearl pearl, float damage) {
        return EventHooks.onEnderPearlLand(player, x, y, z, pearl, damage, null);
    }

    /** {@code onHoeUse(context)}: posts Forge 36's {@link UseHoeEvent1165}; -1 cancelled, 1 a mod tilled (the hoe takes a point of damage), 0 otherwise. */
    public static int onHoeUse(UseOnContext context) {
        UseHoeEvent1165 event = new UseHoeEvent1165(context);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) return -1;
        if (legacyconnector.v1_20_1.ForgeApi1201.storedResult(event) == Event$Result.ALLOW) {
            if (context.getPlayer() != null && !context.getLevel().isClientSide) {
                context.getItemInHand().hurtAndBreak(1, context.getPlayer(), LivingEntity.getSlotForHand(context.getHand()));
            }
            return 1;
        }
        return 0;
    }
}
