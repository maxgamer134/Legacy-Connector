package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import org.kylebeep.legacyconnector.mixin.BiomeSourcePossibleBiomesAccessor;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;

/**
 * 1.18.2 game members that 1.19 or later moved or removed (forward stage B, mc-calls.tsv). Each answers what 1.18.2's own code answered.
 */
public final class WorldMembers1182 {
    private WorldMembers1182() {}

    /**
     * {@code setBlock(pos, state, flags)} of a mod made before 1.19. Without flag 2 the server tells no client; the clicking player's client had run the same
     * code and kept its block. Since 1.19 the client takes back what the server does not confirm, so such a write is sent when a click makes it.
     */
    public static boolean setBlock(net.minecraft.world.level.LevelWriter level, BlockPos pos, BlockState state, int flags) {
        boolean placed = level.setBlock(pos, state, flags);
        if (placed && level instanceof net.minecraft.world.level.LevelAccessor written) org.kylebeep.legacyconnector.core.ClickAim.wrote(written, pos, flags);
        return placed;
    }

    /** 1.16-1.18 {@code setBlock(pos, state, flags, recursionLeft)}: as {@link #setBlock(net.minecraft.world.level.LevelWriter, BlockPos, BlockState, int)}. */
    public static boolean setBlock(net.minecraft.world.level.LevelWriter level, BlockPos pos, BlockState state, int flags, int recursionLeft) {
        boolean placed = level.setBlock(pos, state, flags, recursionLeft);
        if (placed && level instanceof net.minecraft.world.level.LevelAccessor written) org.kylebeep.legacyconnector.core.ClickAim.wrote(written, pos, flags);
        return placed;
    }

    /** {@code Mob.getMeleeAttackRangeSqr(target)} of 1.17 to 1.20.1 (1.21 checks boxes instead): the mob's own answer, else the game's. */
    public static double meleeAttackRangeSqr(Mob mob, LivingEntity target) {
        var own = AskedOverrides1201.own(mob, AskedOverrides1201.MeleeRange.class, "getMeleeAttackRangeSqr(Lnet/minecraft/world/entity/LivingEntity;)D");
        return own != null ? own.getMeleeAttackRangeSqr(target) : meleeAttackRangeSqrSuper(mob, target);
    }

    /** The game's own answer, also {@code super} in a mod's: twice the mob's width, squared, plus the target's width; an axolotl's went by the target alone. */
    public static double meleeAttackRangeSqrSuper(Mob mob, LivingEntity target) {
        if (mob instanceof net.minecraft.world.entity.animal.axolotl.Axolotl) return 1.5 + target.getBbWidth() * 2.0;
        float reach = mob.getBbWidth() * 2.0F;
        return reach * reach + target.getBbWidth();
    }

    /** 1.17-1.18 {@code BehaviorUtils.isWithinMeleeAttackRange(mob, target)}: the squared distance of their positions within {@link #meleeAttackRangeSqr}. */
    public static boolean isWithinMeleeAttackRange(Mob mob, LivingEntity target) {
        return mob.distanceToSqr(target.getX(), target.getY(), target.getZ()) <= meleeAttackRangeSqr(mob, target);
    }

    /** Forge 40's {@code BlockState.getBlockPathType(level, pos)}: the state's path type for no particular mob (NeoForge's takes the mob, nullable). */
    public static PathType blockPathType(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getBlockPathType(level, pos, null);
    }

    /**
     * 1.17-1.18 {@code ChunkMap.readChunk(pos)}: the saved chunk's tag, read now, or null when none is saved (1.21.1's is private and answers a future;
     * the chunk store's own {@code read} is what it reads through).
     */
    public static CompoundTag readChunk(ChunkMap map, ChunkPos pos) {
        try {
            return map.read(pos).join().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 1.17-1.18 {@code AbstractFurnaceBlockEntity.getTotalCookTime(level, recipeType, container)} (private there, widened by mods' access transformers):
     * the cooking time of the recipe the container's input matches, 200 without one. 1.21.1's takes the furnace block entity.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int totalCookTime(Level level, net.minecraft.world.item.crafting.RecipeType<?> type, Container container) {
        if (level == null || type == null || container == null) return 200;
        net.minecraft.world.item.crafting.RecipeInput input = org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers.input(type, container);
        java.util.Optional<net.minecraft.world.item.crafting.RecipeHolder<?>> found = (java.util.Optional) level.getRecipeManager().getRecipeFor((net.minecraft.world.item.crafting.RecipeType) type, input, level);
        return found.map(h -> h.value() instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe c ? c.getCookingTime() : 200).orElse(200);
    }

    private static final Map<BiomeSource, List<FeatureSorter.StepFeatureData>> FEATURES = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * 1.18.2 {@code BiomeSource.featuresPerStep()}: per generation step, the placed features of the source's biomes in their sorted order, with the
     * index of each (1.19 moved the list to the chunk generator, private). Built as 1.18 and 1.21.1 build it, from the source's possible biomes and
     * their (modified) generation settings; once per source.
     */
    public static List<FeatureSorter.StepFeatureData> featuresPerStep(BiomeSource source) {
        return FEATURES.computeIfAbsent(source, s -> FeatureSorter.buildFeaturesPerStep(List.copyOf(s.possibleBiomes()),
                biome -> biome.value().getGenerationSettings().features(), true));
    }

    /**
     * What 1.18.2's constructor {@code BiomeSource(List)} was given, for a hook of it: 1.21.1's takes nothing, and a source under construction cannot name its
     * biomes yet. The list asks the source at its first use, and answers what the source knew by itself even after a mod replaced the set.
     */
    public static List<Holder<Biome>> firstBiomes(Object source) {
        var known = ((BiomeSourcePossibleBiomesAccessor) source).legacyconnector$possibleBiomes();
        return new java.util.AbstractList<>() {
            private List<Holder<Biome>> biomes;

            private synchronized List<Holder<Biome>> biomes() {
                if (biomes == null) biomes = List.copyOf(known.get());
                return biomes;
            }

            @Override
            public Holder<Biome> get(int index) {
                return biomes().get(index);
            }

            @Override
            public int size() {
                return biomes().size();
            }
        };
    }

    /** A write of 1.18.2's {@code BiomeSource.possibleBiomes}: 1.21.1 keeps a supplier of the set. The chunk generator's feature lists come from it too. */
    public static void setPossibleBiomes(BiomeSource source, java.util.Set<Holder<Biome>> biomes) {
        ((BiomeSourcePossibleBiomesAccessor) source).legacyconnector$setPossibleBiomes(() -> biomes);
        FEATURES.remove(source);
    }

    /** A read of 1.18.2's lazy {@code BiomeSource.featuresPerStep}. */
    public static java.util.function.Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStepSupplier(BiomeSource source) {
        return () -> featuresPerStep(source);
    }

    /**
     * A write of 1.18.2's lazy {@code BiomeSource.featuresPerStep}: mods have the lists built again after they changed the source's biomes. The next question
     * builds them from the biomes of then; the chunk generator does so by itself at its first chunk. The given supplier is not kept: it holds the source,
     * which would keep a left world in memory.
     */
    public static void setFeaturesPerStep(BiomeSource source, java.util.function.Supplier<List<FeatureSorter.StepFeatureData>> lists) {
        FEATURES.remove(source);
    }

    /** 1.18.2's private {@code BiomeSource.buildFeaturesPerStep(biomes, strict)}. */
    public static List<FeatureSorter.StepFeatureData> buildFeaturesPerStep(BiomeSource source, List<Holder<Biome>> biomes, boolean strict) {
        return FeatureSorter.buildFeaturesPerStep(biomes, biome -> biome.value().getGenerationSettings().features(), strict);
    }

    /**
     * 1.18.2's static {@code NoteBlockInstrument.byState(state)}: the instrument a note block above that block plays. 1.19.3 moved it into the block's
     * properties, which vanilla's blocks set to what 1.18's material table answered.
     */
    public static net.minecraft.world.level.block.state.properties.NoteBlockInstrument noteInstrument(net.minecraft.world.level.block.state.BlockState state) {
        return state.instrument();
    }

    /** A mod mob class's own 1.18.2 {@code canBeControlledByRider()} override, if it has one (public, so by its name; 1.21.1's classes have none). */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> RIDER_CONTROL = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            return java.util.Optional.ofNullable(org.kylebeep.legacyconnector.util.OwnMethods.find(type, "canBeControlledByRider", java.lang.invoke.MethodType.methodType(boolean.class))).map(org.kylebeep.legacyconnector.util.OwnMethods.Found::handle);
        }
    };

    /** Whether a mob class's {@code getControllingPassenger()} is a mod's own (declared outside Minecraft): then it answers as in 1.18. */
    private static final ClassValue<Boolean> OWN_CONTROLLER = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> answer : new Class<?>[] {net.minecraft.world.entity.LivingEntity.class, net.minecraft.world.entity.Entity.class}) {
                org.kylebeep.legacyconnector.util.OwnMethods.Found found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, "getControllingPassenger", java.lang.invoke.MethodType.methodType(answer));
                if (found != null && !found.declaredBy().getName().startsWith("net.minecraft.")) return true;
            }
            return false;
        }
    };

    /**
     * 1.18.2's {@code Mob.canBeControlledByRider()} (1.19.4 folded it into {@code getControllingPassenger}): the mob class's own override when a mod
     * wrote one (Productive Bees' bumble bee), else what 1.18.2's own classes answered ({@link #vanillaRiderControl}).
     */
    public static boolean canBeControlledByRider(net.minecraft.world.entity.Mob mob) {
        java.lang.invoke.MethodHandle own = RIDER_CONTROL.get(mob.getClass()).orElse(null);
        return own != null ? (boolean) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, mob) : vanillaRiderControl(mob);
    }

    /** {@code super.canBeControlledByRider()} from a mod's override: what the nearest 1.18.2 class above it answered. */
    public static boolean canBeControlledByRiderSuper(net.minecraft.world.entity.Mob mob) {
        return vanillaRiderControl(mob);
    }

    /**
     * 1.18.2's own {@code canBeControlledByRider()} bodies, by the nearest of their classes above the mob's: Pig and Strider, a player controller
     * holding the carrot / warped fungus on a stick in either hand; Llama, false; AbstractHorse, a living controller; Ravager, a living controller and
     * AI on; Mob, false. The controller is 1.18.2's: a mod class's own {@code getControllingPassenger()}, else the first passenger for those four
     * classes and none for the rest (1.21.1's vanilla answers add conditions of their own).
     */
    static boolean vanillaRiderControl(net.minecraft.world.entity.Mob mob) {
        for (Class<?> c = mob.getClass(); c != null && c != net.minecraft.world.entity.Mob.class; c = c.getSuperclass()) {
            if (c == net.minecraft.world.entity.animal.Pig.class) return heldBy(controller(mob), net.minecraft.world.item.Items.CARROT_ON_A_STICK);
            if (c == net.minecraft.world.entity.monster.Strider.class) return heldBy(controller(mob), net.minecraft.world.item.Items.WARPED_FUNGUS_ON_A_STICK);
            if (c == net.minecraft.world.entity.animal.horse.Llama.class) return false;
            if (c == net.minecraft.world.entity.animal.horse.AbstractHorse.class) return controller(mob) instanceof net.minecraft.world.entity.LivingEntity;
            if (c == net.minecraft.world.entity.monster.Ravager.class) return !mob.isNoAi() && controller(mob) instanceof net.minecraft.world.entity.LivingEntity;
        }
        return false;
    }

    /** 1.18.2's {@code getControllingPassenger()} of a mob whose class is one of the four that answered the first passenger, or a mod's. */
    private static net.minecraft.world.entity.Entity controller(net.minecraft.world.entity.Mob mob) {
        return OWN_CONTROLLER.get(mob.getClass()) ? mob.getControllingPassenger() : mob.getFirstPassenger();
    }

    private static boolean heldBy(net.minecraft.world.entity.Entity controller, net.minecraft.world.item.Item item) {
        return controller instanceof net.minecraft.world.entity.player.Player p && (p.getMainHandItem().is(item) || p.getOffhandItem().is(item));
    }

    /**
     * 1.18.2's {@code TreeFeature.doPlace(level, random, pos, trunkSetter, foliageSetter, config)} (private, widened by mods whose tree features place a
     * tree and then decorate it): 1.19 added a root setter in front, which places what a configuration's root placer grows; a 1.18 configuration has
     * none, and blocks a root placer would set go through the trunk setter, as the logs of a 1.18 tree did.
     */
    public static boolean treeDoPlace(net.minecraft.world.level.levelgen.feature.TreeFeature feature, net.minecraft.world.level.WorldGenLevel level,
            java.util.Random random, net.minecraft.core.BlockPos pos,
            java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> trunk,
            java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> foliage,
            net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration config) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.LinkGaps1192.treeDoPlace(feature, level, Random1182.source(random), pos, trunk, trunk, foliage,
                config);
    }

    /**
     * 1.18.2's {@code PoiManager.checkConsistencyWithBlocks(chunkPos, section)}: the section's height came from the section itself
     * ({@code bottomBlockY()}, gone in 1.20), which its chunk or the legacy constructor recorded; 1.21.1 takes the section position.
     */
    public static void checkConsistencyWithBlocks(net.minecraft.world.entity.ai.village.poi.PoiManager manager, net.minecraft.world.level.ChunkPos pos,
            net.minecraft.world.level.chunk.LevelChunkSection section) {
        int y = org.kylebeep.legacyconnector.v1_16_5.migrate.LevelChunks1165.bottomBlockY(section);
        manager.checkConsistencyWithBlocks(net.minecraft.core.SectionPos.of(pos, net.minecraft.core.SectionPos.blockToSectionCoord(y)), section);
    }

    private static final net.minecraft.util.RandomSource DISPENSER_RANDOM = net.minecraft.util.RandomSource.createThreadSafe();

    /**
     * 1.18.2's {@code DispenserBlockEntity.getRandomSlot()}: a random filled slot, -1 when none, drawn from one random shared by every dispenser as in
     * 1.18 (1.21.1 takes the random; a mod's dispenser that is not placed, such as one riding a minecart, has no level to draw from).
     */
    public static int randomSlot(net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser) {
        // a dispenser's own getRandomSlot() is reached through this one (mc-bridges.tsv)
        return dispenser.getRandomSlot(DISPENSER_RANDOM);
    }

    /** The random of {@code super.getRandomSlot()}. */
    public static net.minecraft.util.RandomSource dispenserRandom() {
        return DISPENSER_RANDOM;
    }

    /**
     * 1.18.2's {@code new LevelChunkSection(sectionY, states, biomes)} (a mod that reads chunks itself, as JourneyMap does from region files): 1.20 took
     * the height off the section. The section remembers it, as the layer's other legacy sections do, for {@code bottomBlockY()} and the calls that
     * used it.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.level.chunk.LevelChunkSection newSection(int sectionY,
            net.minecraft.world.level.chunk.PalettedContainer<?> states, net.minecraft.world.level.chunk.PalettedContainer<?> biomes) {
        var section = new net.minecraft.world.level.chunk.LevelChunkSection(
                (net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState>) states,
                (net.minecraft.world.level.chunk.PalettedContainerRO<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>) biomes);
        org.kylebeep.legacyconnector.v1_16_5.migrate.LevelChunks1165.noteBottom(section, net.minecraft.core.SectionPos.sectionToBlockCoord(sectionY));
        return section;
    }

    /** 1.19.2's form of the same constructor, whose biomes are read-only ({@code PalettedContainerRO}). */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.level.chunk.LevelChunkSection newSection(int sectionY,
            net.minecraft.world.level.chunk.PalettedContainer<?> states, net.minecraft.world.level.chunk.PalettedContainerRO<?> biomes) {
        var section = new net.minecraft.world.level.chunk.LevelChunkSection(
                (net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState>) states,
                (net.minecraft.world.level.chunk.PalettedContainerRO<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>) biomes);
        org.kylebeep.legacyconnector.v1_16_5.migrate.LevelChunks1165.noteBottom(section, net.minecraft.core.SectionPos.sectionToBlockCoord(sectionY));
        return section;
    }

    /**
     * {@code super.randomizePose(stand, random)} from a 1.18.2 armor stand item's override: the base the layer restores for 1.19.2
     * ({@code ArmorStandItemRandomizePose1192Mixin}) is empty, as 1.21.1's own stands get no tilt either.
     */
    public static void basePose(net.minecraft.world.item.ArmorStandItem item, net.minecraft.world.entity.decoration.ArmorStand stand, java.util.Random random) {
    }

    /** 1.18.2's static {@code DigDurabilityEnchantment.shouldIgnoreDurabilityDrop(stack, level, Random)}: the 1.20.1 rule, with the random as a source. */
    public static boolean ignoreDurabilityDrop(net.minecraft.world.item.ItemStack stack, int level, java.util.Random random) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDigDurabilityEnchantment.shouldIgnoreDurabilityDrop(stack, level, Random1182.source(random));
    }

    /**
     * 1.18.2's {@code Mob.enchantSpawnedArmor(chance, slot)}: the slot's item, if any, is enchanted with probability {@code 0.5 * chance} at level
     * {@code 5 + chance * random(18)} with the enchanting table's enchantments, the 1.18.2 rule (1.21.1's version takes a difficulty and a provider).
     */
    public static void enchantSpawnedArmor(net.minecraft.world.entity.Mob mob, float chance, net.minecraft.world.entity.EquipmentSlot slot) {
        net.minecraft.world.item.ItemStack stack = mob.getItemBySlot(slot);
        net.minecraft.util.RandomSource random = mob.getRandom();
        if (stack.isEmpty() || random.nextFloat() >= 0.5F * chance) return;
        net.minecraft.core.RegistryAccess access = mob.level().registryAccess();
        var table = access.registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getTag(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE);
        mob.setItemSlot(slot, net.minecraft.world.item.enchantment.EnchantmentHelper.enchantItem(random, stack, (int) (5.0F + chance * random.nextInt(18)),
                access, table));
    }

    /** The search time {@code LocateCommand.showLocateResult} reports since 1.19.3 (1.18.2's form had none): none measured. */
    public static java.time.Duration noSearchTime() {
        return java.time.Duration.ZERO;
    }

    /** 1.18.2's {@code new WorldGenSettings(seed, generateFeatures, bonusChest, dimensions)} (the dimensions typed as a plain registry). */
    public static net.minecraft.world.level.levelgen.WorldGenSettings worldGenSettings(long seed, boolean generateFeatures, boolean bonusChest,
            net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> dimensions) {
        return new net.minecraft.world.level.levelgen.WorldGenSettings(new net.minecraft.world.level.levelgen.WorldOptions(seed, generateFeatures, bonusChest),
                new net.minecraft.world.level.levelgen.WorldDimensions(dimensions));
    }

    /** 1.18.2's {@code WorldGenSettings.withOverworld(dimensionTypes, dimensions, generator)}: the dimensions with the overworld's generator replaced. */
    public static net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> withOverworld(
            net.minecraft.core.Registry<net.minecraft.world.level.dimension.DimensionType> types,
            net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> dimensions, net.minecraft.world.level.chunk.ChunkGenerator generator) {
        var map = net.minecraft.world.level.levelgen.WorldDimensions.withOverworld(types,
                new net.minecraft.world.level.levelgen.WorldDimensions(dimensions).dimensions(), generator);
        net.minecraft.core.MappedRegistry<net.minecraft.world.level.dimension.LevelStem> out = new net.minecraft.core.MappedRegistry<>(
                net.minecraft.core.registries.Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        map.forEach((k, v) -> out.register(k, v, net.minecraft.core.RegistrationInfo.BUILT_IN));
        return out;
    }

    /** 1.18.2's {@code FlatLevelGeneratorSettings.getDefault(biomes, structureSets)}: the classic flat world (1.19.3 added placed features). */
    public static net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings flatDefault(net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes,
            net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.StructureSet> structureSets) {
        return org.kylebeep.legacyconnector.v1_16_5.world.Levels1165.flatDefault(biomes);
    }

    /** 1.18.2's command result consumer as 1.21.1's callback (the consumer's context argument is gone: null). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.commands.CommandResultCallback resultCallback(com.mojang.brigadier.ResultConsumer consumer) {
        if (consumer == null) return net.minecraft.commands.CommandResultCallback.EMPTY;
        return (success, result) -> consumer.onCommandComplete(null, success, result);
    }

    /** The signing context of a command source 1.18.2 made (no signed chat then): anonymous. */
    public static net.minecraft.commands.CommandSigningContext anonymousSigning() {
        return net.minecraft.commands.CommandSigningContext.ANONYMOUS;
    }

    /** The chat message chainer of a command source 1.18.2 made: messages run at once on the server, as vanilla's sources do. */
    public static net.minecraft.util.TaskChainer immediateChainer(net.minecraft.server.MinecraftServer server) {
        return net.minecraft.util.TaskChainer.immediate(server);
    }

    /**
     * 1.18.2's {@code new VanillaPackResources(metadata, namespaces...)} (Just Enough Resources reads loot tables through its own resource manager
     * on a client without a server): 1.21.1 builds the vanilla pack in one place, which serves the {@code minecraft} namespace with the game's metadata.
     */
    public static net.minecraft.server.packs.VanillaPackResources vanillaPack(net.minecraft.server.packs.metadata.pack.PackMetadataSection metadata,
            String[] namespaces) {
        return net.minecraft.server.packs.repository.ServerPacksSource.createVanillaPackSource();
    }

    /** 1.18's {@code Entity.getPacketCoordinates()}: the position the movement packets count from (1.19: the position codec's base). */
    public static net.minecraft.world.phys.Vec3 packetCoordinates(net.minecraft.world.entity.Entity entity) {
        return entity.getPositionCodec().getBase();
    }

    public static void setPacketCoordinates(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 position) {
        entity.getPositionCodec().setBase(position);
    }

    /** {@code MultifaceBlock.canSpread(state, level, pos, face)} (glow lichen): 1.19 asks the block's spreader. */
    public static boolean multifaceCanSpread(net.minecraft.world.level.block.MultifaceBlock block, BlockState state, BlockGetter level, BlockPos pos,
            net.minecraft.core.Direction face) {
        return block.getSpreader().canSpreadInAnyDirection(state, level, pos, face);
    }

    /** {@code MultifaceBlock.spreadFromFaceTowardRandomDirection(...)}: whether it spread. */
    public static boolean multifaceSpread(net.minecraft.world.level.block.MultifaceBlock block, BlockState state, net.minecraft.world.level.LevelAccessor level,
            BlockPos pos, net.minecraft.core.Direction face, java.util.Random random, boolean postProcess) {
        return block.getSpreader().spreadFromFaceTowardRandomDirection(state, level, pos, face, Random1182.source(random), postProcess).isPresent();
    }

    /** {@code MultifaceBlock.spreadFromRandomFaceTowardRandomDirection(...)}, what bone meal does to glow lichen: whether it spread. */
    public static boolean multifaceSpreadAnyFace(net.minecraft.world.level.block.MultifaceBlock block, BlockState state,
            net.minecraft.server.level.ServerLevel level, BlockPos pos, java.util.Random random) {
        return block.getSpreader().spreadFromRandomFaceTowardRandomDirection(state, level, pos, Random1182.source(random)).isPresent();
    }
}
