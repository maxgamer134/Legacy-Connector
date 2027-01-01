package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;

/**
 * Forward stage A1, round 10 (entity-ai): 1.16 entity, mob and player members that later versions renamed, reshaped or dropped, for the calls
 * and overrides of {@code forward/1.16.5/mc-calls.tsv}, {@code mc-fields.tsv} and {@code mc-bridges.tsv} (blocks {@code r10-entity-ai}).
 */
public final class EntityAi1165 {
    private EntityAi1165() {
    }

    // ------------------------------------------------------------------ experience (1.16 getExperienceReward(Player); 1.19 getExperienceReward(); 1.21 getBaseExperienceReward())

    private static final MethodHandle BASE_EXPERIENCE = method(LivingEntity.class, "getBaseExperienceReward", MethodType.methodType(int.class));

    /**
     * The player argument 1.16 passed to {@code getExperienceReward(player)}: the player that last hurt the entity ({@code lastHurtByPlayer},
     * which {@code getKillCredit} answers first).
     */
    public static Player lastHurtByPlayer(Object entity) {
        return entity instanceof LivingEntity living && living.getKillCredit() instanceof Player player ? player : null;
    }

    /** {@code entity.getExperienceReward(player)} called on another entity: its base reward (a mod override is reached through the bridge). */
    public static int experienceReward(LivingEntity entity, Player player) {
        try {
            return (int) BASE_EXPERIENCE.invokeExact(entity);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ entities and mobs

    private static final VarHandle PLAYER_HURT_DIR = field(Player.class, "hurtDir", float.class);
    private static final Map<Entity, Boolean> FORCED_LOADING = new com.google.common.collect.MapMaker().weakKeys().makeMap(); // by identity: both sides' objects of an entity are equal (same id)

    /** {@code entity.setSlot(slot, stack)} (1.16; 1.17 answers a slot access: {@code getSlot(slot).set(stack)}): the same slot numbers. */
    public static boolean setSlot(Entity entity, int slot, ItemStack stack) {
        return entity.getSlot(slot).set(stack);
    }

    /**
     * {@code living.hurtDir = yaw}: since 1.19.4 only players keep the direction they were hurt from (the camera tilt); for others 1.21.1
     * answers 0 and keeps nothing.
     */
    public static void setHurtDir(LivingEntity living, float yaw) {
        if (living instanceof Player player) PLAYER_HURT_DIR.set(player, yaw);
    }

    /** The random 1.19 handed {@code populateDefaultEquipmentSlots}: the entity's own (as {@code finalizeSpawn} passes it). */
    public static RandomSource random(Entity entity) {
        return entity.getRandom();
    }

    /** {@code inventory.hurtArmor(source, damage)}: 1.16 wore all four armor pieces (1.17 took the slots). */
    public static void hurtArmor(Inventory inventory, DamageSource source, float damage) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round16Compat.hurtArmor(inventory, source, damage, new int[] {0, 1, 2, 3});
    }

    /** {@code shulker.setAttachPosition(pos)}: since 1.17 a shulker is attached where it stands; 1.16's tick moved it onto the position. */
    public static void setAttachPosition(Shulker shulker, BlockPos pos) {
        if (pos != null) shulker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    /** {@code endermite.setPlayerSpawned(spawned)}: 1.17 dropped the flag (endermen attack every endermite since); nothing to keep. */
    public static void setPlayerSpawned(net.minecraft.world.entity.monster.Endermite endermite, boolean spawned) {
    }

    /** {@code entity.forcedLoading}: 1.16 added such an entity even to an unloaded chunk; 1.17's entity sections always take it. Kept for reads. */
    public static boolean forcedLoading(Entity entity) {
        return FORCED_LOADING.getOrDefault(entity, Boolean.FALSE);
    }

    public static void setForcedLoading(Entity entity, boolean value) {
        FORCED_LOADING.put(entity, value);
    }

    /** {@code entity.checkAndResetForcedChunkAdditionFlag()}: the flag as it was, cleared. */
    public static boolean checkAndResetForcedLoading(Entity entity) {
        boolean was = forcedLoading(entity);
        if (was) setForcedLoading(entity, false);
        return was;
    }

    /** {@code EntityType.create(id, level)}: the type with that numeric registry id, or null (the 1.16 client spawn packets used it). */
    public static Entity createById(int id, Level level) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.byId(id);
        return type == null ? null : type.create(level);
    }

    /** {@code type.getTags()} (Forge 36): the names of the entity type tags the type is in. */
    public static Set<ResourceLocation> entityTypeTags(EntityType<?> type) {
        return type.builtInRegistryHolder().tags().map(TagKey::location).collect(Collectors.toSet());
    }

    /** {@code mob.tickLeash()} (1.21 moved the leash to {@code Leashable}): the mob's own override, else break or pull the leash as 1.21.1's mob tick does. */
    public static void tickLeash(Mob mob) {
        if (mob instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLeashTicker own) own.tickLeash();
        else org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLeash.tick(mob);
    }

    /** Of its own, so that this class names none of the game's when it loads: mods ask it before their mixins are in place. */
    private static final class OwnUseItem {
        static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> METHODS =
                org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.own("usePlayerItem", void.class, Player.class, ItemStack.class);
    }

    /** {@code animal.usePlayerItem(player, stack)} (1.17 gave it the hand): the animal's own, else the game's. */
    public static void usePlayerItem(net.minecraft.world.entity.animal.Animal animal, Player player, ItemStack stack) {
        java.lang.invoke.MethodHandle own = OwnUseItem.METHODS.get(animal.getClass()).orElse(null);
        if (own != null) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, animal, player, stack);
        else usePlayerItemSuper(animal, player, stack);
    }

    /** The game's own, also {@code super} in a mod's animal: one item, unless the player is in creative; a cat and a fox ate with a sound. */
    public static void usePlayerItemSuper(net.minecraft.world.entity.animal.Animal animal, Player player, ItemStack stack) {
        if (animal instanceof net.minecraft.world.entity.animal.Cat && animal.isFood(stack)) animal.playSound(net.minecraft.sounds.SoundEvents.CAT_EAT, 1.0F, 1.0F);
        if (animal instanceof net.minecraft.world.entity.animal.Fox && animal.isFood(stack)) animal.playSound(animal.getEatingSound(stack), 1.0F, 1.0F);
        if (!player.getAbilities().instabuild) stack.shrink(1);
    }

    /** {@code effect.applyEffect(entity)}: one tick of the effect's work, while it lasts. */
    public static void applyEffect(MobEffectInstance effect, LivingEntity entity) {
        var own = AskedOverrides1201.own(effect, AskedOverrides1201.ApplyEffect.class, "applyEffect(Lnet/minecraft/world/entity/LivingEntity;)V");
        if (own != null) own.applyEffect(entity);
        else if (effect.isInfiniteDuration() || effect.getDuration() > 0) effect.getEffect().value().applyEffectTick(entity, effect.getAmplifier());
    }

    /** {@code EnchantmentHelper.getMobLooting(entity)}: the looting level of what the entity holds (1.21 reads it from the registry). */
    public static int mobLooting(LivingEntity entity) {
        return entity.level().registryAccess().lookup(Registries.ENCHANTMENT).flatMap(r -> r.get(Enchantments.LOOTING))
                .map(holder -> EnchantmentHelper.getEnchantmentLevel(holder, entity)).orElse(0);
    }

    /**
     * {@code ProtectionEnchantment.getFireAfterDampener(entity, ticks)}: fire protection shortened burning by 15% a level; 1.21 keeps that as the
     * burning time attribute (1 less 0.15 a level), which this reads.
     */
    public static int fireAfterDampener(LivingEntity entity, int ticks) {
        double reduction = 1.0 - entity.getAttributeValue(Attributes.BURNING_TIME);
        return reduction > 0.0 ? ticks - Mth.floor(ticks * reduction) : ticks;
    }

    /** {@code horse.getCustomJump()}: the jump strength attribute (1.16 kept it in a field the attribute filled). */
    public static double customJump(net.minecraft.world.entity.animal.horse.AbstractHorse horse) {
        return horse.getAttributeValue(Attributes.JUMP_STRENGTH);
    }

    /** {@code Sheep.COLORARRAY_BY_COLOR}: each dye's wool colour as red, green and blue fractions (1.21 keeps it as one packed colour). */
    public static Map<net.minecraft.world.item.DyeColor, float[]> sheepColors() {
        Map<net.minecraft.world.item.DyeColor, float[]> out = new java.util.EnumMap<>(net.minecraft.world.item.DyeColor.class);
        for (net.minecraft.world.item.DyeColor dye : net.minecraft.world.item.DyeColor.values()) {
            int color = net.minecraft.world.entity.animal.Sheep.getColor(dye);
            out.put(dye, new float[] {(color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F});
        }
        return out;
    }

    /** {@code DismountHelper.findDismountLocation(level, x, y, z, entity, pose)}: the spot if the entity fits there in that pose, else null. */
    public static Vec3 findDismountLocation(CollisionGetter level, double x, double y, double z, LivingEntity entity, net.minecraft.world.entity.Pose pose) {
        if (Double.isInfinite(y)) return null;
        Vec3 spot = new Vec3(x, y, z);
        return net.minecraft.world.entity.vehicle.DismountHelper.canDismountTo(level, spot, entity, pose) ? spot : null;
    }

    /**
     * {@code minecart.dropContentsWhenDead(drop)}: kept on the cart; with false its {@code remove()} (here {@code discard()}, whose removal drops the
     * contents) leaves the contents in place, as 1.16's did ({@code MinecartContainerDropFlag1165Mixin}). Mods that copy a cart into a new one
     * clear it before removing the old cart, which otherwise duplicated the items.
     */
    public static void dropContentsWhenDead(net.minecraft.world.entity.vehicle.AbstractMinecartContainer minecart, boolean drop) {
        if (minecart instanceof DropContentsFlag flag) flag.legacyconnector$setDropContentsWhenDead(drop);
    }

    /** Implemented on {@code AbstractMinecartContainer} by {@code MinecartContainerDropFlag1165Mixin}. */
    public interface DropContentsFlag {
        void legacyconnector$setDropContentsWhenDead(boolean drop);
    }

    /** {@code hanging.getWidth()}: the width in pixels (a painting's variant, else the entity's box across its facing). */
    public static int hangingWidth(net.minecraft.world.entity.decoration.HangingEntity hanging) {
        if (hanging instanceof net.minecraft.world.entity.decoration.Painting painting) return painting.getVariant().value().width() * 16;
        net.minecraft.world.phys.AABB box = hanging.getBoundingBox();
        return Mth.floor(Math.max(box.getXsize(), box.getZsize()) * 16.0 + 0.5);
    }

    /** {@code hanging.getHeight()}: the height in pixels. */
    public static int hangingHeight(net.minecraft.world.entity.decoration.HangingEntity hanging) {
        if (hanging instanceof net.minecraft.world.entity.decoration.Painting painting) return painting.getVariant().value().height() * 16;
        return Mth.floor(hanging.getBoundingBox().getYsize() * 16.0 + 0.5);
    }

    // ------------------------------------------------------------------ 1.16's client-side projectile constructors (spawn packets built them)

    /** {@code new FishingHook(level, player, x, y, z)}: a bobber of the player at the position. */
    public static net.minecraft.world.entity.projectile.FishingHook fishingHook(Level level, Player player, double x, double y, double z) {
        net.minecraft.world.entity.projectile.FishingHook hook = new net.minecraft.world.entity.projectile.FishingHook(EntityType.FISHING_BOBBER, level);
        hook.setOwner(player);
        hook.setPos(x, y, z);
        hook.xo = x;
        hook.yo = y;
        hook.zo = z;
        return hook;
    }

    /**
     * A mod bobber's {@code super(level, player, x, y, z)} (an {@code =args} super call row): 1.16's client constructor made the bobber of the vanilla
     * type and then placed it, so the subclass is built through {@code FishingHook(type, level)} and {@link #placeHook} does the rest.
     */
    public static EntityType<net.minecraft.world.entity.projectile.FishingHook> fishingBobberType() {
        return EntityType.FISHING_BOBBER;
    }

    public static void placeHook(Object hook, Object player, double x, double y, double z) {
        var h = (net.minecraft.world.entity.projectile.FishingHook) hook;
        h.setOwner((Player) player);
        h.setPos(x, y, z);
        h.xo = x;
        h.yo = y;
        h.zo = z;
    }

    /** {@code new LargeFireball(level, x, y, z, accelX, accelY, accelZ)}: at the position, moving along the acceleration (1.20.5's movement). */
    public static net.minecraft.world.entity.projectile.LargeFireball largeFireball(Level level, double x, double y, double z, double ax, double ay,
            double az) {
        net.minecraft.world.entity.projectile.LargeFireball fireball = new net.minecraft.world.entity.projectile.LargeFireball(EntityType.FIREBALL, level);
        placeFireball(fireball, x, y, z, ax, ay, az);
        return fireball;
    }

    /** {@code =args} token: the type 1.16's constructor gave a large fireball, a mod's subclass too. */
    public static EntityType<net.minecraft.world.entity.projectile.LargeFireball> fireballType() {
        return EntityType.FIREBALL;
    }

    /** What the constructor with place and acceleration did after making the fireball (its power stays the class's 1). */
    public static void placeFireball(Object made, double x, double y, double z, double ax, double ay, double az) {
        net.minecraft.world.entity.projectile.LargeFireball fireball = (net.minecraft.world.entity.projectile.LargeFireball) made;
        fireball.moveTo(x, y, z, fireball.getYRot(), fireball.getXRot());
        fireball.setDeltaMovement(new Vec3(ax, ay, az).normalize().scale(fireball.accelerationPower));
        fireball.hasImpulse = true;
    }

    /** The trident a 1.16 {@code new ThrownTrident(level, x, y, z)} carried (1.21.1 takes the stack). */
    public static ItemStack tridentStack() {
        return new ItemStack(net.minecraft.world.item.Items.TRIDENT);
    }

    // ------------------------------------------------------------------ tipped arrows (1.16 kept the potion and effects in fields; 1.20.5 a component)

    private static final MethodHandle ARROW_CONTENTS = method(net.minecraft.world.entity.projectile.Arrow.class, "getPotionContents",
            MethodType.methodType(net.minecraft.world.item.alchemy.PotionContents.class));

    private static net.minecraft.world.item.alchemy.PotionContents contents(net.minecraft.world.entity.projectile.Arrow arrow) {
        try {
            return (net.minecraft.world.item.alchemy.PotionContents) ARROW_CONTENTS.invokeExact(arrow);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code arrow.potion}: the arrow's potion; for none what {@code Potions.EMPTY} is for a legacy mod (the field was never null up to 1.20.1). */
    public static net.minecraft.world.item.alchemy.Potion arrowPotion(net.minecraft.world.entity.projectile.Arrow arrow) {
        return contents(arrow).potion().map(net.minecraft.core.Holder::value)
                .orElseGet(() -> org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultEntry(BuiltInRegistries.POTION));
    }

    public static void setArrowPotion(net.minecraft.world.entity.projectile.Arrow arrow, net.minecraft.world.item.alchemy.Potion potion) {
        net.minecraft.world.item.alchemy.PotionContents old = contents(arrow);
        Optional<net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion>> holder = potion == null ? Optional.empty()
                : Optional.of(BuiltInRegistries.POTION.wrapAsHolder(potion));
        arrow.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(holder, old.customColor(), old.customEffects()));
    }

    /** {@code arrow.effects}: the arrow's own effects (a copy: write it back with {@code arrow.effects = set}, or use {@code addEffect}). */
    public static Set<MobEffectInstance> arrowEffects(net.minecraft.world.entity.projectile.Arrow arrow) {
        return new java.util.HashSet<>(contents(arrow).customEffects());
    }

    public static void setArrowEffects(net.minecraft.world.entity.projectile.Arrow arrow, Set<MobEffectInstance> effects) {
        net.minecraft.world.item.alchemy.PotionContents old = contents(arrow);
        arrow.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(old.potion(), old.customColor(),
                effects == null ? java.util.List.of() : java.util.List.copyOf(effects)));
    }

    // ------------------------------------------------------------------ players

    /** {@code player.awardRecipesByKey(ids)}: a list since 1.20.2. */
    public static void awardRecipesByKey(Player player, ResourceLocation[] ids) {
        player.awardRecipesByKey(Arrays.asList(ids));
    }

    /** {@code player.setGameMode(mode)}: only the server player has one since 1.17. */
    public static void setGameMode(Player player, GameType mode) {
        if (player instanceof ServerPlayer serverPlayer) serverPlayer.setGameMode(mode);
    }

    /**
     * {@code player.canSpawnSoulSpeedParticle()}: every fifth tick while moving on a soul speed block wearing soul speed, not spectating or flying
     * (1.21 made soul speed an enchantment effect and dropped the method).
     */
    public static boolean canSpawnSoulSpeedParticle(Player player) {
        Vec3 motion = player.getDeltaMovement();
        if (player.tickCount % 5 != 0 || motion.x == 0.0 || motion.z == 0.0 || player.isSpectator() || player.getAbilities().flying) return false;
        int level = player.level().registryAccess().lookup(Registries.ENCHANTMENT).flatMap(r -> r.get(Enchantments.SOUL_SPEED))
                .map(holder -> EnchantmentHelper.getEnchantmentLevel(holder, player)).orElse(0);
        return level > 0 && player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).is(BlockTags.SOUL_SPEED_BLOCKS);
    }

    /** {@code contents.getBiggestCraftableStack(recipe, list)}: 1.20.2 takes the recipe's holder, of which only the recipe is read. */
    public static int biggestCraftableStack(StackedContents contents, Recipe<?> recipe, it.unimi.dsi.fastutil.ints.IntList list) {
        return contents.getBiggestCraftableStack(new RecipeHolder<>(ResourceLocation.withDefaultNamespace("legacy_recipe"), recipe), list);
    }

    // ------------------------------------------------------------------ blocks and block entities that act on entities

    private static final VarHandle SAVED_FLOWER_POS = field(BeehiveBlockEntity.class, "savedFlowerPos", BlockPos.class);
    /** The tags 1.21.1 strips from a bee it stores ({@code BeehiveBlockEntity.IGNORED_BEE_TAGS}, package-private). */
    @SuppressWarnings("unchecked")
    private static final java.util.List<String> IGNORED_BEE_TAGS = (java.util.List<String>) staticField(BeehiveBlockEntity.class, "IGNORED_BEE_TAGS");
    private static final MethodHandle ARMOR_STAND_BROKEN = method(ArmorStand.class, "brokenByPlayer",
            MethodType.methodType(void.class, ServerLevel.class, DamageSource.class));

    /**
     * {@code gateway.teleportEntity(entity)} (1.21 made the gateway a portal the entity walks through): unless cooling down, send the entity (its
     * root vehicle; a pearl's thrower instead of the pearl) to the exit, creating it in the End as 1.16 did, and start the cooldown.
     */
    public static void teleportEntity(TheEndGatewayBlockEntity gateway, Entity entity) {
        if (!(gateway.getLevel() instanceof ServerLevel level) || gateway.isCoolingDown()) return;
        Vec3 exit = gateway.getPortalPosition(level, gateway.getBlockPos());
        if (exit != null) {
            Entity target;
            if (entity instanceof ThrownEnderpearl pearl) {
                Entity owner = pearl.getOwner();
                if (owner instanceof ServerPlayer player) CriteriaTriggers.ENTER_BLOCK.trigger(player, gateway.getBlockState());
                if (owner != null) {
                    target = owner;
                    entity.discard();
                } else {
                    target = entity;
                }
            } else {
                target = entity.getRootVehicle();
            }
            target.setPortalCooldown();
            target.teleportTo(exit.x, exit.y, exit.z);
        }
        TheEndGatewayBlockEntity.triggerCooldown(level, gateway.getBlockPos(), gateway.getBlockState(), gateway);
    }

    /**
     * {@code hive.addOccupantWithPresetTicks(bee, hasNectar, ticksInHive)}: 1.21.1's {@code addOccupant} with the time already spent inside and the
     * stay 1.16 gave a bee with or without nectar (2400 or 600 ticks).
     */
    public static void addOccupantWithPresetTicks(BeehiveBlockEntity hive, Entity occupant, boolean hasNectar, int ticksInHive) {
        var own = AskedOverrides1201.own(hive, AskedOverrides1201.BeeEntersAfter.class, "addOccupantWithPresetTicks(Lnet/minecraft/world/entity/Entity;ZI)V");
        if (own != null) {
            own.addOccupantWithPresetTicks(occupant, hasNectar, ticksInHive);
            return;
        }
        if (hive.getOccupantCount() >= 3) return;
        occupant.stopRiding();
        occupant.ejectPassengers();
        CompoundTag tag = new CompoundTag();
        occupant.save(tag);
        IGNORED_BEE_TAGS.forEach(tag::remove);
        hive.storeBee(new BeehiveBlockEntity.Occupant(CustomData.of(tag), ticksInHive, hasNectar ? 2400 : 600));
        Level level = hive.getLevel();
        if (level != null) {
            if (occupant instanceof Bee bee && bee.hasSavedFlowerPos() && (SAVED_FLOWER_POS.get(hive) == null || level.random.nextBoolean())) {
                SAVED_FLOWER_POS.set(hive, bee.getSavedFlowerPos());
            }
            BlockPos pos = hive.getBlockPos();
            level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BEEHIVE_ENTER, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(occupant, hive.getBlockState()));
        }
        occupant.discard();
        hive.setChanged();
    }

    /** {@code hive.addOccupant(bee, hasNectar)}: the hive's own override, else {@link #addOccupantWithPresetTicks} of a bee that comes in now. */
    public static void addOccupant(BeehiveBlockEntity hive, Entity occupant, boolean hasNectar) {
        var own = AskedOverrides1201.own(hive, AskedOverrides1201.BeeEnters.class, "addOccupant(Lnet/minecraft/world/entity/Entity;Z)V");
        if (own != null) own.addOccupant(occupant, hasNectar);
        else addOccupantWithPresetTicks(hive, occupant, hasNectar, 0);
    }

    /** The ticks a bee that comes in now has spent in the hive. */
    public static int noTicks(Entity occupant) {
        return 0;
    }

    /** {@code BedBlock.findStandUpPosition(type, level, pos, yaw)}: 1.17 takes the bed's facing, which 1.16 read from the block at the position. */
    public static Optional<Vec3> findStandUpPosition(EntityType<?> type, CollisionGetter level, BlockPos pos, float yaw) {
        BlockState state = level.getBlockState(pos);
        Direction facing = state.hasProperty(BedBlock.FACING) ? state.getValue(BedBlock.FACING) : Direction.NORTH;
        return BedBlock.findStandUpPosition(type, level, pos, facing, yaw);
    }

    /** {@code sign.setAllowedPlayerEditor(player)}: 1.20 keeps the player's id. */
    public static void setAllowedPlayerEditor(SignBlockEntity sign, Player player) {
        rememberEditor(sign, player);
        sign.setAllowedPlayerEditor(player == null ? null : player.getUUID());
    }

    /** The players signs were opened for: a mod's fake player is in no level's list, so its id alone does not lead back to it. */
    private static final java.util.Map<SignBlockEntity, Player> SIGN_EDITORS = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();

    /** A sign is opened for a player ({@code SignBlockEditorMixin}, {@link #setAllowedPlayerEditor}). */
    public static void rememberEditor(SignBlockEntity sign, Player player) {
        if (sign == null) return;
        if (player == null) SIGN_EDITORS.remove(sign);
        else SIGN_EDITORS.put(sign, player);
    }

    /** {@code sign.getPlayerWhoMayEdit()} up to 1.16.5: the player, of whom 1.17 kept the id. */
    public static Player getPlayerWhoMayEdit(SignBlockEntity sign) {
        java.util.UUID id = sign.getPlayerWhoMayEdit();
        if (id == null) return null;
        Player opened = SIGN_EDITORS.get(sign);
        if (opened != null && opened.getUUID().equals(id)) return opened;
        return sign.getLevel() == null ? null : sign.getLevel().getPlayerByUUID(id);
    }

    /** {@code sign.executeClickCommands(player)}: the front text's commands (1.20 gave signs a back). */
    public static boolean executeClickCommands(SignBlockEntity sign, Player player) {
        return sign.executeClickCommandsIfPresent(player, sign.getLevel(), sign.getBlockPos(), true);
    }

    /** {@code armorStand.brokenByPlayer(source)}: drop the stand item and the stand's items (1.21 takes the server level). */
    public static void brokenByPlayer(ArmorStand stand, DamageSource source) {
        if (!(stand.level() instanceof ServerLevel level)) return;
        try {
            ARMOR_STAND_BROKEN.invokeExact(stand, level, source);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code minecart.getCartItem()} (Forge 36): the item a pick of the cart gives. */
    public static ItemStack cartItem(AbstractMinecart minecart) {
        return minecart.getPickResult();
    }

    /** {@code minecart.getMinecart()} (Forge 36's {@code IForgeAbstractMinecart}): the cart itself. */
    public static AbstractMinecart minecart(AbstractMinecart minecart) {
        return minecart;
    }

    /** {@code egg.spawnsEntity(tag, type)}: 1.16 read the entity id of the item's {@code EntityTag} (1.20.5: the stack's entity data). */
    public static boolean spawnsEntity(SpawnEggItem egg, CompoundTag tag, EntityType<?> type) {
        if (tag != null && tag.contains("EntityTag", 10)) {
            CompoundTag entity = tag.getCompound("EntityTag");
            if (entity.contains("id", 8)) return EntityType.byString(entity.getString("id")).orElse(null) == type;
        }
        return egg.getType(new ItemStack(egg)) == type;
    }

    // ------------------------------------------------------------------ crossbows (1.16's private statics, which mods reached through access transformers)

    /** {@code CrossbowItem.getArrow(level, shooter, crossbow, ammo)}: the ammo's arrow, critical for a player, with the crossbow's hit sound. */
    public static net.minecraft.world.entity.projectile.AbstractArrow crossbowArrow(Level level, LivingEntity shooter, ItemStack crossbow, ItemStack ammo) {
        net.minecraft.world.item.ArrowItem arrowItem = ammo.getItem() instanceof net.minecraft.world.item.ArrowItem item ? item
                : (net.minecraft.world.item.ArrowItem) net.minecraft.world.item.Items.ARROW;
        // 1.21.1 reads the piercing level and "shot from a crossbow" from the weapon handed here
        net.minecraft.world.entity.projectile.AbstractArrow arrow = arrowItem.createArrow(level, ammo, shooter, crossbow);
        if (shooter instanceof Player) arrow.setCritArrow(true);
        arrow.setSoundEvent(SoundEvents.CROSSBOW_HIT);
        return arrow;
    }

    /**
     * {@code CrossbowItem.shootProjectile(level, shooter, hand, crossbow, ammo, pitch, creative, velocity, inaccuracy, angle)}: one charged
     * projectile (a firework or an arrow), aimed at a crossbow mob's target or along the shooter's view turned by the angle; wears the crossbow.
     */
    public static void shootCrossbowProjectile(Level level, LivingEntity shooter, net.minecraft.world.InteractionHand hand, ItemStack crossbow,
            ItemStack ammo, float soundPitch, boolean creative, float velocity, float inaccuracy, float angle) {
        if (level.isClientSide) return;
        boolean firework = ammo.is(net.minecraft.world.item.Items.FIREWORK_ROCKET);
        net.minecraft.world.entity.projectile.Projectile projectile;
        if (firework) {
            projectile = new net.minecraft.world.entity.projectile.FireworkRocketEntity(level, ammo, shooter, shooter.getX(), shooter.getEyeY() - 0.15F,
                    shooter.getZ(), true);
        } else {
            net.minecraft.world.entity.projectile.AbstractArrow arrow = crossbowArrow(level, shooter, crossbow, ammo);
            if (creative || angle != 0.0F) arrow.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.CREATIVE_ONLY;
            projectile = arrow;
        }
        LivingEntity target = shooter instanceof net.minecraft.world.entity.monster.CrossbowAttackMob && shooter instanceof Mob mob ? mob.getTarget() : null;
        if (target != null) {
            double dx = target.getX() - shooter.getX();
            double dz = target.getZ() - shooter.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            double dy = target.getY(1.0 / 3.0) - projectile.getY() + horizontal * 0.2F;
            org.joml.Vector3f aim = projectileShotVector(shooter, new Vec3(dx, dy, dz), angle);
            projectile.shoot(aim.x(), aim.y(), aim.z(), 1.6F, 14 - level.getDifficulty().getId() * 4);
            shooter.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F / (shooter.getRandom().nextFloat() * 0.4F + 0.8F));
        } else {
            Vec3 up = shooter.getUpVector(1.0F);
            org.joml.Quaternionf turn = new org.joml.Quaternionf().setAngleAxis(angle * (float) (Math.PI / 180.0), up.x, up.y, up.z);
            org.joml.Vector3f aim = shooter.getViewVector(1.0F).toVector3f().rotate(turn);
            projectile.shoot(aim.x(), aim.y(), aim.z(), velocity, inaccuracy);
        }
        crossbow.hurtAndBreak(firework ? 3 : 1, shooter, LivingEntity.getSlotForHand(hand));
        level.addFreshEntity(projectile);
        level.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0F, soundPitch);
    }

    /** {@code crossbowMob.getProjectileShotVector(shooter, distance, angle)} (1.16's default method): the aim turned by the angle about the up axis. */
    public static org.joml.Vector3f projectileShotVector(net.minecraft.world.entity.monster.CrossbowAttackMob mob, LivingEntity shooter, Vec3 distance,
            float angle) {
        return projectileShotVector(shooter, distance, angle);
    }

    static org.joml.Vector3f projectileShotVector(LivingEntity shooter, Vec3 distance, float angle) {
        org.joml.Vector3f direction = distance.toVector3f().normalize();
        org.joml.Vector3f axis = new org.joml.Vector3f(direction).cross(new org.joml.Vector3f(0.0F, 1.0F, 0.0F));
        if (axis.lengthSquared() <= 1.0E-7) axis = new org.joml.Vector3f(direction).cross(shooter.getUpVector(1.0F).toVector3f());
        org.joml.Vector3f up = new org.joml.Vector3f(direction).rotateAxis((float) (Math.PI / 2), axis.x, axis.y, axis.z);
        return new org.joml.Vector3f(direction).rotateAxis(angle * (float) (Math.PI / 180.0), up.x, up.y, up.z);
    }

    // ------------------------------------------------------------------ collisions through a LevelAccessor (Level1165 has the same for Level)

    /** {@code level.getBlockCollisions(entity, box)} on any level accessor: a stream until 1.17. */
    public static java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> blockCollisions(net.minecraft.world.level.LevelAccessor level,
            Entity entity, net.minecraft.world.phys.AABB box) {
        return java.util.stream.StreamSupport.stream(level.getBlockCollisions(entity, box).spliterator(), false);
    }

    /** {@code level.getBlockCollisions(entity, box, filter)}: only blocks the filter accepts collide. */
    public static java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> blockCollisions(net.minecraft.world.level.LevelAccessor level,
            Entity entity, net.minecraft.world.phys.AABB box, java.util.function.BiPredicate<BlockState, BlockPos> filter) {
        java.util.List<net.minecraft.world.phys.shapes.VoxelShape> out = new java.util.ArrayList<>();
        net.minecraft.world.phys.shapes.CollisionContext context = entity == null ? net.minecraft.world.phys.shapes.CollisionContext.empty()
                : net.minecraft.world.phys.shapes.CollisionContext.of(entity);
        net.minecraft.world.phys.shapes.VoxelShape boxShape = net.minecraft.world.phys.shapes.Shapes.create(box);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(box.minX - 1.0E-7) - 1, x1 = Mth.floor(box.maxX + 1.0E-7) + 1;
        int y0 = Mth.floor(box.minY - 1.0E-7) - 1, y1 = Mth.floor(box.maxY + 1.0E-7) + 1;
        int z0 = Mth.floor(box.minZ - 1.0E-7) - 1, z1 = Mth.floor(box.maxZ + 1.0E-7) + 1;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!level.hasChunkAt(pos.set(x, 0, z))) continue;
                for (int y = y0; y <= y1; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !filter.test(state, pos)) continue;
                    net.minecraft.world.phys.shapes.VoxelShape shape = state.getCollisionShape(level, pos, context);
                    if (shape.isEmpty()) continue;
                    net.minecraft.world.phys.shapes.VoxelShape moved = shape.move(x, y, z);
                    if (net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(moved, boxShape, net.minecraft.world.phys.shapes.BooleanOp.AND)) out.add(moved);
                }
            }
        }
        return out.stream();
    }

    /** 1.16.5 {@code level.noBlockCollision(entity, box, filter)}: no block the filter accepts collides with the box (1.17's hasBlockCollision, negated). */
    public static boolean noBlockCollision(net.minecraft.world.level.LevelAccessor level, Entity entity, net.minecraft.world.phys.AABB box,
            java.util.function.BiPredicate<BlockState, BlockPos> filter) {
        return !hasBlockCollision(level, entity, box, filter);
    }

    /** {@code level.hasBlockCollision(entity, box, filter)}: some block the filter accepts collides with the box. */
    public static boolean hasBlockCollision(net.minecraft.world.level.LevelAccessor level, Entity entity, net.minecraft.world.phys.AABB box,
            java.util.function.BiPredicate<BlockState, BlockPos> filter) {
        return blockCollisions(level, entity, box, filter).findAny().isPresent();
    }

    /** {@code level.getEntityCollisions(entity, box, filter)}: the boxes of the entities the filter accepts. */
    public static java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> entityCollisions(net.minecraft.world.level.LevelAccessor level,
            Entity entity, net.minecraft.world.phys.AABB box, java.util.function.Predicate<Entity> filter) {
        if (box.getSize() < 1.0E-7) return java.util.stream.Stream.empty();
        return level.getEntities(entity, box.inflate(1.0E-7), Level1165.solidFor(entity, filter))
                .stream().map(e -> net.minecraft.world.phys.shapes.Shapes.create(e.getBoundingBox()));
    }

    /** {@code level.getCollisions(entity, box, filter)}: blocks, then the entities the filter accepts. */
    public static java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> collisions(net.minecraft.world.level.LevelAccessor level,
            Entity entity, net.minecraft.world.phys.AABB box, java.util.function.Predicate<Entity> filter) {
        return java.util.stream.Stream.concat(blockCollisions(level, entity, box), entityCollisions(level, entity, box, filter));
    }

    // ------------------------------------------------------------------ menus

    /**
     * {@code CraftingMenu.slotChangedCraftingGrid(containerId, level, player, grid, result)} (1.17 took the menu; 1.21 a recipe hint): the
     * recipe's result goes to the result slot and to the player's client, as 1.16 sent it.
     */
    public static void slotChangedCraftingGrid(int containerId, Level level, Player player, CraftingContainer grid, ResultContainer result) {
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return;
        CraftingInput input = grid.asCraftInput();
        ItemStack stack = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (recipe.isPresent() && result.setRecipeUsed(level, serverPlayer, recipe.get())) {
            ItemStack made = recipe.get().value().assemble(input, level.registryAccess());
            if (made.isItemEnabled(level.enabledFeatures())) stack = made;
        }
        result.setItem(0, stack);
        AbstractContainerMenu menu = player.containerMenu;
        int state = 0;
        if (menu != null && menu.containerId == containerId) {
            menu.setRemoteSlot(0, stack);
            state = menu.incrementStateId();
        }
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, state, 0, stack));
    }

    private static final MethodHandle DO_CLICK = method(AbstractContainerMenu.class, "doClick",
            MethodType.methodType(void.class, int.class, int.class, net.minecraft.world.inventory.ClickType.class, Player.class));

    /**
     * {@code menu.doClick(slot, button, type, player)} (1.16's click logic, private and void since 1.17): the same logic, answering the clicked
     * slot's stack as it was before the click, as 1.16 did. A mod's {@code clicked} override is not run again.
     */
    public static ItemStack doClick(AbstractContainerMenu menu, int slotId, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        ItemStack before = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId).getItem().copy() : ItemStack.EMPTY;
        try {
            DO_CLICK.invokeExact(menu, slotId, button, type, player);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        return before;
    }

    // ------------------------------------------------------------------ reflection

    private static MethodHandle method(Class<?> owner, String name, MethodType type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, name, type);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Object staticField(Class<?> owner, String name) {
        try {
            java.lang.reflect.Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static VarHandle field(Class<?> owner, String name, Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * 1.16's {@code BrainUtil.isWithinMeleeAttackRange(attacker, target)}: the squared distance between the two is at most twice the attacker's width,
     * squared, plus the target's width. 1.21.1 measures melee range on {@code Mob} (attack boxes); a mod's brain behavior keeps 1.16's reach.
     */
    public static boolean isWithinMeleeAttackRange(net.minecraft.world.entity.LivingEntity attacker, net.minecraft.world.entity.LivingEntity target) {
        double distance = attacker.distanceToSqr(target.getX(), target.getY(), target.getZ());
        float reach = attacker.getBbWidth() * 2.0F;
        return distance <= (double) (reach * reach + target.getBbWidth());
    }

    /** 1.16's {@code arrow.setFixedColor(color)}: the arrow's colour no longer follows its effects; 1.20.5 keeps it as the potion contents' custom colour. */
    public static void arrowSetFixedColor(net.minecraft.world.entity.projectile.Arrow arrow, int color) {
        net.minecraft.world.item.alchemy.PotionContents old = contents(arrow);
        arrow.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(old.potion(), java.util.Optional.of(color), old.customEffects()));
    }

    /** 1.16's {@code Entity.glowing} field (the glowing a command or the entity set, not an effect's): 1.21.1's glowing tag. */
    public static boolean glowingTag(net.minecraft.world.entity.Entity entity) {
        return entity.hasGlowingTag();
    }

    /** A write of 1.16's {@code Entity.glowing} field: the glowing tag (1.16 wrote the field, then its tick updated the shared flag). */
    public static void setGlowingTag(net.minecraft.world.entity.Entity entity, boolean glowing) {
        entity.setGlowingTag(glowing);
    }

    private static final MethodHandle DEFAULT_LOOT_TABLE = method(net.minecraft.world.entity.Mob.class, "getDefaultLootTable",
            MethodType.methodType(net.minecraft.resources.ResourceKey.class));

    /**
     * {@code entity.getDefaultLootTable()} called on a mod's entity that does not declare it (1.16 returned the table's id; 1.21.1 a resource key):
     * the entity's own default table, dispatched as the game dispatches it (a subclass's bridged override still answers), as an id. 1.21.1 declares
     * it on {@code Mob} only; another living entity's default is its type's table, as 1.16's {@code LivingEntity} answered.
     */
    public static net.minecraft.resources.ResourceLocation defaultLootTable(LivingEntity entity) {
        if (!(entity instanceof net.minecraft.world.entity.Mob mob)) return entity.getType().getDefaultLootTable().location();
        try {
            net.minecraft.resources.ResourceKey<?> key = (net.minecraft.resources.ResourceKey<?>) DEFAULT_LOOT_TABLE.invokeExact(mob);
            return key == null ? null : key.location();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** The same on any reader. */
    public static java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> blockCollisions(net.minecraft.world.level.CollisionGetter level,
            Entity entity, net.minecraft.world.phys.AABB box) {
        return java.util.stream.StreamSupport.stream(level.getBlockCollisions(entity, box).spliterator(), false);
    }
}
