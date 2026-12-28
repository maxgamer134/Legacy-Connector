package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.mob.*;
import legacyconnector.vb1_7_3.net.minecraft.entity.passive.*;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;

/**
 * A mob of the base game that original code builds itself ({@code new EntityCreeper(world)}) and spawns: the game's own mob of that kind
 * appears, with its native behaviour, at the place and with the motion the original object holds, and the object becomes its view. Only the
 * exact Beta classes: a mod's subclass is hosted with its own code.
 */
public final class VanillaMobsB173 {
    private static final Map<Class<?>,EntityType<? extends Mob>> TYPES=Map.ofEntries(
            Map.entry(CreeperEntity.class,EntityType.CREEPER),Map.entry(SkeletonEntity.class,EntityType.SKELETON),
            Map.entry(ZombieEntity.class,EntityType.ZOMBIE),Map.entry(PigZombieEntity.class,EntityType.ZOMBIFIED_PIGLIN),
            Map.entry(SpiderEntity.class,EntityType.SPIDER),Map.entry(GhastEntity.class,EntityType.GHAST),
            Map.entry(SlimeEntity.class,EntityType.SLIME),Map.entry(PigEntity.class,EntityType.PIG),
            Map.entry(SheepEntity.class,EntityType.SHEEP),Map.entry(CowEntity.class,EntityType.COW),
            Map.entry(ChickenEntity.class,EntityType.CHICKEN),Map.entry(SquidEntity.class,EntityType.SQUID),
            Map.entry(WolfEntity.class,EntityType.WOLF));
    private VanillaMobsB173(){}

    public static boolean handles(Class<?> type){return TYPES.containsKey(type);}
    public static EntityType<? extends Mob> typeOf(Class<?> type){return TYPES.get(type);}

    /** The health the constructor of that Beta class gives. */
    static int freshHealth(LivingEntity legacy){
        try{
            var fresh=(LivingEntity)legacy.getClass().getConstructor(World.class).newInstance(legacy.world);
            if(fresh instanceof SlimeEntity slime)slime.setSize(((SlimeEntity)legacy).getSize());
            return fresh.health;
        }catch(ReflectiveOperationException error){return legacy.health;}
    }

    public static boolean spawn(net.minecraft.world.level.Level level,LivingEntity legacy){
        if(!(level instanceof ServerLevel server)||legacy.mcc$modern!=null)return false;
        Mob mob=TYPES.get(legacy.getClass()).create(server, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        if(mob==null)return false;
        boolean added=false;
        try{
            // read what the original object says before it answers for the native mob
            int size=legacy instanceof SlimeEntity slime?slime.getSize():0;
            boolean charged=legacy instanceof CreeperEntity creeper&&creeper.isCharged();
            int wool=legacy instanceof SheepEntity sheep?sheep.getColor():0;boolean sheared=legacy instanceof SheepEntity sheep&&sheep.isSheared();
            boolean saddled=legacy instanceof PigEntity pig&&pig.isSaddled();
            var wolf=legacy instanceof WolfEntity view?view:null;
            boolean tamed=wolf!=null&&wolf.isTamed(),angry=wolf!=null&&wolf.isAngry(),sitting=wolf!=null&&wolf.isInSittingPose();
            int health=legacy.health;boolean healthSet=health!=freshHealth(legacy);
            mob.snapTo(legacy.x,legacy.y-legacy.standingEyeHeight,legacy.z,legacy.yaw,legacy.pitch);
            mob.setYHeadRot(legacy.yaw);mob.setYBodyRot(legacy.yaw);
            // the mob's own equipment (a skeleton's bow); what Beta's object decides itself follows after it
            finalizeSpawn(legacy.world==null?World.mcc$wrap(level):legacy.world,server,mob);
            if(mob instanceof net.minecraft.world.entity.monster.Slime slime)slime.setSize(size,true);
            if(mob instanceof net.minecraft.world.entity.animal.sheep.Sheep sheep){sheep.setColor(net.minecraft.world.item.DyeColor.byId(wool));sheep.setSheared(sheared);}
            if(charged&&mob instanceof net.minecraft.world.entity.monster.Creeper){
                var tag=new net.minecraft.nbt.CompoundTag();mob.addAdditionalSaveData(tag);tag.putBoolean("powered",true);mob.readAdditionalSaveData(tag);
            }
            if(saddled&&mob instanceof net.minecraft.world.entity.animal.pig.Pig pig)pig.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE),null);
            if(mob instanceof net.minecraft.world.entity.animal.wolf.Wolf dog){
                if(tamed){
                    dog.setTame(true,true);
                    var owner=server.getServer().getPlayerList().getPlayerByName(wolf.getOwnerName());
                    if(owner!=null)dog.setOwnerUUID(owner.getUUID());
                }
                if(sitting){dog.setOrderedToSit(true);dog.setInSittingPose(true);}
                if(angry)dog.startPersistentAngerTimer();
            }
            // the native mob's own health, unless original code chose one
            if(healthSet)mob.setHealth(health);
            mob.setDeltaMovement(legacy.velocityX,legacy.velocityY,legacy.velocityZ);
            if(legacy.fireTicks>0)mob.setRemainingFireTicks(legacy.fireTicks);
            legacy.mcc$modern=mob;
            added=World.mcc$wrap(level).mcc$spawnNative(mob);
            if(added){legacy.health=Math.round(mob.getHealth());EntityViewsB173.spawned(mob,legacy);}
            return added;
        }finally{if(!added){legacy.mcc$modern=null;mob.discard();}}
    }

    /**
     * What the spawn may read of the world. While a mod's generator runs this is the region being generated: the real level would answer a question about a
     * chunk that is not finished by waiting for it, and it waits for this very generator.
     */
    static net.minecraft.world.level.ServerLevelAccessor reads(World world,ServerLevel server){
        return world.mcc$access() instanceof net.minecraft.server.level.WorldGenRegion region?region:server;
    }

    private static void finalizeSpawn(World world,ServerLevel server,Mob mob){
        var access=reads(world,server);var at=mob.blockPosition();
        // a wolf reads the biome around it. Outside of the region nothing can be read: such a mob comes without the game's own equipment
        if(access instanceof net.minecraft.server.level.WorldGenRegion region)for(int dx=-8;dx<=8;dx+=16)for(int dz=-8;dz<=8;dz+=16)
            if(!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region,(at.getX()+dx)>>4,(at.getZ()+dz)>>4))return;
        net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(mob,access,access.getCurrentDifficultyAt(at),EntitySpawnReason.EVENT,group(mob));
        dropRiders(mob);
    }

    /** What Beta's mobs did not have: small zombies, and spiders with a potion effect. */
    static net.minecraft.world.entity.SpawnGroupData group(Mob mob){
        if(mob instanceof net.minecraft.world.entity.monster.zombie.Zombie)return new net.minecraft.world.entity.monster.zombie.Zombie.ZombieGroupData(false,false);
        if(mob instanceof net.minecraft.world.entity.monster.spider.Spider)return new net.minecraft.world.entity.monster.spider.Spider.SpiderEffectsGroupData();
        return null;
    }

    /** One spider in a hundred gets a skeleton from the game here. In Beta the natural spawner alone did that, never the spider a mod made. */
    static void dropRiders(Mob mob){
        // not stopRiding() first: a rider that is still in the world looks for a place to stand, in the live level, which waits for the chunk being
        // generated here. A removed one is taken off without that.
        for(var rider:java.util.List.copyOf(mob.getPassengers()))rider.discard();
    }
}
