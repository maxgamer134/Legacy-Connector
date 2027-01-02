package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.kylebeep.legacyconnector.v1_15_2.world.Generation1152;
import org.kylebeep.legacyconnector.v1_16_5.world.FeatureConfigs1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182;

/** Constructors of 1.14 that 1.15 changed. */
public final class Leftovers1144 {
    private Leftovers1144() {}

    /** 1.14's stonecutter kept the items it takes for shift-clicks; since 1.15 it asks the recipes, so a mod's list is not needed. */
    public static void validItems(ImmutableList<?> items) {}

    /** The sound of work belonged to the workplace in 1.14, not to the profession: a mod's profession stays silent. */
    public static SoundEvent noSound() {
        return null;
    }

    @SuppressWarnings("rawtypes")
    public static VillagerProfession profession(String name, PoiType jobSite, ImmutableSet requestedItems, ImmutableSet secondaryPoi) {
        return Villagers1182.newProfession(name, jobSite, requestedItems, secondaryPoi, noSound());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static PoiType poiType(String name, Set states, int tickets, SoundEvent sound, int range) {
        return Villagers1182.newPoiType(name, states, tickets, range);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static PoiType poiType(String name, Set states, int tickets, SoundEvent sound, Predicate predicate, int range) {
        return Villagers1182.newPoiType(name, states, tickets, predicate, range);
    }

    /** {@code new PerlinNoise(random, octaves)}: the octaves from 0 down. The mod's random gives the seed, and is read on by nobody else in the constructor. */
    public static PerlinNoise perlin(Random random, int octaves) {
        WorldgenRandom source = new WorldgenRandom(new LegacyRandomSource(0L)) {
            @Override
            public int next(int bits) {
                return random.nextInt() >>> 32 - bits;
            }
        };
        return Generation1152.perlin(source, octaves - 1, 0);
    }

    public static SimpleBlockConfiguration simpleBlock(BlockState state, BlockState[] placeOn, BlockState[] placeIn, BlockState[] placeUnder) {
        return FeatureConfigs1165.simpleBlock(state, List.of(placeOn), List.of(placeIn), List.of(placeUnder));
    }

    public static double getValue(PerlinNoise noise, double x, double y, double z) {
        return noise.getValue(x, y, z) * largest(noise);
    }

    @SuppressWarnings("deprecation")
    public static double getValue(PerlinNoise noise, double x, double y, double z, double yScale, double yMax, boolean useFixedY) {
        return noise.getValue(x, y, z, yScale, yMax, useFixedY) * largest(noise);
    }

    /** 2^octaves - 1; the octave noises are counted from the highest down, null past the last. */
    private static double largest(PerlinNoise noise) {
        int octaves = noise.noiseLevels.length;
        return Math.pow(2.0, octaves) - 1.0;
    }

    /** {@code ForgeConfig.CLIENT.forgeLightPipelineEnabled}; here because a server has that configuration object too. */
    public static net.neoforged.neoforge.common.ModConfigSpec.BooleanValue lightPipeline(net.neoforged.neoforge.common.NeoForgeConfig.Client config) {
        return config.experimentalForgeLightPipelineEnabled;
    }

    /**
     * {@code ForgeConfig.CLIENT.allowEmissiveItems}: whether item quads with baked light are drawn lit. NeoForge has no such setting, they always are, so
     * this answers a value of Forge's default, true: a spec of its own that is never loaded, as a 1.14 jar's {@code get()} reads it ({@code Misc1182}).
     */
    public static net.neoforged.neoforge.common.ModConfigSpec.BooleanValue allowEmissiveItems(net.neoforged.neoforge.common.NeoForgeConfig.Client config) {
        return Emissive.VALUE;
    }

    /** Its own class, so the other helpers load no configuration class. */
    private static final class Emissive {
        static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue VALUE;

        static {
            var builder = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
            VALUE = builder.define("allowEmissiveItems", true);
            builder.build();
        }
    }

    /** {@code netherPortalBlock.isPortal(level, pos)}: the frame without portal blocks around the position, null when there is none. */
    public static net.minecraft.world.level.portal.PortalShape emptyPortal(net.minecraft.world.level.block.NetherPortalBlock block,
            net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        return net.minecraft.world.level.portal.PortalShape.findEmptyPortalShape(level, pos, net.minecraft.core.Direction.Axis.X).orElse(null);
    }

    // ---- numbers 1.15 made constructor parameters

    /** How far 1.14's {@code FlyingMoveControl} let a mob tilt per tick. */
    public static int flyingTurn() {
        return 10;
    }

    /** How far down 1.14's four-legged models moved the halved body of a baby. */
    public static int babyBodyOffset() {
        return 24;
    }

    /** {@code jumpGoal.rotlerp(from, to, share)}: 1.15 moved it to {@code Mth}. */
    public static float rotlerp(net.minecraft.world.entity.ai.goal.JumpGoal goal, float from, float to, float share) {
        return net.minecraft.util.Mth.rotLerp(share, from, to);
    }

    private static final List<String> TAG_NAMES = List.of("TAG_End", "TAG_Byte", "TAG_Short", "TAG_Int", "TAG_Long", "TAG_Float", "TAG_Double",
            "TAG_Byte_Array", "TAG_String", "TAG_List", "TAG_Compound", "TAG_Int_Array", "TAG_Long_Array");

    /** {@code Tag.getTagTypeName(id)}. */
    public static String tagTypeName(int id) {
        if (id == 99) return "Any Numeric Tag";
        return id >= 0 && id < TAG_NAMES.size() ? TAG_NAMES.get(id) : "UNKNOWN";
    }

    private static final java.util.Map<net.minecraft.server.level.ServerLevel, java.util.List<Object>> TELEPORTERS =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    static {
        // weak keys alone keep the entry: a teleporter holds the world it was made for
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> TELEPORTERS.remove(level));
    }

    /**
     * {@code world.customTeleporters} of 1.14.4: the teleporters a world ticked to drop old portal positions. A mod's teleporter (MCreator's portals)
     * adds itself there in its constructor; 1.21.1 keeps portal positions in the points of interest, so the list is only kept.
     */
    public static java.util.List<Object> customTeleporters(net.minecraft.server.level.ServerLevel level) {
        java.util.List<Object> list = TELEPORTERS.computeIfAbsent(level, l -> java.util.Collections.synchronizedList(new java.util.ArrayList<>()));
        synchronized (list) {
            if (list.size() >= 64) list.remove(0);
        }
        return list;
    }

    /** {@code poiType.getUseSound()}: the work sound of the profession that has this workplace, or null. */
    public static SoundEvent useSound(PoiType type) {
        net.minecraft.core.Holder<PoiType> holder = net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE.wrapAsHolder(type);
        for (VillagerProfession profession : net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION) {
            if (profession.workSound() != null && profession.heldJobSite().test(holder)) return profession.workSound();
        }
        return null;
    }

    /** {@code new EnterBlockTrigger.TriggerInstance(block, properties)}: the wanted state as a map of property to value. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.advancements.critereon.EnterBlockTrigger.TriggerInstance newEnterBlock(net.minecraft.world.level.block.Block block,
            java.util.Map properties) {
        net.minecraft.advancements.critereon.StatePropertiesPredicate state = null;
        if (properties != null && !properties.isEmpty()) {
            var builder = net.minecraft.advancements.critereon.StatePropertiesPredicate.Builder.properties();
            for (Object o : properties.entrySet()) {
                java.util.Map.Entry<?, ?> e = (java.util.Map.Entry<?, ?>) o;
                net.minecraft.world.level.block.state.properties.Property property = (net.minecraft.world.level.block.state.properties.Property) e.getKey();
                builder.hasProperty((net.minecraft.world.level.block.state.properties.Property<?>) property, property.getName((Comparable) e.getValue()));
            }
            state = builder.build().orElse(null);
        }
        return org.kylebeep.legacyconnector.v1_20_1.migrate.Round8Compat.newEnterBlock(null, block, state);
    }

    /** Forge 28's {@code block.getRayTraceResult(state, level, pos, start, end, original)}: the block's own say in a hit; the default kept the hit. */
    public static net.minecraft.world.phys.HitResult rayTraceResult(net.minecraft.world.level.block.Block block, BlockState state,
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.phys.Vec3 start, net.minecraft.world.phys.Vec3 end,
            net.minecraft.world.phys.HitResult original) {
        return original;
    }
}
