package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * What a living thing of 1.7.10 knows of itself while no entity of the game stands behind it: one made without a world, or in a world a mod made itself.
 * It goes over to the game's entity when there is one.
 */
public final class LivingWithoutHost1710 {
    public float health, absorption, lastDamage;
    public float yawHead, prevYawHead, bodyYaw, prevBodyYaw, swingProgress, prevSwingProgress;
    public int arrows, recentlyHit, swingTicks, hurtTime, maxHurtTime, deathTime;
    /** Whether the head was turned; the head of one that was only placed looks where its body does. */
    public boolean headTurned;
    public boolean swinging;
    /** What it holds, then boots to helmet. */
    public final ItemStack[] gear = new ItemStack[5];
    /** By the effect's number, in the order 1.7.10 kept them. */
    public final Map<Integer, PotionEffect> effects = new HashMap<>();
    /** Effects 1.7.10 has no number for. */
    public final List<MobEffectInstance> others = new ArrayList<>();
}
