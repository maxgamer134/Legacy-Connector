package legacyconnector.v1_7_10.net.minecraft.tileentity;

import io.netty.buffer.ByteBuf;
import legacyconnector.v1_7_10.net.minecraft.command.server.CommandBlockLogic;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * A command block: its {@link CommandBlockLogic} ({@link #func_145993_a}) holds the command, the success count and the last
 * output. For a vanilla command block it is a view whose logic reads and runs the modern block's command (ComputerCraft's
 * command block peripheral drives vanilla command blocks this way).
 */
public class TileEntityCommandBlock extends TileEntity {
    private final CommandBlockLogic field_145994_a = new Logic();
    /** The game's command block this shows; null for a mod's own. */
    private net.minecraft.world.level.block.entity.CommandBlockEntity mcc$block;

    public TileEntityCommandBlock() {
    }

    /** View of a vanilla command block. */
    public TileEntityCommandBlock(net.minecraft.world.level.block.entity.CommandBlockEntity block) {
        this.mcc$block = block;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity block)) return;
        mcc$block = block;
    }

    private final class Logic extends CommandBlockLogic {
        private net.minecraft.world.level.BaseCommandBlock modern() {
            return mcc$block == null ? null : mcc$block.getCommandBlock();
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(xCoord, yCoord, zCoord);
        }

        @Override
        public World getEntityWorld() {
            return getWorldObj();
        }

        @Override
        public void setCommand(String command) {
            var modern = modern();
            if (modern == null) {
                super.setCommand(command);
                markDirty();
                return;
            }
            modern.setCommand(command == null ? "" : command);
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$block);
        }

        @Override
        public String getCustomName() {
            var modern = modern();
            return modern == null ? super.getCustomName() : modern.getCommand();
        }

        @Override
        public String getCommandSenderName() {
            var modern = modern();
            return modern == null ? super.getCommandSenderName() : modern.getName().getString();
        }

        @Override
        public void func_145754_b(String name) {
            super.func_145754_b(name);
            var modern = modern();
            if (modern == null) return;
            modern.setCustomName(name == null ? null : net.minecraft.network.chat.Component.literal(name));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$block);
        }

        @Override
        public int getSuccessCount() {
            var modern = modern();
            return modern == null ? super.getSuccessCount() : modern.getSuccessCount();
        }

        @Override
        public IChatComponent getLastOutput() {
            var modern = modern();
            if (modern == null) return super.getLastOutput();
            return modern.getLastOutput().getString().isEmpty() ? null : IChatComponent.mcc$fromModern(modern.getLastOutput());
        }

        @Override
        public void func_145750_b(IChatComponent output) {
            super.func_145750_b(output);
            var modern = modern();
            if (modern != null) modern.setLastOutput(output == null ? null : output.mcc$toModern());
        }

        @Override
        public void func_145755_a(World world) {
            var modern = modern();
            if (modern == null) {
                super.func_145755_a(world);
                return;
            }
            var level = mcc$block.getLevel();
            if (level != null && !level.isClientSide()) modern.performCommand(level);
        }

        @Override
        public void writeDataToNBT(NBTTagCompound tag) {
            super.writeDataToNBT(tag);
            var modern = modern();
            if (modern == null) return;
            tag.setString("Command", getCustomName());
            tag.setInteger("SuccessCount", getSuccessCount());
            tag.setString("CustomName", getCommandSenderName());
            var output = getLastOutput();
            if (output == null) tag.removeTag("LastOutput");
            else tag.setString("LastOutput", IChatComponent.Serializer.componentToJson(output));
            tag.setBoolean("TrackOutput", modern.isTrackOutput());
        }

        @Override
        public void readDataFromNBT(NBTTagCompound tag) {
            super.readDataFromNBT(tag);
            var modern = modern();
            if (modern == null || !tag.hasKey("Command", 8)) return;
            modern.setCommand(tag.getString("Command"));
            modern.setSuccessCount(tag.getInteger("SuccessCount"));
            String name = tag.getString("CustomName");
            if (!name.isEmpty()) modern.setCustomName(name.equals("@") ? null : net.minecraft.network.chat.Component.literal(name)); // "@" is one without a name
            if (tag.hasKey("LastOutput", 8)) func_145750_b(IChatComponent.Serializer.jsonToComponent(tag.getString("LastOutput")));
            if (tag.hasKey("TrackOutput", 1)) modern.setTrackOutput(tag.getBoolean("TrackOutput"));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$block);
        }

        @Override
        public void func_145756_e() {
            if (mcc$block != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$block);
            else if (worldObj != null) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }

        @Override
        public int func_145751_f() {
            return 0;
        }

        @Override
        public void func_145757_a(ByteBuf buf) {
            buf.writeInt(xCoord);
            buf.writeInt(yCoord);
            buf.writeInt(zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        field_145994_a.writeDataToNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        field_145994_a.readDataFromNBT(tag);
    }

    /** The command block's logic (command, success count, output). */
    public CommandBlockLogic func_145993_a() {
        return field_145994_a;
    }

    /** The clients are told what it holds. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.network.Packet getDescriptionPacket() {
        return mcc$savedAs(2);
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 2;
    }
}
