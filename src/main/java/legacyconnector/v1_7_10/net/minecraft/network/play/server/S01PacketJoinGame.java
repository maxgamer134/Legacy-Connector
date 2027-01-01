package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;

/** What a client is told when it enters a server. The game lets players in itself; this is for mods that make or read the packet. */
public class S01PacketJoinGame extends Packet {
    private int field_149206_a;
    private boolean field_149204_b;
    private WorldSettings.GameType field_149205_c;
    private int field_149202_d;
    private EnumDifficulty field_149203_e;
    private int field_149200_f;
    private WorldType field_149201_g;

    public S01PacketJoinGame() {
    }

    public S01PacketJoinGame(int entityId, WorldSettings.GameType gameType, boolean hardcore, int dimension, EnumDifficulty difficulty, int maxPlayers,
            WorldType worldType) {
        this.field_149206_a = entityId;
        this.field_149202_d = dimension;
        this.field_149203_e = difficulty;
        this.field_149205_c = gameType;
        this.field_149200_f = maxPlayers;
        this.field_149204_b = hardcore;
        this.field_149201_g = worldType;
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        field_149206_a = data.readInt();
        int type = data.readUnsignedByte();
        field_149204_b = (type & 8) == 8;
        field_149205_c = WorldSettings.GameType.getByID(type & -9);
        field_149202_d = data.readByte();
        field_149203_e = EnumDifficulty.getDifficultyEnum(data.readUnsignedByte());
        field_149200_f = data.readUnsignedByte();
        field_149201_g = WorldType.parseWorldType(data.readStringFromBuffer(16));
        if (field_149201_g == null) field_149201_g = WorldType.DEFAULT;
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeInt(field_149206_a);
        int type = field_149205_c.getID();
        data.writeByte(field_149204_b ? type | 8 : type);
        data.writeByte(field_149202_d);
        data.writeByte(field_149203_e.getDifficultyId());
        data.writeByte(field_149200_f);
        data.writeStringToBuffer(field_149201_g.getWorldTypeName());
    }

    /** The player's entity number. */
    public int func_149197_c() {
        return field_149206_a;
    }

    /** Whether the world is hardcore. */
    public boolean func_149195_d() {
        return field_149204_b;
    }

    public WorldSettings.GameType func_149198_e() {
        return field_149205_c;
    }

    /** The dimension's number. */
    public int func_149194_f() {
        return field_149202_d;
    }

    public EnumDifficulty func_149192_g() {
        return field_149203_e;
    }

    /** How many players the server takes. */
    public int func_149193_h() {
        return field_149200_f;
    }

    public WorldType func_149196_i() {
        return field_149201_g;
    }
}
