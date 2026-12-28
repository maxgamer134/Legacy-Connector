package org.kylebeep.legacyconnector.v1_13_2.migrate;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.core.OldOreDrops;

/**
 * Forge 25's {@code BlockEvent.HarvestDropsEvent}: the last version whose {@code Block} posted it (the patched {@code dropBlockAsItemWithChance} and
 * {@code harvestBlock}); Forge 28 had the class but never posted it ({@code LegacyHarvestDrops1152}), so 1.13.2 mods have their own and only they get it.
 * Posted from NeoForge's {@link BlockDropsEvent}.
 */
public class LegacyHarvestDrops1132 extends BlockEvent {
    private final int fortuneLevel;
    private final NonNullList<ItemStack> drops;
    private final boolean isSilkTouching;
    private float dropChance;
    private final Player harvester;

    public LegacyHarvestDrops1132(Level level, BlockPos pos, BlockState state, int fortuneLevel, float dropChance, NonNullList<ItemStack> drops, Player harvester,
                                  boolean isSilkTouching) {
        super(level, pos, state);
        this.fortuneLevel = fortuneLevel;
        this.dropChance = dropChance;
        this.drops = drops;
        this.harvester = harvester;
        this.isSilkTouching = isSilkTouching;
    }

    public int getFortuneLevel() {
        return fortuneLevel;
    }

    public List<ItemStack> getDrops() {
        return drops;
    }

    public boolean isSilkTouching() {
        return isSilkTouching;
    }

    public float getDropChance() {
        return dropChance;
    }

    public void setDropChance(float dropChance) {
        this.dropChance = dropChance;
    }

    public Player getHarvester() {
        return harvester;
    }

    /** Forge 25's {@code BlockEvent.getWorld()}. */
    public LevelAccessor getWorld() {
        return getLevel();
    }

    /** Posts the event over the drops of a broken block; the item entities are made again only when a handler changed something. */
    public static void onDrops(BlockDropsEvent e) {
        var level = e.getLevel();
        int fortune = 0;
        boolean silk = false;
        if (!e.getTool().isEmpty()) {
            var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            fortune = e.getTool().getEnchantmentLevel(enchantments.getOrThrow(Enchantments.FORTUNE));
            silk = e.getTool().getEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH)) > 0;
        }
        ObjectArrayList<ItemStack> before = new ObjectArrayList<>();
        for (ItemEntity entity : e.getDrops()) before.add(entity.getItem().copy());
        int reported = silk ? 0 : fortune; // the silk touch branch passed 0
        boolean silkTouch = silk;
        Player harvester = e.getBreaker() instanceof Player p ? p : null;
        ObjectArrayList<ItemStack> after = OldOreDrops.through(e.getState(), copies(before), shown -> {
            NonNullList<ItemStack> list = NonNullList.create();
            list.addAll(shown);
            var event = new LegacyHarvestDrops1132(level, e.getPos(), e.getState(), reported, 1.0F, list, harvester, silkTouch);
            NeoForge.EVENT_BUS.post(event);
            return dropped(list, event.getDropChance(), level.getRandom()::nextFloat);
        });
        if (same(before, after)) return;
        e.getDrops().clear();
        var at = e.getPos();
        for (ItemStack stack : after) {
            var item = new ItemEntity(level, at.getX() + 0.5D, at.getY() + 0.5D, at.getZ() + 0.5D, stack);
            item.setDefaultPickUpDelay();
            e.getDrops().add(item);
        }
    }

    private static ObjectArrayList<ItemStack> copies(List<ItemStack> stacks) {
        ObjectArrayList<ItemStack> out = new ObjectArrayList<>(stacks.size());
        for (ItemStack stack : stacks) out.add(stack.copy());
        return out;
    }

    /** What falls of a handled list: every stack for itself, with the chance the handlers left. */
    static ObjectArrayList<ItemStack> dropped(List<ItemStack> stacks, float chance, java.util.function.DoubleSupplier random) {
        ObjectArrayList<ItemStack> out = new ObjectArrayList<>();
        for (ItemStack stack : stacks) if (!stack.isEmpty() && (chance >= 1.0F || random.getAsDouble() <= chance)) out.add(stack);
        return out;
    }

    static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }
}
