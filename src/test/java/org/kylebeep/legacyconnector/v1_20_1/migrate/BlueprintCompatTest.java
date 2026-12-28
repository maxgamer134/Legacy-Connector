package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class BlueprintCompatTest {

    /** Shaped like Blueprint 8's tracked data builder: the stream codec in a private field. */
    static final class FakeBuilder {
        private final StreamCodec<?, ?> streamCodec;
        private final Supplier<?> defaultValue = () -> 0;

        FakeBuilder(StreamCodec<?, ?> streamCodec) {
            this.streamCodec = streamCodec;
        }
    }

    @Test
    void processorsKeepTheirOldCompoundKeys() {
        assertEquals(7, BlueprintCompat.DataProcessors.INT.write(7).getIntOr("Integer", 0));
        assertEquals(true, BlueprintCompat.DataProcessors.BOOLEAN.write(true).getBooleanOr("Boolean", false));
        BlockPos pos = new BlockPos(3, -60, 12);
        CompoundTag written = BlueprintCompat.DataProcessors.POS.write(pos);
        assertEquals(pos.asLong(), written.getLongOr("Pos", 0L));
        assertEquals(pos, BlueprintCompat.DataProcessors.POS.read(written));
        Identifier id = Identifier.fromNamespaceAndPath("m", "x");
        assertEquals(id, BlueprintCompat.DataProcessors.RESOURCE_LOCATION.read(BlueprintCompat.DataProcessors.RESOURCE_LOCATION.write(id)));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theStreamCodecSendsTheProcessorsCompound() {
        StreamCodec codec = BlueprintCompat.streamCodec(BlueprintCompat.DataProcessors.INT);
        ByteBuf buf = Unpooled.buffer();
        codec.encode(buf, 42);
        assertEquals(42, codec.decode(buf));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void enableSavingFindsTheProcessorThroughTheBuildersStreamCodec() {
        Object builder = new FakeBuilder(BlueprintCompat.streamCodec(BlueprintCompat.DataProcessors.INT));
        MapCodec saving = BlueprintCompat.savingCodec(builder);
        Tag saved = (Tag) saving.codec().encodeStart(NbtOps.INSTANCE, 5).getOrThrow();
        assertEquals(5, ((CompoundTag) saved).getCompoundOrEmpty("Value").getIntOr("Integer", 0));
        assertEquals(5, saving.codec().parse(NbtOps.INSTANCE, saved).getOrThrow());

        Object foreign = new FakeBuilder(net.minecraft.network.codec.ByteBufCodecs.VAR_INT);
        assertThrows(IllegalStateException.class, () -> BlueprintCompat.savingCodec(foreign));
    }

    @Test
    void theOldTrappedChestNameIsKept() {
        assertEquals("palm_trapped_chest", BlueprintCompat.trappedChestName("palm"));
    }

    @Test
    void anEmptyTriggerInstanceNamesItsTrigger() {
        Identifier id = Identifier.fromNamespaceAndPath("m", "eat");
        BlueprintCompat.EmptyTrigger trigger = new BlueprintCompat.EmptyTrigger(id);
        assertSame(id, trigger.getId());
        assertEquals(id, trigger.createInstance().getCriterion());
    }
}
