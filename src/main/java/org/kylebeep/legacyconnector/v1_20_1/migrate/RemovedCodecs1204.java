package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import legacyconnector.v1_20_4.net.minecraft.world.effect.AttributeModifierTemplate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

/** Constants and methods of 1.20.2 to 1.20.4 that 1.20.5 removed (rows of forward/changed-1.20.5). */
public final class RemovedCodecs1204 {
    private RemovedCodecs1204() {}

    private static Codec<Item> itemNonAir;
    private static Codec<ItemStack> stackNonAir;
    private static Codec<ItemStack> stackObject;

    public static synchronized Codec<Item> itemNonAir() {
        if (itemNonAir == null) {
            itemNonAir = BuiltInRegistries.ITEM.byNameCodec().validate(
                    item -> item == Items.AIR ? DataResult.error(() -> "Crafting result must not be minecraft:air") : DataResult.success(item));
        }
        return itemNonAir;
    }

    public static synchronized Codec<ItemStack> stackNonAir() {
        if (stackNonAir == null) stackNonAir = itemNonAir().xmap(ItemStack::new, ItemStack::getItem);
        return stackNonAir;
    }

    /** {@code {"item": id, "count": n, "nbt": {...}}}, a recipe's result until 1.20.5. */
    public static synchronized Codec<ItemStack> stackObject() {
        if (stackObject == null) {
            stackObject = RecordCodecBuilder.create(i -> i.group(
                    itemNonAir().fieldOf("item").forGetter(ItemStack::getItem),
                    Codec.INT.optionalFieldOf("count", 1).forGetter(ItemStack::getCount),
                    CompoundTag.CODEC.optionalFieldOf("nbt").forGetter(
                            s -> Optional.ofNullable(s.get(DataComponents.CUSTOM_DATA)).map(CustomData::copyTag))
            ).apply(i, (item, count, tag) -> {
                ItemStack stack = new ItemStack(item, count);
                tag.ifPresent(t -> stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t)));
                return stack;
            }));
        }
        return stackObject;
    }

    public static Codec<Component> component() {
        return ComponentSerialization.CODEC;
    }

    public static Codec<Component> flatComponent() {
        return ComponentSerialization.FLAT_CODEC;
    }

    public static Codec<List<Block>> blocks() {
        return BuiltInRegistries.BLOCK.byNameCodec().listOf();
    }

    public static Codec<List<Item>> items() {
        return BuiltInRegistries.ITEM.byNameCodec().listOf();
    }

    public static Codec<LootItemCondition> lootConditions() {
        return LootItemCondition.DIRECT_CODEC;
    }

    public static Codec<LootItemCondition> typedLootConditions() {
        return LootItemCondition.TYPED_CODEC;
    }

    public static JsonElement ingredientToJson(Ingredient ingredient, boolean allowEmpty) {
        return (allowEmpty ? Ingredient.CODEC : Ingredient.CODEC_NONEMPTY).encodeStart(JsonOps.INSTANCE, ingredient)
                .getOrThrow(IllegalStateException::new);
    }

    /** NeoForge 20.4's {@code NBTIngredient.of}: a component ingredient. */
    public static Ingredient nbtIngredient(boolean strict, ItemStack stack) {
        return DataComponentIngredient.of(strict, stack);
    }

    public static Ingredient nbtIngredient(boolean strict, CompoundTag tag, ItemLike... items) {
        return RoundCompat.partialIngredient(tag, items);
    }

    /** {@code MobEffect.getAttributeModifiers()} of 1.20.2 to 1.20.4: attribute to the template of its modifier. */
    public static Map<Attribute, AttributeModifierTemplate> attributeTemplates(MobEffect effect) {
        Map<Attribute, AttributeModifierTemplate> out = new LinkedHashMap<>();
        effect.createModifiers(0, (attribute, first) -> out.put(attribute.value(), new AttributeModifierTemplate() {
            @Override
            public UUID getAttributeModifierId() {
                return UUID.nameUUIDFromBytes(first.id().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }

            @Override
            public AttributeModifier create(int amplifier) {
                AttributeModifier[] found = {first};
                effect.createModifiers(amplifier, (other, modifier) -> {
                    if (other.equals(attribute)) found[0] = modifier;
                });
                return found[0];
            }
        }));
        return out;
    }

    /** {@code ItemStack.RESULT_CODEC}: the fields of a recipe's result as 1.20.4 wrote them, {@code result} (the item) and {@code count}. */
    public static com.mojang.serialization.MapCodec<net.minecraft.world.item.ItemStack> resultFields() {
        return com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("result").forGetter(net.minecraft.world.item.ItemStack::getItemHolder),
                com.mojang.serialization.Codec.INT.optionalFieldOf("count", 1).forGetter(net.minecraft.world.item.ItemStack::getCount))
                .apply(i, net.minecraft.world.item.ItemStack::new));
    }
}
