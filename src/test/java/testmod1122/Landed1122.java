package testmod1122;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter;

/** What a 1.12.2 mod answers about its land and who lives there. */
public final class Landed1122 {
    private Landed1122() {}

    /** Goes through a portal when its mod lets it. */
    public static class Stubborn extends Monsters1122.Zombie {
        public final List<Integer> asked = new ArrayList<>();
        public boolean goes;

        public Stubborn(World world) {
            super(world);
        }

        @Override
        public Entity changeDimension(int dimension) {
            asked.add(dimension);
            return goes ? super.changeDimension(dimension) : null;
        }
    }

    /** The same in Forge's form. */
    public static class StubbornToo extends Monsters1122.Zombie {
        public final List<Integer> asked = new ArrayList<>();

        public StubbornToo(World world) {
            super(world);
        }

        @Override
        public Entity changeDimension(int dimension, ITeleporter teleporter) {
            asked.add(dimension);
            return null;
        }
    }

    public static class Bear extends EntityLiving {
        /** The group data each one got. */
        public static final List<IEntityLivingData> GOT = new ArrayList<>();

        public static final class Pack implements IEntityLivingData {}

        public Bear(World world) {
            super(world);
        }

        @Override
        public IEntityLivingData onInitialSpawn(DifficultyInstance difficulty, IEntityLivingData data) {
            GOT.add(data);
            return data == null ? new Pack() : data;
        }
    }

    /** A biome whose list and chance depend on the day. */
    public static class Meadow extends Biome {
        public int chances;
        public final List<SpawnListEntry> today = new ArrayList<>(List.of(new SpawnListEntry(Bear.class, 1, 4, 4)));

        public Meadow() {
            super(new BiomeProperties("Meadow"));
        }

        @Override
        public List<SpawnListEntry> getSpawnableList(EnumCreatureType type) {
            return type == EnumCreatureType.CREATURE ? today : List.of();
        }

        /** One group, then none. */
        @Override
        public float getSpawningChance() {
            return chances++ == 0 ? 1.0F : 0.0F;
        }
    }
}
