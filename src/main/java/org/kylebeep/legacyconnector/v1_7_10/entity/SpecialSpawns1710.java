package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import org.kylebeep.legacyconnector.core.SpawnAsk;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Forge's {@code LivingSpawnEvent.SpecialSpawn}: the natural spawner has made a mob and is about to set it up; mods give it gear or a rider here, or cancel to
 * keep the game's own set-up away. 1.7.10 posted it when the mob was in the world already; the modern spawner sets a mob up first and adds it afterwards.
 */
public final class SpecialSpawns1710 {
    private SpecialSpawns1710() {}

    public static void announce(FinalizeSpawnEvent e) {
        if (!SpawnAsk.special1710(e.getSpawnType()) || !MinecraftForge.EVENT_BUS.mcc$hasListeners(LivingSpawnEvent.SpecialSpawn.class)) return;
        if (!(EntityBridge.wrap(e.getEntity()) instanceof EntityLivingBase mob)) return;
        var event = new LivingSpawnEvent.SpecialSpawn(mob, World.mcc$wrap(e.getLevel()), (float) e.getX(), (float) e.getY(), (float) e.getZ());
        if (MinecraftForge.EVENT_BUS.post(event)) e.setCanceled(true);
    }
}
