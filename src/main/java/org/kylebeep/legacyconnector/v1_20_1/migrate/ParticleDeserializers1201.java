package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.joml.Vector3f;

/**
 * The {@code DESERIALIZER} constants of the game's own particle options, which 1.20.5 removed: a mod makes its own particle type with one ({@code new
 * ParticleType<BlockParticleOption>(false, BlockParticleOption.DESERIALIZER)}) or reads options with it. The command text is read as 1.20.1 read it (the
 * reader stands right after the particle's name). The network form is the one the options have on the wire now, the form
 * {@link Round5Compat#writeParticle} writes for the old {@code writeToNetwork}, so what one side writes the other reads.
 */
public final class ParticleDeserializers1201 {
    private ParticleDeserializers1201() {}

    /** The constants, made when the first is asked for (a table row names the class above, which must not touch the game while it loads). */
    private static final class Made {
        static final OfGame<BlockParticleOption> BLOCK = new OfGame<>((type, reader) -> {
            reader.expect(' ');
            return new BlockParticleOption(type, BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), reader, false).blockState());
        }, BlockParticleOption::streamCodec);
        static final OfGame<ItemParticleOption> ITEM = new OfGame<>((type, reader) -> {
            reader.expect(' ');
            return new ItemParticleOption(type, item(reader));
        }, ItemParticleOption::streamCodec);
        static final OfGame<DustParticleOptions> DUST = new OfGame<>((type, reader) -> {
            Vector3f color = color(reader);
            reader.expect(' ');
            return new DustParticleOptions(color, reader.readFloat());
        }, type -> DustParticleOptions.STREAM_CODEC);
        static final OfGame<DustColorTransitionOptions> DUST_TRANSITION = new OfGame<>((type, reader) -> {
            Vector3f from = color(reader);
            reader.expect(' ');
            float scale = reader.readFloat();
            return new DustColorTransitionOptions(from, color(reader), scale);
        }, type -> DustColorTransitionOptions.STREAM_CODEC);
        static final OfGame<SculkChargeParticleOptions> SCULK_CHARGE = new OfGame<>((type, reader) -> {
            reader.expect(' ');
            return new SculkChargeParticleOptions(reader.readFloat());
        }, type -> SculkChargeParticleOptions.STREAM_CODEC);
        static final OfGame<ShriekParticleOption> SHRIEK = new OfGame<>((type, reader) -> {
            reader.expect(' ');
            return new ShriekParticleOption(reader.readInt());
        }, type -> ShriekParticleOption.STREAM_CODEC);
        static final OfGame<VibrationParticleOption> VIBRATION = new OfGame<>((type, reader) -> {
            reader.expect(' ');
            float x = (float) reader.readDouble();
            reader.expect(' ');
            float y = (float) reader.readDouble();
            reader.expect(' ');
            float z = (float) reader.readDouble();
            reader.expect(' ');
            int ticks = reader.readInt();
            return new VibrationParticleOption(new BlockPositionSource(BlockPos.containing(x, y, z)), ticks);
        }, type -> VibrationParticleOption.STREAM_CODEC);
    }

    public static LegacyParticleDeserializer block() {
        return Made.BLOCK;
    }

    public static LegacyParticleDeserializer item() {
        return Made.ITEM;
    }

    public static LegacyParticleDeserializer dust() {
        return Made.DUST;
    }

    public static LegacyParticleDeserializer dustTransition() {
        return Made.DUST_TRANSITION;
    }

    public static LegacyParticleDeserializer sculkCharge() {
        return Made.SCULK_CHARGE;
    }

    public static LegacyParticleDeserializer shriek() {
        return Made.SHRIEK;
    }

    public static LegacyParticleDeserializer vibration() {
        return Made.VIBRATION;
    }

    /** One item, with the NBT 1.20.1 wrote after its name ({@code minecraft:stick{Damage:3}}). */
    private static ItemStack item(StringReader reader) throws CommandSyntaxException {
        var parsed = ItemStackNbt.parseForItem(null, reader);
        ItemStack stack = new ItemStack(parsed.item(), 1, parsed.components());
        if (reader.canRead() && reader.peek() == '{') ItemStackNbt.setTag(stack, new TagParser(reader).readStruct());
        return stack;
    }

    private static Vector3f color(StringReader reader) throws CommandSyntaxException {
        reader.expect(' ');
        float red = reader.readFloat();
        reader.expect(' ');
        float green = reader.readFloat();
        reader.expect(' ');
        return new Vector3f(red, green, reader.readFloat());
    }

    private interface Command<T extends ParticleOptions> {
        T read(ParticleType<T> type, StringReader reader) throws CommandSyntaxException;
    }

    /** A deserializer of the game's own options class. The class has no writer of its own any more, so this also writes the options. */
    static final class OfGame<T extends ParticleOptions> implements LegacyParticleDeserializer<T> {
        private final Command<T> command;
        private final java.util.function.Function<ParticleType<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>> network;

        OfGame(Command<T> command, java.util.function.Function<ParticleType<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>> network) {
            this.command = command;
            this.network = network;
        }

        @Override
        public T fromCommand(ParticleType<T> type, StringReader reader) throws CommandSyntaxException {
            return command.read(type, reader);
        }

        @Override
        public T fromNetwork(ParticleType<T> type, FriendlyByteBuf buffer) {
            return network.apply(type).decode(buffer instanceof RegistryFriendlyByteBuf known ? known
                    : new RegistryFriendlyByteBuf(buffer, MigrateContext.registries(), ConnectionType.NEOFORGE));
        }

        /** What {@link #fromNetwork} reads back. */
        void write(ParticleType<T> type, T options, RegistryFriendlyByteBuf buffer) {
            network.apply(type).encode(buffer, options);
        }
    }
}
