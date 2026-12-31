package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.OptionalInt;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.level.saveddata.maps.MapId;

/**
 * Game members of 1.20.1 that 1.21.1 dropped or changed, called by mods through their own subclasses (mc-calls.tsv rows of the 2026-12-15 member audit).
 * Each helper does what the 1.20.1 member did, on the 1.21.1 state it now lives in.
 */
public final class Members1201Compat {
    private Members1201Compat() {}

    /** The 1.20.1 {@code lootTable} field of a minecart or boat with a chest (a {@code ResourceLocation}; 1.21.1 keeps a loot table key). */
    public static ResourceLocation containerLootTable(ContainerEntity entity) {
        ResourceKey<?> key = entity.getLootTable();
        return key == null ? null : key.location();
    }

    /** A write of that field: the key of the same id. The seed is left alone, as the field write did. */
    public static void setContainerLootTable(ContainerEntity entity, ResourceLocation id) {
        entity.setLootTable(id == null ? null : ResourceKey.create(Registries.LOOT_TABLE, id));
    }

    /** 1.20.1 {@code ContainerEntity.addChestVehicleSaveData(tag)}: 1.21.1 also wants the registries, the entity's own. */
    public static void addChestVehicleSaveData(ContainerEntity entity, CompoundTag tag) {
        entity.addChestVehicleSaveData(tag, ((Entity) entity).registryAccess());
    }

    /** 1.20.1 {@code ContainerEntity.readChestVehicleSaveData(tag)}. */
    public static void readChestVehicleSaveData(ContainerEntity entity, CompoundTag tag) {
        entity.readChestVehicleSaveData(tag, ((Entity) entity).registryAccess());
    }

    /** Implemented by the layer's mixin on {@code ExperienceOrb}: its private {@code repairPlayerItems}. */
    public interface Mending {
        int legacyconnector$repairPlayerItems(net.minecraft.server.level.ServerPlayer player, int value);
    }

    /**
     * 1.20.1 {@code ExperienceOrb.repairPlayerItems(player, value)}: 1.21.1's own private method (so hooks into it act), which takes a server player;
     * returns the experience left after mending.
     */
    public static int xpOrbRepair(net.minecraft.world.entity.ExperienceOrb orb, net.minecraft.world.entity.player.Player player, int value) {
        return player instanceof net.minecraft.server.level.ServerPlayer sp ? ((Mending) orb).legacyconnector$repairPlayerItems(sp, value) : value;
    }

    /** 1.20.1's private {@code ExperienceOrb.xpToDurability(xp)}. */
    public static int xpToDurability(net.minecraft.world.entity.ExperienceOrb orb, int xp) {
        return xp * 2;
    }

    /** 1.20.1's private {@code ExperienceOrb.durabilityToXp(durability)}. */
    public static int durabilityToXp(net.minecraft.world.entity.ExperienceOrb orb, int durability) {
        return durability / 2;
    }

    /** 1.20.1 {@code Mob.enchantSpawnedArmor(random, chance, slot)}: 1.20.1's body (the item enchanted at level 5 + chance x 0..17, no treasure). */
    public static void enchantSpawnedArmor(net.minecraft.world.entity.Mob mob, net.minecraft.util.RandomSource random, float chance, net.minecraft.world.entity.EquipmentSlot slot) {
        net.minecraft.world.item.ItemStack stack = mob.getItemBySlot(slot);
        if (!stack.isEmpty() && random.nextFloat() < 0.5F * chance) {
            mob.setItemSlot(slot, MiscCompat.enchantItem(random, stack, (int) (5.0F + chance * (float) random.nextInt(18)), false));
        }
    }

    /**
     * 1.16.5-1.20.1 {@code Mob.enchantSpawnedWeapon(random, chance)} (1.16.5-1.18.2 without the random: the mob's own): the main-hand item, if any,
     * is enchanted with probability {@code 0.25 * chance} at level {@code 5 + chance * random(18)}, the old rule (1.21.1's takes a difficulty and a
     * provider).
     */
    public static void enchantSpawnedWeapon(net.minecraft.world.entity.Mob mob, net.minecraft.util.RandomSource random, float chance) {
        net.minecraft.world.item.ItemStack stack = mob.getMainHandItem();
        if (!stack.isEmpty() && random.nextFloat() < 0.25F * chance) {
            mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, MiscCompat.enchantItem(random, stack, (int) (5.0F + chance * (float) random.nextInt(18)), false));
        }
    }

    /** The same without the random (1.16.5-1.18.2): the mob's own. */
    public static void enchantSpawnedWeapon(net.minecraft.world.entity.Mob mob, float chance) {
        enchantSpawnedWeapon(mob, mob.getRandom(), chance);
    }

    /** 1.20.1 {@code CrossbowItem.getShotPitches(random)}: the three pitches of a multishot volley. */
    public static float[] crossbowShotPitches(net.minecraft.util.RandomSource random) {
        boolean high = random.nextBoolean();
        return new float[]{1.0F, shotPitch(high, random), shotPitch(!high, random)};
    }

    public static float shotPitch(boolean high, net.minecraft.util.RandomSource random) {
        float f = high ? 0.63F : 0.43F;
        return 1.0F / (random.nextFloat() * 0.5F + 1.8F) + f;
    }

    /** 1.20.1 {@code LivingEntity.shouldRemoveSoulSpeed(state)}. */
    public static boolean shouldRemoveSoulSpeed(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.level.block.state.BlockState state) {
        return !state.isAir() || entity.isFallFlying();
    }

    /**
     * 1.20.1 {@code LivingEntity.removeSoulSpeed()}: soul speed is an enchantment location effect now; the next location update removes it. On an entity
     * whose class overrides the soul speed methods (a super call) it ends the enchantment's active effects ({@link LegacySoulSpeed}).
     */
    public static void removeSoulSpeed(net.minecraft.world.entity.LivingEntity entity) {
        if (LegacySoulSpeed.overridden(entity)) LegacySoulSpeed.removeNative(entity);
    }

    /** 1.20.1 {@code LivingEntity.tryAddSoulSpeed()}: runs the location-changed enchantment effects, which add or remove soul speed in 1.21.1. */
    public static void tryAddSoulSpeed(net.minecraft.world.entity.LivingEntity entity) {
        // an entity whose class overrides the soul speed methods (a super call): the soul speed enchantment's effects alone
        if (LegacySoulSpeed.overridden(entity)) {
            LegacySoulSpeed.addNative(entity);
            return;
        }
        if (entity.level() instanceof net.minecraft.server.level.ServerLevel level) {
            net.minecraft.world.item.enchantment.EnchantmentHelper.runLocationChangedEffects(level, entity);
        }
    }

    /** 1.20.1 {@code FriendlyByteBuf.readById(map, reader)}: 0 = a direct value written with the reader, otherwise the id plus one. */
    public static <T> net.minecraft.core.Holder<T> readHolderById(net.minecraft.network.FriendlyByteBuf buf, net.minecraft.core.IdMap<net.minecraft.core.Holder<T>> map,
            net.minecraft.network.codec.StreamDecoder<net.minecraft.network.FriendlyByteBuf, T> reader) {
        int id = buf.readVarInt();
        return id == 0 ? net.minecraft.core.Holder.direct(reader.decode(buf)) : map.byIdOrThrow(id - 1);
    }

    /** 1.19.2-1.20.4 {@code buf.writeEither(value, leftWriter, rightWriter)}: a boolean (left) and the side's value, as vanilla wrote it. */
    public static <L, R> void writeEither(net.minecraft.network.FriendlyByteBuf buf, com.mojang.datafixers.util.Either<L, R> value,
            net.minecraft.network.codec.StreamEncoder<net.minecraft.network.FriendlyByteBuf, L> left,
            net.minecraft.network.codec.StreamEncoder<net.minecraft.network.FriendlyByteBuf, R> right) {
        value.ifLeft(l -> {
            buf.writeBoolean(true);
            left.encode(buf, l);
        }).ifRight(r -> {
            buf.writeBoolean(false);
            right.encode(buf, r);
        });
    }

    /** 1.19.2-1.20.4 {@code buf.readEither(leftReader, rightReader)}: the counterpart of {@link #writeEither}. */
    public static <L, R> com.mojang.datafixers.util.Either<L, R> readEither(net.minecraft.network.FriendlyByteBuf buf,
            net.minecraft.network.codec.StreamDecoder<net.minecraft.network.FriendlyByteBuf, L> left,
            net.minecraft.network.codec.StreamDecoder<net.minecraft.network.FriendlyByteBuf, R> right) {
        return buf.readBoolean() ? com.mojang.datafixers.util.Either.left(left.decode(buf)) : com.mojang.datafixers.util.Either.right(right.decode(buf));
    }

    /** 1.20.1 {@code FriendlyByteBuf.writeId(map, holder, writer)}. */
    public static <T> void writeHolderId(net.minecraft.network.FriendlyByteBuf buf, net.minecraft.core.IdMap<net.minecraft.core.Holder<T>> map,
            net.minecraft.core.Holder<T> holder, net.minecraft.network.codec.StreamEncoder<net.minecraft.network.FriendlyByteBuf, T> writer) {
        if (holder.kind() == net.minecraft.core.Holder.Kind.REFERENCE) {
            int id = map.getId(holder);
            if (id == -1) throw new IllegalArgumentException("Can't find id for '" + holder.value() + "' in map " + map);
            buf.writeVarInt(id + 1);
        } else {
            buf.writeVarInt(0);
            writer.encode(buf, holder.value());
        }
    }

    /** Forge 1.20.1 {@code FriendlyByteBuf.accessByteBufWithCorrectSize()}: the written bytes, 0 to the writer index. */
    public static byte[] bufBytesWithCorrectSize(net.minecraft.network.FriendlyByteBuf buf) {
        byte[] bytes = new byte[buf.writerIndex()];
        buf.getBytes(0, bytes);
        return bytes;
    }

    /** 1.20.1 {@code AreaEffectCloud.effects} (a field): the custom effects of its potion contents (read only now). */
    public static java.util.List<net.minecraft.world.effect.MobEffectInstance> cloudEffects(net.minecraft.world.entity.AreaEffectCloud cloud) {
        return GapCompat.cloudContents(cloud).customEffects();
    }

    /** 1.20.1 {@code AreaEffectCloud.getColor()}: the potion colour, 0 for none. */
    public static int cloudColor(net.minecraft.world.entity.AreaEffectCloud cloud) {
        var contents = GapCompat.cloudContents(cloud);
        return contents.equals(net.minecraft.world.item.alchemy.PotionContents.EMPTY) ? 0 : contents.getColor() & 0xFFFFFF;
    }

    /** 1.20.1 {@code Saddleable.equipSaddle(sound)} on a non-horse (striders, pigs): 1.21.1 takes the saddle stack. */
    public static void saddleableEquip(net.minecraft.world.entity.Saddleable saddleable, net.minecraft.sounds.SoundSource sound) {
        saddleable.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), sound);
    }

    /** 1.20.1 {@code EnchantmentHelper.selectEnchantment(random, stack, level, allowTreasure)}: the holders from the server's registry. */
    public static java.util.List<net.minecraft.world.item.enchantment.EnchantmentInstance> selectEnchantment(net.minecraft.util.RandomSource random,
            net.minecraft.world.item.ItemStack stack, int level, boolean allowTreasure) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return new java.util.ArrayList<>();
        var holders = EnchantCandidates1201.rollable(server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).holders(), allowTreasure);
        return net.minecraft.world.item.enchantment.EnchantmentHelper.selectEnchantment(random, stack, level, holders);
    }

    /** 1.20.1 {@code ItemFrame.getFramedMapId()}: the map id of the framed item, if it is a map. */
    public static OptionalInt framedMapId(ItemFrame frame) {
        MapId id = frame.getFramedMapId(frame.getItem());
        return id == null ? OptionalInt.empty() : OptionalInt.of(id.id());
    }

    /**
     * 1.20.1 {@code Mob.getPerceivedTargetDistanceSquareForMeleeAttack(target)}: the larger of the squared distances to the target and to its position
     * (the same measure {@link LegacyMeleeAttackGoal} hands its 1.20.1 attack check).
     */
    public static double perceivedTargetDistanceSquareForMeleeAttack(Mob mob, LivingEntity target) {
        return Math.max(mob.distanceToSqr(target), mob.distanceToSqr(target.position()));
    }

    /**
     * 1.20.1 {@code Entity.getNameTagOffsetY()}: the height of the name tag over the entity's feet. 1.21.1 renders it at the NAME_TAG attachment plus 0.5
     * (the attachment is the entity's height unless the type sets another), which is 1.20.1's {@code getBbHeight() + 0.5}.
     */
    public static float nameTagOffsetY(Entity entity) {
        var own = AskedOverrides1201.own(entity, AskedOverrides1201.NameTagHeight.class, "getNameTagOffsetY()F");
        if (own != null) return own.getNameTagOffsetY();
        net.minecraft.world.phys.Vec3 at = entity.getAttachments().getNullable(net.minecraft.world.entity.EntityAttachment.NAME_TAG, 0, entity.getYRot());
        return (at == null ? entity.getBbHeight() : (float) at.y) + 0.5F;
    }

    /** 1.20.1 {@code CrossbowItem.getPowerForTime(useTime, stack)}: the share of the charge time used, at most 1. */
    public static float crossbowPowerForTime(int useTime, net.minecraft.world.item.ItemStack stack) {
        int duration = Round4Compat.crossbowChargeDuration(stack);
        float f = duration <= 0 ? 1.0F : (float) useTime / (float) duration;
        return Math.min(f, 1.0F);
    }

    /**
     * 1.20.1's static {@code CrossbowItem.performShooting(level, shooter, hand, crossbow, velocity, inaccuracy)}: fires the charged projectiles and empties
     * the crossbow, which 1.21.1's instance method of the crossbow's item does (no target, as the 1.20.1 player path had none).
     */
    public static void performCrossbowShooting(net.minecraft.world.level.Level level, LivingEntity shooter, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.item.ItemStack crossbow, float velocity, float inaccuracy) {
        net.minecraft.world.item.CrossbowItem item = crossbow.getItem() instanceof net.minecraft.world.item.CrossbowItem c ? c
                : (net.minecraft.world.item.CrossbowItem) net.minecraft.world.item.Items.CROSSBOW;
        item.performShooting(level, shooter, hand, crossbow, velocity, inaccuracy, null);
    }

    /**
     * 1.20.1 (Forge) {@code Mob.maybeDisableShield(player, attackerItem, playerItem)}: an item that can disable the shield the player blocks with does so
     * with a chance of 25% plus 5% per efficiency level of the mob's main hand item; the shield cools down for 100 ticks.
     */
    public static void maybeDisableShield(Mob mob, net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack attackerItem,
            net.minecraft.world.item.ItemStack playerItem) {
        if (attackerItem.isEmpty() || playerItem.isEmpty()) return;
        if (!attackerItem.canDisableShield(playerItem, player, mob) || !playerItem.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK)) return;
        int efficiency = 0;
        for (var entry : mob.getMainHandItem().getEnchantments().entrySet()) {
            if (entry.getKey().is(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY)) efficiency = entry.getIntValue();
        }
        if (mob.getRandom().nextFloat() < 0.25F + efficiency * 0.05F) {
            player.getCooldowns().addCooldown(playerItem.getItem(), 100);
            mob.level().broadcastEntityEvent(player, (byte) 30);
        }
    }

    /**
     * 1.20.1 {@code ThrowableProjectile.getGravity()} called on a projectile (not as a super call): 1.21.1's gravity, which is the projectile's default
     * gravity (a mod's own 1.20.1 override answers it through the bridge) unless the projectile has no gravity, where it is 0 (1.20.1 answered the default
     * and the tick skipped it).
     */
    public static float throwableGravity(net.minecraft.world.entity.projectile.ThrowableProjectile projectile) {
        return (float) projectile.getGravity();
    }

    /** 1.20.1 {@code Mob.lootTable} read through a mod's accessor: the mob's own loot table set on it (1.21.1 keeps a resource key), null when none is. */
    public static net.minecraft.resources.ResourceLocation mobLootTable(net.minecraft.world.entity.Mob mob) {
        return mob.lootTable == null ? null : mob.lootTable.location();
    }

    /** 1.20.1 {@code Mob.lootTable} written through a mod's accessor (a loot table name; 1.21.1 keeps a resource key). */
    public static void mobSetLootTable(net.minecraft.world.entity.Mob mob, net.minecraft.resources.ResourceLocation table) {
        mob.lootTable = table == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table);
    }

    /**
     * Forge 1.20.1 {@code FireBlock.tryCatchFire(level, pos, chance, random, age, face)} (Forge's name of the burn-out step, a mod's invoker): 1.21.1
     * names the same method, same parameters, {@code checkBurnOut}.
     */
    public static void fireTryCatchFire(net.minecraft.world.level.block.FireBlock fire, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            int chance, net.minecraft.util.RandomSource random, int age, net.minecraft.core.Direction face) {
        fire.checkBurnOut(level, pos, chance, random, age, face);
    }

    /**
     * 1.20.1 {@code BoatItem.getBoat(level, hit)} (a mod's invoker): 1.21.1 also takes the item stack and player to apply the stack's entity data and name;
     * a stack of the item itself and no player, so the boat is made as 1.20.1 made it.
     */
    public static net.minecraft.world.entity.vehicle.Boat boatItemGetBoat(net.minecraft.world.item.BoatItem item, net.minecraft.world.level.Level level,
            net.minecraft.world.phys.HitResult hit) {
        return item.getBoat(level, hit, new net.minecraft.world.item.ItemStack(item), null);
    }

    /** 1.20.1 {@code BlockBehaviour.drops} (the loot table id) written through a mod's accessor: 1.21.1 keeps the loot table key. */
    public static void blockSetDrops(net.minecraft.world.level.block.state.BlockBehaviour block, net.minecraft.resources.ResourceLocation table) {
        block.drops = table == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table);
    }

    /** 1.20.1 {@code BlockBehaviour.drops} read through a mod's accessor: the loot table key's id (null while the block has not asked for it yet, as then). */
    public static net.minecraft.resources.ResourceLocation blockDrops(net.minecraft.world.level.block.state.BlockBehaviour block) {
        return block.drops == null ? null : block.drops.location();
    }

    /**
     * 1.20.1 {@code SuspiciousStewItem.listPotionEffects(stack, consumer)} (private static, a mod's invoker): each effect of the stew, as an effect
     * instance; 1.21.1 keeps them in the stack's suspicious stew effects component.
     */
    public static void suspiciousStewEffects(net.minecraft.world.item.ItemStack stack, java.util.function.Consumer<net.minecraft.world.effect.MobEffectInstance> consumer) {
        for (net.minecraft.world.item.component.SuspiciousStewEffects.Entry e : stack.getOrDefault(net.minecraft.core.component.DataComponents.SUSPICIOUS_STEW_EFFECTS,
                net.minecraft.world.item.component.SuspiciousStewEffects.EMPTY).effects()) consumer.accept(e.createEffectInstance());
    }

    /** 1.20.1 {@code AbstractCauldronBlock.interactions} (the item map) read through a mod's accessor: 1.21.1 wraps the same map in a named record. */
    public static java.util.Map<net.minecraft.world.item.Item, net.minecraft.core.cauldron.CauldronInteraction> cauldronInteractions(net.minecraft.world.level.block.AbstractCauldronBlock block) {
        return block.interactions.map();
    }

    /** {@code path.getOpenSet()} (until 1.20.1): debug data, which a path has only when the game recorded it. */
    public static net.minecraft.world.level.pathfinder.Node[] openSet(net.minecraft.world.level.pathfinder.Path path) {
        var debug = path.debugData();
        return debug == null ? new net.minecraft.world.level.pathfinder.Node[0] : debug.openSet();
    }

    /** {@code path.getClosedSet()}, as {@link #openSet}. */
    public static net.minecraft.world.level.pathfinder.Node[] closedSet(net.minecraft.world.level.pathfinder.Path path) {
        var debug = path.debugData();
        return debug == null ? new net.minecraft.world.level.pathfinder.Node[0] : debug.closedSet();
    }

    /** 1.16-1.20.1 {@code player.untrackChunk(pos)}: the client forgets the chunk (sent while the player is alive; the chunk sender since 1.20.2). */
    public static void untrackChunk(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.ChunkPos pos) {
        if (player.isAlive() && player.connection != null) player.connection.chunkSender.dropChunk(player, pos);
    }

    /**
     * 1.16-1.20.1 {@code ResourceKey.VALUES}, the interned keys by {@code "<registry>:<location>"} ({@code "minecraft:dimension:minecraft:overworld"}); 1.20.5
     * keys them by a private record. A read-only view: {@code get} of a well-formed name answers the interned key (interning it if no key of that name was
     * made yet, as the 1.20.1 code that read the map then did itself), iteration walks the live keys.
     */
    public static java.util.Map<String, net.minecraft.resources.ResourceKey<?>> resourceKeyValues() {
        return RESOURCE_KEY_VALUES;
    }

    private static final java.util.Map<String, net.minecraft.resources.ResourceKey<?>> RESOURCE_KEY_VALUES = new java.util.AbstractMap<>() {
        @Override
        public net.minecraft.resources.ResourceKey<?> get(Object name) {
            if (!(name instanceof String s)) return null;
            String[] p = s.split(":", -1);
            if (p.length != 4) return null;
            net.minecraft.resources.ResourceLocation registry = net.minecraft.resources.ResourceLocation.tryBuild(p[0], p[1]);
            net.minecraft.resources.ResourceLocation location = net.minecraft.resources.ResourceLocation.tryBuild(p[2], p[3]);
            if (registry == null || location == null) return null;
            return net.minecraft.resources.ResourceKey.create(net.minecraft.resources.ResourceKey.createRegistryKey(registry), location);
        }

        @Override
        public boolean containsKey(Object name) {
            return get(name) != null;
        }

        @Override
        public java.util.Set<java.util.Map.Entry<String, net.minecraft.resources.ResourceKey<?>>> entrySet() {
            java.util.Set<java.util.Map.Entry<String, net.minecraft.resources.ResourceKey<?>>> out = new java.util.LinkedHashSet<>();
            for (net.minecraft.resources.ResourceKey<?> k : net.minecraft.resources.ResourceKey.VALUES.values()) {
                out.add(java.util.Map.entry(k.registry() + ":" + k.location(), k));
            }
            return java.util.Collections.unmodifiableSet(out);
        }
    };

    /** 1.16-1.20.1 {@code path.targetNodes} (the targets of the search, for the pathfinding debug renderer): the path's debug data since 1.20.5, or null. */
    public static java.util.Set<net.minecraft.world.level.pathfinder.Target> pathTargetNodes(net.minecraft.world.level.pathfinder.Path path) {
        net.minecraft.world.level.pathfinder.Path.DebugData debug = path.debugData();
        return debug == null ? null : debug.targetNodes();
    }
}
