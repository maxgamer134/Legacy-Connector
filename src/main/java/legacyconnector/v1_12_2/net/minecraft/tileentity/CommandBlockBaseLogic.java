package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2's command block logic (command blocks and command block minecarts): the command, its last output and success count, and
 * running it with the game's command dispatcher at the block. A command block of the game is seen through logic over the modern one.
 */
public abstract class CommandBlockBaseLogic implements legacyconnector.v1_12_2.net.minecraft.command.ICommandSender {
    /** The world time the command last ran in, -1 for never (or not kept): it runs once a tick. */
    private long lastExecution = -1L;
    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 mcc$UPDATE_LAST_EXECUTION =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.world.level.BaseCommandBlock.class, "updateLastExecution");
    /** Phantom field: whether the time of a run is kept, so that the command runs once a tick. */
    @Deprecated
    private boolean updateLastExecution;
    private boolean mcc$updateLastExecution = true;
    private int successCount;
    private boolean trackOutput = true;
    private ITextComponent lastOutput;
    private String commandStored = "";
    private String customName = "@";
    private net.minecraft.world.level.BaseCommandBlock mcc$modern;

    public CommandBlockBaseLogic() {
        this.mcc$modern = null;
    }

    protected CommandBlockBaseLogic(net.minecraft.world.level.BaseCommandBlock modern) {
        this.mcc$modern = modern;
    }

    /** Its tile entity shows this command block of the game from here on; a mod that holds the logic keeps it. */
    final void mcc$show(net.minecraft.world.level.BaseCommandBlock modern) {
        this.mcc$modern = modern;
    }

    /** The game's command block logic this views, or null for a mod's own. */
    public net.minecraft.world.level.BaseCommandBlock mcc$modern() {
        return mcc$modern;
    }

    public static boolean mcc$get$updateLastExecution(CommandBlockBaseLogic logic) {
        return logic.mcc$modern != null ? mcc$UPDATE_LAST_EXECUTION.getBoolean(logic.mcc$modern) : logic.mcc$updateLastExecution;
    }

    public static void mcc$set$updateLastExecution(CommandBlockBaseLogic logic, boolean value) {
        logic.mcc$updateLastExecution = value;
        if (logic.mcc$modern != null) mcc$UPDATE_LAST_EXECUTION.setBoolean(logic.mcc$modern, value);
    }

    public int getSuccessCount() {
        return mcc$modern != null ? mcc$modern.getSuccessCount() : successCount;
    }

    public void setSuccessCount(int successCountIn) {
        successCount = successCountIn;
        if (mcc$modern != null) mcc$modern.setSuccessCount(successCountIn);
    }

    public ITextComponent getLastOutput() {
        if (mcc$modern != null) return new TextComponentString(mcc$modern.getLastOutput().getString());
        return lastOutput == null ? new TextComponentString("") : lastOutput;
    }

    public NBTTagCompound writeToNBT(NBTTagCompound p_189510_1_) {
        p_189510_1_.setString("Command", getCommand());
        p_189510_1_.setInteger("SuccessCount", getSuccessCount());
        p_189510_1_.setString("CustomName", getName());
        p_189510_1_.setBoolean("TrackOutput", shouldTrackOutput());
        var said = mcc$modern == null ? lastOutput : mcc$modern.getLastOutput().getString().isEmpty() ? null
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(mcc$modern.getLastOutput());
        if (said != null && shouldTrackOutput()) p_189510_1_.setString("LastOutput", ITextComponent.Serializer.componentToJson(said));
        boolean keep = mcc$get$updateLastExecution(this);
        p_189510_1_.setBoolean("UpdateLastExecution", keep);
        if (keep && lastExecution > 0L) p_189510_1_.setLong("LastExecution", lastExecution);
        return p_189510_1_;
    }

    public void readDataFromNBT(NBTTagCompound nbt) {
        setCommand(nbt.getString("Command"));
        setSuccessCount(nbt.getInteger("SuccessCount"));
        if (nbt.hasKey("CustomName", 8)) customName = nbt.getString("CustomName");
        if (nbt.hasKey("TrackOutput", 1)) setTrackOutput(nbt.getBoolean("TrackOutput"));
        if (nbt.hasKey("LastOutput", 8) && shouldTrackOutput()) {
            try {
                lastOutput = ITextComponent.Serializer.jsonToComponent(nbt.getString("LastOutput"));
            } catch (RuntimeException e) {
                lastOutput = new TextComponentString(nbt.getString("LastOutput"));
            }
        } else {
            lastOutput = null;
        }
        if (mcc$modern != null) mcc$modern.setLastOutput(lastOutput == null ? null : lastOutput.mcc$modern());
        if (nbt.hasKey("UpdateLastExecution")) mcc$set$updateLastExecution(this, nbt.getBoolean("UpdateLastExecution"));
        lastExecution = mcc$get$updateLastExecution(this) && nbt.hasKey("LastExecution") ? nbt.getLong("LastExecution") : -1L;
    }

    public boolean canUseCommand(int permLevel, String commandName) {
        return permLevel <= 2;
    }

    public void setCommand(String command) {
        commandStored = command == null ? "" : command;
        successCount = 0;
        if (mcc$modern != null) mcc$modern.setCommand(commandStored);
    }

    public String getCommand() {
        return mcc$modern != null ? mcc$modern.getCommand() : commandStored;
    }

    /** Runs the command at the block (server side): true when it ran. */
    public boolean trigger(World worldIn) {
        if (worldIn == null || worldIn.isRemote) return false;
        var level = worldIn.mcc$level();
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return false;
        if (mcc$modern != null) return mcc$modern.performCommand(server);
        if (worldIn.getTotalWorldTime() == lastExecution) return false;
        if ("Searge".equalsIgnoreCase(getCommand())) {
            lastOutput = new TextComponentString("#itzlipofutzli");
            successCount = 1;
            return true;
        }
        lastExecution = mcc$updateLastExecution ? worldIn.getTotalWorldTime() : -1L;
        // a server with command blocks switched off runs none, a mod's no more than the game's
        if (server.getServer() == null || !server.getServer().isCommandBlockEnabled()) {
            successCount = 0;
            return true;
        }
        String command = getCommand();
        lastOutput = null;
        successCount = 0;
        if (command.isEmpty()) { // the original's handler looked for a command of no name
            var unknown = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation("commands.generic.notFound");
            unknown.getStyle().setColor(legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.RED);
            sendMessage(unknown);
            return true;
        }
        var pos = mcc$at();
        var source = new net.minecraft.commands.CommandSourceStack(mcc$source(),
                pos, net.minecraft.world.phys.Vec2.ZERO, server, 2, getName(), net.minecraft.network.chat.Component.literal(getName()), server.getServer(), null)
                .withCallback((success, result) -> {
                    if (success) ++successCount;
                });
        try {
            server.getServer().getCommands().performPrefixedCommand(source, command);
        } catch (RuntimeException e) {
            lastOutput = new TextComponentString("Command failed: " + e.getMessage());
        }
        return true;
    }

    private net.minecraft.world.phys.Vec3 mcc$at() {
        var p = getPosition();
        return p == null ? net.minecraft.world.phys.Vec3.ZERO : new net.minecraft.world.phys.Vec3(p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D);
    }

    public String getName() {
        return mcc$modern != null ? mcc$modern.getName().getString() : customName;
    }

    public void setName(String name) {
        customName = name;
        if (mcc$modern != null) mcc$modern.setCustomName(name == null ? null : net.minecraft.network.chat.Component.literal(name));
    }

    public void setLastOutput(ITextComponent lastOutputMessage) {
        lastOutput = lastOutputMessage;
        if (mcc$modern != null) mcc$modern.setLastOutput(lastOutputMessage == null ? null : lastOutputMessage.mcc$modern());
    }

    public boolean shouldTrackOutput() {
        return mcc$modern != null ? mcc$modern.isTrackOutput() : trackOutput;
    }

    public void setTrackOutput(boolean shouldTrackOutput) {
        trackOutput = shouldTrackOutput;
        if (mcc$modern != null) mcc$modern.setTrackOutput(shouldTrackOutput);
    }

    public abstract void updateCommand();

    /** What a command says to the block becomes its last output, behind the time of day; nothing when it is not kept. */
    @Override
    public void sendMessage(ITextComponent component) {
        World world = getEntityWorld();
        if (!shouldTrackOutput() || world == null || world.isRemote) return;
        lastOutput = new TextComponentString("[" + new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date()) + "] ").appendSibling(component);
        if (mcc$modern != null) mcc$modern.setLastOutput(lastOutput.mcc$modern());
        updateCommand();
    }

    /** Whether operators are told of what the block does. */
    @Override
    public boolean sendCommandFeedback() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return getServer() == null || server == null || server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_COMMANDBLOCKOUTPUT);
    }

    private net.minecraft.commands.CommandSource mcc$source() {
        return new net.minecraft.commands.CommandSource() {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component component) {
                sendMessage(org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(component));
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return sendCommandFeedback();
            }
        };
    }

    /** Client only: what the edit packet starts with, 0 for a block and 1 for a minecart. */
    public int getCommandBlockType() {
        return mcc$modern instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock.MinecartCommandBase ? 1 : 0;
    }

    /** Client only: writes where the command block is into the edit packet: a block's position, a minecart's entity number. */
    public void fillInInfo(io.netty.buffer.ByteBuf buf) {
        if (mcc$modern instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock.MinecartCommandBase cart) {
            buf.writeInt(cart.getMinecart().getId());
            return;
        }
        var pos = getPosition();
        buf.writeInt(pos.getX());
        buf.writeInt(pos.getY());
        buf.writeInt(pos.getZ());
    }

    public abstract World getEntityWorld();

    public abstract legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getPosition();
}
