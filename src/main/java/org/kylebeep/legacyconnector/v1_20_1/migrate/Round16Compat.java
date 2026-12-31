package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Failure-class round (hard ATM 9 jars): small Minecraft members of 1.20.1 that 1.21.1 changed or dropped (rows in mc-calls.tsv, mc-bridges.tsv and
 * mc-fields.tsv).
 */
public final class Round16Compat {
    private Round16Compat() {}

    static final ResourceLocation UNKNOWN_RECIPE_ID = ResourceLocation.withDefaultNamespace("legacy_unknown_recipe");

    // ------------------------------------------------------------------ portals

    /** {@code Entity.isInsidePortal} (field read, 1.20.1): the entity stands in a portal this tick. */
    public static boolean insidePortal(Entity entity) {
        PortalProcessor p = entity.portalProcess;
        return p != null && p.isInsidePortalThisTick();
    }

    /** {@code entity.isInsidePortal = value} (field write). */
    public static void setInsidePortal(Entity entity, boolean value) {
        PortalProcessor p = value ? process(entity) : entity.portalProcess;
        if (p != null) p.setAsInsidePortalThisTick(value);
    }

    /** The entity's portal process; 1.20.1 counted without one, for the nether portal alone. */
    private static PortalProcessor process(Entity entity) {
        if (entity.portalProcess == null) {
            entity.portalProcess = new PortalProcessor((Portal) Blocks.NETHER_PORTAL, entity.blockPosition());
            entity.portalProcess.setAsInsidePortalThisTick(false);
        }
        return entity.portalProcess;
    }

    /** {@code Entity.portalTime} (field read, 1.20.1): ticks spent in the portal, 0 outside one. */
    public static int portalTime(Entity entity) {
        PortalProcessor p = entity.portalProcess;
        return p == null ? 0 : p.getPortalTime();
    }

    /** {@code entity.portalTime = value} (field write): the counter is the process's in 1.21.1, which counts up in a portal and down outside one as 1.20.1 did. */
    public static void setPortalTime(Entity entity, int value) {
        PortalProcessor p = value > 0 ? process(entity) : entity.portalProcess;
        if (p != null) p.portalTime = value;
    }

    /**
     * {@code entity.handleInsidePortal(pos)} (call): 1.20.1 told the entity that it stands in a (nether) portal block; 1.21.1 hands the portal over as well.
     */
    public static void handleInsidePortal(Entity entity, BlockPos pos) {
        entity.setAsInsidePortal((Portal) Blocks.NETHER_PORTAL, pos);
    }

    /**
     * {@code super.handleInsidePortal(pos)} of an entity whose parent is Minecraft's: what {@code Entity.setAsInsidePortal} does (the override that the layer
     * bridged calls the mod's method, so the real method cannot be called here without looping).
     */
    public static void superHandleInsidePortal(Object receiver, BlockPos pos) {
        Entity entity = (Entity) receiver;
        if (entity.isOnPortalCooldown()) {
            entity.setPortalCooldown();
            return;
        }
        Portal portal = (Portal) Blocks.NETHER_PORTAL;
        if (entity.portalProcess == null || !entity.portalProcess.isSamePortal(portal)) {
            entity.portalProcess = new PortalProcessor(portal, pos.immutable());
        } else if (!entity.portalProcess.isInsidePortalThisTick()) {
            entity.portalProcess.updateEntryPosition(pos.immutable());
            entity.portalProcess.setAsInsidePortalThisTick(true);
        }
    }

    // ------------------------------------------------------------------ chunks, storage

    /** {@code ChunkHolder.getFullChunk()}: the chunk once it is full, else null. */
    public static LevelChunk fullChunk(ChunkHolder holder) {
        ChunkResult<LevelChunk> result = holder.getFullChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK);
        return result.orElse(null);
    }

    // ------------------------------------------------------------------ projectiles

    /** {@code ThrowableProjectile.getGravity()} (a float in 1.20.1) as 1.21.1's {@code getDefaultGravity()} asks it. */
    public static double gravityOf(float gravity) {
        return gravity;
    }

    /**
     * {@code super.getGravity()} of a throwable projectile: the parent's {@code getDefaultGravity()}. The parent may be a class of a library the translator
     * could not read, and then anything: one that is no projectile answers with its own {@code getGravity()}.
     */
    public static float superThrowableGravity(Object self) {
        String caller = SuperCalls.superCaller(self, "getGravity()F");
        try {
            if (!(self instanceof net.minecraft.world.entity.projectile.ThrowableProjectile)) {
                var own = SuperCalls.superMethod(self, caller, "getGravity", java.lang.invoke.MethodType.methodType(float.class));
                if (own != null) return (float) own.invokeExact();
            }
            var game = SuperCalls.superMethod(self, caller, "getDefaultGravity", java.lang.invoke.MethodType.methodType(double.class));
            return game == null ? 0.03F : (float) (double) game.invokeExact();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    // ------------------------------------------------------------------ structures

    /** The pool aliases of a jigsaw structure built through the 1.20.1 constructor (there were none). */
    public static java.util.List<net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasBinding> poolAliases(
            net.minecraft.world.level.levelgen.structure.Structure.StructureSettings settings) {
        return java.util.List.of();
    }

    /** The dimension padding of a jigsaw structure built through the 1.20.1 constructor (none). */
    public static net.minecraft.world.level.levelgen.structure.pools.DimensionPadding dimensionPadding(
            net.minecraft.world.level.levelgen.structure.Structure.StructureSettings settings) {
        return net.minecraft.world.level.levelgen.structure.pools.DimensionPadding.ZERO;
    }

    /** The liquid settings of a jigsaw structure built through the 1.20.1 constructor (waterlogging, as 1.20.1 did). */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings liquidSettings(
            net.minecraft.world.level.levelgen.structure.Structure.StructureSettings settings) {
        return net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING;
    }

    // ------------------------------------------------------------------ skeleton arrows, levers, armor trims, dispensers, enchantment protection

    /** The weapon argument 1.21.1 added to {@code AbstractSkeleton.getArrow}: none known to a 1.20.1 caller. */
    public static net.minecraft.world.item.ItemStack noWeapon(net.minecraft.world.item.ItemStack arrow) {
        return null;
    }

    /** {@code LeverBlock.pull(state, level, pos)} (1.20.1 returned the new state; 1.21.1 takes the pulling player and returns nothing). */
    public static net.minecraft.world.level.block.state.BlockState pullLever(net.minecraft.world.level.block.LeverBlock lever,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        lever.pull(state, level, pos, AskedOverrides1201.userOf(lever));
        return level.getBlockState(pos);
    }

    /** {@code ArmorTrim.setTrim(registries, stack, trim)}: the trim is a data component in 1.21.1; trimmable armor only, as 1.20.1 checked. */
    public static boolean setTrim(net.minecraft.core.RegistryAccess registries, net.minecraft.world.item.ItemStack stack,
            net.minecraft.world.item.armortrim.ArmorTrim trim) {
        if (!stack.is(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR)) return false;
        stack.set(net.minecraft.core.component.DataComponents.TRIM, trim);
        return true;
    }

    /**
     * {@code EnchantmentHelper.getDamageProtection(armor, source)}: the protection of 1.20.1 enchantments is data in 1.21.1 and is computed for the victim,
     * which this call never names. Each enchantment of the stacks is evaluated with {@code Enchantment.modifyDamageProtection} for a stand-in victim (the
     * level's fake player: vanilla protection effects only read the damage source), so Protection, Fire/Blast/Projectile Protection and the like count as
     * they did. The level is the damage source's, else the server's overworld; with no server running the answer is 0.
     */
    public static int damageProtection(Iterable<net.minecraft.world.item.ItemStack> stacks, net.minecraft.world.damagesource.DamageSource source) {
        if (stacks == null) return 0;
        try {
            return damageProtection0(stacks, source);
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static int damageProtection0(Iterable<net.minecraft.world.item.ItemStack> stacks, net.minecraft.world.damagesource.DamageSource source) {
        if (stacks == null) return 0;
        net.minecraft.server.level.ServerLevel level = null;
        Entity attacker = source == null ? null : source.getEntity();
        if (attacker != null && attacker.level() instanceof net.minecraft.server.level.ServerLevel sl) level = sl;
        if (level == null && (attacker == null || !attacker.level().isClientSide)) {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) level = server.overworld();
        }
        Entity victim = level == null ? null : net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        org.apache.commons.lang3.mutable.MutableFloat total = new org.apache.commons.lang3.mutable.MutableFloat();
        int legacyAndFallback = 0;
        for (net.minecraft.world.item.ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> e
                    : stack.getEnchantments().entrySet()) {
                var key = e.getKey().unwrapKey().orElse(null);
                // a 1.20.1 mod's enchantment answers with its own getDamageProtection, as in 1.20.1
                var legacy = key == null ? null : LegacyEnchantments.REGISTRY.get(key.location());
                if (legacy != null) legacyAndFallback += legacy.getDamageProtection(e.getIntValue(), source);
                else if (victim != null) e.getKey().value().modifyDamageProtection(level, e.getIntValue(), stack, victim, source, total);
                else if (key != null) legacyAndFallback += vanillaProtection(key, e.getIntValue(), source);
            }
        }
        return legacyAndFallback + (int) total.floatValue();
    }

    /** No level to evaluate enchantment data with (a client-side query): the vanilla protection enchantments by their 1.20.1 rules. */
    private static int vanillaProtection(net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, int level,
            net.minecraft.world.damagesource.DamageSource source) {
        if (source == null || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return 0;
        if (key.equals(net.minecraft.world.item.enchantment.Enchantments.PROTECTION)) return level;
        if (key.equals(net.minecraft.world.item.enchantment.Enchantments.FIRE_PROTECTION) && source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                || key.equals(net.minecraft.world.item.enchantment.Enchantments.BLAST_PROTECTION) && source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                || key.equals(net.minecraft.world.item.enchantment.Enchantments.PROJECTILE_PROTECTION) && source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) {
            return 2 * level;
        }
        if (key.equals(net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING) && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return 3 * level;
        return 0;
    }

    /**
     * {@code DispenseItemBehavior.setEntityPokingOutOfBlock(source, entity, direction)} (removed in 1.21.1): puts a spawned entity into the dispenser with
     * its front in the face it is dispensed from.
     */
    public static void setEntityPokingOutOfBlock(net.minecraft.core.dispenser.BlockSource source, Entity entity, net.minecraft.core.Direction direction) {
        entity.setPos(pokingOut(source.center(), direction, entity.getBbWidth(), entity.getBbHeight()));
    }

    /** The place 1.20.1 worked out: {@code 0.5000099999997474 - size / 2} of the way out of the block's centre. */
    static net.minecraft.world.phys.Vec3 pokingOut(net.minecraft.world.phys.Vec3 center, net.minecraft.core.Direction direction, float width, float height) {
        return new net.minecraft.world.phys.Vec3(center.x + direction.getStepX() * (0.5000099999997474 - width / 2.0),
                center.y + direction.getStepY() * (0.5000099999997474 - height / 2.0) - height / 2.0,
                center.z + direction.getStepZ() * (0.5000099999997474 - width / 2.0));
    }

    // ------------------------------------------------------------------ trading, spiders, arrows, crossbows, armor wear

    /** {@code MerchantOffer.baseCostA} (field read, an ItemStack in 1.20.1; an ItemCost in 1.21.1). */
    public static net.minecraft.world.item.ItemStack merchantBaseCostA(net.minecraft.world.item.trading.MerchantOffer offer) {
        return offer.getBaseCostA();
    }

    /** {@code MerchantOffer.costB} (field read, an ItemStack in 1.20.1; an optional ItemCost in 1.21.1): empty stack when there is no second cost. */
    public static net.minecraft.world.item.ItemStack merchantCostB(net.minecraft.world.item.trading.MerchantOffer offer) {
        return offer.getCostB();
    }

    /** {@code SpiderEffectsGroupData.effect} (field read, a MobEffect in 1.20.1; a Holder in 1.21.1). */
    public static net.minecraft.world.effect.MobEffect spiderEffect(net.minecraft.world.entity.monster.Spider.SpiderEffectsGroupData data) {
        return data.effect == null ? null : data.effect.value();
    }

    /** {@code data.effect = effect} (field write). */
    public static void setSpiderEffect(net.minecraft.world.entity.monster.Spider.SpiderEffectsGroupData data, net.minecraft.world.effect.MobEffect effect) {
        data.effect = effect == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect);
    }

    /** {@code AbstractArrow.setEnchantmentEffectsFromEntity(shooter, velocity)}: the damage of the shot (as 1.21.1 still rolls it), then the shooter's bow. */
    public static void arrowEnchantmentEffects(net.minecraft.world.entity.projectile.AbstractArrow arrow, net.minecraft.world.entity.LivingEntity shooter, float velocity) {
        arrow.setBaseDamageFromMob(velocity);
        shootersEnchantments(arrow, shooter);
    }

    /**
     * What the removed method took from the shooter's equipment: Power, Punch and Flame. 1.21.1 reads them from the weapon the arrow carries; an arrow that
     * carries one with the enchantment gets it from there, not twice.
     */
    public static void shootersEnchantments(net.minecraft.world.entity.projectile.AbstractArrow arrow, net.minecraft.world.entity.LivingEntity shooter) {
        int power = shootersLevel(net.minecraft.world.item.enchantment.Enchantments.POWER, arrow, shooter);
        int punch = shootersLevel(net.minecraft.world.item.enchantment.Enchantments.PUNCH, arrow, shooter);
        if (power > 0) arrow.setBaseDamage(arrow.getBaseDamage() + power * 0.5 + 0.5);
        if (punch > 0) ArrowKnockback1201.set(arrow, punch);
        if (shootersLevel(net.minecraft.world.item.enchantment.Enchantments.FLAME, arrow, shooter) > 0) arrow.igniteForSeconds(100);
    }

    private static int shootersLevel(net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key,
            net.minecraft.world.entity.projectile.AbstractArrow arrow, net.minecraft.world.entity.LivingEntity shooter) {
        var enchantment = arrow.level().registryAccess().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT).flatMap(all -> all.get(key)).orElse(null);
        if (enchantment == null) return 0;
        net.minecraft.world.item.ItemStack weapon = arrow.getWeaponItem();
        if (weapon != null && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(enchantment, weapon) > 0) return 0;
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(enchantment, shooter);
    }

    /** {@code CrossbowItem.getStartSound(quickCharge)} (private in 1.20.1, gone in 1.21.1). */
    public static net.minecraft.sounds.SoundEvent crossbowStartSound(net.minecraft.world.item.CrossbowItem item, int quickCharge) {
        return switch (quickCharge) {
            case 1 -> net.minecraft.sounds.SoundEvents.CROSSBOW_QUICK_CHARGE_1.value();
            case 2 -> net.minecraft.sounds.SoundEvents.CROSSBOW_QUICK_CHARGE_2.value();
            case 3 -> net.minecraft.sounds.SoundEvents.CROSSBOW_QUICK_CHARGE_3.value();
            default -> net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_START.value();
        };
    }

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class ArmorSlots {
        static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {net.minecraft.world.entity.EquipmentSlot.FEET,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD};
    }

    /** {@code Inventory.hurtArmor(source, damage, slots)} (moved to {@code LivingEntity.doHurtEquipment} in 1.21.1): wears the armor pieces at the inventory indexes. */
    public static void hurtArmor(net.minecraft.world.entity.player.Inventory inventory, net.minecraft.world.damagesource.DamageSource source, float damage, int[] slots) {
        if (damage <= 0.0F) return;
        int amount = (int) Math.max(1.0F, damage / 4.0F);
        for (int index : slots) {
            if (index < 0 || index >= ArmorSlots.ARMOR_SLOTS.length) continue;
            net.minecraft.world.item.ItemStack stack = inventory.armor.get(index);
            if (stack.getItem() instanceof net.minecraft.world.item.ArmorItem && stack.canBeHurtBy(source)) {
                net.minecraft.world.entity.EquipmentSlot slot = ArmorSlots.ARMOR_SLOTS[index];
                stack.hurtAndBreak(amount, inventory.player, slot);
            }
        }
    }

    // ------------------------------------------------------------------ advancement triggers, minecart loot, suspicious blocks, effect packets

    /** The context predicate of a trigger instance, optional in 1.21.1. */
    public static java.util.Optional<net.minecraft.advancements.critereon.ContextAwarePredicate> optionalPredicate(
            net.minecraft.advancements.critereon.ContextAwarePredicate predicate) {
        return java.util.Optional.ofNullable(predicate);
    }

    /** {@code AbstractMinecartContainer.getLootTable()} (a location in 1.20.1; a resource key in 1.21.1). */
    public static ResourceLocation minecartLootTable(net.minecraft.world.entity.vehicle.AbstractMinecartContainer minecart) {
        var key = minecart.getLootTable();
        return key == null ? null : key.location();
    }

    private static net.minecraft.world.item.component.SuspiciousStewEffects.Entry firstSuspiciousEffect(net.minecraft.world.level.block.SuspiciousEffectHolder holder) {
        var list = holder.getSuspiciousEffects().effects();
        return list.isEmpty() ? null : list.get(0);
    }

    /** {@code SuspiciousEffectHolder.getSuspiciousEffect()} (one effect in 1.20.1; a list in 1.21.1): the first. */
    public static net.minecraft.world.effect.MobEffect suspiciousEffect(net.minecraft.world.level.block.SuspiciousEffectHolder holder) {
        var e = firstSuspiciousEffect(holder);
        return e == null ? null : e.effect().value();
    }

    /** {@code SuspiciousEffectHolder.getEffectDuration()}: the first effect's duration. */
    public static int suspiciousEffectDuration(net.minecraft.world.level.block.SuspiciousEffectHolder holder) {
        var e = firstSuspiciousEffect(holder);
        return e == null ? 0 : e.duration();
    }

    /** {@code new ClientboundRemoveMobEffectPacket(entityId, effect)}: the effect is a holder in 1.21.1. */
    public static net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket removeMobEffectPacket(int entityId, net.minecraft.world.effect.MobEffect effect) {
        return new net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket(entityId, net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
    }

    // ------------------------------------------------------------------ recipes

    /**
     * The 1.20.1 {@code SingleItemMaker} a serializer was built with, as 1.21.1's recipe factory (which has no recipe id any more: the id is that of the
     * recipe being read).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static SingleItemRecipe.Factory<?> singleItemFactory(LegacySingleItemMaker maker) {
        return (group, ingredient, result) -> (SingleItemRecipe) maker.create(RecipeCompat.idForSerializer(), group, ingredient, result);
    }
}
