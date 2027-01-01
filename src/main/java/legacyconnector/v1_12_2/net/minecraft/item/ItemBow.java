package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 bow: drawn while the use key is held, shoots an arrow from the player's ammunition when released. A mod's bow shoots as 1.12.2's
 * code did, through its own {@link #findAmmo}, {@link #isArrow}, {@link #getMaxItemUseDuration} and {@link #customizeArrow}; the game's own bow is
 * the modern one.
 */
public class ItemBow extends Item {
    public ItemBow() {
        this.maxStackSize = 1;
        setMaxDamage(384);
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.COMBAT);
        addPropertyOverride(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("pull"), (stack, world, entity) -> {
            if (entity == null || !(entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) || !l.isUsingItem()) return 0.0F;
            var using = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(l.getUseItem());
            return using.getItem() != this ? 0.0F : (float) (stack.getMaxItemUseDuration() - l.getUseItemRemainingTicks()) / 20.0F;
        });
        addPropertyOverride(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("pulling"), (stack, world, entity) ->
                entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l && l.isUsingItem()
                        && org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(l.getUseItem()).getItem() == this ? 1.0F : 0.0F);
    }

    /** The arrows the player would shoot (offhand, main hand, then the inventory), or EMPTY. */
    protected ItemStack findAmmo(EntityPlayer player) {
        if (player == null || !(player.mcc$entity instanceof net.minecraft.world.entity.player.Player p)) return ItemStack.EMPTY;
        if (isArrow(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(p.getOffhandItem()))) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(p.getOffhandItem());
        }
        if (isArrow(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(p.getMainHandItem()))) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(p.getMainHandItem());
        }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var s = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(inv.getItem(i));
            if (isArrow(s)) return s;
        }
        return ItemStack.EMPTY;
    }

    protected boolean isArrow(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof ItemArrow) return true;
        var b = stack.mcc$backing();
        return b != null && b.getItem() instanceof net.minecraft.world.item.ArrowItem;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityLivingBase entity, int timeLeft) {
        if (world == null || !(entity instanceof EntityPlayer player)) return;
        if (mcc$vanillaModern != null) {
            mcc$shootAsTheGames(stack, world, entity, timeLeft);
            return;
        }
        boolean creative = player.isCreative();
        boolean free = creative || mcc$level(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.INFINITY, stack) > 0;
        ItemStack ammo = findAmmo(player);
        // the arrow of a modern mod that has no 1.12.2 view: the game's bow shoots it, and asks the event itself
        EntityArrow made = world.isRemote || ammo.isEmpty() || ammo.getItem() instanceof ItemArrow ? null : mcc$arrowOf(world, ammo, player);
        if (made == null && !world.isRemote && !ammo.isEmpty() && !(ammo.getItem() instanceof ItemArrow)) {
            mcc$shootAsTheGames(stack, world, entity, timeLeft);
            return;
        }
        int charge = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onArrowLoose(stack, world, player,
                getMaxItemUseDuration(stack) - timeLeft, !ammo.isEmpty() || free);
        if (charge < 0 || ammo.isEmpty() && !free) return;
        if (ammo.isEmpty()) ammo = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ARROW);
        float power = getArrowVelocity(charge);
        if (power < 0.1D) return;
        boolean kept = creative || ammo.getItem() instanceof ItemArrow kind && kind.isInfinite(ammo, stack, player);
        if (!world.isRemote) {
            EntityArrow arrow = customizeArrow(made != null ? made : mcc$arrowOf(world, ammo, player));
            arrow.shoot(player, legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationPitch(player),
                    legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationYaw(player), 0.0F, power * 3.0F, 1.0F);
            if (power == 1.0F) arrow.setIsCritical(true);
            int strong = mcc$level(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.POWER, stack);
            if (strong > 0) arrow.setDamage(arrow.getDamage() + strong * 0.5D + 0.5D);
            int punch = mcc$level(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.PUNCH, stack);
            if (punch > 0) arrow.setKnockbackStrength(punch);
            if (mcc$level(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FLAME, stack) > 0) arrow.setFire(100);
            mcc$otherEnchantments(stack, arrow);
            stack.damageItem(1, player);
            if (kept || creative && (ammo.getItem() instanceof ItemSpectralArrow || ammo.getItem() instanceof ItemTippedArrow)) {
                EntityArrow.mcc$set$pickupStatus(arrow, EntityArrow.PickupStatus.CREATIVE_ONLY);
            }
            world.spawnEntity(arrow);
        }
        world.playSound(null, player.mcc$x(), player.mcc$y(), player.mcc$z(), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARROW_SHOOT,
                legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.PLAYERS, 1.0F, 1.0F / (itemRand.nextFloat() * 0.4F + 1.2F) + power * 0.5F);
        if (!kept && !creative) ammo.shrink(1);
        player.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.getObjectUseStats(this));
    }

    /** The enchantments this bow's code knows nothing of (a modern mod's) act through the arrow's weapon, as on the game's bow. */
    private static void mcc$otherEnchantments(ItemStack stack, EntityArrow arrow) {
        if (!(arrow.mcc$modern() instanceof net.minecraft.world.entity.projectile.AbstractArrow modern)
                || !(modern.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var weapon = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).copy();
        if (!mcc$keepOthers(weapon)) return;
        modern.firedFromWeapon = weapon;
        int pierced = net.minecraft.world.item.enchantment.EnchantmentHelper.getPiercingCount(level, weapon, modern.pickupItemStack);
        if (pierced > 0) modern.setPierceLevel((byte) pierced);
        net.minecraft.world.item.enchantment.EnchantmentHelper.onProjectileSpawned(level, weapon, modern, item -> modern.firedFromWeapon = null);
    }

    /** Takes the four enchantments {@link #onPlayerStoppedUsing} applies itself off the stack; false when no other is left. */
    static boolean mcc$keepOthers(net.minecraft.world.item.ItemStack weapon) {
        var all = weapon.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS);
        if (all == null || all.isEmpty()) return false;
        var rest = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(all);
        rest.removeIf(e -> e.is(net.minecraft.world.item.enchantment.Enchantments.POWER) || e.is(net.minecraft.world.item.enchantment.Enchantments.PUNCH)
                || e.is(net.minecraft.world.item.enchantment.Enchantments.FLAME) || e.is(net.minecraft.world.item.enchantment.Enchantments.INFINITY));
        weapon.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, rest.toImmutable());
        return !rest.toImmutable().isEmpty();
    }

    private static int mcc$level(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment, ItemStack stack) {
        return enchantment == null ? 0 : legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(enchantment, stack);
    }

    /** The arrow of this ammunition: the item's own, or for an arrow of a modern mod the one that item makes. */
    private static EntityArrow mcc$arrowOf(World world, ItemStack ammo, EntityPlayer shooter) {
        if (ammo.getItem() instanceof ItemArrow item) return item.createArrow(world, ammo, shooter);
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(ammo);
        if (!(modern.getItem() instanceof net.minecraft.world.item.ArrowItem item)) {
            return ((ItemArrow) legacyconnector.v1_12_2.net.minecraft.init.Items.ARROW).createArrow(world, ammo, shooter);
        }
        var arrow = item.createArrow(world.mcc$level(), modern, shooter.mcc$player(), null);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(arrow) instanceof EntityArrow view ? view : null;
    }

    /** Shoots with the modern bow's code, from a vanilla bow stack standing in for this one. */
    private void mcc$shootAsTheGames(ItemStack stack, World world, EntityLivingBase entity, int timeLeft) {
        if (world == null || entity == null || !(entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l)) return;
        var modern = stack.mcc$backing() != null ? stack.mcc$backing() : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        var vanilla = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW);
        var enchants = modern.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS);
        if (enchants != null) vanilla.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, enchants);
        vanilla.setDamageValue(modern.getDamageValue());
        // the event of this shot is about the stack in the hand, not about the one the game's bow shoots with
        org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.shooting(vanilla, stack, () -> {
            net.minecraft.world.item.Items.BOW.releaseUsing(vanilla, world.mcc$level(), l, timeLeft);
            return 0;
        });
        if (vanilla.isEmpty()) modern.shrink(1);
        else if (modern.isDamageableItem()) modern.setDamageValue(Math.min(vanilla.getDamageValue(), modern.getMaxDamage()));
        else stack.setItemDamage(vanilla.getDamageValue());
    }

    /** How far a bow drawn for this many ticks throws (1 when fully drawn after 20 ticks). */
    public static float getArrowVelocity(int charge) {
        float f = (float) charge / 20.0F;
        f = (f * f + f * 2.0F) / 3.0F;
        return Math.min(f, 1.0F);
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.BOW;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack held = mcc$held(player, hand);
        boolean hasAmmo = !findAmmo(player).isEmpty();
        var answered = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onArrowNock(held, world, player, hand, hasAmmo);
        if (answered != null) return answered;
        var p = player == null ? null : player.mcc$entity instanceof net.minecraft.world.entity.player.Player pl ? pl : null;
        if (p == null || !p.getAbilities().instabuild && !hasAmmo) return new ActionResult<>(EnumActionResult.FAIL, held);
        p.startUsingItem(hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
        return new ActionResult<>(EnumActionResult.SUCCESS, held);
    }

    @Override
    public int getItemEnchantability() {
        return 1;
    }

    /** Forge: lets a bow change the arrow it is about to shoot (mod bows add damage, effects or a different arrow). */
    public legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow customizeArrow(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow arrow) {
        return arrow;
    }
}
