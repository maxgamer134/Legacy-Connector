package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.testsupport.ForwardRows;

/** The DESERIALIZER constants of the game's particle options, as a translated 1.20.1 mod reads them. */
class ParticleDeserializers1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static LegacyParticleDeserializer<ParticleOptions> of(String options) throws Exception {
        LegacyParticleDeserializer d = (LegacyParticleDeserializer) ForwardRows.field("1.20.1", "net/minecraft/core/particles/" + options, "DESERIALIZER");
        org.junit.jupiter.api.Assertions.assertNotNull(d, options + ".DESERIALIZER");
        return d;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ParticleOptions command(String options, net.minecraft.core.particles.ParticleType type, String text) throws Exception {
        StringReader reader = new StringReader(text);
        ParticleOptions read = (ParticleOptions) ((LegacyParticleDeserializer) of(options)).fromCommand(type, reader);
        assertTrue(!reader.canRead(), "the whole text is read: " + text);
        return read;
    }

    @Test
    void readFromTheCommandText() throws Exception {
        BlockParticleOption block = (BlockParticleOption) command("BlockParticleOption", ParticleTypes.FALLING_DUST, " minecraft:lever[powered=true]");
        assertSame(ParticleTypes.FALLING_DUST, block.getType());
        assertEquals(Blocks.LEVER.defaultBlockState().setValue(LeverBlock.POWERED, true), block.getState());
        assertThrows(CommandSyntaxException.class, () -> command("BlockParticleOption", ParticleTypes.BLOCK, "minecraft:stone"), "the space comes first");

        ItemParticleOption item = (ItemParticleOption) command("ItemParticleOption", ParticleTypes.ITEM, " minecraft:diamond_pickaxe{Damage:7}");
        assertSame(Items.DIAMOND_PICKAXE, item.getItem().getItem());
        assertEquals(1, item.getItem().getCount());
        assertEquals(7, item.getItem().getDamageValue());

        DustParticleOptions dust = (DustParticleOptions) command("DustParticleOptions", ParticleTypes.DUST, " 1.0 0.5 0.25 2.0");
        assertEquals(new org.joml.Vector3f(1, 0.5F, 0.25F), dust.getColor());
        assertEquals(2, dust.getScale());

        DustColorTransitionOptions fade = (DustColorTransitionOptions) command("DustColorTransitionOptions", ParticleTypes.DUST_COLOR_TRANSITION, " 1 0 0 2 0 0 1");
        assertEquals(new org.joml.Vector3f(1, 0, 0), fade.getFromColor());
        assertEquals(2, fade.getScale());
        assertEquals(new org.joml.Vector3f(0, 0, 1), fade.getToColor());

        assertEquals(1.5F, ((SculkChargeParticleOptions) command("SculkChargeParticleOptions", ParticleTypes.SCULK_CHARGE, " 1.5")).roll());
        assertEquals(12, ((ShriekParticleOption) command("ShriekParticleOption", ParticleTypes.SHRIEK, " 12")).getDelay());
        VibrationParticleOption wave = (VibrationParticleOption) command("VibrationParticleOption", ParticleTypes.VIBRATION, " 1.5 -2.5 3 20");
        assertEquals(20, wave.getArrivalInTicks());
        assertEquals(new Vec3(1.5, -2.5, 3.5), wave.getDestination().getPosition(null).orElseThrow(), "the block holding the point");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theCommandTextOfTheOptionsReadsBack() throws Exception {
        for (Object[] c : new Object[][] {{"BlockParticleOption", ParticleTypes.BLOCK, " minecraft:lever[face=wall,facing=north,powered=true]"},
                {"ItemParticleOption", ParticleTypes.ITEM, " minecraft:diamond_pickaxe{Damage:7}"},
                {"DustParticleOptions", ParticleTypes.DUST, " 1.00 0.50 0.25 2.00"},
                {"DustColorTransitionOptions", ParticleTypes.DUST_COLOR_TRANSITION, " 1.00 0.00 0.00 2.00 0.00 0.00 1.00"},
                {"SculkChargeParticleOptions", ParticleTypes.SCULK_CHARGE, " 1.50"}, {"ShriekParticleOption", ParticleTypes.SHRIEK, " 12"},
                {"VibrationParticleOption", ParticleTypes.VIBRATION, " 1.50 -2.50 3.50 20"}}) {
            net.minecraft.core.particles.ParticleType type = (net.minecraft.core.particles.ParticleType) c[1];
            assertEquals(BuiltInRegistries.PARTICLE_TYPE.getKey(type) + (String) c[2], FacadeCompat.writeToString(command((String) c[0], type, (String) c[2])));
        }
    }

    @Test
    void readFromTheBytesTheOldWriterWrites() throws Exception {
        // (block states have no numbers without a loaded game)
        for (Object[] c : new Object[][] {{"DustParticleOptions", DustParticleOptions.REDSTONE},
                {"DustColorTransitionOptions", DustColorTransitionOptions.SCULK_TO_REDSTONE}, {"SculkChargeParticleOptions", new SculkChargeParticleOptions(0.5F)}, {"ShriekParticleOption", new ShriekParticleOption(9)}}) {
            ParticleOptions options = (ParticleOptions) c[1];
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            Round5Compat.writeParticle(options, buf);
            buf.writeVarInt(77);
            @SuppressWarnings({"unchecked", "rawtypes"})
            ParticleOptions read = (ParticleOptions) ((LegacyParticleDeserializer) of((String) c[0])).fromNetwork(options.getType(), buf);
            assertEquals(FacadeCompat.writeToString(options), FacadeCompat.writeToString(read));
            assertEquals(77, buf.readVarInt(), "only its own bytes are read");
        }
    }

    /** {@code new ParticleType<DustParticleOptions>(false, DustParticleOptions.DESERIALIZER)} of a mod, sent as a particle packet sends it. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aModsOwnTypeSendsItsOptions() throws Exception {
        LegacyParticleDeserializer deserializer = of("DustParticleOptions");
        net.minecraft.core.particles.ParticleType type = ParticleTypes.DUST;
        for (Codec codec : new Codec[] {DustParticleOptions.CODEC.codec(), null}) {   // with 1.20.1's codec() and without one
            StreamCodec wire = ApiCompat.legacyParticleStreamCodec(type, codec, deserializer);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            wire.encode(buf, new DustParticleOptions(new org.joml.Vector3f(1, 0.5F, 0), 3));
            DustParticleOptions read = (DustParticleOptions) wire.decode(buf);
            assertEquals(new org.joml.Vector3f(1, 0.5F, 0), read.getColor());
            assertEquals(3, read.getScale());
            assertEquals(0, buf.readableBytes());
        }
    }

    /** {@code /particle mod:spark 7 ~ ~ ~}: the mod's deserializer reads its part and leaves the rest. */
    @Test
    void theModReadsItsParticleInACommand() throws Exception {
        record Spark(net.minecraft.core.particles.ParticleType<?> type, int size) implements net.minecraft.core.particles.ParticleOptions {
            @Override
            public net.minecraft.core.particles.ParticleType<?> getType() {
                return type;
            }
        }
        var type = new net.minecraft.core.particles.SimpleParticleType(false);
        var reader = new com.mojang.brigadier.StringReader(" 7 ~ ~ ~");
        org.junit.jupiter.api.Assertions.assertNull(ApiCompat.particleFromCommand(type, reader));
        ApiCompat.rememberParticleDeserializer(type, new LegacyParticleDeserializer<Spark>() {
            @Override
            public Spark fromCommand(net.minecraft.core.particles.ParticleType<Spark> of, com.mojang.brigadier.StringReader text)
                    throws com.mojang.brigadier.exceptions.CommandSyntaxException {
                text.expect(' ');
                return new Spark(of, text.readInt());
            }

            @Override
            public Spark fromNetwork(net.minecraft.core.particles.ParticleType<Spark> of, net.minecraft.network.FriendlyByteBuf buffer) {
                throw new AssertionError();
            }
        });
        org.junit.jupiter.api.Assertions.assertEquals(new Spark(type, 7), ApiCompat.particleFromCommand(type, reader));
        org.junit.jupiter.api.Assertions.assertEquals(" ~ ~ ~", reader.getRemaining());
        org.junit.jupiter.api.Assertions.assertNull(ApiCompat.particleFromCommand(type, new com.mojang.brigadier.StringReader("{size:7} ~ ~ ~")));
        org.junit.jupiter.api.Assertions.assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                () -> ApiCompat.particleFromCommand(type, new com.mojang.brigadier.StringReader(" big")));
    }
}
