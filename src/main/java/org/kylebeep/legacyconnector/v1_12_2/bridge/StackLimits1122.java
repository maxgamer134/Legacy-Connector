package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * 1.12.2 coremods that raise the stack size answer the 64 in {@code getInventoryStackLimit} of every inventory of the game. Today's counterparts take
 * {@code Container.getMaxStackSize}'s default: each answers what the hook of its own class says, and an inventory 1.12.2 had not (a barrel, a modern mod's) the
 * least of them, when the coremod raised them all. Limits are only raised here, and without such a coremod nothing is asked. Chests and container minecarts
 * have their own ({@code ChestStackLimitGame1122Mixin}).
 */
public final class StackLimits1122 {
    private StackLimits1122() {}

    /** What the hooks answered, per site, and for every other inventory; 0: not raised. Null until the mods are loaded, and again when a world starts. */
    private static volatile int[] limits;

    /** A world starts: the mods' settings may have changed. */
    public static void refresh() {
        limits = null;
    }

    /** {@code own}: what the container answers by itself. */
    public static int ofContainer(Container container, int own) {
        return !CoremodSites.any() ? own : Limits.of(container, own);
    }

    /** {@code own}: what an item handler without a limit of its own answers (NeoForge's 99; Forge's was 64). */
    public static int ofHandler(int own) {
        return !CoremodSites.any() ? own : Limits.at(Limits.HANDLER, own);
    }

    /** Apart, so that a game without coremods loads neither the sites nor what they name. */
    private static final class Limits {
        private static final List<Site> SITES = List.of(CoremodSitesGame1122b.LIMIT_PLAYER, CoremodSitesGame1122b.LIMIT_BASIC, CoremodSitesGame1122b.LIMIT_CRAFT_RESULT,
                CoremodSitesGame1122b.LIMIT_CRAFTING, CoremodSitesGame1122b.LIMIT_MERCHANT, CoremodSitesGame1122b.LIMIT_DISPENSER, CoremodSitesGame1122b.LIMIT_FURNACE,
                CoremodSitesGame1122b.LIMIT_HOPPER, CoremodSitesGame1122b.LIMIT_SHULKER_BOX, CoremodSitesGame1122b.LIMIT_HANDLER);
        private static final int HANDLER = SITES.size() - 1, OTHERS = SITES.size();
        private static final boolean LISTED = SITES.stream().anyMatch(Site::listed);

        static int of(Container container, int own) {
            return LISTED ? at(kind(container), own) : own;
        }

        static int at(int kind, int own) {
            if (!LISTED) return own;
            int[] l = limits;
            return Math.max(own, (l != null ? l : read())[kind]);
        }

        private static int[] read() {
            int[] out = new int[SITES.size() + 1];
            boolean asked = false;
            int least = Integer.MAX_VALUE;
            for (int i = 0; i < SITES.size(); i++) {
                Site site = SITES.get(i);
                asked |= site.active();
                out[i] = CoremodSitesGame1122b.stackLimit(site, 0);
                if (i != HANDLER) least = Math.min(least, out[i]);
            }
            out[OTHERS] = least;
            if (asked) limits = out; // before the mods are loaded no hook can be called
            return out;
        }

        private static int kind(Container c) {
            Site site = c instanceof Inventory ? CoremodSitesGame1122b.LIMIT_PLAYER : c instanceof SimpleContainer ? CoremodSitesGame1122b.LIMIT_BASIC
                    : c instanceof ResultContainer ? CoremodSitesGame1122b.LIMIT_CRAFT_RESULT : c instanceof CraftingContainer ? CoremodSitesGame1122b.LIMIT_CRAFTING
                    : c instanceof MerchantContainer ? CoremodSitesGame1122b.LIMIT_MERCHANT : c instanceof DispenserBlockEntity ? CoremodSitesGame1122b.LIMIT_DISPENSER
                    : c instanceof AbstractFurnaceBlockEntity ? CoremodSitesGame1122b.LIMIT_FURNACE : c instanceof HopperBlockEntity ? CoremodSitesGame1122b.LIMIT_HOPPER
                    : c instanceof ShulkerBoxBlockEntity ? CoremodSitesGame1122b.LIMIT_SHULKER_BOX : null;
            return site == null ? OTHERS : SITES.indexOf(site);
        }
    }
}
