package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Collection;
import java.util.function.IntSupplier;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Forge 25's {@code PlayerDropsEvent}: what a dead player drops, on the game bus, cancelled to drop nothing. Forge 28 removed it and posts
 * {@code LivingDropsEvent} for players too, so 1.13.2 mods that empty a player's extra slots (Curios) or put the drops in a grave (Corail Tombstone)
 * listened to a class that was gone. Posted from NeoForge's {@link LivingDropsEvent} with the same collection: what a handler adds or takes counts.
 *
 * <p>In Forge 25 this class was a {@code LivingDropsEvent} itself; here it is not one, or every listener of that event would get a player's death twice.
 * The player patch posted nothing with {@code keepInventory} on.</p>
 */
public class PlayerDrops1132 extends LivingEvent implements ICancellableEvent {
    private final Player player;
    private final DamageSource source;
    private final Collection<ItemEntity> drops;
    private final boolean recentlyHit;
    private final IntSupplier looting;

    public PlayerDrops1132(Player player, DamageSource source, Collection<ItemEntity> drops, boolean recentlyHit) {
        this(player, source, drops, recentlyHit, () -> ForgeApiTail1201.commonHooksLootingLevel(player, source.getEntity(), source));
    }

    PlayerDrops1132(Player player, DamageSource source, Collection<ItemEntity> drops, boolean recentlyHit, IntSupplier looting) {
        super(player);
        this.player = player;
        this.source = source;
        this.drops = drops;
        this.recentlyHit = recentlyHit;
        this.looting = looting;
    }

    public Player getEntityPlayer() {
        return player;
    }

    public LivingEntity getEntityLiving() {
        return player;
    }

    public DamageSource getSource() {
        return source;
    }

    public Collection<ItemEntity> getDrops() {
        return drops;
    }

    public int getLootingLevel() {
        return looting.getAsInt();
    }

    public boolean isRecentlyHit() {
        return recentlyHit;
    }

    /** Last of the listeners: the drops other mods added are in it, and a cancelled death asks nobody. */
    public static void onDrops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof Player player) || org.kylebeep.legacyconnector.core.OldRules.of(player.level()).get(GameRules.KEEP_INVENTORY)) return;
        relay(e, player, () -> ForgeApiTail1201.lootingLevel(e), event -> NeoForge.EVENT_BUS.post(event));
    }

    static void relay(LivingDropsEvent e, Player player, IntSupplier looting, java.util.function.Consumer<PlayerDrops1132> post) {
        PlayerDrops1132 event = new PlayerDrops1132(player, e.getSource(), e.getDrops(), e.isRecentlyHit(), looting);
        post.accept(event);
        if (event.isCanceled()) e.setCanceled(true);
    }
}
