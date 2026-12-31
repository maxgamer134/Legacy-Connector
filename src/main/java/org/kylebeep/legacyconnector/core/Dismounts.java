package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * {@code EntityLivingBase.dismountEntity}, where the old game asked it: on the server, once a rider has left a vehicle, instead of the game's own placing. 1.12.2
 * asked every living entity, 1.7.10 only players (other riders were put on top of the vehicle by the entity itself).
 */
public final class Dismounts {
    private Dismounts() {}

    /** Whether the class of a mod answers where {@code rider} stands after leaving {@code vehicle}; it has placed the rider then. */
    public static boolean answered(LivingEntity rider, Entity vehicle) {
        return LegacyMods.hasFamily("1.12.2") && by1122(rider, vehicle) || rider instanceof Player && LegacyMods.hasFamily("1.7.10") && by1710(rider, vehicle);
    }

    public static boolean by1122(LivingEntity rider, Entity vehicle) {
        var own = rider instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host ? host.mcc$legacy()
                : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.existing(rider);
        if (!(own instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(
                living.getClass(), "dismountEntity", legacyconnector.v1_12_2.net.minecraft.entity.Entity.class)) return false;
        living.dismountEntity(org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(vehicle));
        return true;
    }

    public static boolean by1710(LivingEntity rider, Entity vehicle) {
        if (!(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.existing(rider) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living)
                || !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(living.getClass(), "dismountEntity", legacyconnector.v1_7_10.net.minecraft.entity.Entity.class)) return false;
        living.dismountEntity(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(vehicle));
        return true;
    }
}
