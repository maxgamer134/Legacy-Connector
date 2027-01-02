package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.world.entity.EntityType;

/** 1.13's mobs were made with the world alone ({@code new Chicken(world)}); the game's constructors take the type too (rows of forward/1.13.2/mc-calls.tsv). */
public final class MobTypes1132 {
    private MobTypes1132() {}

    public static EntityType<net.minecraft.world.entity.animal.Chicken> chicken() { return EntityType.CHICKEN; }
    public static EntityType<net.minecraft.world.entity.animal.Pig> pig() { return EntityType.PIG; }
    public static EntityType<net.minecraft.world.entity.animal.Sheep> sheep() { return EntityType.SHEEP; }
    public static EntityType<net.minecraft.world.entity.animal.Wolf> wolf() { return EntityType.WOLF; }
    public static EntityType<net.minecraft.world.entity.animal.Squid> squid() { return EntityType.SQUID; }
    public static EntityType<net.minecraft.world.entity.animal.Rabbit> rabbit() { return EntityType.RABBIT; }
    public static EntityType<net.minecraft.world.entity.animal.Ocelot> ocelot() { return EntityType.OCELOT; }
    public static EntityType<net.minecraft.world.entity.animal.Parrot> parrot() { return EntityType.PARROT; }
    public static EntityType<net.minecraft.world.entity.animal.PolarBear> polarBear() { return EntityType.POLAR_BEAR; }
    public static EntityType<net.minecraft.world.entity.animal.SnowGolem> snowGolem() { return EntityType.SNOW_GOLEM; }
    public static EntityType<net.minecraft.world.entity.animal.IronGolem> ironGolem() { return EntityType.IRON_GOLEM; }
    public static EntityType<net.minecraft.world.entity.animal.MushroomCow> mooshroom() { return EntityType.MOOSHROOM; }
    public static EntityType<net.minecraft.world.entity.animal.Dolphin> dolphin() { return EntityType.DOLPHIN; }
    public static EntityType<net.minecraft.world.entity.animal.Turtle> turtle() { return EntityType.TURTLE; }
    public static EntityType<net.minecraft.world.entity.animal.Cod> cod() { return EntityType.COD; }
    public static EntityType<net.minecraft.world.entity.animal.Salmon> salmon() { return EntityType.SALMON; }
    public static EntityType<net.minecraft.world.entity.animal.Pufferfish> pufferfish() { return EntityType.PUFFERFISH; }
    public static EntityType<net.minecraft.world.entity.animal.TropicalFish> tropicalFish() { return EntityType.TROPICAL_FISH; }
    public static EntityType<net.minecraft.world.entity.animal.horse.Horse> horse() { return EntityType.HORSE; }
    public static EntityType<net.minecraft.world.entity.animal.horse.Donkey> donkey() { return EntityType.DONKEY; }
    public static EntityType<net.minecraft.world.entity.animal.horse.Llama> llama() { return EntityType.LLAMA; }
    public static EntityType<net.minecraft.world.entity.animal.horse.SkeletonHorse> skeletonHorse() { return EntityType.SKELETON_HORSE; }
    public static EntityType<net.minecraft.world.entity.animal.horse.ZombieHorse> zombieHorse() { return EntityType.ZOMBIE_HORSE; }
    public static EntityType<net.minecraft.world.entity.ambient.Bat> bat() { return EntityType.BAT; }
    public static EntityType<net.minecraft.world.entity.monster.Spider> spider() { return EntityType.SPIDER; }
    public static EntityType<net.minecraft.world.entity.monster.CaveSpider> caveSpider() { return EntityType.CAVE_SPIDER; }
    public static EntityType<net.minecraft.world.entity.monster.ZombieVillager> zombieVillager() { return EntityType.ZOMBIE_VILLAGER; }
    public static EntityType<net.minecraft.world.entity.monster.Husk> husk() { return EntityType.HUSK; }
    public static EntityType<net.minecraft.world.entity.monster.Drowned> drowned() { return EntityType.DROWNED; }
    public static EntityType<net.minecraft.world.entity.monster.ZombifiedPiglin> zombifiedPiglin() { return EntityType.ZOMBIFIED_PIGLIN; }
    public static EntityType<net.minecraft.world.entity.monster.Skeleton> skeleton() { return EntityType.SKELETON; }
    public static EntityType<net.minecraft.world.entity.monster.Stray> stray() { return EntityType.STRAY; }
    public static EntityType<net.minecraft.world.entity.monster.WitherSkeleton> witherSkeleton() { return EntityType.WITHER_SKELETON; }
    public static EntityType<net.minecraft.world.entity.monster.Creeper> creeper() { return EntityType.CREEPER; }
    public static EntityType<net.minecraft.world.entity.monster.EnderMan> enderman() { return EntityType.ENDERMAN; }
    public static EntityType<net.minecraft.world.entity.monster.Blaze> blaze() { return EntityType.BLAZE; }
    public static EntityType<net.minecraft.world.entity.monster.Witch> witch() { return EntityType.WITCH; }
    public static EntityType<net.minecraft.world.entity.monster.Silverfish> silverfish() { return EntityType.SILVERFISH; }
    public static EntityType<net.minecraft.world.entity.monster.Endermite> endermite() { return EntityType.ENDERMITE; }
    public static EntityType<net.minecraft.world.entity.monster.Ghast> ghast() { return EntityType.GHAST; }
    public static EntityType<net.minecraft.world.entity.monster.MagmaCube> magmaCube() { return EntityType.MAGMA_CUBE; }
    public static EntityType<net.minecraft.world.entity.monster.Guardian> guardian() { return EntityType.GUARDIAN; }
    public static EntityType<net.minecraft.world.entity.monster.ElderGuardian> elderGuardian() { return EntityType.ELDER_GUARDIAN; }
    public static EntityType<net.minecraft.world.entity.monster.Vex> vex() { return EntityType.VEX; }
    public static EntityType<net.minecraft.world.entity.monster.Vindicator> vindicator() { return EntityType.VINDICATOR; }
    public static EntityType<net.minecraft.world.entity.monster.Evoker> evoker() { return EntityType.EVOKER; }
    public static EntityType<net.minecraft.world.entity.monster.Shulker> shulker() { return EntityType.SHULKER; }
    public static EntityType<net.minecraft.world.entity.monster.Giant> giant() { return EntityType.GIANT; }
    public static EntityType<net.minecraft.world.entity.monster.Illusioner> illusioner() { return EntityType.ILLUSIONER; }
}
