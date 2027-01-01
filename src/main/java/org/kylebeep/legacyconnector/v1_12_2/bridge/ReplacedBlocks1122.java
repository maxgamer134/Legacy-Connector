package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlockSpecial;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.v1_12_2.adapter.ItemCallbacks1122;

/**
 * The vanilla items of blocks a mod replaced, where the vanilla block cannot run the mod's ({@link VanillaSwap1122}: another set of states, a tile
 * entity of its own) and the mod's block has an id of its own instead. In Forge 1.12.2 there was one block of the name, the mod's, and the vanilla
 * item placed it: {@code ItemBlock} and {@code ItemBlockSpecial} read their block through its registry delegate, {@code ItemRedstone} the
 * {@code Blocks} constant, which Forge pointed at the mod's. So the item places the mod's block here too. Two kinds of redstone dust in one world
 * do not join and hold each other's signal up.
 *
 * <p>Not covered: a vanilla block the world itself holds (structures, commands, worlds from before the mod) stays vanilla's; the items with
 * placement code of their own: doors, beds, signs, skulls, banners, slabs (joined halves), snow layers, seeds, cocoa and the lily pad.
 */
public final class ReplacedBlocks1122 {
    private static final Map<String, Block> BY_NAME = new ConcurrentHashMap<>();
    private static final Map<net.minecraft.world.item.Item, Optional<Item>> BY_ITEM = new ConcurrentHashMap<>();

    private ReplacedBlocks1122() {}

    /** The mod's block was registered under this vanilla name and lives under an id of its own. */
    static void replaced(String vanillaName, Block block) {
        BY_NAME.put(vanillaName, block);
        BY_ITEM.clear();
    }

    /** Undoes {@link #replaced} (tests). */
    static void forget(String vanillaName) {
        BY_NAME.remove(vanillaName);
        BY_ITEM.clear();
    }

    /** The click of a vanilla item whose block a mod replaced: places the mod's. Null: the item places its own block. */
    public static InteractionResult useOn(net.minecraft.world.item.Item item, UseOnContext context) {
        Item placer = placer(item);
        return placer == null || context.getPlayer() == null ? null : ItemCallbacks1122.use(placer, context);
    }

    /** The legacy item that places the mod's block for this vanilla item, or null. */
    static Item placer(net.minecraft.world.item.Item item) {
        return BY_NAME.isEmpty() ? null : BY_ITEM.computeIfAbsent(item, i -> Optional.ofNullable(find(i))).orElse(null);
    }

    private static Item find(net.minecraft.world.item.Item item) {
        if (!(item instanceof BlockItem holder) || ownPlacement(holder.getBlock())
                || !"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace())) return null;
        // the 1.12 block of the state the item places (an unpowered repeater, not the powered one of the same modern block)
        int key = VanillaFlattening.legacyKey(holder.getBlock().defaultBlockState());
        if (key < 0) return null;
        String name = VanillaFlattening.legacyName(key >> 4);
        Block block = name == null ? null : BY_NAME.get(name.substring(name.indexOf(':') + 1));
        if (block == null) return null;
        if (item == net.minecraft.world.item.Items.REDSTONE) return new Dust(block);
        // an item of its own only for a subtype (granite is stone's metadata 1); a chest's facing is no metadata of its item
        int meta = VanillaFlattening.state(key >> 4, 0).is(holder.getBlock()) ? 0 : key & 15;
        return Vanilla1122.isBlockPlacer(item) ? new SpecialPlacer(block, meta) : new Placer(block, meta);
    }

    private static boolean ownPlacement(net.minecraft.world.level.block.Block block) {
        return block instanceof net.minecraft.world.level.block.DoorBlock || block instanceof net.minecraft.world.level.block.BedBlock
                || block instanceof net.minecraft.world.level.block.SignBlock || block instanceof net.minecraft.world.level.block.AbstractSkullBlock
                || block instanceof net.minecraft.world.level.block.AbstractBannerBlock || block instanceof net.minecraft.world.level.block.SlabBlock
                || block instanceof net.minecraft.world.level.block.SnowLayerBlock || block instanceof net.minecraft.world.level.block.CropBlock
                || block instanceof net.minecraft.world.level.block.StemBlock || block instanceof net.minecraft.world.level.block.NetherWartBlock
                || block instanceof net.minecraft.world.level.block.CocoaBlock || block instanceof net.minecraft.world.level.block.WaterlilyBlock;
    }

    /** 1.12.2's {@code ItemBlockSpecial} (repeater, cake, sugar cane) with the mod's block. */
    private static final class SpecialPlacer extends Placer implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Exactly {
        SpecialPlacer(Block block, int meta) {
            super(block, meta);
        }
    }

    /** 1.12.2's {@code ItemBlock} with the mod's block; no plain {@code ItemBlockSpecial} to a mod that asks for the class. */
    static sealed class Placer extends ItemBlockSpecial implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        private final Block block;
        final int meta;

        Placer(Block block, int meta) {
            super(block);
            this.block = block;
            this.meta = meta;
        }

        @Override
        protected int mcc$placedMeta(ItemStack stack) {
            // 1.12.2's ItemLeaves: leaves a player placed do not decay
            return block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves ? meta | 4 : meta;
        }
    }

    /** 1.12.2's {@code ItemRedstone} with the mod's dust: the block's default state, and no sound. */
    static final class Dust extends legacyconnector.v1_12_2.net.minecraft.item.ItemRedstone {
        final Block dust;

        Dust(Block dust) {
            this.dust = dust;
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
            BlockPos at = world.getBlockState(pos).getBlock().isReplaceable(world, pos) ? pos : pos.offset(facing);
            ItemStack stack = player.getHeldItem(hand);
            if (!player.canPlayerEdit(at, facing, stack) || !world.mayPlace(world.getBlockState(at).getBlock(), at, false, facing, player)
                    || !dust.canPlaceBlockAt(world, at)) return EnumActionResult.FAIL;
            world.setBlockState(at, dust.getDefaultState());
            if (player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP placer) {
                legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.PLACED_BLOCK.trigger(placer, at, stack);
            }
            stack.shrink(1);
            return EnumActionResult.SUCCESS;
        }
    }
}
