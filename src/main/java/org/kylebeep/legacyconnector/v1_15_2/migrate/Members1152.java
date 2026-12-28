package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.OptionalDynamic;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/**
 * Members of 1.14 and 1.15 that later versions renamed or reshaped ({@code forward/1.15.2/mc-calls.tsv}, batch 21); both sides. The DataFixerUpper of those
 * versions answered an {@code Optional} where 1.16's answers a {@code DataResult}.
 */
public final class Members1152 {
    private Members1152() {}

    // ------------------------------------------------------------------ dynamics

    public static Optional<String> asString(Dynamic<?> dynamic) {
        return dynamic.asString().result();
    }

    public static Optional<String> asString(OptionalDynamic<?> dynamic) {
        return dynamic.asString().result();
    }

    public static Optional<Number> asNumber(Dynamic<?> dynamic) {
        return dynamic.asNumber().result();
    }

    public static Optional<Number> asNumber(OptionalDynamic<?> dynamic) {
        return dynamic.asNumber().result();
    }

    public static Optional<? extends Stream<? extends Dynamic<?>>> asStreamOpt(Dynamic<?> dynamic) {
        return dynamic.asStreamOpt().result();
    }

    public static Optional<? extends Stream<? extends Dynamic<?>>> asStreamOpt(OptionalDynamic<?> dynamic) {
        return dynamic.asStreamOpt().result();
    }

    public static Optional<? extends Dynamic<?>> get(OptionalDynamic<?> dynamic) {
        return dynamic.result();
    }

    /** {@code dynamic.get(key).map(reader)}: a reader that answered null left the Optional empty. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional<?> map(OptionalDynamic<?> dynamic, Function<?, ?> reader) {
        return ((Optional) dynamic.result()).map(reader);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional<?> flatMap(OptionalDynamic<?> dynamic, Function<?, ?> reader) {
        return ((Optional) dynamic.result()).flatMap(reader);
    }

    /** {@code ops.mergeInto(map, key, value)}: the map with the entry, or the map itself when it is none. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object mergeInto(DynamicOps<?> ops, Object map, Object key, Object value) {
        return ((DynamicOps) ops).mergeToMap(map, key, value).result().orElse(map);
    }

    /** {@code BlockState.serialize(ops, state)}: the name and the properties, the form {@code BlockState.CODEC} still writes. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Dynamic<?> serializeState(DynamicOps<?> ops, BlockState state) {
        return new Dynamic(ops, BlockState.CODEC.encodeStart((DynamicOps) ops, state).getOrThrow());
    }

    // ------------------------------------------------------------------ blocks and levels

    /** {@code block.getMapColor(state, level, pos)}: the called block's colour, also for the state of another block. */
    public static MapColor mapColor(net.minecraft.world.level.block.Block block, BlockState state, BlockGetter level, BlockPos pos) {
        return state.getBlock() == block ? state.getMapColor(level, pos) : block.getMapColor(state, level, pos, block.defaultMapColor());
    }

    /** {@code super.getMapColor(state, level, pos)}: the colour of the block's properties. */
    public static MapColor superMapColor(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        // 1.15 answered this.materialColor, also when asked with another block's state
        return block instanceof Block b && state.getBlock() != b ? b.defaultMapColor() : state.mapColor;
    }

    /** {@code chunkSource.isInAccessibleChunk(entity)}: the entity's chunk is loaded fully. */
    public static boolean isInAccessibleChunk(ServerChunkCache chunks, Entity entity) {
        return chunks.getChunkNow(Mth.floor(entity.getX()) >> 4, Mth.floor(entity.getZ()) >> 4) != null;
    }

    /** 1.14's {@code level.getHorizonHeight()} (the client level's since 1.15). */
    public static double horizonHeight(Level level) {
        return level.isClientSide() ? ClientMembers1152.horizonHeight(level) : 63.0;
    }

    /** {@code furnace.awardResetAndExperience(player)}: the recipes used and their experience for the player. */
    public static void awardResetAndExperience(AbstractFurnaceBlockEntity furnace, Player player) {
        if (player instanceof ServerPlayer server) furnace.awardUsedRecipesAndPopExperience(server);
    }

    /** {@code =args} token: the category of a game rule registered without one. */
    public static GameRules.Category miscCategory() {
        return GameRules.Category.MISC;
    }

    // ------------------------------------------------------------------ entities

    public static Component displayNameWithUuid(Player player) {
        return Component.literal("").append(player.getName()).append(" (").append(player.getGameProfile().getId().toString()).append(")");
    }

    /** {@code horse.getVariant()}: the coat colour, and the markings from bit 8. */
    public static int horseVariant(Horse horse) {
        return horse.getVariant().getId() | horse.getMarkings().getId() << 8;
    }

    public static void setHorseVariant(Horse horse, int variant) {
        org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setHorseTypeVariant(horse, variant);
    }

    /** {@code =args} token of {@code new EndermanLookForPlayerGoal(enderman)}: whom the enderman is angry at (1.16 passes it in). */
    public static java.util.function.Predicate<net.minecraft.world.entity.LivingEntity> angryAt(net.minecraft.world.entity.monster.EnderMan enderman) {
        return enderman::isAngryAt;
    }

    private static java.lang.reflect.Method updateInWater;

    /** {@code entity.updateInWaterState()} asked from outside the entity: protected since 1.16, a mod's own override answers too. */
    public static boolean updateInWaterState(Entity entity) {
        try {
            if (updateInWater == null) {
                updateInWater = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Entity.class, "updateInWaterStateAndDoFluidPushing");
            }
            return (Boolean) updateInWater.invoke(entity);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ tags

    /** Counts tag reloads from the first question on: a cache compares two answers, the number itself means nothing. */
    private static final class Generation {
        private static volatile int count = 1;

        static {
            NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> count++);
        }
    }

    /** Forge's {@code BlockTags.getGeneration()}: changes whenever the tags are loaded again. */
    public static int tagGeneration() {
        return Generation.count;
    }
}
