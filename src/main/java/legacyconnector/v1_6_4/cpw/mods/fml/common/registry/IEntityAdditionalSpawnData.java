package legacyconnector.v1_6_4.cpw.mods.fml.common.registry;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import io.netty.buffer.ByteBuf;

/**
 * FML 1.4.7 to 1.6.4's extra spawn data: streams of Guava where 1.7.10 has a {@code ByteBuf}. The layer's spawn packet asks the 1.7.10 interface,
 * so its two methods carry the mod's bytes through.
 */
public interface IEntityAdditionalSpawnData extends legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData {
    void writeSpawnData(ByteArrayDataOutput data);

    void readSpawnData(ByteArrayDataInput data);

    @Override
    default void writeSpawnData(ByteBuf buffer) {
        ByteArrayDataOutput data = ByteStreams.newDataOutput();
        writeSpawnData(data);
        buffer.writeBytes(data.toByteArray());
    }

    @Override
    default void readSpawnData(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        readSpawnData(ByteStreams.newDataInput(bytes));
    }
}
