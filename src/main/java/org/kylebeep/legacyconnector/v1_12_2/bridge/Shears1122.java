package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.IShearable;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * Forge 1.12's ItemShears.onBlockStartBreak for {@link IShearable} blocks (leaves, bushes, mushrooms of mods): shears that break such a block drop what
 * the block's {@code onSheared} gives (not its normal drops), lose one point of durability and remove the block. Modern shears and legacy ItemShears alike.
 */
public final class Shears1122 {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final java.util.Set<Class<?>> TOLD = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether a class of shears has its own {@code onBlockStartBreak}. */
    private static final ClassValue<Boolean> OWN_START = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "onBlockStartBreak", ItemStack.class, BlockPos.class, EntityPlayer.class)
                        != legacyconnector.v1_12_2.net.minecraft.item.ItemShears.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    private Shears1122() {}

    /** What 1.12.2's {@code ItemShears.onBlockStartBreak} did: the block's {@code onSheared} drops, one point of wear, the block gone; true when it did. */
    public static boolean shear(ItemStack stack, BlockPos pos, EntityPlayer player) {
        var user = player == null ? null : player.mcc$player();
        if (user == null || user.isCreative() || !(user.level() instanceof ServerLevel level)) return false;
        var world = WorldBridge1122.wrap(level);
        if (!(world.getBlockState(pos).getBlock() instanceof IShearable target) || !target.isShearable(stack, world, pos)) return false;
        var mined = level.getBlockState(pos.mcc$modern()).getBlock();
        drop(level, pos.mcc$modern(), target.onSheared(stack, world, pos,
                legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FORTUNE, stack)));
        stack.damageItem(1, player);
        user.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(mined));
        takeAway(level, pos.mcc$modern());
        return true;
    }

    /** Air where a mod's block stood, as in 1.12.2; the game's later plants and leaves can stand in water, which stays. */
    private static void takeAway(ServerLevel level, net.minecraft.core.BlockPos at) {
        var there = level.getBlockState(at);
        level.setBlock(at, there.getBlock() instanceof Legacy1122Block ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : there.getFluidState().createLegacyBlock(), 11);
    }

    private static void drop(ServerLevel level, net.minecraft.core.BlockPos at, java.util.List<ItemStack> drops) {
        if (drops == null) return;
        for (var drop : drops) {
            var modern = Stacks1122.toModern(drop);
            if (modern.isEmpty()) continue;
            var item = new net.minecraft.world.entity.item.ItemEntity(level, at.getX() + level.random.nextFloat() * 0.7F + 0.15D,
                    at.getY() + level.random.nextFloat() * 0.7F + 0.15D, at.getZ() + level.random.nextFloat() * 0.7F + 0.15D, modern);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
    }

    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || e.getPlayer() == null || e.getPlayer().isCreative()) return;
        if (!(e.getState().getBlock() instanceof Legacy1122Block block) || !(block.legacy() instanceof IShearable shearable)) return;
        var player = e.getPlayer();
        var held = player.getMainHandItem();
        if (held.isEmpty()) return;
        if (!(held.getItem() instanceof ShearsItem)) {
            if (!(Stacks1122.fromModern(held).getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemShears legacy)) return;
            // a mod's shears with an onBlockStartBreak of their own (area shears) are asked right after this and shear through shear()
            if (OWN_START.get(legacy.getClass())) return;
        }
        try {
            var world = WorldBridge1122.wrap(level);
            var pos = BlockPos.mcc$of(e.getPos());
            var view = Stacks1122.view(held);
            if (!shearable.isShearable(view, world, pos)) return;
            var enchants = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            int fortune = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.FORTUNE), held);
            drop(level, e.getPos(), shearable.onSheared(view, world, pos, fortune));
            held.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            player.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(e.getState().getBlock()));
            level.setBlock(e.getPos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 11);
            e.setCanceled(true);
        } catch (RuntimeException | LinkageError ex) {
            // the block breaks the ordinary way
            if (TOLD.add(shearable.getClass())) LOGGER.error("1.12.2: {} could not be shorn", shearable.getClass().getName(), ex);
        } finally {
            Stacks1122.flushViews();
        }
    }
}
