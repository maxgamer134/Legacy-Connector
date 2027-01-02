package org.kylebeep.legacyconnector.v1_19_2.migrate;

import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * 1.19.2's {@code LootContext.Builder} (stage C renames the class to this one for 1.19.2 jars only): 1.20 split it into {@link LootParams.Builder}
 * (the parameters, what {@code Block.getDrops} takes) and a new {@code LootContext.Builder} (random and the context). This one keeps the old API over a
 * {@link LootParams.Builder}, which {@link #params()} hands to 1.21.1 code; a mod's {@code getDrops(state, builder)} override receives one made around
 * the builder vanilla passes ({@link Loot1192#wrap}).
 */
public class LegacyLootContextBuilder1192 {
    private final LootParams.Builder builder;
    /** The builder's own map under 1.19.2's name: a mod's mixin shadows it and puts a parameter in. */
    private final java.util.Map<LootContextParam<?>, Object> params;
    @Nullable
    private RandomSource random;
    private long seed;
    /**
     * 1.19.2's {@code luck} field (mods read and set it through access transformers). {@link #params()} and {@link #create} pass a value a mod set on
     * the field to the 1.21.1 builder; a wrapped vanilla builder keeps its own luck until then.
     */
    public float luck;
    private float passedLuck;

    public LegacyLootContextBuilder1192(ServerLevel level) {
        this(new LootParams.Builder(level));
    }

    LegacyLootContextBuilder1192(LootParams.Builder params) {
        this.builder = params;
        this.params = ObfuscationReflectionHelper.getPrivateValue(LootParams.Builder.class, params, "params");
    }

    /**
     * Forge 1.16-1.19's copy constructor {@code new LootContext.Builder(context)} (a loot modifier rolling another table with the context it was given):
     * the level, random, luck and the vanilla parameters of the context. A 1.21.1 context does not list its parameters, so mod-defined ones and the
     * dynamic drops are not copied.
     */
    public LegacyLootContextBuilder1192(LootContext context) {
        this(new LootParams.Builder(context.getLevel()));
        withRandom(context.getRandom());
        withLuck(context.getLuck());
        for (LootContextParam<?> p : VANILLA_PARAMS) copy(context, p);
    }

    private static final java.util.List<LootContextParam<?>> VANILLA_PARAMS = java.util.List.of(
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.LAST_DAMAGE_PLAYER,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.DIRECT_ATTACKING_ENTITY,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_STATE,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ENCHANTMENT_LEVEL,
            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ENCHANTMENT_ACTIVE);

    private <T> void copy(LootContext context, LootContextParam<T> param) {
        builder.withOptionalParameter(param, context.getParamOrNull(param));
    }

    /** The 1.21.1 builder holding the parameters. */
    public LootParams.Builder params() {
        passLuck();
        return builder;
    }

    private void passLuck() {
        if (luck != passedLuck) {
            builder.withLuck(luck);
            passedLuck = luck;
        }
    }

    public LegacyLootContextBuilder1192 withRandom(RandomSource random) {
        this.random = random;
        return this;
    }

    public LegacyLootContextBuilder1192 withOptionalRandomSeed(long seed) {
        if (seed != 0L) this.random = RandomSource.create(seed);
        this.seed = seed;
        return this;
    }

    public LegacyLootContextBuilder1192 withOptionalRandomSeed(long seed, RandomSource fallback) {
        this.random = seed == 0L ? fallback : RandomSource.create(seed);
        this.seed = seed;
        return this;
    }

    public LegacyLootContextBuilder1192 withLuck(float luck) {
        this.luck = luck;
        this.passedLuck = luck;
        builder.withLuck(luck);
        return this;
    }

    public <T> LegacyLootContextBuilder1192 withParameter(LootContextParam<T> param, T value) {
        builder.withParameter(param, value);
        return this;
    }

    /**
     * Minecraft 1.13.2's {@code withPosition(pos)} (1.14: the {@code POSITION} parameter): the context's origin is the middle of that block.
     */
    public LegacyLootContextBuilder1192 func_204313_a(net.minecraft.core.BlockPos pos) {
        return withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(pos));
    }

    public <T> LegacyLootContextBuilder1192 withOptionalParameter(LootContextParam<T> param, @Nullable T value) {
        builder.withOptionalParameter(param, value);
        return this;
    }

    public LegacyLootContextBuilder1192 withDynamicDrop(ResourceLocation id, LegacyDynamicDrop1192 drop) {
        // the context of the roll itself is not handed on in 1.21.1: one of the same parameters stands in for it
        builder.withDynamicDrop(id, LegacyDynamicDrop1192.host(drop,
                () -> create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.EMPTY)));
        return this;
    }

    public ServerLevel getLevel() {
        return builder.getLevel();
    }

    public <T> T getParameter(LootContextParam<T> param) {
        // 1.18.2 and 1.19.2 threw this type and text for a missing one, 1.21.1 throws NoSuchElementException
        T value = builder.getOptionalParameter(param);
        if (value == null) throw new IllegalArgumentException("No parameter " + param);
        return value;
    }

    @Nullable
    public <T> T getOptionalParameter(LootContextParam<T> param) {
        return builder.getOptionalParameter(param);
    }

    /** The random a context made now uses: the one set, else one from the seed, else the level's (1.19.2's fallback). */
    RandomSource random() {
        if (random != null) return random;
        return seed != 0L ? RandomSource.create(seed) : builder.getLevel().getRandom();
    }

    /** {@code builder.create(paramSet)}: the parameters checked against the set, then a 1.21.1 context with this builder's random. */
    public LootContext create(LootContextParamSet set) {
        passLuck();
        LootParams.Builder outer = CREATING.get();
        CREATING.set(builder);
        try {
            return new LootContext.Builder(builder.create(set)).withOptionalRandomSource(random()).create(java.util.Optional.empty());
        } finally {
            if (outer == null) CREATING.remove();
            else CREATING.set(outer);
        }
    }

    /** The parameters a {@link #create} is making right now: its hooks ran already. */
    private static final ThreadLocal<LootParams.Builder> CREATING = new ThreadLocal<>();

    /**
     * The game makes a loot roll's parameters itself ({@code LootParams.Builder.create}), where 1.19.2 went through {@code LootContext.Builder.create}: a
     * mod's hooks there (a loot scripting mod adds a parameter to every context, and leaves loot without it alone) run on an old builder around the game's
     * one, so what they put in is part of the roll. Nothing to do when no mod has mixed into this class.
     */
    public static void vanillaCreates(LootParams.Builder params, LootContextParamSet set) {
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201.any(LegacyLootContextBuilder1192.class)) runCreateHooks(params, set);
    }

    static void runCreateHooks(LootParams.Builder params, LootContextParamSet set) {
        if (CREATING.get() != params) new LegacyLootContextBuilder1192(params).create(set);
    }
}
