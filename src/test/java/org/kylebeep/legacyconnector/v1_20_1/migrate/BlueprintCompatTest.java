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
import net.minecraft.resources.ResourceLocation;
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
        assertEquals(7, BlueprintCompat.DataProcessors.INT.write(7).getInt("Integer"));
        assertEquals(true, BlueprintCompat.DataProcessors.BOOLEAN.write(true).getBoolean("Boolean"));
        BlockPos pos = new BlockPos(3, -60, 12);
        CompoundTag written = BlueprintCompat.DataProcessors.POS.write(pos);
        assertEquals(pos.asLong(), written.getLong("Pos"));
        assertEquals(pos, BlueprintCompat.DataProcessors.POS.read(written));
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "x");
        assertEquals(id, BlueprintCompat.DataProcessors.RESOURCE_LOCATION.read(BlueprintCompat.DataProcessors.RESOURCE_LOCATION.write(id)));
    }

    /** Blueprint 7's stack processor is {@code ItemStack.save} and {@code ItemStack.of}: a mod reads Count and tag out of what it wrote. */
    @Test
    void aStackIsWrittenAsTheOldGameDid() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.asLookup(),
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 3);
        ItemStackNbt.setTag(stack, net.minecraft.nbt.TagParser.parseTag("{a:1}"));
        CompoundTag written = BlueprintCompat.DataProcessors.STACK.write(stack);
        assertEquals(3, written.getByte("Count"));
        assertEquals(1, written.getCompound("tag").getInt("a"));
        assertEquals(true, net.minecraft.world.item.ItemStack.matches(stack, BlueprintCompat.DataProcessors.STACK.read(written)));
        // what 1.20.1 saved, and what the layer wrote before
        var old = BlueprintCompat.DataProcessors.STACK.read(net.minecraft.nbt.TagParser.parseTag("{id:\"minecraft:stick\",Count:3b,tag:{a:1}}"));
        assertEquals(true, net.minecraft.world.item.ItemStack.matches(stack, old));
        var modern = BlueprintCompat.DataProcessors.STACK.read((CompoundTag) stack.save(MigrateContext.provider(), new CompoundTag()));
        assertEquals(true, net.minecraft.world.item.ItemStack.matches(stack, modern));
        var none = net.minecraft.world.item.ItemStack.EMPTY;
        assertEquals(true, BlueprintCompat.DataProcessors.STACK.read(BlueprintCompat.DataProcessors.STACK.write(none)).isEmpty());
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
        assertEquals(5, ((CompoundTag) saved).getCompound("Value").getInt("Integer"));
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
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "eat");
        BlueprintCompat.EmptyTrigger trigger = new BlueprintCompat.EmptyTrigger(id);
        assertSame(id, trigger.getId());
        assertEquals(id, trigger.createInstance().getCriterion());
    }
}
