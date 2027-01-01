package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.cpw.mods.fml.common.network.IGuiHandler;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge;

/** Opens the machines' windows; they belong to no mod, so they have a name of their own. */
final class MachineWindows implements IGuiHandler {
    private static final String NAME = "legacyconnector:forestry_machines";

    private MachineWindows() {}

    static void register() {
        GuiBridge.register(NAME, new MachineWindows());
    }

    static void open(EntityPlayer player, MachineTile machine) {
        if (player.mcc$entity instanceof ServerPlayer there) {
            GuiBridge.openContainer(there, new MachineContainer(player.inventory, machine), NAME, 0, machine.xCoord, machine.yCoord, machine.zCoord);
        }
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof MachineTile machine ? new MachineContainer(player.inventory, machine) : null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof MachineTile machine ? new MachineScreen(new MachineContainer(player.inventory, machine)) : null;
    }
}
