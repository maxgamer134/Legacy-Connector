package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** A world border update: the border's size, centre or warnings, sent as the modern border packet of the action. */
public class SPacketWorldBorder implements Packet<INetHandlerPlayClient> {
    private Action action;
    private int size;
    private double centerX;
    private double centerZ;
    private double targetSize;
    private double diameter;
    private long timeUntilTarget;
    private int warningTime;
    private int warningDistance;
    private net.minecraft.world.level.border.WorldBorder border;

    public SPacketWorldBorder() {
    }

    public SPacketWorldBorder(legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder border, Action actionIn) {
        this.action = actionIn;
        this.border = border.mcc$modern();
        this.centerX = this.border.getCenterX();
        this.centerZ = this.border.getCenterZ();
        this.diameter = this.border.getSize();
        this.targetSize = this.border.getLerpTarget();
        this.timeUntilTarget = this.border.getLerpRemainingTime();
        this.size = this.border.getAbsoluteMaxSize();
        this.warningTime = this.border.getWarningTime();
        this.warningDistance = this.border.getWarningBlocks();
    }

    public Action mcc$action() {
        return action;
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (action == null) return null;
        // one that was read describes a border of its own
        var border = this.border;
        if (border == null) {
            var described = new legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder();
            apply(described);
            border = described.mcc$modern();
        }
        return switch (action) {
            case SET_SIZE -> new net.minecraft.network.protocol.game.ClientboundSetBorderSizePacket(border);
            case LERP_SIZE -> new net.minecraft.network.protocol.game.ClientboundSetBorderLerpSizePacket(border);
            case SET_CENTER -> new net.minecraft.network.protocol.game.ClientboundSetBorderCenterPacket(border);
            case INITIALIZE -> new net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket(border);
            case SET_WARNING_TIME -> new net.minecraft.network.protocol.game.ClientboundSetBorderWarningDelayPacket(border);
            case SET_WARNING_BLOCKS -> new net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket(border);
        };
    }

    /** Changes {@code border} as the packet says. */
    public void apply(legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder border) {
        switch (action) {
            case SET_SIZE -> border.setTransition(targetSize);
            case LERP_SIZE -> border.setTransition(diameter, targetSize, timeUntilTarget);
            case SET_CENTER -> border.setCenter(centerX, centerZ);
            case INITIALIZE -> {
                border.setCenter(centerX, centerZ);
                if (timeUntilTarget > 0) border.setTransition(diameter, targetSize, timeUntilTarget);
                else border.setTransition(targetSize);
                border.setSize(size);
                border.setWarningDistance(warningDistance);
                border.setWarningTime(warningTime);
            }
            case SET_WARNING_TIME -> border.setWarningTime(warningTime);
            case SET_WARNING_BLOCKS -> border.setWarningDistance(warningDistance);
        }
    }

    public enum Action {
        SET_SIZE, LERP_SIZE, SET_CENTER, INITIALIZE, SET_WARNING_TIME, SET_WARNING_BLOCKS
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        action = buf.readEnumValue(Action.class);
        switch (action) {
            case SET_SIZE -> {
                targetSize = buf.readDouble();
            }
            case LERP_SIZE -> {
                diameter = buf.readDouble();
                targetSize = buf.readDouble();
                timeUntilTarget = buf.readVarLong();
            }
            case SET_CENTER -> {
                centerX = buf.readDouble();
                centerZ = buf.readDouble();
            }
            case INITIALIZE -> {
                centerX = buf.readDouble();
                centerZ = buf.readDouble();
                diameter = buf.readDouble();
                targetSize = buf.readDouble();
                timeUntilTarget = buf.readVarLong();
                size = buf.readVarInt();
                warningDistance = buf.readVarInt();
                warningTime = buf.readVarInt();
            }
            case SET_WARNING_TIME -> {
                warningTime = buf.readVarInt();
            }
            case SET_WARNING_BLOCKS -> {
                warningDistance = buf.readVarInt();
            }
        }
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeEnumValue(action);
        switch (action) {
            case SET_SIZE -> {
                buf.writeDouble(targetSize);
            }
            case LERP_SIZE -> {
                buf.writeDouble(diameter);
                buf.writeDouble(targetSize);
                buf.writeVarLong(timeUntilTarget);
            }
            case SET_CENTER -> {
                buf.writeDouble(centerX);
                buf.writeDouble(centerZ);
            }
            case INITIALIZE -> {
                buf.writeDouble(centerX);
                buf.writeDouble(centerZ);
                buf.writeDouble(diameter);
                buf.writeDouble(targetSize);
                buf.writeVarLong(timeUntilTarget);
                buf.writeVarInt(size);
                buf.writeVarInt(warningDistance);
                buf.writeVarInt(warningTime);
            }
            case SET_WARNING_TIME -> {
                buf.writeVarInt(warningTime);
            }
            case SET_WARNING_BLOCKS -> {
                buf.writeVarInt(warningDistance);
            }
        }
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleWorldBorder(this);
    }
}
