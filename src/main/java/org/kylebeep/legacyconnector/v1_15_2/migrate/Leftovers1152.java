package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.io.File;
import java.nio.file.Path;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.criterion.ImpossibleTrigger;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Constructors and members of 1.14 and 1.15 that single mods use and later versions reshaped. */
public final class Leftovers1152 {
    private Leftovers1152() {}

    // ---- constructors

    public static StringTag emptyString() {
        return StringTag.valueOf("");
    }

    /** {@code new Criterion()}: one without a trigger, which only code can grant. */
    public static Criterion<?> criterion() {
        return CriteriaTriggers.IMPOSSIBLE.createCriterion(new ImpossibleTrigger.TriggerInstance());
    }

    public static com.mojang.datafixers.DataFixer fixer(MinecraftServer server) {
        return server.getFixerUpper();
    }

    public static PlayerList players(MinecraftServer server) {
        return server.getPlayerList();
    }

    public static ServerAdvancementManager advancements(MinecraftServer server) {
        return server.getAdvancements();
    }

    public static Path path(File file) {
        return file.toPath();
    }

    public static boolean no() {
        return false;
    }

    /** The level data of a second dimension: over the first one's, which it was given. */
    public static WorldData worldData() {
        return ServerLifecycleHooks.getCurrentServer().getWorldData();
    }

    public static ServerLevelData serverData(LevelData data) {
        return data instanceof ServerLevelData server ? server : worldData().overworldData();
    }

    // ---- the setters of the level data; a second dimension's data ignored them all, as here

    public static void setDifficulty(LevelData data, Difficulty difficulty) {
        if (data instanceof PrimaryLevelData world) world.setDifficulty(difficulty);
    }

    public static void setDifficultyLocked(LevelData data, boolean locked) {
        if (data instanceof PrimaryLevelData world) world.setDifficultyLocked(locked);
    }

    public static void setInitialized(LevelData data, boolean initialized) {
        if (data instanceof PrimaryLevelData world) world.setInitialized(initialized);
    }

    public static void setLevelName(LevelData data, String name) {
        if (data instanceof PrimaryLevelData world) settings(world, name, world.isAllowCommands());
    }

    public static void setAllowCommands(LevelData data, boolean allowed) {
        if (data instanceof PrimaryLevelData world) settings(world, world.getLevelName(), allowed);
    }

    /** The version number of the save format: the game writes its own. */
    public static void setVersion(LevelData data, int version) {}

    /** The generator of a world that runs already stays. */
    public static void setGenerator(LevelData data, LegacyLevelType1152 type) {}

    private static void settings(PrimaryLevelData world, String name, boolean commands) {
        LevelSettings old = world.getLevelSettings();
        LevelSettings changed = new LevelSettings(name, old.gameType(), old.hardcore(), old.difficulty(), commands, old.gameRules(), old.getDataConfiguration());
        try {
            var field = PrimaryLevelData.class.getDeclaredField("settings");
            field.setAccessible(true);
            field.set(world, changed);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The settings of the world cannot be written", e);
        }
    }

    // ---- entities

    /** {@code wolf.setAngry(angry)}: a flag until 1.16, then a time. */
    public static void setAngry(Wolf wolf, boolean angry) {
        if (angry) wolf.startPersistentAngerTimer();
        else wolf.stopBeingAngry();
    }

    /** {@code new Brain(memories, sensors, data)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.entity.ai.Brain<?> brain(java.util.Collection memories, java.util.Collection sensors, com.mojang.serialization.Dynamic<?> data) {
        return net.minecraft.world.entity.ai.Brain.provider(memories, sensors).makeBrain(data);
    }

    public static java.util.function.Supplier<net.minecraft.util.profiling.ProfilerFiller> profiler(net.minecraft.util.profiling.ProfilerFiller profiler) {
        return () -> profiler;
    }

    public static void setFramed(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.decoration.ItemFrame frame) {
        stack.setEntityRepresentation(frame);
    }

    /** Forge's {@code blockEntity.canRenderBreaking()}: its default was the kinds whose renderer draws the cracks itself. */
    public static boolean canRenderBreaking(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        net.minecraft.world.level.block.Block block = blockEntity.getBlockState().getBlock();
        return block instanceof net.minecraft.world.level.block.ChestBlock || block instanceof net.minecraft.world.level.block.EnderChestBlock
                || block instanceof net.minecraft.world.level.block.SignBlock || block instanceof net.minecraft.world.level.block.AbstractSkullBlock;
    }

    public static void setDamageSource(net.minecraft.world.level.Explosion explosion, net.minecraft.world.damagesource.DamageSource source) {
        ((org.kylebeep.legacyconnector.mixin.ExplosionSourceAccess1152) explosion).legacyconnector$setDamageSource(source);
    }

    public static net.minecraft.network.chat.Component getName(net.minecraft.world.level.block.Block block) {
        return block.getName();
    }

    public static void advanceTree(net.minecraft.world.level.block.SaplingBlock sapling, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, java.util.Random random) {
        if (level instanceof net.minecraft.world.level.ServerLevelAccessor server)
            sapling.advanceTree(server.getLevel(), pos, state, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    /** What a campfire did to those who stepped on it. */
    public static int campfireDamage() {
        return 1;
    }

    // ------------------------------------------------------------------ advancement criteria made in code: no player predicate yet

    public static net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance newInventoryChange(
            net.minecraft.advancements.criterion.MinMaxBounds.Ints occupied, net.minecraft.advancements.criterion.MinMaxBounds.Ints full,
            net.minecraft.advancements.criterion.MinMaxBounds.Ints empty, net.minecraft.advancements.criterion.ItemPredicate[] items) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.Round8Compat.newInventoryChange(null, occupied, full, empty, items);
    }

    public static net.minecraft.advancements.criterion.EnterBlockTrigger.TriggerInstance newEnterBlock(net.minecraft.world.level.block.Block block,
            net.minecraft.advancements.criterion.StatePropertiesPredicate state) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.Round8Compat.newEnterBlock(null, block, state);
    }

    // ------------------------------------------------------------------ world generation

    /**
     * {@code feature.getSpecialEnemies()}: the spawns a structure brought along; the game's structures carry theirs in their data now, so only a mod's own
     * feature class that declares the method answers something.
     */
    public static java.util.List<?> specialEnemies(net.minecraft.world.level.levelgen.feature.Feature<?> feature) {
        return ownSpawns(feature, "getSpecialEnemies");
    }

    public static java.util.List<?> specialAnimals(net.minecraft.world.level.levelgen.feature.Feature<?> feature) {
        return ownSpawns(feature, "getSpecialAnimals");
    }

    private static java.util.List<?> ownSpawns(net.minecraft.world.level.levelgen.feature.Feature<?> feature, String method) {
        org.kylebeep.legacyconnector.util.OwnMethods.Found own = org.kylebeep.legacyconnector.util.OwnMethods.find(feature.getClass(), method, java.lang.invoke.MethodType.methodType(java.util.List.class));
        return own != null && org.kylebeep.legacyconnector.util.OwnMethods.invoke(own.handle(), feature) instanceof java.util.List<?> spawns ? spawns : java.util.List.of();
    }

    /** {@code settings.getPalette(palettes, pos)}: one of the template's palettes, a plain list of blocks until 1.15. */
    public static java.util.List<?> palette(net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings,
            java.util.List<?> palettes, net.minecraft.core.BlockPos pos) {
        if (palettes.isEmpty()) return java.util.List.of();
        Object palette = palettes.get(settings.getRandom(pos).nextInt(palettes.size()));
        return palette instanceof net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Palette p ? p.blocks() : (java.util.List<?>) palette;
    }

    // ------------------------------------------------------------------ path finding: the node a mob is stuck at was an exact position

    public static net.minecraft.world.phys.Vec3 timeoutCachedNode(net.minecraft.world.entity.ai.navigation.PathNavigation navigation) {
        return net.minecraft.world.phys.Vec3.atLowerCornerOf(navigation.timeoutCachedNode);
    }

    public static void setTimeoutCachedNode(net.minecraft.world.entity.ai.navigation.PathNavigation navigation, net.minecraft.world.phys.Vec3 node) {
        navigation.timeoutCachedNode = net.minecraft.core.BlockPos.containing(node);
    }

    /** The seed the dragon fight shuffles its gateways with. */
    public static long levelSeed(net.minecraft.server.level.ServerLevel level) {
        return level.getSeed();
    }

    /** {@code super.advanceTree(level, pos, state, random)}: the game's own growth, not the override that calls it. */
    public static void superAdvanceTree(net.minecraft.world.level.block.SaplingBlock sapling, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, java.util.Random random) {
        if (!(level instanceof net.minecraft.world.level.ServerLevelAccessor server)) return;
        try {
            SaplingGrowth.GROW.invoke(sapling, server.getLevel(), pos, state, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** Built on first use: this helper's own initialiser loads no game class (HelperStaticInitTest). */
    private static final class SaplingGrowth {
        static final java.lang.invoke.MethodHandle GROW;

        static {
            Class<?> c = net.minecraft.world.level.block.SaplingBlock.class;
            try {
                GROW = java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup()).findSpecial(c, "advanceTree",
                        java.lang.invoke.MethodType.methodType(void.class, net.minecraft.server.level.ServerLevel.class, net.minecraft.core.BlockPos.class,
                                net.minecraft.world.level.block.state.BlockState.class, net.minecraft.util.RandomSource.class), c);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
