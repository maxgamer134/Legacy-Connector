package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** The item of a module that 10.7 passes without one (three of a module's questions): 10.7 asks them for what a player wears or holds. */
final class WornModules {
    private static boolean warned;

    private WornModules() {}

    static ItemStack stackOf(IModule<?> module) {
        ItemStack found = FMLEnvironment.dist.isClient() ? Client.stackOf(module) : ItemStack.EMPTY;
        MinecraftServer server = found.isEmpty() ? ServerLifecycleHooks.getCurrentServer() : null;
        if (server != null) {
            for (Player player : server.getPlayerList().getPlayers()) {
                found = stackOf(module, player);
                if (!found.isEmpty()) break;
            }
        }
        if (found.isEmpty() && !warned) {
            warned = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("A module of a 1.20.1 mod is asked about without its item: {} (logged once)", module.getDataHolder());
        }
        return found;
    }

    private static ItemStack stackOf(IModule<?> module, LivingEntity wearer) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = wearer.getItemBySlot(slot);
            IModuleContainer modules = stack.isEmpty() ? null : IModuleHelper.INSTANCE.getModuleContainer(stack);
            if (modules != null && modules.get(module.getDataHolder()) == module) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static final class Client {
        static ItemStack stackOf(IModule<?> module) {
            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
            return game == null || game.player == null ? ItemStack.EMPTY : WornModules.stackOf(module, game.player);
        }
    }
}
