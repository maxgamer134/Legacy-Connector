package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTestType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * Structure processors, pool elements and rule tests of 1.14 and 1.15 mods as data. Their types were functions ({@code MyProcessor::new} over a
 * {@code Dynamic}) and the objects wrote themselves ({@code getDynamic(ops)}); since 1.16 a type holds a codec. A mod's method reference is made an instance
 * of one of the interfaces below (forward/1.15.2/lib-lambdas.tsv), whose codec reads with that function and writes with {@code getDynamic}.
 */
public final class Deserialized1152 {
    private Deserialized1152() {}

    /** Put on a translated class that writes itself (forward/1.15.2/mc-bridges.tsv). */
    public interface Written {
        Dynamic<?> getDynamic(DynamicOps<?> ops);
    }

    public interface ProcessorType<P extends StructureProcessor> extends StructureProcessorType<P> {
        Object deserialize(Dynamic<?> data);

        @Override
        default MapCodec<P> codec() {
            return Deserialized1152.codec(this::deserialize);
        }
    }

    public interface ElementType<P extends StructurePoolElement> extends StructurePoolElementType<P> {
        Object deserialize(Dynamic<?> data);

        @Override
        default MapCodec<P> codec() {
            return Deserialized1152.codec(this::deserialize);
        }
    }

    public interface TestType<P extends RuleTest> extends RuleTestType<P> {
        Object deserialize(Dynamic<?> data);

        @Override
        default MapCodec<P> codec() {
            return Deserialized1152.codec(this::deserialize);
        }
    }

    static <P> MapCodec<P> codec(java.util.function.Function<Dynamic<?>, Object> reader) {
        return MapCodec.assumeMapUnsafe(Codec.of(new Encoder<P>() {
            @Override
            public <T> DataResult<T> encode(P input, DynamicOps<T> ops, T prefix) {
                T written = write(input, ops).getValue();
                if (ops.empty().equals(written)) return ops.empty().equals(prefix) ? DataResult.success(ops.emptyMap()) : DataResult.success(prefix);
                return ops.getMap(written).flatMap(map -> ops.mergeToMap(prefix, map));
            }
        }, new Decoder<P>() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> DataResult<Pair<P, T>> decode(DynamicOps<T> ops, T input) {
                try {
                    return DataResult.success(Pair.of((P) reader.apply(new Dynamic<>(ops, input)), input));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "A 1.15 mod's structure data could not be read: " + e);
                }
            }
        }));
    }

    @SuppressWarnings("unchecked")
    private static <T> Dynamic<T> write(Object value, DynamicOps<T> ops) {
        if (value instanceof Written own) {
            Dynamic<?> data = own.getDynamic(ops);
            return data == null ? new Dynamic<>(ops) : (Dynamic<T>) data;
        }
        return value instanceof StructurePoolElement element ? superDynamic(element, ops) : new Dynamic<>(ops);
    }

    /** {@code super.getDynamic(ops)} of a pool element: the single element's template, processors and projection. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> Dynamic<T> superDynamic(Object self, DynamicOps<T> ops) {
        if (!(self instanceof SinglePoolElement single)) return new Dynamic<>(ops);
        return new Dynamic<>(ops, ((MapCodec<SinglePoolElement>) (MapCodec) SinglePoolElement.CODEC).codec().encodeStart(ops, single).getOrThrow());
    }

    // ---- registration

    @SuppressWarnings("unchecked")
    public static StructureProcessorType<?> register(String name, StructureProcessorType<?> type) {
        return MiscCompat.registerLate(BuiltInRegistries.STRUCTURE_PROCESSOR, Identifier.parse(name), type);
    }

    public static StructurePoolElementType<?> register(String name, StructurePoolElementType<?> type) {
        return MiscCompat.registerLate(BuiltInRegistries.STRUCTURE_POOL_ELEMENT, Identifier.parse(name), type);
    }

    public static RuleTestType<?> register(String name, RuleTestType<?> type) {
        return MiscCompat.registerLate(BuiltInRegistries.RULE_TEST, Identifier.parse(name), type);
    }

    // ---- reading and writing the game's own objects

    /** {@code Deserializer.deserialize(data, registry, key, fallback)}: the type named under the key reads the data. */
    public static Object deserialize(Dynamic<?> data, Registry<?> registry, String key, Object fallback) {
        Identifier id = Identifier.tryParse(data.get(key).asString(""));
        Object type = id == null ? null : registry.getValue(id);
        MapCodec<?> codec = type instanceof RuleTestType<?> test ? test.codec() : type instanceof StructureProcessorType<?> processor ? processor.codec()
                : type instanceof StructurePoolElementType<?> element ? element.codec() : null;
        if (codec == null) return fallback;
        return codec.codec().parse(data).result().<Object>map(o -> o).orElse(fallback);
    }

    public static <T> Dynamic<T> serialize(RuleTest test, DynamicOps<T> ops) {
        return new Dynamic<>(ops, RuleTest.CODEC.encodeStart(ops, test).result().orElseGet(ops::emptyMap));
    }

    public static <T> Dynamic<T> serialize(StructureProcessor processor, DynamicOps<T> ops) {
        return new Dynamic<>(ops, StructureProcessorType.SINGLE_CODEC.encodeStart(ops, processor).result().orElseGet(ops::emptyMap));
    }

    public static <T> Dynamic<T> serialize(StructurePoolElement element, DynamicOps<T> ops) {
        return new Dynamic<>(ops, StructurePoolElement.CODEC.encodeStart(ops, element).result().orElseGet(ops::emptyMap));
    }

    // ---- super(data) of a mod's single pool element

    private static SinglePoolElement read(Dynamic<?> data) {
        return SinglePoolElement.CODEC.codec().parse(data).getOrThrow();
    }

    public static com.mojang.datafixers.util.Either<Identifier, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate> template(Dynamic<?> data) {
        return com.mojang.datafixers.util.Either.left(Identifier.parse(data.get("location").asString("")));
    }

    public static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList> processors(Dynamic<?> data) {
        return read(data).processors;
    }

    public static net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection projection(Dynamic<?> data) {
        return read(data).getProjection();
    }

    // ---- placing a pool element: 1.16 added the structure manager, the generator and the piece's own position

    private static net.minecraft.server.level.ServerLevel server(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.ServerLevelAccessor server ? server.getLevel() : null;
    }

    public static net.minecraft.world.level.WorldGenLevel genLevel(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.WorldGenLevel gen ? gen : server(level);
    }

    public static net.minecraft.world.level.StructureManager structures(net.minecraft.world.level.LevelAccessor level) {
        return server(level).structureManager();
    }

    public static net.minecraft.world.level.chunk.ChunkGenerator generator(net.minecraft.world.level.LevelAccessor level) {
        return server(level).getChunkSource().getGenerator();
    }

    public static net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings liquid() {
        return net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING;
    }

    /** Jigsaw blocks become what they stand for: the only way before 1.16. */
    public static boolean keepJigsaws() {
        return false;
    }

    /** {@code rule.test(input, location, random)}: 1.16 rules can also ask for positions. */
    public static boolean test(net.minecraft.world.level.levelgen.structure.templatesystem.ProcessorRule rule, net.minecraft.world.level.block.state.BlockState input,
            net.minecraft.world.level.block.state.BlockState location, java.util.Random random) {
        net.minecraft.core.BlockPos zero = net.minecraft.core.BlockPos.ZERO;
        return rule.test(input, location, zero, zero, zero, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }
}
