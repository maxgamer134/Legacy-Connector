package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockCommandBlock;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's command block tile entity: its {@link CommandBlockBaseLogic}. A command block of the game is seen through a view of it. */
public class TileEntityCommandBlock extends TileEntity {
    private final CommandBlockBaseLogic commandBlockLogic;
    private net.minecraft.world.level.block.entity.CommandBlockEntity mcc$command;
    private boolean powered;
    private boolean auto;
    private boolean conditionMet;
    private boolean sendToClient;

    public TileEntityCommandBlock() {
        this.commandBlockLogic = new Logic(null);
        this.mcc$command = null;
    }

    /** A view of a game command block. */
    public TileEntityCommandBlock(net.minecraft.world.level.block.entity.CommandBlockEntity command) {
        this.commandBlockLogic = new Logic(command.getCommandBlock());
        this.mcc$command = command;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity command)) return;
        mcc$command = command;
        commandBlockLogic.mcc$show(command.getCommandBlock());
    }

    /** The game's command block this views, or null for a mod's own tile entity. */
    public net.minecraft.world.level.block.entity.CommandBlockEntity mcc$commandBlock() {
        return mcc$command;
    }

    private final class Logic extends CommandBlockBaseLogic {
        Logic(net.minecraft.world.level.BaseCommandBlock modern) {
            super(modern);
        }

        @Override
        public void updateCommand() {
            markDirty();
        }

        @Override
        public World getEntityWorld() {
            return world;
        }

        @Override
        public BlockPos getPosition() {
            return pos;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getPositionVector() {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getServer() {
            return world == null ? null : world.getMinecraftServer();
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        commandBlockLogic.writeToNBT(compound);
        compound.setBoolean("powered", isPowered());
        compound.setBoolean("conditionMet", isConditionMet());
        compound.setBoolean("auto", isAuto());
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        commandBlockLogic.readDataFromNBT(compound);
        setPowered(compound.getBoolean("powered"));
        conditionMet = compound.getBoolean("conditionMet");
        setAuto(compound.getBoolean("auto"));
    }

    /** The data goes to clients only when one opens the screen (a view's data is sent by the game). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        if (!isSendToClient() || mcc$command != null) return null;
        setSendToClient(false);
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 2, writeToNBT(new NBTTagCompound()));
    }

    public boolean isSendToClient() {
        return sendToClient;
    }

    public void setSendToClient(boolean send) {
        sendToClient = send;
    }

    @Override
    public boolean onlyOpsCanSetNbt() {
        return true;
    }

    public CommandBlockBaseLogic getCommandBlockLogic() {
        return commandBlockLogic;
    }

    public void setPowered(boolean poweredIn) {
        if (mcc$command != null) mcc$command.setPowered(poweredIn);
        else powered = poweredIn;
    }

    public boolean isPowered() {
        return mcc$command != null ? mcc$command.isPowered() : powered;
    }

    public boolean isAuto() {
        return mcc$command != null ? mcc$command.isAutomatic() : auto;
    }

    /** "Always active": switched on without power, the command runs with the next tick. */
    public void setAuto(boolean autoIn) {
        if (mcc$command != null) {
            mcc$command.setAutomatic(autoIn);
            return;
        }
        boolean was = auto;
        auto = autoIn;
        if (was || !autoIn || powered || world == null || getMode() == Mode.SEQUENCE) return;
        if (getBlockType() instanceof BlockCommandBlock block) {
            setConditionMet();
            world.scheduleUpdate(pos, block, block.tickRate(world));
        }
    }

    public boolean isConditionMet() {
        return mcc$command != null ? mcc$command.wasConditionMet() : conditionMet;
    }

    /** Asks the condition again: a conditional block needs the command block behind it to have succeeded. */
    public boolean setConditionMet() {
        if (mcc$command != null) return mcc$command.hasLevel() ? mcc$command.markConditionMet() : mcc$conditionInGeneration();
        conditionMet = true;
        if (isConditional()) {
            BlockPos behind = pos.offset(world.getBlockState(pos).getValue(BlockCommandBlock.FACING).getOpposite());
            // the tile entity says it for the game's own command blocks, whose object here is no BlockCommandBlock
            conditionMet = world.getTileEntity(behind) instanceof TileEntityCommandBlock other && other.getCommandBlockLogic().getSuccessCount() > 0;
        }
        return conditionMet;
    }

    /** The same while the game's block has no level: the block behind is asked through this tile's world. */
    private boolean mcc$conditionInGeneration() {
        boolean met = true;
        if (isConditional()) {
            var facing = mcc$command.getBlockState().getValue(net.minecraft.world.level.block.CommandBlock.FACING);
            met = world != null && world.getTileEntity(pos.add(-facing.getStepX(), -facing.getStepY(), -facing.getStepZ())) instanceof TileEntityCommandBlock other
                    && other.getCommandBlockLogic().getSuccessCount() > 0;
        }
        if (world == null || world.mcc$access() == null) return met;
        var registries = world.mcc$access().registryAccess();
        var saved = mcc$command.saveCustomOnly(registries);
        saved.putBoolean("conditionMet", met);
        mcc$command.loadCustomOnly(saved, registries);
        return met;
    }

    public Mode getMode() {
        if (mcc$command != null) return Mode.valueOf(mcc$command.getMode().name());
        Block block = getBlockType();
        if (block == Blocks.REPEATING_COMMAND_BLOCK) return Mode.AUTO;
        return block == Blocks.CHAIN_COMMAND_BLOCK ? Mode.SEQUENCE : Mode.REDSTONE;
    }

    public boolean isConditional() {
        if (mcc$command != null) {
            if (mcc$command.hasLevel()) return mcc$command.isConditional();
            var modern = mcc$command.getBlockState(); // in a chunk that is generated the game's block has no level to ask
            return modern.hasProperty(net.minecraft.world.level.block.CommandBlock.CONDITIONAL) && modern.getValue(net.minecraft.world.level.block.CommandBlock.CONDITIONAL);
        }
        var state = world.getBlockState(getPos());
        return state.getBlock() instanceof BlockCommandBlock && state.getValue(BlockCommandBlock.CONDITIONAL);
    }

    @Override
    public void validate() {
        blockType = null;
        super.validate();
    }

    public enum Mode {
        SEQUENCE, AUTO, REDSTONE
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 2;
    }
}
