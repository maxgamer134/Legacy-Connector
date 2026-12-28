package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.LoggerFactory;

/**
 * The game's enchanting table with 1.12.2's container. A mod whose mixin gives {@code ContainerEnchantment} slots or synchronised values of its
 * own (#717: 41 slots instead of 38) can only work with that container, so the table then opens it (with {@code GuiEnchantment} on the client)
 * instead of the modern menu. A pack without such a mixin keeps the modern menu and everything other mods do to it; hooks on the offers alone
 * do not count.
 */
public final class EnchantingTable1122 {
    /** Stands where a mod id stands in the menu's opening data. */
    public static final String ID = "minecraft:enchanting_table";

    private EnchantingTable1122() {}

    /** Asked once, after the container class (and with it the mods' mixins on it) was loaded. */
    private static final class Hooked {
        static final boolean OWN_CONTAINER = ask();

        private static boolean ask() {
            String name = "legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment";
            try {
                Class.forName(name, true, EnchantingTable1122.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Gui").error("The 1.12.2 enchanting container does not load; the table keeps the modern menu", e);
                return false;
            }
            return LegacyHookTargets.hooksAny(name.replace('.', '/'), Set.of("<init>", "broadcastData", "updateProgressBar"));
        }
    }

    /** What the table at {@code pos} opens: 1.12.2's container when a mod needs it, else {@code modern}. */
    public static MenuProvider provider(MenuProvider modern, Level level, net.minecraft.core.BlockPos pos) {
        return provider(modern, level, pos, null);
    }

    /** The same for a table a mod opens itself ({@code displayGui}, a portable table): {@code own} is the container the mod made for it, or null. */
    public static MenuProvider provider(MenuProvider modern, Level level, net.minecraft.core.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.inventory.Container own) {
        if (modern == null || level.isClientSide() || GuiBridge1122.menuType() == null || !Hooked.OWN_CONTAINER) return modern;
        return new Legacy(modern, level, pos, own instanceof ContainerEnchantment table ? table : null);
    }

    private record Legacy(MenuProvider modern, Level level, net.minecraft.core.BlockPos pos, ContainerEnchantment own) implements MenuProvider {
        @Override
        public Component getDisplayName() {
            return modern.getDisplayName();
        }

        @Override
        public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
            try {
                if (EntityBridge1122.wrap(player) instanceof EntityPlayer p) {
                    var container = own != null ? own
                            : new ContainerEnchantment(EntityPlayer.mcc$get$inventory(p), WorldBridge1122.wrap(level), BlockPos.mcc$of(pos));
                    return new LegacyMenu1122(GuiBridge1122.menuType(), windowId, inventory, container, null);
                }
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Gui").error("The 1.12.2 enchanting container failed; opening the modern one", e);
            }
            return modern.createMenu(windowId, inventory, player);
        }

        @Override
        public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) {
            if (!(menu instanceof LegacyMenu1122)) return;
            buf.writeUtf(ID);
            buf.writeVarInt(0);
            buf.writeInt(pos.getX());
            buf.writeInt(pos.getY());
            buf.writeInt(pos.getZ());
        }
    }
}
