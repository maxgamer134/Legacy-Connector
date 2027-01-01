package legacyconnector.v1_7_10.net.minecraft.command.server;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.command.CommandException;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.command.NumberInvalidException;
import legacyconnector.v1_7_10.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTException;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;

/**
 * {@code /testforblock <x> <y> <z> <block> [data] [tag]}. The game no longer has it (now {@code /execute if block}), so it runs here, as in
 * 1.7.10. Mods also use its tag comparison.
 */
public class CommandTestForBlock extends ServerCommandDelegate {
    public CommandTestForBlock() {
        super("testforblock", 2);
    }

    @Override
    public boolean mcc$runsHere() {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length < 4) throw new WrongUsageException("commands.testforblock.usage");
        var at = sender.getPlayerCoordinates();
        int x = MathHelper.floor_double(clamp_coord(sender, at.posX, args[0]));
        int y = MathHelper.floor_double(clamp_coord(sender, at.posY, args[1]));
        int z = MathHelper.floor_double(clamp_coord(sender, at.posZ, args[2]));
        Block block = Block.getBlockFromName(args[3]);
        if (block == null) throw new NumberInvalidException("commands.setblock.notFound", args[3]);
        int meta = args.length >= 5 ? parseIntBounded(sender, args[4], -1, 15) : -1;
        var world = sender.getEntityWorld();
        if (!world.blockExists(x, y, z)) throw new CommandException("commands.testforblock.outOfWorld");
        NBTTagCompound wanted = null;
        if (args.length >= 6 && block.hasTileEntity()) {
            try {
                if (!(JsonToNBT.func_150315_a(func_147178_a(sender, args, 5).getUnformattedText()) instanceof NBTTagCompound tag)) {
                    throw new CommandException("commands.setblock.tagError", "Not a valid tag");
                }
                wanted = tag;
            } catch (NBTException e) {
                throw new CommandException("commands.setblock.tagError", e.getMessage());
            }
        }
        Block there = world.getBlock(x, y, z);
        if (there != block) throw new CommandException("commands.testforblock.failed.tile", x, y, z, there.getLocalizedName(), block.getLocalizedName());
        if (meta > -1 && world.getBlockMetadata(x, y, z) != meta) {
            throw new CommandException("commands.testforblock.failed.data", x, y, z, world.getBlockMetadata(x, y, z), meta);
        }
        if (wanted != null) {
            var tile = world.getTileEntity(x, y, z);
            if (tile == null) throw new CommandException("commands.testforblock.failed.tileEntity", x, y, z);
            NBTTagCompound actual = new NBTTagCompound();
            tile.writeToNBT(actual);
            if (!func_147181_a(wanted, actual)) throw new CommandException("commands.testforblock.failed.nbt", x, y, z);
        }
        sender.addChatMessage(new ChatComponentTranslation("commands.testforblock.success", x, y, z));
    }

    /** Whether {@code actual} holds everything {@code wanted} asks for: compounds may hold more, any other tag (lists too) must be equal. */
    public boolean func_147181_a(NBTBase wanted, NBTBase actual) {
        if (wanted == null || wanted == actual) return true;
        if (actual == null || wanted.getId() != actual.getId()) return false;
        if (!(wanted instanceof NBTTagCompound pattern)) return wanted.equals(actual);
        NBTTagCompound tag = (NBTTagCompound) actual;
        for (Object key : pattern.getKeySet()) {
            if (!func_147181_a(pattern.getTag((String) key), tag.getTag((String) key))) return false;
        }
        return true;
    }
}
