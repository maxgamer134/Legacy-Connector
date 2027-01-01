package org.kylebeep.legacyconnector.v1_18_2.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;

/** Forge 1.18.2 loot modifiers on NeoForge 1.21.1 (see {@link GlobalLootModifierSerializer1182}). */
public final class Loot1182 {
    private Loot1182() {}

    private static final ThreadLocal<ResourceLocation> FILE = new ThreadLocal<>();

    /** Reads one file of the loot modifier folder; a serializer's {@code read} is told its name, as Forge 36 to 40 did. */
    public static <R> R reading(ResourceLocation file, java.util.function.Supplier<R> read) {
        ResourceLocation outer = FILE.get();
        FILE.set(file);
        try {
            return read.get();
        } finally {
            if (outer == null) FILE.remove();
            else FILE.set(outer);
        }
    }

    /** The bridge of Forge 40's {@code doApply(List, LootContext)}: its result as the list type NeoForge expects. */
    public static ObjectArrayList<ItemStack> toObjectArrayList(List<ItemStack> loot) {
        if (loot instanceof ObjectArrayList<ItemStack> same) return same;
        return loot == null ? new ObjectArrayList<>() : new ObjectArrayList<>(loot);
    }

    /** A registry value of the loot modifier registry: a 1.18.2 serializer is registered as its codec. */
    public static Object registryValue(Object value) {
        return value instanceof GlobalLootModifierSerializer1182<?> s ? s.codec() : value;
    }

    private static <T> DataResult<T> failed(ResourceLocation id, RuntimeException e) {
        return DataResult.error(() -> "1.18.2 loot modifier " + id + ": " + e);
    }

    static <T extends IGlobalLootModifier> MapCodec<T> codecOf(GlobalLootModifierSerializer1182<T> serializer) {
        return new MapCodec<>() {
            @Override
            public <O> Stream<O> keys(DynamicOps<O> ops) {
                return Stream.of(ops.createString("conditions"));
            }

            @Override
            public <O> DataResult<T> decode(DynamicOps<O> ops, MapLike<O> input) {
                JsonObject json = new JsonObject();
                input.entries().forEach(e -> {
                    String key = ops.getStringValue(e.getFirst()).result().orElse(null);
                    if (key != null) json.add(key, ops.convertTo(JsonOps.INSTANCE, e.getSecond()));
                });
                O raw = input.get("conditions");
                LootItemCondition[] conditions = new LootItemCondition[0];
                if (raw != null) {
                    DataResult<List<LootItemCondition>> parsed = LootItemCondition.DIRECT_CODEC.listOf().parse(ops, raw);
                    if (parsed.error().isPresent()) return DataResult.error(() -> "conditions: " + parsed.error().get().message());
                    conditions = parsed.getOrThrow().toArray(new LootItemCondition[0]);
                }
                ResourceLocation id = FILE.get();
                if (id == null) id = RegistryNames1182.getRegistryName(serializer);   // read from somewhere else than the folder
                try {
                    return DataResult.success(serializer.read(id, json, conditions));
                } catch (RuntimeException e) {
                    return failed(id, e);
                }
            }

            @Override
            public <O> RecordBuilder<O> encode(T input, DynamicOps<O> ops, RecordBuilder<O> prefix) {
                JsonObject json = serializer.write(input);
                if (json == null) return prefix;
                for (Map.Entry<String, JsonElement> e : json.entrySet()) {
                    if (e.getKey().equals("type")) continue;
                    prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                }
                return prefix;
            }
        };
    }

    /**
     * Forge 36 to 40's {@code ForgeRegistries.LOOT_MODIFIER_SERIALIZERS} read as a field (1.20.1's {@code GLOBAL_LOOT_MODIFIER_SERIALIZERS} is a supplier):
     * the registry it supplies, so {@code DeferredRegister.create(registry, modid)} reaches the serializer registry like the key form does.
     */
    @SuppressWarnings("rawtypes")
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry lootModifierSerializers() {
        return legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS.get();
    }
}
