package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * Where a mob of a 1.13.2 mod may spawn. Up to 1.13 the mob itself said so ({@code canSpawn(world, fromSpawner)}): the game's classes held the light, the
 * ground and the difficulty, and a mod's class inherited or changed that. 1.14 moved those rules into a list by entity type, where a 1.13 mod's type has
 * no entry, so its monsters would come at any light. Asked in NeoForge's position check, after every handler had its say.
 */
public final class SpawnRules1132 {
    private SpawnRules1132() {}

    public static void onCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getResult() != MobSpawnEvent.PositionCheck.Result.DEFAULT) return;
        Mob mob = event.getEntity();
        var name = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (name.getNamespace().equals("minecraft") || !LegacyCallers.registeredBy(name.getNamespace()).startsWith("1.13")) return;
        boolean spawner = event.getSpawner() != null;
        event.setResult(canSpawn(mob, event.getLevel(), spawner) && mob.checkSpawnObstruction(event.getLevel())
                ? MobSpawnEvent.PositionCheck.Result.SUCCEED : MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    /** {@code mob.canSpawn(world, fromSpawner)}: the mod's own answer, else that of the game's class above it. */
    public static boolean canSpawn(Mob mob, LevelAccessor level, boolean fromSpawner) {
        var own = BlockQueries1132.own(mob, "func_205020_a", boolean.class, LevelAccessor.class, boolean.class);
        return own != null ? (Boolean) OwnMethods1201.invoke(own, mob, level, fromSpawner) : superRule(mob, level, fromSpawner);
    }

    /** The rule of the game's class the mob extends, as 1.13.2 had it. */
    public static boolean superRule(Mob mob, LevelAccessor level, boolean fromSpawner) {
        var random = mob.getRandom();
        BlockPos at = mob.blockPosition();
        if (mob instanceof MagmaCube || mob instanceof ZombifiedPiglin) return level.getDifficulty() != Difficulty.PEACEFUL;
        if (mob instanceof Slime) return slime(mob, level);
        if (mob instanceof Ghast) return random.nextInt(20) == 0 && standing(mob, level) && level.getDifficulty() != Difficulty.PEACEFUL;
        if (mob instanceof Squid) return mob.getY() > 45.0 && mob.getY() < level.getSeaLevel();
        if (mob instanceof Dolphin) {
            return mob.getY() > 45.0 && mob.getY() < level.getSeaLevel() && (!level.getBiome(at).is(Biomes.OCEAN) || creature(mob, level));
        }
        if (mob instanceof AbstractFish) {
            return level.getBlockState(at).is(Blocks.WATER) && level.getBlockState(at.above()).is(Blocks.WATER) && creature(mob, level);
        }
        if (mob instanceof Bat) return bat(mob, level);
        if (mob instanceof Ocelot) return random.nextInt(3) != 0;
        if (mob instanceof Animal) return animal(mob, level);
        if (mob instanceof Monster monster) return monster(monster, level, fromSpawner);
        return mob instanceof PathfinderMob ? creature(mob, level) : standing(mob, level);
    }

    /** {@code EntityLiving}: the block below lets the mob spawn on it. */
    private static boolean standing(Mob mob, LevelAccessor level) {
        BlockState below = level.getBlockState(mob.blockPosition().below());
        return BlockQueries1132.canEntitySpawn(below.getBlock(), below, mob);
    }

    /** {@code EntityCreature}: and it would walk there. */
    private static boolean creature(Mob mob, LevelAccessor level) {
        return standing(mob, level) && (!(mob instanceof PathfinderMob walker) || walker.getWalkTargetValue(feet(mob), level) >= 0.0F);
    }

    private static BlockPos feet(Mob mob) {
        return BlockPos.containing(mob.getX(), mob.getBoundingBox().minY, mob.getZ());
    }

    private static boolean animal(Mob mob, LevelAccessor level) {
        BlockPos feet = feet(mob);
        Block below = level.getBlockState(feet.below()).getBlock();
        if (mob instanceof PolarBear && (level.getBiome(feet).is(Biomes.FROZEN_OCEAN) || level.getBiome(feet).is(Biomes.DEEP_FROZEN_OCEAN))) {
            return level.getRawBrightness(feet, 0) > 8 && below == Blocks.ICE;
        }
        if (mob instanceof Rabbit && (below == Blocks.GRASS_BLOCK || below == Blocks.SNOW_BLOCK || below == Blocks.SAND)) return true;
        boolean plain = below == (mob instanceof MushroomCow ? Blocks.MYCELIUM : Blocks.GRASS_BLOCK) && level.getRawBrightness(feet, 0) > 8 && creature(mob, level);
        if (mob instanceof Parrot) {
            return below instanceof LeavesBlock || below == Blocks.GRASS_BLOCK || below.defaultBlockState().is(BlockTags.LOGS) || below == Blocks.AIR && plain;
        }
        return plain && (!(mob instanceof Turtle) || feet.getY() < level.getSeaLevel() + 4);
    }

    private static boolean monster(Monster mob, LevelAccessor level, boolean fromSpawner) {
        var random = mob.getRandom();
        if (mob instanceof Guardian && random.nextInt(20) != 0 && level.canSeeSkyFromBelowWater(mob.blockPosition())) return false;
        if (mob instanceof Drowned) {
            var biome = level.getBiome(mob.blockPosition());
            if (biome.is(Biomes.RIVER) || biome.is(Biomes.FROZEN_RIVER)) {
                if (random.nextInt(15) != 0) return false;
            } else if (random.nextInt(40) != 0 || mob.getBoundingBox().minY >= level.getSeaLevel() - 5) return false;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL || !dark(mob, level) || !creature(mob, level)) return false;
        if (mob instanceof Husk || mob instanceof Stray) return fromSpawner || level.canSeeSky(mob.blockPosition());
        if (mob instanceof Endermite) return level.getNearestPlayer(mob, 5.0) == null;
        if (mob instanceof Silverfish) return level.getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 5.0, true) == null;
        return true;
    }

    /** {@code monster.isValidLightLevel()}: the mod's own answer, else the game's. */
    public static boolean dark(Monster mob) {
        return dark(mob, mob.level());
    }

    private static boolean dark(Monster mob, LevelAccessor level) {
        var own = BlockQueries1132.own(mob, "func_70814_o", boolean.class);
        return own != null ? (Boolean) OwnMethods1201.invoke(own, mob) : superDark(mob, level);
    }

    public static boolean superDark(Monster mob) {
        return superDark(mob, mob.level());
    }

    /** The light of the sky at most a random number below 32, and the light there at most one below 8. */
    private static boolean superDark(Monster mob, LevelAccessor level) {
        if (mob instanceof Guardian || mob instanceof Endermite || mob instanceof Silverfish) return true;
        BlockPos feet = feet(mob);
        var random = mob.getRandom();
        if (level.getBrightness(LightLayer.SKY, feet) > random.nextInt(32)) return false;
        boolean thunder = level instanceof ServerLevelAccessor server && server.getLevel().isThundering();
        int light = thunder ? level.getMaxLocalRawBrightness(feet, 10) : level.getMaxLocalRawBrightness(feet);
        return light <= random.nextInt(8);
    }

    private static boolean slime(Mob mob, LevelAccessor level) {
        var random = mob.getRandom();
        if (level instanceof ServerLevelAccessor server && server.getLevel().isFlat() && random.nextInt(4) != 1) return false;
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        BlockPos at = mob.blockPosition();
        if (level.getBiome(at).is(Biomes.SWAMP) && mob.getY() > 50.0 && mob.getY() < 70.0 && random.nextFloat() < 0.5F
                && random.nextFloat() < level.getMoonBrightness() && level.getMaxLocalRawBrightness(at) <= random.nextInt(8)) {
            return standing(mob, level);
        }
        if (!(level instanceof WorldGenLevel seeded)) return false;
        boolean slimeChunk = WorldgenRandom.seedSlimeChunk(at.getX() >> 4, at.getZ() >> 4, seeded.getSeed(), 987234911L).nextInt(10) == 0;
        return random.nextInt(10) == 0 && slimeChunk && mob.getY() < 40.0 && standing(mob, level);
    }

    /** Below the sea and dark (at Halloween 1.13 let more of them come, which is left out). */
    private static boolean bat(Mob mob, LevelAccessor level) {
        BlockPos feet = feet(mob);
        var random = mob.getRandom();
        return feet.getY() < level.getSeaLevel() && !random.nextBoolean() && level.getMaxLocalRawBrightness(feet) <= random.nextInt(4) && standing(mob, level);
    }
}
