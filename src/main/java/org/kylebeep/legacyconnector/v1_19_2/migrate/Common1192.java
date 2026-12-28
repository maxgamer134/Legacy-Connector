package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Forward stage C (1.19.2 -> 1.20.1): common (both sides) members whose shape 1.19.3 and later changed, found by the offline probe of a 1.19.2 pack
 * (rows: forward/1.19.2/mc-calls.tsv, mc-fields.tsv). Each helper does what the 1.19.2 member did, with the 1.21.1 API.
 */
public final class Common1192 {
    private Common1192() {}

    // ---- nbt, text, effects --------------------------------------------------------------------------------------------------

    /** 1.19.2 {@code DataFixTypes.getType()}: the constant's type reference (a private field since 1.20). */
    public static com.mojang.datafixers.DSL.TypeReference dataFixType(net.minecraft.util.datafix.DataFixTypes types) {
        return ((org.kylebeep.legacyconnector.mixin.DataFixTypesAccess1192) (Object) types).legacyconnector$type();
    }

    /** {@code NbtUtils.readBlockState(tag)}: 1.19.3 added the block lookup; the game's block registry, as 1.19.2 read it. */
    public static BlockState readBlockState(CompoundTag tag) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    /** {@code new TranslatableContents(key)}: no fallback, no arguments. */
    public static TranslatableContents translatable(String key) {
        return new TranslatableContents(key, null, TranslatableContents.NO_ARGS);
    }

    /** {@code =args} token of a {@code TranslatableContents} subclass's 1.19.2 super call: no fallback key (1.19.2 had none). */
    public static String noFallback() {
        return null;
    }

    /** {@code =args} token of a {@code TranslatableContents} subclass's {@code super(key)}: the empty argument array 1.19.2 used. */
    public static Object[] noArgs() {
        return TranslatableContents.NO_ARGS;
    }

    /** {@code new TranslatableContents(key, args)}: no fallback. */
    public static TranslatableContents translatable(String key, Object[] args) {
        return new TranslatableContents(key, null, args);
    }

    /**
     * 1.19.2's {@code MobEffectInstance.setNoCounter(flag)}: the effect list shows "**:**" in place of the time (MobEffectUtil.formatDuration). Kept per
     * instance in the store the 1.16 layer uses, which the layer's formatDuration hook reads.
     */
    public static void setNoCounter(MobEffectInstance effect, boolean noCounter) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.BlockItem1165.setNoCounter(effect, noCounter);
    }

    /** 1.19.2's {@code MobEffectInstance.isNoCounter()}. */
    public static boolean isNoCounter(MobEffectInstance effect) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.BlockItem1165.isNoCounter(effect);
    }

    /** {@code MobEffectUtil.formatDuration(effect, factor)}: 1.19.2 answered the text ("1:30", "**:**"); the game's normal 20 ticks a second. */
    public static String formatDuration(MobEffectInstance effect, float factor) {
        return MobEffectUtil.formatDuration(effect, factor, 20.0F).getString();
    }

    // ---- math ------------------------------------------------------------------------------------------------------------------

    /** {@code Mth.fastInvSqrt(float)} (gone): the inverse square root. */
    public static float fastInvSqrt(float value) {
        return Mth.invSqrt(value);
    }

    /** {@code Mth.fastFloor(double)} (gone): the floor. */
    public static int fastFloor(double value) {
        return Mth.floor(value);
    }

    /** {@code Direction.fromNormal(x, y, z)}: renamed {@code fromDelta}. */
    public static Direction fromNormal(int x, int y, int z) {
        return Direction.fromDelta(x, y, z);
    }

    /** {@code Direction.fromNormal(BlockPos)}: the direction of a unit offset, or null. */
    public static Direction fromNormal(BlockPos normal) {
        return Direction.fromDelta(normal.getX(), normal.getY(), normal.getZ());
    }

    // ---- sounds ------------------------------------------------------------------------------------------------------------------

    /** {@code NoteBlockInstrument.getSoundEvent()}: a holder since 1.19.3. */
    public static SoundEvent instrumentSound(NoteBlockInstrument instrument) {
        return instrument.getSoundEvent().value();
    }

    /** {@code new ClientboundSoundPacket(sound, source, x, y, z, volume, pitch, seed)}: the packet takes the sound's holder. */
    public static ClientboundSoundPacket soundPacket(SoundEvent sound, SoundSource source, double x, double y, double z, float volume, float pitch, long seed) {
        return new ClientboundSoundPacket(Sounds1192.holder(sound), source, x, y, z, volume, pitch, seed);
    }

    // ---- entities ------------------------------------------------------------------------------------------------------------------

    /** {@code new ClientboundAddEntityPacket(entity)}: the entity at its own position, no extra data. */
    public static ClientboundAddEntityPacket addEntityPacket(Entity entity) {
        return new ClientboundAddEntityPacket(entity, 0, entity.blockPosition());
    }

    /** {@code new ClientboundAddEntityPacket(entity, data)}. */
    public static ClientboundAddEntityPacket addEntityPacket(Entity entity, int data) {
        return new ClientboundAddEntityPacket(entity, data, entity.blockPosition());
    }

    // ---- commands ------------------------------------------------------------------------------------------------------------------

    /** {@code BlockStateParser.parseForBlock(Registry<Block>, reader, allowNbt)}: the registry's lookup. */
    public static BlockStateParser.BlockResult parseForBlock(Registry<Block> blocks, StringReader reader, boolean allowNbt) throws CommandSyntaxException {
        return BlockStateParser.parseForBlock(blocks.asLookup(), reader, allowNbt);
    }

    public static BlockStateParser.BlockResult parseForBlock(Registry<Block> blocks, String input, boolean allowNbt) throws CommandSyntaxException {
        return BlockStateParser.parseForBlock(blocks.asLookup(), input, allowNbt);
    }

    public static Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parseForTesting(Registry<Block> blocks, StringReader reader, boolean allowNbt)
            throws CommandSyntaxException {
        return BlockStateParser.parseForTesting(blocks.asLookup(), reader, allowNbt);
    }

    public static Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parseForTesting(Registry<Block> blocks, String input, boolean allowNbt)
            throws CommandSyntaxException {
        return BlockStateParser.parseForTesting(blocks.asLookup(), input, allowNbt);
    }

    /** {@code new CommandBuildContext(registryAccess)}: every feature enabled, as 1.19.2 had no feature flags. */
    public static CommandBuildContext commandBuildContext(RegistryAccess access) {
        return CommandBuildContext.simple(access, FeatureFlags.REGISTRY.allFlags());
    }

    /**
     * {@code context.missingTagAccessPolicy(policy)} (1.19.2): 1.21.1's command context has no such setting (a mod's dev command set it before
     * building its arguments); nothing changes.
     */
    public static void missingTagAccessPolicy(CommandBuildContext context, MissingTagAccessPolicy1192 policy) {
    }

    // ---- registries and world generation ---------------------------------------------------------------------------------------------

    /** {@code RegistryAccess.BUILTIN}: the built-in registries (the world's once one is loaded), see {@link BuiltinRegistries1192#access()}. */
    public static Supplier<RegistryAccess.Frozen> builtinAccess() {
        return () -> (RegistryAccess.Frozen) BuiltinRegistries1192.access();
    }

    /**
     * {@code WritableRegistry.register(key, value, lifecycle)}: the lifecycle as registration info. A 1.19.2 mod that makes a registry of its own at the
     * end of {@code BuiltinRegistries.bootstrap} (Repurposed Structures' json conditions) does so at the end of 1.21.1's
     * {@code BuiltInRegistries.createContents}, where the root registry is still writable (a C row of {@code mixin-targets.tsv}). When such a registry
     * still arrives after the root was frozen (a class first initialized later), it is added late, as a fallback: only a registry in a translated mod's
     * namespace, only on the thread that owns the registries (main, server or render thread; never a reload worker), refrozen in all cases, and counted
     * as a {@code workaround} problem. Otherwise the mod keeps its registry object alone (a direct holder), counted as {@code dropped_data}: other mods
     * cannot look it up.
     */
    public static <T> Holder<T> register(WritableRegistry<T> registry, ResourceKey<T> key, T value, Lifecycle lifecycle) {
        RegistrationInfo info = new RegistrationInfo(Optional.empty(), lifecycle);
        try {
            return registry.register(key, value, info);
        } catch (IllegalStateException e) {
            if (registry != net.minecraft.core.registries.BuiltInRegistries.REGISTRY || !(value instanceof net.minecraft.core.Registry<?>)) throw e;
            return registerLateRegistry(registry, key, value, info, e);
        }
    }

    private static boolean ownsRegistries(Thread t) {
        String name = t.getName();
        return name.equals("main") || name.equals("Server thread") || name.equals("Render thread");
    }

    private static boolean translatedNamespace(String ns) {
        try {
            return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(ns);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static synchronized <T> Holder<T> registerLateRegistry(WritableRegistry<T> root, ResourceKey<T> key, T value, RegistrationInfo info,
            IllegalStateException frozen) {
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201");
        String why;
        if (!translatedNamespace(key.location().getNamespace())) {
            why = "its namespace is not a translated mod's";
        } else if (!ownsRegistries(Thread.currentThread())) {
            why = "it was made on " + Thread.currentThread().getName() + ", not on the thread that owns the registries";
        } else if (!(root instanceof net.minecraft.core.MappedRegistry<T> mapped)) {
            why = "the root registry cannot be unfrozen";
        } else {
            why = null;
            try {
                mapped.unfreeze();
                Holder<T> holder = mapped.register(key, value, info);
                log.warn("1.19.2 registry {} was made after the registries were frozen; it was added to the root registry late", key.location());
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.WORKAROUND,
                        key.location(), "registry made after the registries were frozen, added to the root registry late");
                return holder;
            } catch (RuntimeException e) {
                frozen.addSuppressed(e);
                why = "adding it failed: " + e;
            } finally {
                try {
                    mapped.freeze();
                } catch (RuntimeException e) {
                    log.warn("Refreezing the root registry after adding {} failed", key.location(), e);
                }
            }
        }
        log.warn("1.19.2 registry {} is made after the registries were frozen and stays the mod's own ({}); other mods cannot look it up",
                key.location(), why, frozen);
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_DATA,
                key.location(), "registry made after the registries were frozen, not in the root registry (" + why + ")");
        return Holder.direct(value);
    }

    /** {@code new NoiseBasedChunkGenerator(structureSets, noises, biomeSource, settings)}: the generator needs only the last two since 1.19.3. */
    public static NoiseBasedChunkGenerator noiseGenerator(Registry<?> structureSets, Registry<?> noises, BiomeSource biomeSource,
            Holder<NoiseGeneratorSettings> settings) {
        return new NoiseBasedChunkGenerator(biomeSource, settings);
    }

    /** {@code StructureTemplatePool.getFallback()}: the fallback pool's id (a holder since 1.19.3); {@code minecraft:empty} for an unregistered one. */
    public static Identifier poolFallback(StructureTemplatePool pool) {
        return pool.getFallback().unwrapKey().map(ResourceKey::location).orElse(Identifier.withDefaultNamespace("empty"));
    }

    /**
     * The replaceable-blocks predicate 1.20 added to {@code HugeFungusConfiguration} (its 1.19.2 constructor, also a mod subclass's super call, gets
     * it inserted before {@code planted}). 1.19.2 let an unplanted fungus replace any plant; the trees' replaceable blocks, saplings and small flowers
     * stand for those (tags, read when the fungus grows, so nothing is bound while mods load).
     */
    public static BlockPredicate fungusReplaceable(boolean planted) {
        return BlockPredicate.anyOf(BlockPredicate.matchesTag(BlockTags.REPLACEABLE_BY_TREES), BlockPredicate.matchesTag(BlockTags.SAPLINGS),
                BlockPredicate.matchesTag(BlockTags.SMALL_FLOWERS));
    }

    /** {@code StructureTemplate.load(tag)}: the game's block registry, as 1.19.2 read it. */
    public static void loadTemplate(StructureTemplate template, CompoundTag tag) {
        template.load(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    // --- ATM8 client gaps
    /**
     * {@code RecipeManager.getAllRecipesFor(type)} of 1.19.2 code: smithing had one kind of recipe then (the upgrade recipe, now the transform recipe), and
     * 1.19.2 code casts every smithing recipe to it; the trim recipes 1.19.4 added are left out of what it sees (an item list plugin and its addon failed
     * to register their smithing recipes, pack client run 42). Other types are the list 1.20.1 code gets.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.List allRecipesFor(net.minecraft.world.item.crafting.RecipeManager manager, net.minecraft.world.item.crafting.RecipeType type) {
        java.util.List all = org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.getAllRecipesFor(manager, type);
        return smithingAsIn1192(type, all);
    }

    /** {@code RecipeManager.byType(type)} (1.16-1.19.2, read by JEI 1.16's smithing category): for smithing only the transform recipes. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.Map byType(net.minecraft.world.item.crafting.RecipeManager manager, net.minecraft.world.item.crafting.RecipeType type) {
        return smithingAsIn1192(type, (java.util.Map) org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.byType(manager, type));
    }

    /** {@code RecipeManager.getRecipesFor(type, container, level)}: for smithing only the transform recipes. */
    public static java.util.List recipesFor(net.minecraft.world.item.crafting.RecipeManager manager, net.minecraft.world.item.crafting.RecipeType type,
            net.minecraft.world.Container container, net.minecraft.world.level.Level level) {
        return smithingAsIn1192(type, org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.getRecipesFor(manager, type, container, level));
    }

    /** {@code RecipeManager.getRecipeFor(type, container, level)}: for smithing the first transform recipe that matches. */
    @SuppressWarnings("rawtypes")
    public static java.util.Optional recipeFor(net.minecraft.world.item.crafting.RecipeManager manager, net.minecraft.world.item.crafting.RecipeType type,
            net.minecraft.world.Container container, net.minecraft.world.level.Level level) {
        if (type != net.minecraft.world.item.crafting.RecipeType.SMITHING) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.getRecipeFor(manager, type, container, level);
        }
        return recipesFor(manager, type, container, level).stream().findFirst();
    }

    /** The recipes by id 1.19.2 code may see of a type: for smithing only the transform recipes; any other type unchanged. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static java.util.Map smithingAsIn1192(net.minecraft.world.item.crafting.RecipeType type, java.util.Map all) {
        if (type != net.minecraft.world.item.crafting.RecipeType.SMITHING) return all;
        java.util.Map out = new java.util.LinkedHashMap();
        all.forEach((id, r) -> {
            if (r instanceof net.minecraft.world.item.crafting.SmithingTransformRecipe) out.put(id, r);
        });
        return out;
    }

    /** The recipes 1.19.2 code may see of a type: for smithing only the transform recipes; any other type unchanged. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static java.util.List smithingAsIn1192(net.minecraft.world.item.crafting.RecipeType type, java.util.List all) {
        if (type != net.minecraft.world.item.crafting.RecipeType.SMITHING) return all;
        return (java.util.List) all.stream().filter(r -> r instanceof net.minecraft.world.item.crafting.SmithingTransformRecipe).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }
    // --- END ATM8 client gaps
}
