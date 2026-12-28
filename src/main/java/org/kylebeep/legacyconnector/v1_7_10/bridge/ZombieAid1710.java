package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.ZombieEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.kylebeep.legacyconnector.core.entity.ZombieAid;

/** {@code ZombieEvent.SummonAidEvent} of 1.7.10 mods for the game's own zombies; a mod's zombie posts it from its legacy class. */
public final class ZombieAid1710 {
    private ZombieAid1710() {}

    public static ZombieAid.Answer ask(Zombie zombie, LivingEntity attacker, int x, int y, int z, double chance) {
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(ZombieEvent.SummonAidEvent.class)
                && !MinecraftForge.EVENT_BUS.mcc$hasListeners(ZombieEvent.class)) return null;
        if (!(EntityBridge.wrap(zombie) instanceof EntityZombie view)) return null;
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(zombie.level());
        EntityLivingBase target = EntityBridge.wrap(attacker) instanceof EntityLivingBase living ? living : null;
        var event = ForgeEventFactory.fireZombieSummonAid(view, world, x, y, z, target, chance);
        if (event.getResult() == Event.Result.DENY) return ZombieAid.Answer.DENY;
        if (event.getResult() != Event.Result.ALLOW) return null;
        EntityZombie custom = event.customSummonedAid;
        if (custom == null) return ZombieAid.Answer.ALLOW;
        // the mod's own helper (of any class) is placed by the legacy code; the game's then calls none
        EntityZombie.mcc$placeAid(world, view.getRNG(), custom, target, x, y, z);
        return ZombieAid.Answer.DENY;
    }
}
