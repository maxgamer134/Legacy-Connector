package legacyconnector.v1_12_2.net.minecraft.command.server;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.command.NumberInvalidException;
import legacyconnector.v1_12_2.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTException;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;

/** {@code /testforblock <x> <y> <z> <block> [data or state] [tag]}. The game no longer has it (now {@code /execute if block}), so it runs here, as in 1.12.2. */
public class CommandTestForBlock extends ServerCommandDelegate {
    public CommandTestForBlock() {
        super("testforblock", 2);
    }

    @Override
    public boolean mcc$runsHere() {
        return true;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 4) throw new WrongUsageException("commands.testforblock.usage");
        sender.setCommandStat(CommandResultStats.Type.AFFECTED_BLOCKS, 0);
        var pos = parseBlockPos(sender, args, 0, false);
        Block block = getBlockByText(sender, args[3]);
        if (block == null) throw new NumberInvalidException("commands.setblock.notFound", args[3]);
        var world = sender.getEntityWorld();
        if (!world.isBlockLoaded(pos)) throw new CommandException("commands.testforblock.outOfWorld");
        NBTTagCompound wanted = null;
        if (args.length >= 6 && block.hasTileEntity()) {
            try {
                wanted = JsonToNBT.getTagFromJson(buildString(args, 5));
            } catch (NBTException e) {
                throw new CommandException("commands.setblock.tagError", e.getMessage());
            }
        }
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var state = world.getBlockState(pos);
        Block there = state.getBlock();
        if (there != block) throw new CommandException("commands.testforblock.failed.tile", x, y, z, there.getLocalizedName(), block.getLocalizedName());
        if (args.length >= 5 && !convertArgToBlockStatePredicate(block, args[4]).apply(state)) {
            try {
                int meta = there.getMetaFromState(state);
                throw new CommandException("commands.testforblock.failed.data", x, y, z, meta, Integer.parseInt(args[4]));
            } catch (NumberFormatException e) {
                throw new CommandException("commands.testforblock.failed.data", x, y, z, state.toString(), args[4]);
            }
        }
        if (wanted != null) {
            var tile = world.getTileEntity(pos);
            if (tile == null) throw new CommandException("commands.testforblock.failed.tileEntity", x, y, z);
            if (!NBTUtil.areNBTEquals(wanted, tile.writeToNBT(new NBTTagCompound()), true)) throw new CommandException("commands.testforblock.failed.nbt", x, y, z);
        }
        sender.setCommandStat(CommandResultStats.Type.AFFECTED_BLOCKS, 1);
        notifyCommandListener(sender, this, "commands.testforblock.success", x, y, z);
    }
}
