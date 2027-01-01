package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorMaterial;

/**
 * 1.19.2 entity and armor calls on 1.21.1 (stage C rows): armor pieces named their equipment slot where 1.19.4 introduced {@link ArmorItem.Type};
 * the walk animation fields became {@code WalkAnimationState}; Forge's reach getters became attributes.
 */
public final class Entities1192 {
    private Entities1192() {}

    /** {@code super.positionRider(passenger)} of a 1.19.2 vehicle: the move the final {@code Entity.positionRider(Entity)} passes (forward/1.19.2/mc-calls.tsv). */
    public static net.minecraft.world.entity.Entity.MoveFunction setPosMove(net.minecraft.world.entity.Entity passenger) {
        return net.minecraft.world.entity.Entity::setPos;
    }

    /**
     * A 1.19.2 call of {@code entity.getControllingPassenger()} (typed Entity; 1.19.4 typed it LivingEntity): the entity's controlling passenger
     * (forward/1.19.2/mc-calls.tsv). The generated member table had matched it to 1.20's {@code getControlledVehicle} (the vehicle this entity steers,
     * the other way round), so a mount's rider check answered null.
     */
    public static net.minecraft.world.entity.Entity controllingPassenger(net.minecraft.world.entity.Entity entity) {
        return entity.getControllingPassenger();
    }

    /** A 1.19.2 mount's {@code getControllingPassenger()} answer as 1.21.1 asks it (forward/1.19.2/mc-bridges.tsv): only a living passenger steers. */
    public static net.minecraft.world.entity.LivingEntity livingController(net.minecraft.world.entity.Entity controller) {
        return controller instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    // ------------------------------------------------------------------ armor: slot <-> type

    /** The armor type of a 1.19.2 slot (a slot that is no armor slot, as some mods pass, counts as the chest plate). */
    public static ArmorItem.Type armorType(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ArmorItem.Type.HELMET;
            case LEGS -> ArmorItem.Type.LEGGINGS;
            case FEET -> ArmorItem.Type.BOOTS;
            default -> ArmorItem.Type.CHESTPLATE;
        };
    }

    /** The slot a 1.19.2 material method was asked about, for a type. */
    public static EquipmentSlot slot(ArmorItem.Type type) {
        return type.getSlot();
    }

    /** {@code new ArmorItem(material, slot, properties)}: the durability 1.19.2 derived from the material and slot. */
    public static Item.Properties armorProperties(LegacyArmorMaterial material, EquipmentSlot slot, Item.Properties props) {
        return ArmorCompat.properties(material, armorType(slot), props);
    }

    /** An armor item's {@code slot} field (protected until 1.19.4, read by subclasses): the slot of its 1.21.1 armor type. */
    public static EquipmentSlot armorSlot(ArmorItem item) {
        return item.getEquipmentSlot();
    }

    /** {@code material.getDefenseForSlot(slot)}. */

    public static int defenseForSlot(LegacyArmorMaterial material, EquipmentSlot slot) {
        return material.getDefenseForType(armorType(slot));
    }

    /** {@code material.getDurabilityForSlot(slot)}. */
    public static int durabilityForSlot(LegacyArmorMaterial material, EquipmentSlot slot) {
        return material.getDurabilityForType(armorType(slot));
    }

    // ------------------------------------------------------------------ living entities and players

    /** {@code entity.animationPosition}. */
    public static float animationPosition(LivingEntity e) {
        return e.walkAnimation.position();
    }

    /** {@code entity.animationSpeed}. */
    public static float animationSpeed(LivingEntity e) {
        return e.walkAnimation.speed();
    }

    /** {@code entity.animationSpeedOld}: the speed of the last tick (the state lerps from it). */
    public static float animationSpeedOld(LivingEntity e) {
        return e.walkAnimation.speed(0.0F);
    }

    /** {@code entity.animationSpeed = value}. */
    public static void setAnimationSpeed(LivingEntity e, float value) {
        e.walkAnimation.setSpeed(value);
    }

    /** {@code entity.animationPosition = value} / {@code animationSpeedOld = value}: the walk state has no setter for them; the write is dropped. */
    public static void setAnimationIgnored(LivingEntity e, float value) {}

    /** {@code spawner.setEntityId(type)}: 1.21.1 asks for a level, random and position, used only when there is no next spawn entry yet. */
    public static void setEntityId(net.minecraft.world.level.BaseSpawner spawner, EntityType<?> type) {
        spawner.setEntityId(type, noLevel(), newRandom(), noPosition());
    }

    /** What {@code super.setEntityId(type)} of a mod's spawner has no value for (as in {@link #setEntityId}). */
    @javax.annotation.Nullable
    public static net.minecraft.world.level.Level noLevel() {
        return null;
    }

    public static net.minecraft.util.RandomSource newRandom() {
        return net.minecraft.util.RandomSource.create();
    }

    public static BlockPos noPosition() {
        return BlockPos.ZERO;
    }

    /** Forge's {@code player.getReachDistance()}: the block interaction range attribute. */
    public static double reachDistance(Player p) {
        return p.blockInteractionRange();
    }

    /** Forge's {@code player.getAttackRange()}: the entity interaction range attribute. */
    public static double attackRange(Player p) {
        return p.entityInteractionRange();
    }

    /** Forge's {@code player.canHit(entity, padding)}. */
    public static boolean canHit(Player p, Entity target, double padding) {
        return p.canInteractWithEntity(target, padding);
    }

    /** {@code goalSelector.removeAllGoals()}. */
    public static void removeAllGoals(GoalSelector goals) {
        goals.removeAllGoals(goal -> true);
    }

    /** {@code resultContainer.awardUsedRecipes(player)}: the crafted-with items (only the crafting trigger reads them) were not passed in 1.19.2. */
    public static void awardUsedRecipes(ResultContainer container, Player player) {
        container.awardUsedRecipes(player, List.of());
    }

    /** The client settings a server player starts with (1.19.2 passed the chat signing key, which 1.21.1 sends later). */
    public static net.minecraft.server.level.ClientInformation clientInfo(@Nullable net.minecraft.world.entity.player.ProfilePublicKey key) {
        return net.minecraft.server.level.ClientInformation.createDefault();
    }

    /** {@code itemEntity.getThrower()}: the UUID of the entity that threw it, while that entity is loaded (1.21.1 keeps the UUID private). */
    @Nullable
    public static java.util.UUID thrower(net.minecraft.world.entity.item.ItemEntity item) {
        Entity owner = item.getOwner();
        return owner != null ? owner.getUUID() : null;
    }

    // ------------------------------------------------------------------ spawning

    /**
     * {@code type.spawn(level, tag, customName, player, pos, spawnType, alignPosition, invertY)}: 1.20 folded the tag and the name into a callback that
     * runs on the entity before it is added.
     */
    @Nullable
    public static <T extends Entity> T spawn(EntityType<T> type, ServerLevel level, @Nullable CompoundTag tag, @Nullable Component name,
            @Nullable Player player, BlockPos pos, MobSpawnType spawnType, boolean alignPosition, boolean invertY) {
        return type.spawn(level, e -> configure(level, tag, name, player, e), pos, spawnType, alignPosition, invertY);
    }

    /** {@code type.create(level, tag, customName, player, pos, spawnType, alignPosition, invertY)}: as {@link #spawn}, without adding the entity. */
    @Nullable
    public static <T extends Entity> T create(EntityType<T> type, ServerLevel level, @Nullable CompoundTag tag, @Nullable Component name,
            @Nullable Player player, BlockPos pos, MobSpawnType spawnType, boolean alignPosition, boolean invertY) {
        return type.create(level, e -> configure(level, tag, name, player, e), pos, spawnType, alignPosition, invertY);
    }

    /**
     * {@code type.create(level)}: until 1.19.2 only the type's factory was asked, so a mod could make an entity for no level (to read its size or draw
     * it). 1.19.3 asks the level first which features are on.
     */
    @Nullable
    public static <T extends Entity> T create(EntityType<T> type, @Nullable net.minecraft.world.level.Level level) {
        return level != null || type.getClass() != EntityType.class ? type.create(level) : type.factory.create(type, null);
    }

    /** The profiler a new mob gives its goals. 1.15.2 made a mob for no level too; such goals measure nothing. */
    public static java.util.function.Supplier<net.minecraft.util.profiling.ProfilerFiller> goalProfiler(@Nullable net.minecraft.world.level.Level level,
            java.util.function.Supplier<java.util.function.Supplier<net.minecraft.util.profiling.ProfilerFiller>> ofLevel) {
        return level != null ? ofLevel.get() : () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE;
    }

    private static void configure(ServerLevel level, @Nullable CompoundTag tag, @Nullable Component name, @Nullable Player player, Entity e) {
        if (name != null) e.setCustomName(name);
        org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.updateCustomEntityTag(level, player, e, tag); // the stack's tag: its "EntityTag"
    }

    // ------------------------------------------------------------------ variant tables (static arrays until 1.19.3)

    private static net.minecraft.world.entity.animal.axolotl.Axolotl.Variant[] axolotlById;

    /**
     * {@code Axolotl.Variant.BY_ID} (forward/1.19.2/mc-fields.tsv): a public array of the variants ordered by id in 1.19.2, a private
     * {@code IntFunction} since 1.19.3. One array, as the 1.19.2 field was one; a mod that writes into it changes only this copy.
     */
    public static net.minecraft.world.entity.animal.axolotl.Axolotl.Variant[] axolotlVariantsById() {
        var a = axolotlById;
        if (a == null) {
            a = java.util.Arrays.stream(net.minecraft.world.entity.animal.axolotl.Axolotl.Variant.values())
                    .sorted(java.util.Comparator.comparingInt(net.minecraft.world.entity.animal.axolotl.Axolotl.Variant::getId))
                    .toArray(net.minecraft.world.entity.animal.axolotl.Axolotl.Variant[]::new);
            axolotlById = a;
        }
        return a;
    }

    /** The answer of a mod's {@code rideableUnderWater()} or {@code canBeRiddenInWater(rider)} to {@code dismountsUnderwater()}. */
    public static boolean dismounts(boolean rideable) {
        return !rideable;
    }

    /** The rider {@code canBeRiddenInWater(rider)} is asked about: {@code dismountsUnderwater()} names none. */
    public static Entity rider(Object vehicle) {
        return ((Entity) vehicle).getFirstPassenger();
    }
}
