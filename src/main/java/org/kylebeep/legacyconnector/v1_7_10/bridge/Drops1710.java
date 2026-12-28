package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingDropsEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDropsEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;

/** What a dying creature drops, told to 1.7.10 mods: a player's as {@code PlayerDropsEvent}, which a {@code LivingDropsEvent} listener gets too. */
public final class Drops1710 {
    private Drops1710() {}

    /** {@code EntityLivingBase.onDeath}: the looting level counts only when a player is behind the damage. */
    public static int looting(DamageSource source) {
        return source != null && source.getEntity() instanceof Player killer && EntityBridge.wrap(killer) instanceof EntityPlayer player
                ? EnchantmentHelper.getLootingModifier(player) : 0;
    }

    static void onDrops(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        EventBus bus = MinecraftForge.EVENT_BUS;
        boolean player = e.getEntity() instanceof Player;
        if (!org.kylebeep.legacyconnector.core.EventRules.postsDrops(player,
                org.kylebeep.legacyconnector.core.OldRules.of(e.getEntity().level()).get(GameRules.KEEP_INVENTORY), e.getEntity().isSpectator())) return;
        if (!bus.mcc$hasListeners(player ? PlayerDropsEvent.class : LivingDropsEvent.class)) return;
        if (!(EntityBridge.wrap(e.getEntity()) instanceof EntityLivingBase dying)) return;
        ArrayList<EntityItem> drops = new ArrayList<>();
        for (var item : e.getDrops()) if (EntityBridge.wrap(item) instanceof EntityItem legacyItem) drops.add(legacyItem);
        var source = EventBridge1710.legacySource(e.getSource());
        LivingDropsEvent legacy;
        if (player) {
            if (!(dying instanceof EntityPlayer p)) return;
            legacy = new PlayerDropsEvent(p, source, drops, e.isRecentlyHit());
        } else {
            int looting = looting(e.getSource());
            legacy = new LivingDropsEvent(dying, source, drops, looting, e.isRecentlyHit(), special(e, dying, looting));
        }
        if (bus.post(legacy)) {
            e.setCanceled(true);
            return;
        }
        // listeners may have removed drops or added their own: the modern list becomes what the legacy list holds
        e.getDrops().clear();
        for (EntityItem item : legacy.drops) {
            if (item != null && item.mcc$entity() instanceof ItemEntity modern) e.getDrops().add(modern);
        }
    }

    /**
     * The roll for the rare drop: a legacy mob's own one, made while it dropped its loot. The game's mobs decide on theirs in their loot tables,
     * so they get a roll of the same range that is not tied to what they dropped; 0 when 1.7.10 rolled none.
     */
    private static int special(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e, EntityLivingBase dying, int looting) {
        var modern = e.getEntity();
        if (modern instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost) return dying.mcc$specialDrop;
        if (!e.isRecentlyHit() || modern.isBaby() || !org.kylebeep.legacyconnector.core.OldRules.of(modern.level()).get(GameRules.MOB_DROPS)) return 0;
        return modern.getRandom().nextInt(200) - looting;
    }
}
