package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_6_4.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import org.junit.jupiter.api.Test;

/** The spawn data a 1.6.4 entity writes into Guava streams arrives through the 1.7.10 buffer methods the spawn packet uses. */
class OldSpawnData164Test {
    private static final class Data implements IEntityAdditionalSpawnData {
        int number;
        String name;

        @Override
        public void writeSpawnData(ByteArrayDataOutput out) {
            out.writeInt(number);
            out.writeUTF(name);
        }

        @Override
        public void readSpawnData(ByteArrayDataInput in) {
            number = in.readInt();
            name = in.readUTF();
        }
    }

    @Test
    void theModsBytesGoThroughTheBuffer() {
        Data sent = new Data();
        sent.number = 42;
        sent.name = "robot";
        ByteBuf buffer = Unpooled.buffer();
        ((legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData) sent).writeSpawnData(buffer);
        Data received = new Data();
        ((legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData) received).readSpawnData(buffer);
        assertEquals(42, received.number);
        assertEquals("robot", received.name);
        assertEquals(0, buffer.readableBytes());
    }
}
