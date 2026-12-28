package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.DamagePredicate;
import net.minecraft.advancements.criterion.DistancePredicate;
import net.minecraft.advancements.criterion.DistanceTrigger;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Crackiness;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/** Vanilla members of 1.16 to 1.20.1 that 1.20.2 to 1.21.1 removed or replaced, for the rows of {@code forward/1.20.1}. */
public final class RemovedMembers1201 {
    private RemovedMembers1201() {}

    /** {@code CriteriaTriggers.getCriterion(id)}: null when there is none. The triggers are a registry since 1.20.3. */
    public static CriterionTrigger<?> criterion(Identifier id) {
        return BuiltInRegistries.TRIGGER_TYPES.getValue(id);
    }

    /** {@code new DistanceTrigger(id)}: triggers carry no id since 1.20.2; it is kept for the registration that follows. */
    public static DistanceTrigger newDistanceTrigger(Identifier id) {
        DistanceTrigger trigger = new DistanceTrigger();
        Round19Compat.TRIGGER_IDS.put(trigger, id);
        return trigger;
    }

    /** {@code new DistanceTrigger.TriggerInstance(id, player, startPosition, distance)}, marked as that trigger's for advancement builders. */
    public static DistanceTrigger.TriggerInstance distanceCondition(Identifier id, ContextAwarePredicate player, LocationPredicate start, DistancePredicate distance) {
        var condition = new DistanceTrigger.TriggerInstance(Round16Compat.optionalPredicate(player), Optional.ofNullable(start), Optional.ofNullable(distance));
        CriterionTrigger<?> trigger = criterion(id);
        if (trigger != null) Round6Compat.MADE_BY.put(condition, trigger);
        return condition;
    }

    /** {@code Criterion.criterionFromJson(json, context)}. */
    public static Criterion<?> criterionFromJson(JsonObject json, LegacyDeserializationContext context) {
        Criterion<?> criterion = CritCompat.decode(Criterion.CODEC, json);
        if (criterion == null) throw new JsonSyntaxException("Invalid criterion of " + context.getAdvancementId());
        return criterion;
    }

    /** The reader of saved data, which gets the registries too since 1.20.5. */
    public static <T> BiFunction<CompoundTag, HolderLookup.Provider, T> withRegistries(Function<CompoundTag, T> read) {
        return (tag, registries) -> read.apply(tag);
    }

    /** {@code EntityDataSerializer.simpleId(map)}: a value written as its number in the map. */
    public static <T> EntityDataSerializer<T> simpleId(IdMap<T> map) {
        return EntityDataSerializer.forValueType(ByteBufCodecs.idMapper(map));
    }

    /** The item number {@code addItemToSlot(items, slot, amount, y, x)} took from the iterator itself: 0 (no item) at its end. */
    public static Integer nextItem(java.util.Iterator<Integer> items) {
        return items.hasNext() ? items.next() : 0;
    }

    /** {@code jukebox.isRecordPlaying()}. */
    public static boolean isRecordPlaying(JukeboxBlockEntity jukebox) {
        return jukebox.getSongPlayer().isPlaying();
    }

    /** {@code IronGolem.Crackiness.byFraction(health)}: 1.21.1 has the golem's thresholds beside the wolf armor's. */
    public static Crackiness.Level golemCrackiness(float fraction) {
        return Crackiness.GOLEM.byFraction(fraction);
    }

    /** {@code Frog.TEMPTATION_ITEM}: the slime ball, since 1.20.5 an item tag. */
    public static Ingredient frogFood() {
        return Ingredient.of(ItemTags.FROG_FOOD);
    }

    /** {@code ServerGamePacketListenerImpl.MAX_INTERACTION_DISTANCE}: the square of the 6 blocks up to which the server accepted a click (an attribute now). */
    public static double maxInteractionDistance() {
        return 36.0;
    }

    /** Forge's {@code ServerPlayerGameMode.removeBlock(pos, canHarvest)}; NeoForge's takes the state too. */
    public static boolean removeBlock(ServerPlayerGameMode mode, BlockPos pos, boolean canHarvest) {
        return mode.removeBlock(pos, mode.level.getBlockState(pos), canHarvest);
    }

    /**
     * {@code structureCheck.checkStart(chunk, structure, skipKnown)}: 1.21.1 also asks the placement whether the chunk may hold the structure at all
     * (its frequency), which 1.20.1 left to the caller; this placement always says yes.
     */
    public static StructureCheckResult checkStart(StructureCheck check, ChunkPos chunk, Structure structure, boolean skipKnown) {
        return check.checkStart(chunk, structure, new RandomSpreadStructurePlacement(1, 0, RandomSpreadType.LINEAR, 0), skipKnown);
    }

    /** {@code DistancePredicate.ANY}: a predicate without a condition. */
    public static DistancePredicate distanceAny() {
        MinMaxBounds.Doubles any = MinMaxBounds.Doubles.ANY;
        return new DistancePredicate(any, any, any, any, any);
    }

    /** {@code DamagePredicate.ANY}: a predicate without a condition. */
    public static DamagePredicate damageAny() {
        return DamagePredicate.Builder.damageInstance().build();
    }

    /** {@code animal.reassessTameGoals()}: vanilla's own did nothing (cats override it). */
    public static void reassessTameGoals(TamableAnimal animal) {}

    /** {@code goal.teleportToOwner()}: the animal does it itself since 1.21. */
    public static void teleportToOwner(FollowOwnerGoal goal) {
        goal.tamable.tryToTeleportToOwner();
    }

    /** The contents of a bundle tooltip, which {@code new ClientBundleTooltip(tooltip)} takes itself now. */
    public static BundleContents contents(BundleTooltip tooltip) {
        return tooltip.contents();
    }

    /** {@code respawnPacket.getDimension()} and the like: 1.20.2 put them together in one record. */
    public static ResourceKey<Level> respawnDimension(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().dimension();
    }

    public static ResourceKey<DimensionType> respawnDimensionType(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().dimensionType().unwrapKey().orElse(null);
    }

    public static net.minecraft.world.level.GameType respawnGameType(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().gameType();
    }

    public static net.minecraft.world.level.GameType respawnPreviousGameType(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().previousGameType();
    }

    public static boolean respawnDebug(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().isDebug();
    }

    public static boolean respawnFlat(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().isFlat();
    }

    public static java.util.Optional<net.minecraft.core.GlobalPos> respawnLastDeath(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().lastDeathLocation();
    }

    public static int respawnPortalCooldown(ClientboundRespawnPacket packet) {
        return packet.commonPlayerSpawnInfo().portalCooldown();
    }
}
