package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import java.lang.reflect.Method;
import java.util.function.Function;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.EndGatewayConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SpikeConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Minecraft 1.15's world generation types were built from a deserializer ({@code Function<Dynamic<?>, FC>}, DataFixerUpper 2) where 1.16 takes a
 * {@link Codec}: {@code new Feature<>(NoneFeatureConfiguration::deserialize)}. The deserializer becomes a codec that reads through it and writes through the
 * configuration's own {@code serialize(DynamicOps)} (1.15's interface method; a mod's class still has it) or the {@code CODEC} its class has since 1.16:
 * the layer writes a structure a mod configured in code as data. The configurations' static {@code deserialize(Dynamic)} methods read through that codec.
 */
public final class Worldgen1152 {
    private Worldgen1152() {}

    /** A codec reading through a 1.15 deserializer; it writes as {@link #write} does. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Codec<?> codec(Function<?, ?> deserializer) {
        Function<Dynamic<?>, Object> read = (Function) deserializer;
        return new Codec<Object>() {
            @Override
            public <T> DataResult<Pair<Object, T>> decode(DynamicOps<T> ops, T input) {
                try {
                    return DataResult.success(Pair.of(read.apply(new Dynamic<>(ops, input)), ops.empty()));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "1.15 deserializer failed: " + e);
                }
            }

            @Override
            public <T> DataResult<T> encode(Object value, DynamicOps<T> ops, T prefix) {
                return write(value, ops, prefix);
            }
        };
    }

    /** A 1.15 configuration as data: through its own {@code serialize(DynamicOps)}, else through its class's {@code CODEC}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> DataResult<T> write(Object value, DynamicOps<T> ops, T prefix) {
        try {
            for (Method m : Declared.publicMethods(value.getClass())) {
                if (!m.getName().equals("serialize") || m.getParameterCount() != 1 || m.getParameterTypes()[0] != DynamicOps.class
                        || !Dynamic.class.isAssignableFrom(m.getReturnType())) continue;
                m.setAccessible(true);
                return Codec.PASSTHROUGH.encode((Dynamic<?>) m.invoke(value, ops), ops, prefix);
            }
            if (Declared.publicField(value.getClass(), "CODEC").get(null) instanceof Codec codec) return codec.encode(value, ops, prefix);
        } catch (NoSuchFieldException e) {
            // told below
        } catch (ReflectiveOperationException | RuntimeException | NoClassDefFoundError e) {
            Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
            return DataResult.error(() -> "a 1.15 world generation configuration cannot be written: " + value + ": " + cause);
        }
        return DataResult.error(() -> "a 1.15 world generation configuration cannot be written: " + value);
    }

    private static <T> T parse(Codec<T> codec, Dynamic<?> dynamic) {
        return codec.parse(dynamic).getOrThrow(IllegalArgumentException::new);
    }

    public static NoneFeatureConfiguration noneConfiguration(Dynamic<?> dynamic) {
        return NoneFeatureConfiguration.INSTANCE;
    }

    public static ProbabilityFeatureConfiguration probabilityConfiguration(Dynamic<?> dynamic) {
        return parse(ProbabilityFeatureConfiguration.CODEC, dynamic);
    }

    public static BlockStateConfiguration blockStateConfiguration(Dynamic<?> dynamic) {
        return parse(BlockStateConfiguration.CODEC, dynamic);
    }

    public static DiskConfiguration diskConfiguration(Dynamic<?> dynamic) {
        return parse(DiskConfiguration.CODEC, dynamic);
    }

    public static SpikeConfiguration spikeConfiguration(Dynamic<?> dynamic) {
        return parse(SpikeConfiguration.CODEC, dynamic);
    }

    public static EndGatewayConfiguration endGatewayConfiguration(Dynamic<?> dynamic) {
        return parse(EndGatewayConfiguration.CODEC, dynamic);
    }

    public static OreConfiguration oreConfiguration(Dynamic<?> dynamic) {
        return parse(OreConfiguration.CODEC, dynamic);
    }

    public static TreeConfiguration treeConfiguration(Dynamic<?> dynamic) {
        return parse(TreeConfiguration.CODEC, dynamic);
    }

    /** {@code BlockState.deserialize(dynamic)} (1.15 read a state as {Name, Properties}, as the codec does). */
    public static BlockState blockState(Dynamic<?> dynamic) {
        return parse(BlockState.CODEC, dynamic);
    }

    /** 1.15 kept the structures as constants of {@code Feature} (1.16: {@code StructureFeature}). */
    public static org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?> structure(String field) {
        try {
            return (org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?>)
                    org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171.class.getField(field).get(null);
        } catch (ReflectiveOperationException e) {
            throw new NoSuchFieldError("Feature." + field);
        }
    }

    /** 1.14's and 1.15's {@code Feature.SWAMP_HUT}, typed as the hut's own class. */
    public static org.kylebeep.legacyconnector.v1_17_1.world.structure.SwamplandHutFeature1171 swampHut() {
        return (org.kylebeep.legacyconnector.v1_17_1.world.structure.SwamplandHutFeature1171)
                org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171.SWAMP_HUT;
    }

    /** 1.14's and 1.15's {@code swampHut.isSwamphut(level, pos)}: whether the position is in a hut's piece. */
    public static boolean isSwamphut(org.kylebeep.legacyconnector.v1_17_1.world.structure.SwamplandHutFeature1171 feature,
            net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        return feature.isInsideFeature(level, pos);
    }

    public static com.google.common.collect.BiMap<String, org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?>> structures() {
        return org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171.STRUCTURES_REGISTRY;
    }

    /** A constant of 1.14's and 1.15's {@code StructureFeatureIO} (MCP {@code Structures}), which named two structures differently. */
    public static org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?> savedStructure(String field) {
        return structure(switch (field) {
            case "NETHER_FORTRESS" -> "NETHER_BRIDGE";
            case "JUNGLE_PYRAMID" -> "JUNGLE_TEMPLE";
            default -> field;
        });
    }
}
