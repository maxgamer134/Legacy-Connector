package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.NumberProviders;

/**
 * {@code set_attributes} of 1.14.4 to 1.20.1 loot ({@code SetAttributesFunction}). A modifier's {@code id} was a UUID and optional: without one every item
 * got a new UUID, so two worn pieces both counted. 1.21.1's function wants a fixed id, by which a second piece replaces the first, and drops the modifiers
 * an earlier function gave the stack. The ids are those the layer uses for a modifier made in code ({@link HolderCompat#modifierId(UUID)}).
 */
public final class OldAttributesLoot1201 extends LootItemConditionalFunction {
    /** @param slots one of them is drawn for each item */
    record Modifier(Holder<Attribute> attribute, AttributeModifier.Operation operation, NumberProvider amount, Optional<UUID> id, List<EquipmentSlot> slots) {
        private static final Codec<Holder<Attribute>> ATTRIBUTE = Codec.STRING.comapFlatMap(name -> {
            Identifier id = Identifier.tryParse(ItemTagKeys.attributeName(name));
            return Optional.ofNullable(id).flatMap(BuiltInRegistries.ATTRIBUTE::getHolder).<DataResult<Holder<Attribute>>>map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Unknown attribute: " + name));
        }, Holder::getRegisteredName);
        private static final Codec<AttributeModifier.Operation> OPERATION = Codec.STRING.comapFlatMap(name -> switch (name) {
            case "addition" -> DataResult.success(AttributeModifier.Operation.ADD_VALUE);
            case "multiply_base" -> DataResult.success(AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            case "multiply_total" -> DataResult.success(AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            default -> DataResult.error(() -> "Unknown attribute modifier operation " + name);
        }, operation -> switch (operation) {
            case ADD_VALUE -> "addition";
            case ADD_MULTIPLIED_BASE -> "multiply_base";
            case ADD_MULTIPLIED_TOTAL -> "multiply_total";
        });
        private static final Codec<UUID> ID = Codec.STRING.comapFlatMap(text -> {
            try {
                return DataResult.success(UUID.fromString(text));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "Invalid attribute modifier id '" + text + "' (must be UUID format, with dashes)");
            }
        }, UUID::toString);
        static final Codec<Modifier> CODEC = RecordCodecBuilder.create(i -> i.group(
                ATTRIBUTE.fieldOf("attribute").forGetter(Modifier::attribute),
                OPERATION.fieldOf("operation").forGetter(Modifier::operation),
                NumberProviders.CODEC.fieldOf("amount").forGetter(Modifier::amount),
                ID.optionalFieldOf("id").forGetter(Modifier::id),
                ExtraCodecs.nonEmptyList(Codec.withAlternative(EquipmentSlot.CODEC.listOf(), EquipmentSlot.CODEC, List::of)).fieldOf("slot").forGetter(Modifier::slots)).apply(i, Modifier::new));
    }

    public static final MapCodec<OldAttributesLoot1201> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            Modifier.CODEC.listOf().fieldOf("modifiers").forGetter((OldAttributesLoot1201 f) -> f.modifiers)).apply(i, OldAttributesLoot1201::new));
    public static final LootItemFunctionType<OldAttributesLoot1201> TYPE = new LootItemFunctionType<>(CODEC);

    private final List<Modifier> modifiers;

    OldAttributesLoot1201(List<LootItemCondition> conditions, List<Modifier> modifiers) {
        super(conditions);
        this.modifiers = List.copyOf(modifiers);
    }

    @Override
    public LootItemFunctionType<OldAttributesLoot1201> getType() {
        return TYPE;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return modifiers.stream().flatMap(m -> m.amount.getReferencedContextParams().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        for (Modifier m : modifiers) {
            add(stack, m, Util.getRandom(m.slots, context.getRandom()), m.amount.getFloat(context));
        }
        return stack;
    }

    static void add(ItemStack stack, Modifier m, EquipmentSlot slot, float amount) {
        MiddleCompat.addAttributeModifier(stack, m.attribute.value(), new AttributeModifier(HolderCompat.modifierId(m.id.orElseGet(UUID::randomUUID)), amount, m.operation), slot);
    }
}
