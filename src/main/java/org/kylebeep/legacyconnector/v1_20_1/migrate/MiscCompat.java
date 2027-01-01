package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.kylebeep.legacyconnector.util.Declared;

/** Small signature changes of Minecraft 1.20.1 to 1.21.1 that need a line or two of code (see {@code mc-calls.tsv}). */
public final class MiscCompat {
    private MiscCompat() {}

    /**
     * DFU 6's {@code Codec.optionalField(name, codec)} (1.20.1): a value that fails to parse reads as absent. DFU 7 made the two-argument form strict and
     * added a {@code lenient} flag; the old behaviour is the lenient one.
     */
    public static <F> com.mojang.serialization.MapCodec<java.util.Optional<F>> optionalField(String name, com.mojang.serialization.Codec<F> codec) {
        return com.mojang.serialization.Codec.optionalField(name, codec, true);
    }

    /** {@code PackResources.location()} of a pack written for 1.20.1, which only has {@code packId()}. */
    /**
     * {@code StringRepresentable.fromEnum(Enum::values)}: a mod that copies vanilla's own pattern for {@code ArmorMaterials} (Brutality) hands in the values of the
     * stand-in class, which is no enum, and 1.21.1 casts the array to {@code Enum[]}. The result is a codec over the values' serialized names (their
     * {@code getSerializedName} or, for the stand-ins, {@code toString}): the field type {@code EnumCodec} is kept by a subclass that overrides encode and decode.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.util.StringRepresentable.EnumCodec fromEnum(Supplier values) {
        try {
            return net.minecraft.util.StringRepresentable.fromEnum(values);
        } catch (ClassCastException e) {
            Object[] all = (Object[]) values.get();
            java.util.Map<String, Object> byName = new java.util.LinkedHashMap<>();
            for (Object o : all) byName.put(nameOf(o), o);
            com.mojang.serialization.Codec<Object> codec = com.mojang.serialization.Codec.stringResolver(MiscCompat::nameOf, byName::get);
            return new net.minecraft.util.StringRepresentable.EnumCodec(new Enum[0], byName::get) {
                @Override
                public com.mojang.serialization.DataResult decode(com.mojang.serialization.DynamicOps ops, Object value) {
                    return codec.decode(ops, value);
                }

                @Override
                public com.mojang.serialization.DataResult encode(net.minecraft.util.StringRepresentable input, com.mojang.serialization.DynamicOps ops, Object prefix) {
                    return codec.encode(input, ops, prefix);
                }
            };
        }
    }

    private static String nameOf(Object o) {
        return o instanceof net.minecraft.util.StringRepresentable r ? r.getSerializedName() : String.valueOf(o);
    }

    private static final ThreadLocal<Boolean> IN_PACK_LOCATION = new ThreadLocal<>();

    /**
     * The {@code location()} the migration adds to a 1.20.1 pack class: built from the pack's {@code packId()}. A pack class without its own {@code packId()}
     * gets 1.21.1's default, which asks {@code location()} again: the class name stands in for the id then, instead of an endless recursion.
     */
    public static net.minecraft.server.packs.PackLocationInfo packLocation(Object pack) {
        String id;
        if (IN_PACK_LOCATION.get() != null) {
            id = pack.getClass().getName();
        } else {
            IN_PACK_LOCATION.set(Boolean.TRUE);
            try {
                id = ((net.minecraft.server.packs.PackResources) pack).packId();
            } finally {
                IN_PACK_LOCATION.remove();
            }
        }
        return new net.minecraft.server.packs.PackLocationInfo(id, Component.literal(id), net.minecraft.server.packs.repository.PackSource.BUILT_IN,
                java.util.Optional.empty());
    }

    // ------------------------------------------------------------------ items and entities

    /**
     * 1.20.1 {@code hurtAndBreak(int, LivingEntity, Consumer<LivingEntity> onBroken)}: 1.21.1 wants the server level and reports the broken item;
     * the old callback receives the entity as before, while the entity still holds the broken stack. The item's own {@code damageItem} is told the entity,
     * a player in creative mode wears nothing, and what is left of a broken stack is whole again.
     */
    @SuppressWarnings("unchecked")
    public static <T extends LivingEntity> void hurtAndBreak(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        if (!(entity.level() instanceof ServerLevel level) || entity instanceof Player p && p.getAbilities().instabuild) return;
        Item item = stack.getItem();
        // a mod's damageItem may call this itself, with the entity as in 1.20.1: no type is asked of what comes
        int count = stack.getCount();
        boolean[] broke = {false};
        Consumer<Object> broken = ignored -> {
            broke[0] |= stack.getCount() < count; // a mod's damageItem may tell of a break and keep the tool
            boolean gone = stack.isEmpty();
            if (gone) stack.setCount(1);
            var stat = entity instanceof ServerPlayer ? net.minecraft.stats.Stats.ITEM_BROKEN.get(item) : null;
            int before = stat == null ? 0 : ((ServerPlayer) entity).getStats().getValue(stat);
            try {
                onBroken.accept(entity);
            } finally {
                if (gone) stack.setCount(0);
            }
            // the break animation counts it already (broadcastBreakEvent)
            if (gone && stat != null && ((ServerPlayer) entity).getStats().getValue(stat) == before) ((ServerPlayer) entity).awardStat(stat);
        };
        stack.hurtAndBreak(amount, level, (LivingEntity) entity, (Consumer<Item>) (Consumer<?>) broken);
        leftWhole(stack, broke[0]);
    }

    /** What is left of a stack after one of it broke is whole; a stack that was spared at its last point stays as worn as it is. */
    static void leftWhole(ItemStack stack, boolean broke) {
        if (broke && !stack.isEmpty() && stack.isDamageableItem()) stack.setDamageValue(0);
    }

    /** {@code Player.broadcastBreakEvent(InteractionHand)}: the break animation of the stack in that hand. */
    public static void broadcastBreakEvent(LivingEntity entity, InteractionHand hand) {
        ItemStack held = entity.getItemInHand(hand);
        entity.onEquippedItemBroken(held.getItem(), hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    public static void broadcastBreakEvent(LivingEntity entity, EquipmentSlot slot) {
        entity.onEquippedItemBroken(entity.getItemBySlot(slot).getItem(), slot);
    }

    public static void setSecondsOnFire(Entity entity, int seconds) {
        entity.igniteForSeconds(seconds);
    }

    /**
     * 1.20.1's {@code Item.getMaxDamage()}: the durability the item was built with, read from its own default components. Not through an
     * {@code ItemStack}: mods that hook {@code ItemStack.getMaxDamage} and call this from the hook (per-stack durability built on the item's) would loop.
     */
    public static int getMaxDamage(Item item) {
        // The old no-arg getter read the item field without invoking stack-level overrides.
        return item.components().getOrDefault(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 0);
    }

    public static net.minecraft.world.phys.AABB newAabb(BlockPos a, BlockPos b) {
        return new net.minecraft.world.phys.AABB(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    /** {@code DyeColor.getTextureDiffuseColors()}: the color as float RGB. */
    public static float[] dyeColors(net.minecraft.world.item.DyeColor color) {
        int c = color.getTextureDiffuseColor();
        return new float[] {(c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F};
    }

    /**
     * Forge's {@code forge:dyes/<colour>} item tags, in colour id order (read beside NeoForge's {@code c:dyes/<colour>}). In a holder, as every game
     * value of this class: mods call helpers here (the declared mod version) from mixin config plugins, while Mixin prepares, where loading a game
     * class (DyeColor, TemptGoal, Util and the item and block entity classes they pull in) is re-entrant and loads mixin targets too early.
     */
    private static final class ForgeDyes {
        static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item>[] TAGS = forgeDyeTags();
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.tags.TagKey<net.minecraft.world.item.Item>[] forgeDyeTags() {
        var colours = net.minecraft.world.item.DyeColor.values();
        var tags = new net.minecraft.tags.TagKey[colours.length];
        for (var c : colours) tags[c.getId()] = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("forge", "dyes/" + c.getName()));
        return tags;
    }

    /**
     * Forge 1.16.5-1.20.1 {@code DyeColor.getColor(ItemStack)}: a dye item's own colour, else the first colour (by id) whose dye tag holds the item.
     * NeoForge 1.21.1 answers only for {@code DyeItem}s, so an item a pack adds to a colour's dye tag (ink sac in {@code dyes/black}) had no colour.
     */
    public static net.minecraft.world.item.DyeColor dyeColorOf(ItemStack stack) {
        if (stack.getItem() instanceof net.minecraft.world.item.DyeItem dye) return dye.getDyeColor();
        for (var colour : net.minecraft.world.item.DyeColor.values()) {
            if (stack.is(colour.getTag()) || stack.is(ForgeDyes.TAGS[colour.getId()])) return colour;
        }
        return null;
    }

    public static Component readComponent(FriendlyByteBuf buf) {
        return fromJson(buf.readUtf(262144));
    }

    public static FriendlyByteBuf writeComponent(FriendlyByteBuf buf, Component c) {
        return buf.writeUtf(toJson(c), 262144);
    }

    /** Trades took an {@code ItemCost} for the price instead of a stack. */
    public static net.minecraft.world.item.trading.MerchantOffer newOffer(ItemStack costA, ItemStack result, int maxUses, int xp, float priceMultiplier) {
        return new net.minecraft.world.item.trading.MerchantOffer(cost(costA), result, maxUses, xp, priceMultiplier);
    }

    public static net.minecraft.world.item.trading.MerchantOffer newOffer(ItemStack costA, ItemStack costB, ItemStack result, int maxUses, int xp, float priceMultiplier) {
        return new net.minecraft.world.item.trading.MerchantOffer(cost(costA), costB.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(cost(costB)), result,
                maxUses, xp, priceMultiplier);
    }

    private static net.minecraft.world.item.trading.ItemCost cost(ItemStack s) {
        return RemovedCalls1201.itemCost(s);
    }

    // ------------------------------------------------------------------ tools: attack damage and speed moved into the item attribute modifiers

    public static Item.Properties swordProps(net.minecraft.world.item.Tier tier, int damage, float speed, Item.Properties props) {
        return props.attributes(net.minecraft.world.item.SwordItem.createAttributes(tier, damage, speed));
    }

    /** {@code slot.index} of an item handler slot: the menu's slot number, which NeoForge's protected field of the same name (the handler's) hides now. */
    public static int slotIndex(net.minecraft.world.inventory.Slot slot) {
        return slot.index;
    }

    // calls whose dropped value the game still takes in another form (a reconnection never leaves a value out by itself)

    /** {@code renderModel(.., modelData)}: the overload with the model data also takes the render type; null asks for every quad. */
    public static net.minecraft.client.renderer.RenderType anyRenderType() {
        return null;
    }

    /** {@code new MappedRegistry(key, lifecycle, intrusiveHolderSource)}: a flag in 1.21.1. */
    public static boolean intrusive(java.util.function.Function<?, ?> holderSource) {
        return holderSource != null;
    }

    /** {@code new AnimalMakeLove(type, speed)}: 1.21.1's own distance, given with the speed. */
    public static int closeEnough() {
        return 2;
    }

    /** {@code new HurtByTargetGoal(mob, callsForHelp, ignored)}. */
    public static net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal hurtByTarget(net.minecraft.world.entity.PathfinderMob mob,
            boolean callsForHelp, Class<?>[] ignored) {
        var goal = new net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal(mob, ignored);
        return callsForHelp ? goal.setAlertOthers() : goal;
    }

    /** {@code GameType.byId(id, fallback)}. */
    public static net.minecraft.world.level.GameType gameType(int id, net.minecraft.world.level.GameType fallback) {
        var type = net.minecraft.world.level.GameType.byNullableId(id);
        return type == null ? fallback : type;
    }

    /** {@code template.filterBlocks(pos, settings, block, relative)}: NeoForge's four-argument form answers its own list type. */
    public static java.util.List<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo> filterBlocks(
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings, net.minecraft.world.level.block.Block block,
            boolean relative) {
        return template.filterBlocks(pos, settings, block, relative);
    }

    /** {@code new RegistryOps(ops, access)}. */
    public static <T> net.minecraft.resources.RegistryOps<T> registryOps(com.mojang.serialization.DynamicOps<T> ops, net.minecraft.core.RegistryAccess access) {
        return net.minecraft.resources.RegistryOps.create(ops, access);
    }

    /** 1.13 to 1.15 {@code HoeItem(tier, attackSpeed, props)}: a hoe added no attack damage then, so the tier's bonus is taken off again. */
    public static Item.Properties oldHoeProps(net.minecraft.world.item.Tier tier, float speed, Item.Properties props) {
        return props.attributes(net.minecraft.world.item.DiggerItem.createAttributes(tier, -tier.getAttackDamageBonus(), speed));
    }

    /** The position test of a processor rule written before 1.16, which had none: every position. */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.PosRuleTest anyPosition() {
        return net.minecraft.world.level.levelgen.structure.templatesystem.PosAlwaysTrueTest.INSTANCE;
    }

    /** The block entity tag of a processor rule before 1.20, as the change that adds it. */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.rule.blockentity.RuleBlockEntityModifier tagModifier(net.minecraft.nbt.CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_16_5.world.Processors1165.tagModifier(java.util.Optional.ofNullable(tag));
    }

    public static Item.Properties diggerProps(net.minecraft.world.item.Tier tier, float damage, float speed, Item.Properties props) {
        return props.attributes(net.minecraft.world.item.DiggerItem.createAttributes(tier, damage, speed));
    }

    public static Item.Properties diggerProps(net.minecraft.world.item.Tier tier, int damage, float speed, Item.Properties props) {
        return props.attributes(net.minecraft.world.item.DiggerItem.createAttributes(tier, damage, speed));
    }

    /**
     * The builder behind {@code super(row, column, type, title, icon, items)} of a creative tab class of its own (1.20.1): 1.21.1 builds a tab from a builder only,
     * and its {@code type} is the builder's for subclasses.
     */
    public static net.minecraft.world.item.CreativeModeTab.Builder tabBuilder(net.minecraft.world.item.CreativeModeTab.Row row, int column,
            net.minecraft.world.item.CreativeModeTab.Type type, net.minecraft.network.chat.Component title,
            java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon, net.minecraft.world.item.CreativeModeTab.DisplayItemsGenerator items) {
        class Typed extends net.minecraft.world.item.CreativeModeTab.Builder {
            Typed() {
                super(row, column);
                type(type);
            }
        }
        return new Typed().title(title).icon(icon).displayItems(items);
    }

    private static com.google.gson.Gson lootModifierGson;

    /** {@code LootModifierManager.GSON_INSTANCE} (Forge 1.20.1): the Gson that reads loot pool entries, functions and conditions; codec adapters now. */
    public static synchronized com.google.gson.Gson lootModifierGson() {
        if (lootModifierGson == null) lootModifierGson = LegacyLootDeserializers.createLootTableSerializer().create();
        return lootModifierGson;
    }

    /** {@code LootItemFunctions.compose(BiFunction[])} (1.20.1): the functions applied in turn; 1.21.1 takes a list of loot functions. */
    public static java.util.function.BiFunction<ItemStack, net.minecraft.world.level.storage.loot.LootContext, ItemStack> composeLootFunctions(java.util.function.BiFunction[] functions) {
        java.util.List<net.minecraft.world.level.storage.loot.functions.LootItemFunction> list = new java.util.ArrayList<>();
        for (java.util.function.BiFunction f : functions) {
            if (f instanceof net.minecraft.world.level.storage.loot.functions.LootItemFunction lf) list.add(lf);
            else list.add(new net.minecraft.world.level.storage.loot.functions.LootItemFunction() {
                @Override
                public net.minecraft.world.level.storage.loot.functions.LootItemFunctionType<? extends net.minecraft.world.level.storage.loot.functions.LootItemFunction> getType() {
                    throw new UnsupportedOperationException("a bare BiFunction has no loot function type");
                }

                @Override
                public ItemStack apply(ItemStack stack, net.minecraft.world.level.storage.loot.LootContext context) {
                    return (ItemStack) f.apply(stack, context);
                }
            });
        }
        return net.minecraft.world.level.storage.loot.functions.LootItemFunctions.compose(list);
    }

    /** {@code LootDataType.directory()} (1.20.1): the data pack folder; 1.21.1 derives it from the registry key. */
    public static String lootDataTypeDirectory(net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        return net.minecraft.core.registries.Registries.elementsDirPath(type.registryKey());
    }

    /** In a class of its own: this one is loaded before the game's classes may be. */
    private static final class OwnStacks {
        static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>>
                DEFAULT = OwnMethods1201.own("getDefaultInstance", ItemStack.class),
                CHECK = OwnMethods1201.own("verifyComponentsAfterLoad", void.class, ItemStack.class);
    }

    public static boolean isEdible(Item item) {
        // a stack of an item that overrides neither has exactly the item's components: none is built to ask them
        if (OwnStacks.DEFAULT.get(item.getClass()).isEmpty() && OwnStacks.CHECK.get(item.getClass()).isEmpty())
            return item.components().has(net.minecraft.core.component.DataComponents.FOOD);
        return item.getDefaultInstance().has(net.minecraft.core.component.DataComponents.FOOD);
    }

    public static net.minecraft.world.food.FoodProperties getFoodProperties(Item item) {
        // the item's own components: a stack of it cannot be built while its constructor runs (Item.foodProperties read in a subclass constructor)
        return FoodMeat1201.ofItem(item);
    }

    public static boolean stackIsEdible(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.FOOD);
    }

    /**
     * {@code define} of a mod's replacement of {@code defineSynchedData()}, which runs after 1.21.1's own method: an id that one defined takes the mod's
     * default, the mod's own ids are new.
     */
    public static <T> void defineOver(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor<T> accessor, T value) {
        var builder = data == null ? null : MigrateContext.builderForView(data);
        if (builder == null) builder = MigrateContext.builder();
        try {
            builder.define(accessor, value);
        } catch (IllegalArgumentException e) {
            if (e.getMessage() == null || !e.getMessage().startsWith("Duplicate id")) throw e;
            ((OverridableBuilder) (Object) builder).legacyconnector$overrideDefault(accessor, value);
        }
    }

    /** {@code SynchedEntityData.define} inside {@code defineSynchedData}: the 1.21.1 builder of the call in progress (remembered by the generated bridge). */
    public static <T> void define(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor<T> accessor, T value) {
        if (data != null) {
            var builder = MigrateContext.builderForView(data);
            if (builder != null) {
                builder.define(accessor, value);
                return;
            }
            // after the entity exists (a mixin at the end of Entity.<init>): the id was defined with its default by LegacyEntityData; this sets the value
            // wanted. An id reserved only now (the handler's class reserved it in its static initializer) is added to this entity's data, as 1.16 did.
            if (!LegacyEntityData.defineLate(data, accessor, value)) {
                try {
                    data.set(accessor, value);
                } catch (RuntimeException e) {
                    // undefined id: nothing to set
                }
            }
            return;
        }
        MigrateContext.builder().define(accessor, value);
    }

    /** 1.20.1 {@code LevelRenderer.renderSky(PoseStack, projection, partialTick, camera, foggy, fogSetup)}: 1.21.1 takes the model-view matrix instead of the stack. */
    public static void renderSky(net.minecraft.client.renderer.LevelRenderer renderer, com.mojang.blaze3d.vertex.PoseStack pose, org.joml.Matrix4f projection,
            float partialTick, net.minecraft.client.Camera camera, boolean foggy, Runnable fogSetup) {
        renderer.renderSky(pose.last().pose(), projection, partialTick, camera, foggy, fogSetup);
    }

    private static net.minecraft.network.RegistryFriendlyByteBuf registryBuf(net.minecraft.network.FriendlyByteBuf buf) {
        return buf instanceof net.minecraft.network.RegistryFriendlyByteBuf r ? r : new net.minecraft.network.RegistryFriendlyByteBuf(buf, MigrateContext.registries());
    }

    /** {@code EntityDataSerializer.write(FriendlyByteBuf, value)} of 1.20.1: 1.21.1 has a stream codec over the registry buffer (a plain buffer is wrapped). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void serializerWrite(net.minecraft.network.syncher.EntityDataSerializer serializer, net.minecraft.network.FriendlyByteBuf buf, Object value) {
        serializer.codec().encode(registryBuf(buf), value);
    }

    /** {@code EntityDataSerializer.read(FriendlyByteBuf)} of 1.20.1. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object serializerRead(net.minecraft.network.syncher.EntityDataSerializer serializer, net.minecraft.network.FriendlyByteBuf buf) {
        return serializer.codec().decode(registryBuf(buf));
    }

    /** The stream codec of a legacy {@code EntityDataSerializer} (a mod class with {@code write(FriendlyByteBuf, T)} and {@code read(FriendlyByteBuf)}). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.network.codec.StreamCodec serializerCodec(Object serializer) {
        java.lang.reflect.Method write = null;
        java.lang.reflect.Method read = null;
        for (java.lang.reflect.Method m : Declared.methods(serializer.getClass())) {
            if (m.isBridge() || m.isSynthetic()) continue;
            if (m.getName().equals("write") && m.getParameterCount() == 2 && net.minecraft.network.FriendlyByteBuf.class.isAssignableFrom(m.getParameterTypes()[0])) write = m;
            if (m.getName().equals("read") && m.getParameterCount() == 1 && net.minecraft.network.FriendlyByteBuf.class.isAssignableFrom(m.getParameterTypes()[0])) read = m;
        }
        if (write == null || read == null) throw new IllegalStateException("legacy EntityDataSerializer without write/read: " + serializer.getClass());
        final java.lang.reflect.Method w = write;
        final java.lang.reflect.Method r = read;
        w.setAccessible(true);
        r.setAccessible(true);
        return new net.minecraft.network.codec.StreamCodec<net.minecraft.network.FriendlyByteBuf, Object>() {
            @Override
            public Object decode(net.minecraft.network.FriendlyByteBuf buf) {
                try {
                    return r.invoke(serializer, buf);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }

            @Override
            public void encode(net.minecraft.network.FriendlyByteBuf buf, Object value) {
                try {
                    w.invoke(serializer, buf, value);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }
        };
    }

    /** {@code ModList.getModObjectById(id)} of 1.20.1: the mod instance of the container. */
    public static java.util.Optional<?> modObjectById(net.neoforged.fml.ModList list, String id) {
        return list.getModContainerById(id).map(legacyconnector.v1_20_1.ForgeApi1201::modContainerGetMod);
    }

    /** {@code ItemStackLinkedSet.createTypeAndTagSet()} of 1.20.1: a set of stacks compared by item and tag (1.21.1: item and components). */
    public static java.util.Set<net.minecraft.world.item.ItemStack> typeAndTagSet() {
        return net.minecraft.world.item.ItemStackLinkedSet.createTypeAndComponentsSet();
    }

    public static int getMaxStackSize(Item item) {
        return item.getDefaultMaxStackSize();
    }

    public static boolean isDamageable(Item item) {
        return item.getDefaultInstance().isDamageableItem();
    }

    // ------------------------------------------------------------------ blocks

    // ------------------------------------------------------------------ nbt and containers

    public static BlockPos readBlockPos(CompoundTag tag) {
        return new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
    }

    public static CompoundTag writeBlockPos(BlockPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", pos.getX());
        tag.putInt("Y", pos.getY());
        tag.putInt("Z", pos.getZ());
        return tag;
    }

    /**
     * 1.20.1 {@code ContainerHelper.loadAllItems}. Each entry is read in either form ({@link ItemStackNbt#of}): 1.20.1's {@code id}/{@code Count}/{@code tag} of
     * an old world or of a mod's own code, and 1.21.1's {@code id}/{@code count}/{@code components}, which {@link #saveAllItems} of the layer wrote at first.
     */
    public static void loadAllItems(CompoundTag tag, NonNullList<ItemStack> items) {
        ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < items.size()) items.set(slot, ItemStackNbt.of(entry));
        }
    }

    public static CompoundTag saveAllItems(CompoundTag tag, NonNullList<ItemStack> items) {
        return saveAllItems(tag, items, true);
    }

    /**
     * 1.20.1 {@code ContainerHelper.saveAllItems}. The entries have 1.20.1's keys, which a mod's own reader (a tooltip, a renderer, another block) asks for,
     * and 1.21.1's beside them, so 1.21.1's {@code ContainerHelper} reads them too.
     */
    public static CompoundTag saveAllItems(CompoundTag tag, NonNullList<ItemStack> items, boolean alwaysPutTag) {
        ListTag list = new ListTag();
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putByte("Slot", (byte) i);
            ItemStackNbt.save(stack, entry);
            list.add(entry);
        }
        if (!list.isEmpty() || alwaysPutTag) tag.put("Items", list);
        return tag;
    }

    // ------------------------------------------------------------------ worldgen key helpers (1.20.1 parsed the name: "mymod:feature" kept its namespace)

    public static <T extends SavedData> T computeIfAbsent(DimensionDataStorage storage, Function<CompoundTag, T> loader, Supplier<T> factory, String name) {
        return storage.computeIfAbsent(new SavedData.Factory<>(factory, (tag, provider) -> {
            MigrateContext.remember(provider);
            return loader.apply(tag);
        }, null), legacyconnector.v1_20_1.ForgeApi1201.isolatedSavedDataName(loader, name));
    }

    // ------------------------------------------------------------------ text and network

    /**
     * Preserve 1.20.1 Gson semantics for an absent component. Gson encoded a
     * null Component as the JSON literal {@code null}; the 1.21.1 Component
     * codec rejects a Java null before it can encode anything.
     *
     * <p>Palladium's NameChangeAbility intentionally synchronizes a null
     * cached name during initialization and teardown, so this is a normal
     * value, not an invalid caller.</p>
     */
    public static String toJson(Component c) {
        if (c == null) return "null";
        return TextJson1201.toJson(c, MigrateContext.provider());
    }

    public static MutableComponent fromJson(String json) {
        if (json == null || "null".equals(json.trim())) return null;
        JsonElement parsed;
        try {
            parsed = com.google.gson.JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return own(Component.Serializer.fromJson(json, MigrateContext.provider()));
        }
        return fromJson(parsed);
    }

    public static MutableComponent fromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return null;
        return own(Component.Serializer.fromJson(legacyText(json), MigrateContext.provider()));
    }

    /** A text the caller may append to and style: one the codec read has lists that cannot be changed, and a stack's name is the stack's own object today. */
    private static MutableComponent own(Component text) {
        if (text == null) return null;
        MutableComponent out = MutableComponent.create(text.getContents()).setStyle(text.getStyle());
        for (Component sibling : text.getSiblings()) out.append(own(sibling));
        return out;
    }

    /** {@code ItemStack.getHoverName()}: up to 1.20.1 a name kept on the stack was read anew for every call, and mods added to what they got. */
    public static Component getHoverName(ItemStack stack) {
        Component name = stack.getHoverName();
        return name == stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) || name == stack.get(net.minecraft.core.component.DataComponents.ITEM_NAME) ? own(name) : name;
    }

    /**
     * A component's JSON as 1.16.5 to 1.20.1 read it ({@code Component.Serializer}, {@code Style.Serializer}), in the form 1.21.1's codec takes. Those read
     * any JSON primitive as literal text (a number or boolean at the top, in an array, as "text", in "extra"), where the codec takes strings only ("Not a
     * string: 1"). They passed over what a style could not use, where the codec refuses the whole component: a colour nobody knows ("none"), a click or
     * hover event without a known action or without its value. A hover event's item gets its {@code tag} as components, which are all the
     * codec reads of one. The rest is left as it is.
     */
    public static JsonElement legacyText(JsonElement j) {
        if (j.isJsonPrimitive() && !j.getAsJsonPrimitive().isString()) return new com.google.gson.JsonPrimitive(j.getAsString());
        if (j.isJsonArray()) {
            com.google.gson.JsonArray out = new com.google.gson.JsonArray();
            for (JsonElement e : j.getAsJsonArray()) out.add(legacyText(e));
            return out;
        }
        if (!j.isJsonObject()) return j;
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        for (var e : j.getAsJsonObject().entrySet()) {
            JsonElement value = legacyMember(e.getKey(), e.getValue());
            if (value != null) out.add(e.getKey(), value);
        }
        return out.equals(j) ? j : out;
    }

    /** One member of a component or style object; null for one the old reader passed over. */
    private static JsonElement legacyMember(String key, JsonElement value) {
        return switch (key) {
            case "text", "separator" -> legacyText(value);
            case "extra", "with" -> value.isJsonArray() ? legacyText(value) : value;
            case "color" -> value.isJsonPrimitive() ? legacyColor(value.getAsString()) : value;
            // JsonElement.getAsBoolean: true for true and "true", false for any other primitive
            case "bold", "italic", "underlined", "strikethrough", "obfuscated" ->
                    value.isJsonPrimitive() ? new com.google.gson.JsonPrimitive(value.getAsBoolean()) : value;
            case "insertion" -> value.isJsonPrimitive() ? new com.google.gson.JsonPrimitive(value.getAsString()) : value;
            case "clickEvent" -> value.isJsonObject() ? legacyClick(value.getAsJsonObject()) : value;
            case "hoverEvent" -> value.isJsonObject() ? legacyHover(value.getAsJsonObject()) : value;
            default -> value;
        };
    }

    /** {@code TextColor.parseColor}: null for a name nobody knows; a number beyond 24 bits was taken, and drawn with its lower 24. */
    private static JsonElement legacyColor(String color) {
        if (color.startsWith("#")) {
            try {
                return new com.google.gson.JsonPrimitive(String.format(java.util.Locale.ROOT, "#%06X", Integer.parseInt(color.substring(1), 16) & 0xFFFFFF));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return net.minecraft.network.chat.TextColor.parseColor(color).isSuccess() ? new com.google.gson.JsonPrimitive(color) : null;
    }

    private static JsonElement legacyClick(com.google.gson.JsonObject event) {
        JsonElement action = event.get("action"), value = event.get("value");
        if (action == null || value == null) return null;
        if (!action.isJsonPrimitive() || !value.isJsonPrimitive()) return event;
        for (var known : net.minecraft.network.chat.ClickEvent.Action.values()) {
            if (!known.getSerializedName().equals(action.getAsString()) || !known.isAllowedFromServer()) continue;
            com.google.gson.JsonObject out = new com.google.gson.JsonObject();
            out.addProperty("action", action.getAsString());
            out.addProperty("value", value.getAsString());
            return out;
        }
        return null;
    }

    private static JsonElement legacyHover(com.google.gson.JsonObject event) {
        JsonElement action = event.get("action");
        if (action == null) return null;
        String name = action.isJsonPrimitive() ? action.getAsString() : "";
        if (!java.util.Set.of("show_text", "show_item", "show_entity").contains(name)) return action.isJsonPrimitive() ? null : event;
        String key = event.has("contents") ? "contents" : "value";
        JsonElement shown = event.get(key);
        if (shown == null || shown.isJsonNull()) return null;
        if (name.equals("show_entity")) return event;
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        if (name.equals("show_item")) {
            JsonElement item;
            if (key.equals("contents")) {
                item = TextJson1201.readItem(shown);
                if (item == shown) return event;
            } else {
                MutableComponent text = fromJson(shown);
                item = text == null ? null : TextJson1201.readItemText(text.getString());
                if (item == null) return event;
            }
            out.addProperty("action", name);
            out.add("contents", item);
            return out;
        }
        out.addProperty("action", name);
        out.add("contents", legacyText(shown));
        return out;
    }

    /** The 1.20.1 wire form of a stack: present flag, item registry id, count, NBT. Independent of the registry access, so it works on any buffer. */
    public static FriendlyByteBuf writeItem(FriendlyByteBuf buf, ItemStack stack) {
        return writeItem(buf, stack, true);
    }

    /** {@code limitedTag}: the tag the item shares (its getShareTag), as Forge's writeItem sent; else the whole one. */
    static FriendlyByteBuf writeItem(FriendlyByteBuf buf, ItemStack stack, boolean limitedTag) {
        // an item that was never registered (an entry of a mod left out, a stand-in): 1.16/1.20.1 wrote its id -1, which reads as air on the other
        // side; 1.21.1's encoder throws on its unbound holder ("Trying to access unbound value") and stopped the server sending PneumaticCraft's trades
        if (stack.isEmpty() || !ItemStackNbt.registered(stack.getItem())) {
            buf.writeBoolean(false);
        } else {
            buf.writeBoolean(true);
            buf.writeVarInt(BuiltInRegistries.ITEM.getId(stack.getItem()));
            buf.writeByte(stack.getCount());
            CompoundTag whole = ItemStackNbt.save(limitedTag ? ShareTags1201.written(stack) : stack, new CompoundTag());
            whole.remove("id");
            whole.remove("Count");
            whole.remove("count");
            whole.remove(ItemStackNbt.WRITTEN);
            buf.writeNbt(whole.isEmpty() ? null : whole);
        }
        return buf;
    }

    public static ItemStack readItem(FriendlyByteBuf buf) {
        if (!buf.readBoolean()) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.byId(buf.readVarInt());
        int count = buf.readByte();
        CompoundTag extra = buf.readNbt();
        CompoundTag whole = extra == null ? new CompoundTag() : extra;
        whole.putString("id", BuiltInRegistries.ITEM.getKey(item).toString());
        whole.putByte("Count", (byte) count);
        whole.putInt("count", count);
        ItemStack stack = ItemStackNbt.of(whole);
        return stack.isEmpty() ? stack : ShareTags1201.read(stack);
    }

    public static FriendlyByteBuf writeNbt(FriendlyByteBuf buf, CompoundTag tag) {
        return buf.writeNbt((Tag) tag);
    }

    // ------------------------------------------------------------------ ingredients

    public static Ingredient ingredientFromJson(JsonElement json) {
        try {
            return parseIngredient(json, Ingredient.CODEC);
        } catch (RuntimeException e) {
            Ingredient legacy = legacyTypedIngredient(json);
            if (legacy != null) return legacy;
            throw e;
        }
    }

    /**
     * An ingredient of a type a 1.20.1 mod registered ({@code CraftingHelper.register}) read by its own serializer, as Forge's {@code Ingredient.fromJson}
     * did. NeoForge's codec refuses one that is empty when it is read (an exclusion of a tag: data loaders run before the reload binds the tags, and
     * Forge resolved the tag on first use, not while parsing); null when the JSON names no such type or the serializer fails too.
     */
    private static Ingredient legacyTypedIngredient(JsonElement json) {
        if (json == null || !json.isJsonObject() || !json.getAsJsonObject().has("type")) return null;
        try {
            var serializer = legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.mcc$serializer(
                    ResourceLocation.tryParse(json.getAsJsonObject().get("type").getAsString()));
            return serializer == null ? null : serializer.parse(json.getAsJsonObject());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A 1.20.1 ingredient JSON through a 1.21.1 ingredient codec; Forge's NBT ingredients ({@code forge:nbt}, {@code forge:partial_nbt}, which the data
     * converter's id mapping writes as {@code neoforge:...} in the original JSON a hosted serializer reads) are not 1.21.1 types and become data
     * component ingredients ({@link #legacyNbtIngredient}), also inside an array.
     */
    public static Ingredient parseIngredient(JsonElement json, com.mojang.serialization.Codec<Ingredient> codec) {
        json = withoutVanillaType(oneArray(json));
        Ingredient nbt = legacyNbtIngredient(json);
        if (nbt != null) return nbt;
        if (json != null && json.isJsonArray()) {
            boolean anyNbt = false;
            for (JsonElement e : json.getAsJsonArray()) anyNbt |= nbtIngredientType(e) != null;
            if (anyNbt) {
                List<Ingredient> parts = new ArrayList<>();
                for (JsonElement e : json.getAsJsonArray()) parts.add(parseIngredient(e, Ingredient.CODEC_NONEMPTY));
                return net.neoforged.neoforge.common.crafting.CompoundIngredient.of(parts.toArray(Ingredient[]::new));
            }
        }
        return codec.parse(MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE), singleItemsAsList(json)).getOrThrow(com.google.gson.JsonParseException::new);
    }

    /**
     * Forge read every element of an ingredient array as an ingredient again, so an array may hold arrays (Tinkers' Construct: a tag, a tag and a list of two
     * items); 1.21.1's codec takes objects only. The parts are alternatives at every depth: one array of them all means the same.
     */
    static JsonElement oneArray(JsonElement json) {
        if (json == null || !json.isJsonArray()) return json;
        boolean nested = false;
        for (JsonElement e : json.getAsJsonArray()) nested |= e.isJsonArray();
        if (!nested) return json;
        var out = new com.google.gson.JsonArray();
        for (JsonElement e : json.getAsJsonArray()) {
            if (e.isJsonArray()) out.addAll(oneArray(e).getAsJsonArray());
            else out.add(e);
        }
        return out;
    }

    /**
     * Forge's {@code CraftingHelper.getIngredient} read an ingredient's {@code type} with {@code minecraft:item} as the default and had the vanilla reader
     * registered under that id, so {@code {"type": "minecraft:item", "item": ..}} is the plain ingredient. 1.21.1's codec takes every {@code type} for one
     * of NeoForge's ingredient types, which has none of that name: the vanilla type is left out, also in an array and in the parts of a compound,
     * intersection or difference. The caller's JSON stays as it is; a copy is made only when something changes.
     */
    static JsonElement withoutVanillaType(JsonElement json) {
        if (json == null) return null;
        if (json.isJsonArray()) {
            com.google.gson.JsonArray out = new com.google.gson.JsonArray();
            boolean changed = false;
            for (JsonElement e : json.getAsJsonArray()) {
                JsonElement plain = withoutVanillaType(e);
                changed |= plain != e;
                out.add(plain);
            }
            return changed ? out : json;
        }
        if (!json.isJsonObject()) return json;
        com.google.gson.JsonObject object = json.getAsJsonObject(), out = null;
        if (object.get("type") instanceof com.google.gson.JsonPrimitive type && type.isString()
                && ResourceLocation.withDefaultNamespace("item").equals(ResourceLocation.tryParse(type.getAsString()))) {
            out = object.deepCopy();
            out.remove("type");
        }
        for (String part : List.of("children", "base", "subtracted")) {
            JsonElement inner = object.get(part), plain = withoutVanillaType(inner);
            if (plain == inner) continue;
            if (out == null) out = object.deepCopy();
            out.add(part, plain);
        }
        return out == null ? json : out;
    }

    /** True for strict, false for partial NBT matching, null when the JSON is no Forge NBT ingredient. */
    static Boolean nbtIngredientType(JsonElement json) {
        if (json == null || !json.isJsonObject() || !(json.getAsJsonObject().get("type") instanceof com.google.gson.JsonPrimitive p) || !p.isString()) return null;
        return switch (p.getAsString()) {
            case "forge:nbt", "neoforge:nbt", "forge:strict_nbt", "neoforge:strict_nbt" -> Boolean.TRUE;
            case "forge:partial_nbt", "neoforge:partial_nbt" -> Boolean.FALSE;
            default -> null;
        };
    }

    /**
     * Forge's NBT ingredient ({@code {"type": "forge:nbt", "item": id, "nbt": {..} or "{snbt}"}}, partial: {@code "items": [..]}). The partial one is
     * {@link PartialNbtIngredient1201}, the strict one {@link StrictNbtIngredient1201}, each with Forge's own test.
     * Null when the JSON is no NBT ingredient.
     */
    public static Ingredient legacyNbtIngredient(JsonElement json) {
        Boolean strict = nbtIngredientType(json);
        if (strict == null) return null;
        com.google.gson.JsonObject o = json.getAsJsonObject();
        List<Item> items = new ArrayList<>();
        JsonElement names = o.has("item") ? o.get("item") : o.get("items");
        if (names != null && names.isJsonArray()) {
            for (JsonElement n : names.getAsJsonArray()) items.add(nbtIngredientItem(n));
        } else if (names != null) {
            items.add(nbtIngredientItem(names));
        }
        if (items.isEmpty()) throw new com.google.gson.JsonSyntaxException("An NBT ingredient needs an item");
        CompoundTag tag = o.has("nbt") ? legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getNBT(o.get("nbt")) : null;
        if (!strict) return new PartialNbtIngredient1201(new java.util.LinkedHashSet<>(items), tag).toVanilla();
        int count = net.minecraft.util.GsonHelper.getAsInt(o, "count", 1);
        List<Ingredient> parts = new ArrayList<>();
        for (Item item : items) {
            ItemStack stack = new ItemStack(item, count);
            if (tag != null) ItemStackNbt.setTag(stack, tag.copy());
            parts.add(new StrictNbtIngredient1201(stack).toVanilla());
        }
        return parts.size() == 1 ? parts.get(0) : net.neoforged.neoforge.common.crafting.CompoundIngredient.of(parts.toArray(Ingredient[]::new));
    }

    private static Item nbtIngredientItem(JsonElement name) {
        String id = name.isJsonObject() && name.getAsJsonObject().has("item") ? name.getAsJsonObject().get("item").getAsString() : name.getAsString();
        Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(id)).orElse(null);
        if (item == null || item == net.minecraft.world.item.Items.AIR) throw new com.google.gson.JsonSyntaxException("Unknown item '" + id + "'");
        return item;
    }

    /**
     * The registry-less {@code JsonOps} parse a mod's {@code fromJson} does only accepts an item list for the {@code items} of a {@code neoforge:components}
     * ingredient (the data pack parse with registry ops also takes one id): a single id becomes a one-element list. A copy is made only when something changes.
     */
    public static JsonElement singleItemsAsList(JsonElement json) {
        if (json == null) return null;
        if (json.isJsonArray()) {
            com.google.gson.JsonArray out = null;
            var array = json.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement fixed = singleItemsAsList(array.get(i));
                if (fixed != array.get(i) && out == null) {
                    out = new com.google.gson.JsonArray();
                    for (int j = 0; j < i; j++) out.add(array.get(j));
                }
                if (out != null) out.add(fixed);
            }
            return out != null ? out : json;
        }
        if (!json.isJsonObject()) return json;
        var obj = json.getAsJsonObject();
        JsonElement items = obj.get("items");
        boolean single = obj.has("type") && items != null && items.isJsonPrimitive() && items.getAsJsonPrimitive().isString()
                && !items.getAsString().startsWith("#");
        boolean changed = single;
        JsonElement children = obj.get("children");
        JsonElement fixedChildren = children == null ? null : singleItemsAsList(children);
        if (fixedChildren != children) changed = true;
        if (!changed) return json;
        var copy = obj.deepCopy();
        if (single) {
            com.google.gson.JsonArray list = new com.google.gson.JsonArray();
            list.add(items.getAsString());
            copy.add("items", list);
        }
        if (fixedChildren != children) copy.add("children", fixedChildren);
        return copy;
    }

    /** {@code Ingredient.toJson()}: a 1.20.1 ingredient with its own serializer in that serializer's form, as Forge wrote it; any other through the codec. */
    public static JsonElement ingredientToJson(Ingredient ingredient) {
        JsonElement legacy = legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.toLegacyJson(ingredient);
        if (legacy != null) return legacy;
        return Ingredient.CODEC.encodeStart(MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE), ingredient).getOrThrow(IllegalStateException::new);
    }

    public static void ingredientToNetwork(Ingredient ingredient, FriendlyByteBuf buf) {
        // a 1.20.1 ingredient with its own serializer goes in that serializer's form, as Forge's toNetwork wrote it (read back by ingredientFromNetwork)
        if (legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.writeLegacy(buf, ingredient)) return;
        // a 1.21.1 custom ingredient (what a Forge one became: difference, intersection, compound, components): in its own form, as Forge 1.20.1 wrote a
        // non-vanilla ingredient; its item list may be empty (a difference that leaves nothing) and readers refuse an empty ingredient
        if (ingredient.isCustom() && buf instanceof net.minecraft.network.RegistryFriendlyByteBuf registry) {
            buf.writeVarInt(CUSTOM_FORM);
            Ingredient.CONTENTS_STREAM_CODEC.encode(registry, ingredient);
            return;
        }
        ingredientItemsToNetwork(ingredient, buf);
    }

    /**
     * A translated {@code FriendlyByteBuf.Reader} (a {@code StreamDecoder} now) where 1.20.1 code keeps it as the {@code Function<FriendlyByteBuf, T>} it
     * extended (a network layer's message table): a function that decodes ({@code ValueAdapters1201}). A function stays itself; null stays null.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Function readerAsFunction(Object value) {
        if (value == null || value instanceof java.util.function.Function<?, ?>) return (java.util.function.Function) value;
        if (value instanceof net.minecraft.network.codec.StreamDecoder decoder) return buf -> decoder.decode(buf);
        return (java.util.function.Function) value;
    }

    /** A translated {@code FriendlyByteBuf.Writer} (a {@code StreamEncoder} now) kept as the {@code BiConsumer<FriendlyByteBuf, T>} it extended. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.BiConsumer writerAsBiConsumer(Object value) {
        if (value == null || value instanceof java.util.function.BiConsumer<?, ?>) return (java.util.function.BiConsumer) value;
        if (value instanceof net.minecraft.network.codec.StreamEncoder encoder) return (buf, v) -> encoder.encode(buf, v);
        return (java.util.function.BiConsumer) value;
    }

    /**
     * Vanilla's {@code PortalForcer} where 1.20.1 code hands it on as the {@code ITeleporter} Forge made it ({@code ValueAdapters1201}): a teleporter with
     * the vanilla placement that says it is the vanilla one, as Forge's forcer did. A teleporter stays itself; null stays null.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter teleporterOf(Object value) {
        if (value == null || value instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter) {
            return (legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter) value;
        }
        if (value instanceof net.minecraft.world.level.portal.PortalForcer forcer) return new VanillaTeleporter(forcer);
        return (legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter) value;
    }

    /** The vanilla portal forcer as Forge 1.20.1's teleporter: every method keeps its vanilla default. */
    record VanillaTeleporter(net.minecraft.world.level.portal.PortalForcer forcer) implements legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter {
        @Override
        public boolean isVanilla() {
            return true;
        }
    }

    /** Count marker of a 1.21.1 custom ingredient written in its own form ({@link Ingredient#CONTENTS_STREAM_CODEC}). */
    static final int CUSTOM_FORM = -2;

    /** The plain form: the matching items. */
    public static void ingredientItemsToNetwork(Ingredient ingredient, FriendlyByteBuf buf) {
        ItemStack[] items = ingredient.getItems();
        buf.writeVarInt(items.length);
        for (ItemStack s : items) writeItem(buf, s);
    }

    /** {@code Ingredient.fromNetwork}: the item list, or (count {@code -1}, as in Forge 1.20.1) a serializer's key and its own form ({@code CraftingHelper.write}). */
    public static Ingredient ingredientFromNetwork(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n == -1) return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(buf.readResourceLocation(), buf);
        if (n == CUSTOM_FORM) return Ingredient.CONTENTS_STREAM_CODEC.decode(registryBuf(buf));
        List<ItemStack> stacks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) stacks.add(readItem(buf));
        // one item value per stack read, an empty one included, as Forge 1.20.1's fromNetwork built it: a mod reading values[0] of what it sent (Alchemistry's
        // IngredientStack) found one there. Dropping the empty stacks gave Ingredient.EMPTY, its values[0] failed in the recipe sync and the client was
        // disconnected (ATM9 pack run)
        return Ingredient.fromValues(stacks.stream().map(Ingredient.ItemValue::new));
    }

    // ------------------------------------------------------------------ small signature changes (milestone 2)

    /** {@code Tier.getLevel()} had no successor: the tag of blocks the tier cannot mine drops from (vanilla levels 0 to 4). */
    public static net.minecraft.tags.TagKey<Block> incorrectBlocksForLevel(int level) {
        return switch (Math.max(level, 0)) { // 1.20.1 asked whether the level was below 1, 2 and 3
            case 0 -> net.minecraft.tags.BlockTags.INCORRECT_FOR_WOODEN_TOOL;
            case 1 -> net.minecraft.tags.BlockTags.INCORRECT_FOR_STONE_TOOL;
            case 2 -> net.minecraft.tags.BlockTags.INCORRECT_FOR_IRON_TOOL;
            case 3 -> net.minecraft.tags.BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
            default -> net.minecraft.tags.BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        };
    }

    /** The same for a mod's own tier class, whose {@code getLevel()} answered {@code level}: also the tier's place in Forge's order counts. */
    public static net.minecraft.tags.TagKey<Block> incorrectBlocksForTier(int level, Object tier) {
        return tier instanceof net.minecraft.world.item.Tier own ? TierTags1201.incorrectFor(own, level) : incorrectBlocksForLevel(level);
    }

    /** {@code ResourceLocation.isValidResourceLocation(String)}. */
    public static boolean isValidResourceLocation(String s) {
        return net.minecraft.resources.ResourceLocation.tryParse(s) != null;
    }

    /** {@code SharedConstants.isAllowedChatCharacter(char)} moved to {@code StringUtil}. */
    public static boolean isAllowedChatCharacter(char c) {
        return net.minecraft.util.StringUtil.isAllowedChatCharacter(c);
    }

    /** {@code ItemStack.getUseDuration()}: 1.21.1 asks the user of the item; without one the item's own answer is used (0 when it needs the entity). */
    public static int getUseDuration(ItemStack stack) {
        try {
            return stack.getUseDuration(null);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** {@code ItemStack.getTooltipLines(Player, TooltipFlag)}: the context is the player's level (empty without one). */
    public static List<Component> getTooltipLines(ItemStack stack, Player player, net.minecraft.world.item.TooltipFlag flag) {
        Item.TooltipContext context = player != null ? Item.TooltipContext.of(player.level()) : Item.TooltipContext.EMPTY;
        return stack.getTooltipLines(context, player, flag);
    }

    /** {@code FoodProperties.getEffects()}: effect and probability pairs. */
    public static List<com.mojang.datafixers.util.Pair<net.minecraft.world.effect.MobEffectInstance, Float>> getEffects(net.minecraft.world.food.FoodProperties food) {
        List<com.mojang.datafixers.util.Pair<net.minecraft.world.effect.MobEffectInstance, Float>> out = new ArrayList<>();
        for (net.minecraft.world.food.FoodProperties.PossibleEffect e : food.effects()) out.add(com.mojang.datafixers.util.Pair.of(e.effect(), e.probability()));
        return out;
    }

    /** {@code VertexConsumer.defaultColor(r, g, b, a)} is gone: the colour is remembered per consumer and written by {@code endVertex} for vertices that wrote none ({@link VertexCompat}). */
    public static void defaultColor(com.mojang.blaze3d.vertex.VertexConsumer consumer, int r, int g, int b, int a) {
        VertexCompat.defaultColor(consumer, r, g, b, a);
    }

    public static void unsetDefaultColor(com.mojang.blaze3d.vertex.VertexConsumer consumer) {
        VertexCompat.unsetDefaultColor(consumer);
    }

    private static final class NoFunction {
        static final net.minecraft.commands.CacheableFunction VALUE = new net.minecraft.commands.CacheableFunction(null);
    }

    /**
     * {@code CommandFunction.CacheableFunction.NONE} (1.20.1) is gone in 1.21.1: it was a function without an id. A mod's own recipe
     * serializers use it as the "no function" value and call {@code get} on it later, so reading it must not give null.
     */
    public static net.minecraft.commands.CacheableFunction noCacheableFunction() {
        return NoFunction.VALUE;
    }

    // SpawnPlacements.Type became SpawnPlacementType with its constants in SpawnPlacementTypes
    public static net.minecraft.world.entity.SpawnPlacementType spawnOnGround() {
        return net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND;
    }

    /** {@code SpawnPlacements.Type.valueOf(name)} (a mod reading the placement from its config): the enum constants are the four SpawnPlacementTypes now. */
    public static net.minecraft.world.entity.SpawnPlacementType spawnPlacementValueOf(String name) {
        return switch (name) {
            case "ON_GROUND" -> net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND;
            case "IN_WATER" -> net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER;
            case "IN_LAVA" -> net.minecraft.world.entity.SpawnPlacementTypes.IN_LAVA;
            case "NO_RESTRICTIONS" -> net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS;
            default -> {
                net.minecraft.world.entity.SpawnPlacementType custom = RoundCompat.CUSTOM_PLACEMENTS.get(name);
                if (custom == null) throw new IllegalArgumentException("No enum constant SpawnPlacements.Type." + name);
                yield custom;
            }
        };
    }

    public static net.minecraft.world.entity.SpawnPlacementType spawnInWater() {
        return net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER;
    }

    public static net.minecraft.world.entity.SpawnPlacementType spawnInLava() {
        return net.minecraft.world.entity.SpawnPlacementTypes.IN_LAVA;
    }

    public static net.minecraft.world.entity.SpawnPlacementType spawnNoRestrictions() {
        return net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS;
    }

    /** {@code LivingEntity.getMobType()}: a mod entity's own override, else the entity type tags that replaced {@code MobType}. */
    public static LegacyMobType getMobType(LivingEntity entity) {
        if (entity instanceof LegacyMobTypeSource source) {
            LegacyMobType own = source.getMobType();
            if (own != null) return own;
            return superMobType(entity);
        }
        LegacyMobType asked = org.kylebeep.legacyconnector.v1_20_1.LegacyQueries1201.mobType(entity); // the put-back method, with mods' injections
        return asked != null ? asked : superMobType(entity);
    }

    /**
     * {@code super.getMobType()} in a mod override, and what a mob without one answers (the override itself must not run again): the tags, which hold the
     * game's mobs, then for a legacy mod's mob the game's class it extends, whose {@code getMobType()} it inherited.
     */
    public static LegacyMobType superMobType(LivingEntity entity) {
        net.minecraft.world.entity.EntityType<?> type = entity.getType();
        if (type.is(net.minecraft.tags.EntityTypeTags.UNDEAD)) return LegacyMobType.UNDEAD;
        if (type.is(net.minecraft.tags.EntityTypeTags.ARTHROPOD)) return LegacyMobType.ARTHROPOD;
        if (type.is(net.minecraft.tags.EntityTypeTags.ILLAGER)) return LegacyMobType.ILLAGER;
        if (type.is(net.minecraft.tags.EntityTypeTags.AQUATIC)) return LegacyMobType.WATER;
        return DamageRules1201.inPlace(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(entity.getClass())) ? MobTypes1201.inherited(entity)
                : LegacyMobType.UNDEFINED;
    }

    /** {@code MinecraftServer.getLootData()}. */
    public static LegacyLootData getLootData(net.minecraft.server.MinecraftServer server) {
        return new LegacyLootData(server);
    }

    /**
     * {@code Registry.register} after the registries froze (a mod adding a custom stat or a similar entry in common setup, which 1.20.1 allowed until the game
     * started): the registry is opened for this one entry. Mods are constructed in parallel, so these calls are serialized: two at once wrote the registry's
     * maps together (ConcurrentModificationException) and one could close the registry while the other was still registering.
     */
    @SuppressWarnings("unchecked")
    public static <V, T extends V> T registerLate(net.minecraft.core.Registry<V> registry, ResourceLocation id, T value) {
        // the deferred register whose supplier this is registers the value right after (a second registration fails on 1.21.1)
        if (legacyconnector.v1_20_1.ForgeApi1201.suppliedByDeferredRegister(registry, id)) return value;
        if (registry != null && !(registry instanceof net.minecraft.core.WritableRegistry)) {
            net.minecraft.core.Registry<V> real = writableOf(registry, value);
            if (real == null) {   // data-driven in 1.21.1: the entry becomes a file of the generated data pack
                DataDrivenEntries1201.record(registry.key(), id, () -> value);
                return value;
            }
            registry = real;
        }
        // a legacy Codec registered into a host registry that holds MapCodecs since 1.20.5 (biome sources, chunk generators): the map codec is
        // registered, as on the DeferredRegister path (ForgeApi1201.legacyCodecValue); the caller gets back what it passed
        Object stored = registry == null ? value : legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(registry.key(), value);
        if (stored != value) {
            registerLateValue(registry, id, (V) stored);
            return value;
        }
        return registerLateValue(registry, id, value);
    }

    /** {@code Registry.registerForHolder(registry, id, value)}: the same two of 1.21.1, with a codec as the map codec the registry holds now. */
    public static <T> net.minecraft.core.Holder.Reference<T> registerForHolder(net.minecraft.core.Registry<T> registry, ResourceLocation id, T value) {
        return net.minecraft.core.Registry.registerForHolder(registry, id, legacyconnector.v1_20_1.ForgeApi1201.registryEntry(registry, value));
    }

    public static <T> net.minecraft.core.Holder.Reference<T> registerForHolder(net.minecraft.core.Registry<T> registry, net.minecraft.resources.ResourceKey<T> key, T value) {
        return net.minecraft.core.Registry.registerForHolder(registry, key, legacyconnector.v1_20_1.ForgeApi1201.registryEntry(registry, value));
    }

    /**
     * The registry behind a view the layer hands out for a {@code BuiltInRegistries} field whose type or kind changed (potions, enchantments, painting
     * variants: {@code RoundCompat.defaulted}, {@code HolderCompat.enchantmentRegistry}): a view answers questions, it cannot be registered into. Null when
     * 1.21.1 has no built-in registry of that key.
     */
    @SuppressWarnings("unchecked")
    private static <V> net.minecraft.core.Registry<V> writableOf(net.minecraft.core.Registry<V> view, Object value) {
        if (value instanceof LegacyEnchantment) return (net.minecraft.core.Registry<V>) (net.minecraft.core.Registry<?>) LegacyEnchantments.REGISTRY;
        return (net.minecraft.core.Registry<V>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(view.key().location());
    }

    private static <V, T extends V> T registerLateValue(net.minecraft.core.Registry<V> registry, ResourceLocation id, T value) {
        synchronized (LATE_REGISTRATION) {
            if (legacyconnector.v1_20_1.ForgeApi1201.copyDuplicate(registry, id)) return value;
            // up to 1.20.4 a second registration of an id was logged ("Adding duplicate key") and loading went on; 1.21.1 throws. The first entry stays
            // registered, the caller gets its own value back. A block or item built for the refused entry is left out at the freeze, as 1.20.1 allowed (a mod
            // with its own minecraft:crafter)
            if (registry != null && id != null && registry.containsKey(id)) {
                logDuplicate(registry, id);
                org.kylebeep.legacyconnector.core.ReplacedRegistrations.note(value, registry.get(id));
                return value;
            }
            if (registry instanceof net.minecraft.core.MappedRegistry<V> mapped && mapped.frozen) {
                mapped.frozen = false;
                try {
                    return net.minecraft.core.Registry.register(registry, id, value);
                } finally {
                    mapped.frozen = true;
                }
            }
            return net.minecraft.core.Registry.register(registry, id, value);
        }
    }

    static void logDuplicate(net.minecraft.core.Registry<?> registry, ResourceLocation id) {
        if (DUPLICATES_LOGGED.add(registry.key().location() + " " + id))
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").warn("Adding duplicate key {} to registry {}: kept the first entry, as Minecraft 1.20.1 went on",
                    id, registry.key().location());
    }

    static final Object LATE_REGISTRATION = new Object();
    private static final java.util.Set<String> DUPLICATES_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code LootItemConditionalFunction.simpleBuilder(Function<LootItemCondition[], LootItemFunction>)} (until 1.20.4): 1.20.5 hands the function a
     * {@code List}; a legacy lambda typed with the array then fails with a ClassCastException when the builder is built (inside a loot table load,
     * which stops the server's data pack load). The legacy function gets the array it was written for.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.Builder<?> simpleBuilder(java.util.function.Function legacy) {
        return net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.simpleBuilder(
                (java.util.List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditions) ->
                        (net.minecraft.world.level.storage.loot.functions.LootItemFunction) legacy.apply(
                                conditions.toArray(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0])));
    }

    public static <V, T extends V> T registerLate(net.minecraft.core.Registry<V> registry, String name, T value) {
        return registerLate(registry, ResourceLocation.parse(name), value);
    }

    public static <V, T extends V> T registerLate(net.minecraft.core.Registry<V> registry, net.minecraft.resources.ResourceKey<V> key, T value) {
        return registerLate(registry, key.location(), value);
    }

    /** A 1.20.1 state's values ({@code ImmutableMap}) as the map a 1.21.1 state is built with (custom {@code BlockState}/{@code FluidState} constructors). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap stateValueMap(com.google.common.collect.ImmutableMap values) {
        return values == null ? null : new it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap(values);
    }

    private record StateTable(java.lang.ref.WeakReference<java.util.Map<?, ?>> old, int size, java.util.Map<?, ?> table) {}

    private static volatile StateTable lastStateTable;

    /**
     * {@code StateHolder.populateNeighbours(table)} called by a mod that builds states itself, with a table keyed by 1.20.1's {@code ImmutableMap}s. A 1.21.1
     * state looks its neighbours up by a {@code Reference2ObjectArrayMap}, whose hash code is another one (keys by identity): none was found and the
     * state's own table refused the null. A mod calls this once per state with the same table, so the last converted one is kept.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void populateNeighbours(net.minecraft.world.level.block.state.StateHolder state, java.util.Map table) {
        state.populateNeighbours(stateTable(table));
    }

    static java.util.Map<?, ?> stateTable(java.util.Map<?, ?> table) {
        boolean old = false;
        for (Object key : table.keySet()) {
            old = key instanceof com.google.common.collect.ImmutableMap;
            break;
        }
        if (!old) return table;
        StateTable last = lastStateTable;
        if (last != null && last.old.get() == table && last.size == table.size()) return last.table;
        java.util.Map<Object, Object> out = new java.util.HashMap<>();
        table.forEach((key, state) -> out.put(key instanceof com.google.common.collect.ImmutableMap<?, ?> values ? stateValueMap(values) : key, state));
        lastStateTable = new StateTable(new java.lang.ref.WeakReference<>(table), table.size(), out);
        return out;
    }

    /** The values a 1.21.1 {@code StateDefinition.Factory} is called with, as the {@code ImmutableMap} a 1.20.1 state constructor takes. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.google.common.collect.ImmutableMap immutableStateValues(it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap values) {
        return values == null ? null : com.google.common.collect.ImmutableMap.copyOf((java.util.Map) values);
    }

    /** {@code ExtraCodecs.either(first, second)}: moved to DataFixerUpper ({@code Codec.either}) in 1.21.1. */
    public static <F, S> com.mojang.serialization.Codec<com.mojang.datafixers.util.Either<F, S>> codecEither(com.mojang.serialization.Codec<F> first, com.mojang.serialization.Codec<S> second) {
        return com.mojang.serialization.Codec.either(first, second);
    }

    /** {@code ExtraCodecs.xor(first, second)}: moved to DataFixerUpper ({@code Codec.xor}) in 1.21.1. */
    public static <F, S> com.mojang.serialization.Codec<com.mojang.datafixers.util.Either<F, S>> codecXor(com.mojang.serialization.Codec<F> first, com.mojang.serialization.Codec<S> second) {
        return com.mojang.serialization.Codec.xor(first, second);
    }

    /** {@code ExtraCodecs.withAlternative(primary, alternative)}: moved to DataFixerUpper ({@code Codec.withAlternative}) in 1.21.1. */
    public static <T> com.mojang.serialization.Codec<T> codecWithAlternative(com.mojang.serialization.Codec<T> primary, com.mojang.serialization.Codec<? extends T> alternative) {
        return com.mojang.serialization.Codec.withAlternative(primary, alternative);
    }

    /** {@code ExtraCodecs.withAlternative(primary, alternative, converter)}. */
    public static <T, U> com.mojang.serialization.Codec<T> codecWithAlternative(com.mojang.serialization.Codec<T> primary, com.mojang.serialization.Codec<U> alternative,
            java.util.function.Function<U, T> converter) {
        return com.mojang.serialization.Codec.withAlternative(primary, alternative, converter);
    }

    private static volatile java.lang.reflect.Field propertiesMapColor;

    /**
     * {@code BlockBehaviour.Properties.copy(block)}: 1.21.1's {@code ofLegacyCopy}, which copies what 1.20.1's copy did. {@code ofFullCopy} also takes the
     * source's state predicates (view blocking, suffocating, spawning, redstone conductor), jump factor and loot table: a slab copying snow then has snow's
     * view-blocking test, which reads {@code layers} and fails on every state of the slab while chunks mesh. The copy takes the source's map color function, and in 1.21.1 some
     * vanilla blocks that had a plain color in 1.20.1 read their own {@code waterlogged} state for it (the barrier became waterloggable). On a mod block
     * without that property every state then fails to build ("Cannot get property ... waterlogged"). The copied function is kept; a state it cannot read gets
     * the color of the source's default state, which is what the 1.20.1 copy gave.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.level.block.state.BlockBehaviour.Properties copyProperties(net.minecraft.world.level.block.state.BlockBehaviour source) {
        net.minecraft.world.level.block.state.BlockBehaviour.Properties props = net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofLegacyCopy(source);
        org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.copied(source.properties(), props);
        java.util.function.Function<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.material.MapColor> copied;
        try {
            java.lang.reflect.Field field = propertiesMapColor;
            if (field == null) {
                field = net.minecraft.world.level.block.state.BlockBehaviour.Properties.class.getDeclaredField("mapColor");
                field.setAccessible(true);
                propertiesMapColor = field;
            }
            copied = (java.util.function.Function<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.material.MapColor>) field.get(props);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return props;   // the copy as it is
        }
        if (copied == null || !(source instanceof net.minecraft.world.level.block.Block block)) return props;
        net.minecraft.world.level.material.MapColor fallback;
        try {
            fallback = copied.apply(block.defaultBlockState());
        } catch (RuntimeException e) {
            fallback = net.minecraft.world.level.material.MapColor.NONE;
        }
        net.minecraft.world.level.material.MapColor plain = fallback;
        return props.mapColor(state -> {
            try {
                return copied.apply(state);
            } catch (IllegalArgumentException e) {   // a property of the source block that this block does not have
                return plain;
            }
        });
    }

    private static volatile java.lang.reflect.Field locationBlock;

    /** {@code LocationPredicate.Builder.setBlock(BlockPredicate)}: 1.21.1 takes a builder; the built predicate goes into the builder's block slot. */
    public static net.minecraft.advancements.critereon.LocationPredicate.Builder locationSetBlock(net.minecraft.advancements.critereon.LocationPredicate.Builder builder,
            net.minecraft.advancements.critereon.BlockPredicate predicate) {
        try {
            java.lang.reflect.Field field = locationBlock;
            if (field == null) {
                field = net.minecraft.advancements.critereon.LocationPredicate.Builder.class.getDeclaredField("block");
                field.setAccessible(true);
                locationBlock = field;
            }
            field.set(builder, java.util.Optional.ofNullable(predicate));
            return builder;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot set the block predicate of a location predicate", e);
        }
    }

    /** {@code new AbstractPackResources(name, isBuiltin)} (a mod's pack class calling the 1.20.1 super constructor): the pack's location info. */
    public static net.minecraft.server.packs.PackLocationInfo packLocation(String name, boolean builtin) {
        return new net.minecraft.server.packs.PackLocationInfo(name, net.minecraft.network.chat.Component.literal(name),
                builtin ? net.minecraft.server.packs.repository.PackSource.BUILT_IN : net.minecraft.server.packs.repository.PackSource.DEFAULT, java.util.Optional.empty());
    }

    /** {@code Ingredient.valueFromJson(JsonObject)}: {@code {"item": id}} or {@code {"tag": id}} through the 1.21.1 value codec. */
    public static net.minecraft.world.item.crafting.Ingredient.Value ingredientValueFromJson(com.google.gson.JsonObject json) {
        return net.minecraft.world.item.crafting.Ingredient.Value.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                .getOrThrow(com.google.gson.JsonParseException::new);
    }

    private static volatile java.lang.reflect.Field serializerIds;

    /**
     * {@code EntityDataSerializers.registerSerializer(serializer)} from mod code (usually a static initializer). Forge 1.20.1 added the serializer to the vanilla
     * id map (ids below 256, synced by registration order like vanilla's); NeoForge 1.21.1 throws for any caller outside the class ("must be registered to
     * NeoForgeRegistries.ENTITY_DATA_SERIALIZERS"), which killed the mod's class initialisation. The serializer goes to the same vanilla map Forge used;
     * NeoForge's id lookups ({@code CommonHooks.getSerializerId/getSerializer}) read that map first. A serializer already known is not added twice.
     */
    @SuppressWarnings("unchecked")
    public static void registerEntityDataSerializer(net.minecraft.network.syncher.EntityDataSerializer<?> serializer) {
        if (serializer == null) return;
        try {
            java.lang.reflect.Field field = serializerIds;
            if (field == null) {
                field = net.minecraft.network.syncher.EntityDataSerializers.class.getDeclaredField("SERIALIZERS");
                field.setAccessible(true);
                serializerIds = field;
            }
            var ids = (net.minecraft.util.CrudeIncrementalIntIdentityHashBiMap<net.minecraft.network.syncher.EntityDataSerializer<?>>) field.get(null);
            synchronized (ids) {
                if (ids.getId(serializer) != -1) return;
                if (ids.add(serializer) >= 256) throw new IllegalStateException("Vanilla DataSerializer ID limit exceeded");
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot add a legacy entity data serializer", e);
        }
    }

    /** {@code StructureType.register(name, codec)} (private in vanilla; mods open it with an access transformer): the codec becomes the type's MapCodec. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.level.levelgen.structure.StructureType registerStructureType(String name, com.mojang.serialization.Codec codec) {
        net.minecraft.world.level.levelgen.structure.StructureType type = () -> EntityCompat.toMapCodec(codec);
        return registerLate((net.minecraft.core.Registry) net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_TYPE, name, type);
    }

    /** {@code new DimensionDataStorage(folder, fixer)}: 1.21.1's storage also wants the registries its saved data is read with. */
    public static net.minecraft.world.level.storage.DimensionDataStorage dimensionDataStorage(java.io.File folder, com.mojang.datafixers.DataFixer fixer) {
        return new net.minecraft.world.level.storage.DimensionDataStorage(folder, fixer, legacyconnector.v1_20_1.ForgeApi1201.registries());
    }

    /** {@code DataFixerBuilder.buildUnoptimized()} (Datafixer Upper 6): 8 builds a result holding the fixer; nothing is optimised here either. */
    public static com.mojang.datafixers.DataFixer buildUnoptimized(com.mojang.datafixers.DataFixerBuilder builder) {
        return builder.build().fixer();
    }

    /**
     * {@code DataFixerBuilder.buildOptimized(Executor)} (Datafixer Upper 5, Minecraft 1.19.2 and older; Datafixer Upper 4 of 1.18.2 named it
     * {@code build(Executor)}): 8 builds a result and optimises only the type
     * references named. The fixer works unoptimised (its rules are built on first use), so it is returned as built.
     */
    public static com.mojang.datafixers.DataFixer buildOptimized(com.mojang.datafixers.DataFixerBuilder builder, java.util.concurrent.Executor executor) {
        return builder.build().fixer();
    }

    /**
     * {@code DataFixerBuilder.buildOptimized(types, executor)} (Datafixer Upper 6): 8 builds a result holding the fixer, and its {@code optimize} starts the
     * same background rule optimisation for those types. No set (null: mods that ran with a lazy-DFU mod, which never read it) optimises nothing.
     */
    public static com.mojang.datafixers.DataFixer buildOptimized(com.mojang.datafixers.DataFixerBuilder builder,
            java.util.Set<com.mojang.datafixers.DSL.TypeReference> types, java.util.concurrent.Executor executor) {
        com.mojang.datafixers.DataFixerBuilder.Result result = builder.build();
        if (types != null && !types.isEmpty()) result.optimize(types, executor);
        return result.fixer();
    }

    /** Minecraft 1.20.1's data version. */
    static final int DATA_VERSION_1201 = 3465;

    /**
     * {@code fixer.getSchema(version)}. A version beyond the running game's (the usual {@code Integer.MAX_VALUE - 1}) asks for the newest schema: for a
     * 1.20.1 mod that is 1.20.1's (a mod comparing it with the data versions it knows refused to start on any newer game). Every real version, the
     * current one included, is answered by the game's fixer as is, so data is still upgraded to 1.21.1.
     */
    public static com.mojang.datafixers.schemas.Schema dataFixerSchema(com.mojang.datafixers.DataFixer fixer, int versionKey) {
        int current = net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (versionKey >= com.mojang.datafixers.DataFixUtils.makeKey(current + 1)) versionKey = com.mojang.datafixers.DataFixUtils.makeKey(DATA_VERSION_1201);
        return fixer.getSchema(versionKey);
    }

    /** {@code new ShapedRecipe(id, group, category, width, height, ingredients, result)}: the shape is a pattern object now. */
    public static net.minecraft.world.item.crafting.ShapedRecipePattern pattern(int width, int height, NonNullList<Ingredient> ingredients) {
        // 1.21.1's pattern reads width x height ingredients when it is made; 1.20.1's shaped recipe took any list (a recipe that overrides
        // getIngredients/matches and fills its own list later passed an empty one: Index 0 out of bounds). A short list is padded with empty ingredients.
        if (ingredients.size() < width * height) {
            NonNullList<Ingredient> padded = NonNullList.withSize(width * height, Ingredient.EMPTY);
            for (int i = 0; i < ingredients.size(); i++) padded.set(i, ingredients.get(i));
            ingredients = padded;
        }
        return new net.minecraft.world.item.crafting.ShapedRecipePattern(width, height, ingredients, java.util.Optional.empty());
    }

    public static float intToFloat(int value) {
        return value;
    }

    public static List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditions(net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] array) {
        return java.util.Arrays.asList(array);
    }

    /** {@code new StemBlock(fruit, seed, properties)}: 1.21.1 names the fruit, the attached stem and the seed by key (the fruit block and its attached stem follow vanilla's naming). */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.Block> stemFruitKey(net.minecraft.world.level.block.Block fruit) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(fruit));
    }

    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.Block> stemAttachedKey(net.minecraft.world.level.block.Block fruit) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(fruit);
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, id.withPath("attached_" + id.getPath() + "_stem"));
    }

    /**
     * The seed key a stem is built with. The legacy seed supplier is not asked here: the stem is made while blocks register, and asking it made the seed
     * item early, before the stem it names existed (CoFH's and Undergarden's seeds failed and became plain stand-ins). A bound holder answers with its key;
     * anything else gets melon seeds until {@link #stemSeedLater} sets the real key once items are registered.
     */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item> stemSeedKey(java.util.function.Supplier<?> seed) {
        if (seed instanceof net.minecraft.core.Holder<?> h && h.isBound() && h.unwrapKey().isPresent()
                && h.unwrapKey().get().isFor(net.minecraft.core.registries.Registries.ITEM)) {
            @SuppressWarnings("unchecked")
            net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item> k = (net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item>) h.unwrapKey().get();
            return k;
        }
        return net.minecraft.world.item.Items.MELON_SEEDS.builtInRegistryHolder().key();
    }

    private static final java.util.List<Object[]> STEM_SEEDS = new java.util.ArrayList<>();
    private static boolean stemSeedsHooked;

    /** After a legacy stem (or attached stem) constructor: the seed supplier is asked once items are registered (the end of the item RegisterEvent), and its key set on the stem. */
    public static void stemSeedLater(Object stem, Object seed) {
        if (!(stem instanceof net.minecraft.world.level.block.StemBlock || stem instanceof net.minecraft.world.level.block.AttachedStemBlock)
                || !(seed instanceof java.util.function.Supplier<?>)) return;
        synchronized (STEM_SEEDS) {
            STEM_SEEDS.add(new Object[] {stem, seed});
            if (stemSeedsHooked) return;
            stemSeedsHooked = true;
        }
        try {
            net.neoforged.fml.ModList list = net.neoforged.fml.ModList.get();
            net.neoforged.bus.api.IEventBus bus = list == null ? null
                    : list.getModContainerById("legacyconnector").map(net.neoforged.fml.ModContainer::getEventBus).orElse(null);
            if (bus != null) bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.registries.RegisterEvent.class, e -> {
                if (e.getRegistryKey().equals(net.minecraft.core.registries.Registries.ITEM)) resolveStemSeeds();
            });
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").debug("stem seeds: no mod bus ({})", e.toString());
        }
    }

    static void resolveStemSeeds() {
        java.util.List<Object[]> todo;
        synchronized (STEM_SEEDS) {
            todo = new java.util.ArrayList<>(STEM_SEEDS);
            STEM_SEEDS.clear();
        }
        for (Object[] p : todo) {
            try {
                Object item = ((java.util.function.Supplier<?>) p[1]).get();
                if (!(item instanceof net.minecraft.world.item.Item i)) continue;
                var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getResourceKey(i);
                if (key.isEmpty()) continue;
                java.lang.reflect.Field f = (p[0] instanceof net.minecraft.world.level.block.StemBlock ? net.minecraft.world.level.block.StemBlock.class
                        : net.minecraft.world.level.block.AttachedStemBlock.class).getDeclaredField("seed");
                f.setAccessible(true);
                f.set(p[0], key.get());
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Legacy Connector: the seed of stem {} could not be set ({}); melon seeds stand in",
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) p[0]), e.toString());
            }
        }
    }

    /**
     * {@code BlockEntityType.Builder.build(type)} in a legacy mod: the type before 1.21 had no registry holder, so a mod could build one it never
     * registered (AE2 add-ons build one per crafting block, only for its factory). The type is noted, so an unregistered one is dropped before the
     * registry freezes instead of failing it ("Some intrusive holders were not registered").
     */
    public static net.minecraft.world.level.block.entity.BlockEntityType<?> buildBlockEntityType(
            net.minecraft.world.level.block.entity.BlockEntityType.Builder<?> builder, com.mojang.datafixers.types.Type<?> type) {
        return org.kylebeep.legacyconnector.core.registry.LegacyRegistrar.legacyBuilt(builder.build(type));
    }

    /** {@code SwordItem.getDamage()}: the attack damage the sword was built with, kept as its main hand attack damage modifier in 1.21.1. */
    public static float swordDamage(net.minecraft.world.item.SwordItem sword) {
        return attackDamage(sword);
    }

    /** {@code DiggerItem.getAttackDamage()}: the same, for pickaxes, axes, shovels and hoes. */
    public static float diggerDamage(net.minecraft.world.item.DiggerItem tool) {
        return attackDamage(tool);
    }

    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> SWORD_DAMAGE = OwnMethods1201.own("getDamage", float.class);
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> DIGGER_DAMAGE = OwnMethods1201.own("getAttackDamage", float.class);

    /** {@code sword.getDamage()} of a caller that is not the item's own super call: a mod's sword may answer itself (from its settings, say). */
    public static float askSwordDamage(net.minecraft.world.item.SwordItem sword) {
        var own = SWORD_DAMAGE.get(sword.getClass());
        return own.isPresent() ? (float) OwnMethods1201.invoke(own.get(), sword) : swordDamage(sword);
    }

    /** The same for {@code tool.getAttackDamage()}. */
    public static float askDiggerDamage(net.minecraft.world.item.DiggerItem tool) {
        var own = DIGGER_DAMAGE.get(tool.getClass());
        return own.isPresent() ? (float) OwnMethods1201.invoke(own.get(), tool) : diggerDamage(tool);
    }

    private static float attackDamage(net.minecraft.world.item.Item item) {
        net.minecraft.world.item.component.ItemAttributeModifiers mods = item.components().get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        double sum = 0;
        if (mods != null) {
            for (net.minecraft.world.item.component.ItemAttributeModifiers.Entry e : mods.modifiers()) {
                if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE.unwrapKey().orElseThrow())
                        && e.modifier().operation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE) sum += e.modifier().amount();
            }
        }
        return (float) sum;
    }

    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.Block> stemOfFruitKey(net.minecraft.world.level.block.Block fruit) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(fruit);
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, id.withPath(id.getPath() + "_stem"));
    }

    /** {@code FoodProperties.isFastFood()}: the flag became the eating time (0.8 s for fast food against the default 1.6 s). */
    public static boolean isFastFood(net.minecraft.world.food.FoodProperties food) {
        return food.eatSeconds() < 1.6F;
    }

    private static volatile java.lang.reflect.Method conditionsGetter;

    /** {@code LootItemConditionalFunction.Builder.getConditions()}: protected, returned an array in 1.20.1 and a list in 1.21.1 (read through reflection, the caller is a mod class). */
    public static net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] builderConditions(net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.Builder<?> builder) {
        try {
            java.lang.reflect.Method m = conditionsGetter;
            if (m == null) {
                m = net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.Builder.class.getDeclaredMethod("getConditions");
                m.setAccessible(true);
                conditionsGetter = m;
            }
            @SuppressWarnings("unchecked")
            List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> list = (List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>) m.invoke(builder);
            return list.toArray(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0]);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static volatile java.lang.reflect.Method entryConditionsGetter;

    /**
     * {@code LootPoolEntryContainer.Builder.getConditions()}: protected, an array up to 1.20.1 and a list in 1.21.1 (a mod's own entry builder reads it
     * when it builds the entry: LibX's group, sequence and alternative builders). Read through reflection, the caller is a mod class.
     */
    public static net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] entryBuilderConditions(
            net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder<?> builder) {
        try {
            java.lang.reflect.Method m = entryConditionsGetter;
            if (m == null) {
                m = net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder.class.getDeclaredMethod("getConditions");
                m.setAccessible(true);
                entryConditionsGetter = m;
            }
            @SuppressWarnings("unchecked")
            List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> list = (List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>) m.invoke(builder);
            return list.toArray(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0]);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ dispenser: BlockSource became a record

    public static BlockPos sourcePos(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.getPos() : s.pos();
    }

    public static ServerLevel sourceLevel(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.getLevel() : s.level();
    }

    public static net.minecraft.world.level.block.state.BlockState sourceState(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.getBlockState() : s.state();
    }

    public static net.minecraft.world.level.block.entity.BlockEntity sourceEntity(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.getEntity() : s.blockEntity();
    }

    public static double sourceX(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.x() : s.pos().getX() + 0.5;
    }

    public static double sourceY(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.y() : s.pos().getY() + 0.5;
    }

    public static double sourceZ(net.minecraft.core.dispenser.BlockSource s) {
        return (Object) s instanceof LegacyBlockSource l ? l.z() : s.pos().getZ() + 0.5;
    }

    /** The dispenser of a legacy block source (the record's slot is typed; a mod's source may answer another block entity, which then only the legacy getter sees). */
    public static net.minecraft.world.level.block.entity.DispenserBlockEntity asDispenser(net.minecraft.world.level.block.entity.BlockEntity e) {
        return e instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity d ? d : null;
    }

    // ------------------------------------------------------------------ other signature changes

    /**
     * {@code ItemStack.getAttributeModifiers(slot)}: the layer's put-back of the method ({@link LegacyAttributeSlots}), so legacy mods' injections into it
     * apply to their own calls as on Forge: the stack's modifiers in that slot, {@code ItemAttributeModifierEvent} included.
     */
    public static com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier>
            getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
        return (Object) stack instanceof LegacyAttributeSlots slots ? slots.getAttributeModifiers(slot) : AttributeSlots1201.base(stack, slot);
    }

    /** {@code EnchantedBookItem.getEnchantments(stack)}: the stored enchantments as the list of {@code {id, lvl}} compounds. */
    public static net.minecraft.nbt.ListTag getBookEnchantments(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack); // the stack's own list, as in 1.20.1
        return tag == null ? new net.minecraft.nbt.ListTag() : tag.getList("StoredEnchantments", net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    public static net.minecraft.world.scores.Team getTeam(Entity entity) {
        return entity.getTeam();
    }

    public static <T> void writeId(FriendlyByteBuf buf, net.minecraft.core.IdMap<T> map, T value) {
        RegistryNumbers1201.write(buf, map, value);
    }

    public static <T> T readById(FriendlyByteBuf buf, net.minecraft.core.IdMap<T> map) {
        return RegistryNumbers1201.read(buf, map);
    }

    public static java.util.function.Predicate<ItemStack> asPredicate(Ingredient ingredient) {
        return ingredient;
    }

    private static final class TemptItems {
        static final java.lang.reflect.Field FIELD = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(
                net.minecraft.world.entity.ai.goal.TemptGoal.class, "items");
    }

    /**
     * 1.19.2/1.20.1 {@code goal.items = ingredient}: what tempts the mob from then on (the field holds a {@code Predicate<ItemStack>} in 1.21.1; the
     * ingredient is one). Remembered, so a later read answers the same ingredient.
     */
    public static void setTemptItems(net.minecraft.world.entity.ai.goal.TemptGoal goal, Ingredient ingredient) {
        try {
            TemptItems.FIELD.set(goal, ingredient);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("TemptGoal.items", e);
        }
    }
    private static final java.util.Map<java.util.function.Predicate<?>, Ingredient> TEMPT_INGREDIENTS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * 1.20.1 {@code TemptGoal.items}, an {@link Ingredient} then, a {@code Predicate<ItemStack>} in 1.21.1 (vanilla animals tempt with a lambda over an
     * item tag). A goal built from an ingredient answers it; otherwise the ingredient of every item the predicate accepts (computed once per predicate).
     * A mod that read the field to test an item (what breeds or tempts this animal) failed with a ClassCastException on each vanilla animal.
     */
    @SuppressWarnings("unchecked")
    public static Ingredient temptItems(net.minecraft.world.entity.ai.goal.TemptGoal goal) {
        Object items;
        try {
            items = TemptItems.FIELD.get(goal);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        if (items instanceof Ingredient ingredient) return ingredient;
        if (!(items instanceof java.util.function.Predicate<?> predicate)) return Ingredient.EMPTY;
        java.util.function.Predicate<ItemStack> test = (java.util.function.Predicate<ItemStack>) predicate;
        return TEMPT_INGREDIENTS.computeIfAbsent(predicate, k -> {
            net.minecraft.world.level.ItemLike[] accepted = BuiltInRegistries.ITEM.stream()
                    .filter(item -> item != net.minecraft.world.item.Items.AIR && test.test(new ItemStack(item)))
                    .toArray(net.minecraft.world.level.ItemLike[]::new);
            return accepted.length == 0 ? Ingredient.EMPTY : Ingredient.of(accepted);
        });
    }

    public static net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings setKeepLiquids(
            net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings, boolean keep) {
        return settings.setLiquidSettings(keep ? net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING
                : net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.IGNORE_WATERLOGGING);
    }

    /**
     * What the trigger's own {@code getId()} answers. The method is public by its interface, but its class need not be, and the game called it through the
     * interface: it is opened here. Null, with a warning, when there is none or it fails.
     */
    static ResourceLocation ownTriggerId(net.minecraft.advancements.CriterionTrigger<?> trigger) {
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
        try {
            ResourceLocation id = Round5Compat.triggerId(trigger);
            if (id != null) return id;
            log.warn("Advancement trigger {} of mod {} has no id of its own: it is registered under its class name", trigger.getClass().getName(),
                    org.kylebeep.legacyconnector.core.degraded.FailedCalls.modOf(trigger.getClass()));
        } catch (RuntimeException | LinkageError e) {
            log.warn("Advancement trigger {} of mod {} could not tell its id: it is registered under its class name", trigger.getClass().getName(),
                    org.kylebeep.legacyconnector.core.degraded.FailedCalls.modOf(trigger.getClass()), e);
        }
        return null;
    }

    /**
     * {@code CriteriaTriggers.register(trigger)}: the trigger carried its id ({@code getId()}); 1.21.1 registers by name. The registry may be frozen when a mod
     * registers in common setup, as in {@link #registerLate}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.advancements.CriterionTrigger registerTrigger(net.minecraft.advancements.CriterionTrigger trigger) {
        String name;
        ResourceLocation kept = Round19Compat.TRIGGER_IDS.remove(trigger);   // a vanilla trigger built with its 1.20.1 id
        if (kept != null) name = kept.toString();
        else {
            ResourceLocation own = ownTriggerId(trigger);
            name = own != null ? own.toString() : trigger.getClass().getName().toLowerCase(java.util.Locale.ROOT).replace('.', '_').replace('$', '_');
        }
        net.minecraft.core.Registry registry = BuiltInRegistries.TRIGGER_TYPES;
        // a side-by-side library copy: the native build registers the same ids (maybe later, from its deferred register); the copy keeps its trigger unregistered
        // ModList does not exist yet when a mod registers from Minecraft's bootstrap (a mixin into Bootstrap.bootStrap): no active mod then
        net.neoforged.fml.ModContainer active = net.neoforged.fml.ModList.get() == null ? null : legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
        if (active != null && legacyconnector.v1_20_1.ForgeApi1201.isolated(active)) return trigger;   // its own class: the native one may be another type
        ResourceLocation id = ResourceLocation.parse(name);
        // a replacement of a vanilla trigger (Forge allowed it after removing the vanilla one from CRITERIA): the vanilla trigger stays, as for every
        // registry override (ForgeApi1201.vanillaOverride); the mod's trigger is returned unregistered
        if (legacyconnector.v1_20_1.ForgeApi1201.vanillaOverride(registry, id, trigger)) return trigger;
        return (net.minecraft.advancements.CriterionTrigger) registerLate(registry, id, trigger);
    }

    /**
     * The mixin invoker {@code JigsawPlacement.addPieces(...)} of 1.20.1 (the private recursive piece placer, reached by structures that grow extra jigsaw
     * branches themselves): 1.21.1 added the pool alias lookup and the liquid settings; the 1.20.1 behaviour is no aliases and waterlogging next to water.
     */
    public static void jigsawAddPieces(net.minecraft.world.level.levelgen.RandomState randomState, int maxDepth, boolean useExpansionHack,
            net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates,
            net.minecraft.world.level.LevelHeightAccessor heightAccessor, net.minecraft.util.RandomSource random,
            net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool> pools,
            net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece piece,
            java.util.List<net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece> pieces, net.minecraft.world.phys.shapes.VoxelShape shape) {
        net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement.addPieces(randomState, maxDepth, useExpansionHack, generator, templates, heightAccessor, random,
                pools, piece, pieces, shape, net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup.EMPTY,
                net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
    }

    /**
     * {@code CriteriaTriggers.CRITERIA} (a mixin accessor of YUNG's API and others): the id-to-trigger map is the {@code TRIGGER_TYPES} registry in 1.21.1. A view
     * over it; {@code put} registers late (the registry may be frozen), the rest reads the registry.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    /** {@code CriteriaTriggers.INVENTORY_CHANGED = trigger} (a mod replacing the vanilla trigger): the vanilla trigger stays, see {@link #registerTrigger}. */
    public static void keepInventoryChangedTrigger(net.minecraft.advancements.critereon.InventoryChangeTrigger trigger) {
        keepReplacement(net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED, trigger, "inventory_changed");
    }

    /** {@code CriteriaTriggers.ENCHANTED_ITEM = trigger}: as {@link #keepInventoryChangedTrigger}. */
    public static void keepEnchantedItemTrigger(net.minecraft.advancements.critereon.EnchantedItemTrigger trigger) {
        keepReplacement(net.minecraft.advancements.CriteriaTriggers.ENCHANTED_ITEM, trigger, "enchanted_item");
    }

    /**
     * A mod's replacement of a vanilla trigger written to its {@code CriteriaTriggers} field (1.20.1: every caller then called it, and criteria of that
     * type read their conditions through it): kept, so that criteria of the type bind to it ({@code CriterionLegacyReplacedTrigger1201Mixin}) and the
     * vanilla trigger's calls reach it (the layer's mixin on the trigger). Registered under an id of its own (the vanilla id stays the vanilla trigger's).
     */
    private static void keepReplacement(net.minecraft.advancements.CriterionTrigger<?> vanilla, net.minecraft.advancements.CriterionTrigger<?> trigger, String name) {
        if (trigger == null || trigger == vanilla) return;
        REPLACED_TRIGGERS.put(vanilla, trigger);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "replaced/minecraft/" + name);
        // the mod may have registered it already (CriteriaTriggers.register before the field write): a registry takes a value once
        if (BuiltInRegistries.TRIGGER_TYPES.getKey((net.minecraft.advancements.CriterionTrigger) trigger) == null && !BuiltInRegistries.TRIGGER_TYPES.containsKey(id)) {
            registerLate((net.minecraft.core.Registry) BuiltInRegistries.TRIGGER_TYPES, id, trigger);
        }
    }

    /**
     * The conditions codec of a criterion bound to a kept replacement: a 1.20.1 subclass of a vanilla trigger reads its conditions in its own
     * {@code createInstance(json, player, context)} (the vanilla codec it inherits would drop its own keys); the instance it builds is written with the
     * trigger's codec. Other replacements answer their own codec.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.Codec<?> replacementConditions(net.minecraft.advancements.CriterionTrigger<?> trigger) {
        com.mojang.serialization.Codec own = trigger.codec();
        if (trigger instanceof LegacySimpleCriterionTrigger) return own;
        java.lang.reflect.Method create = null;
        for (Class<?> c = trigger.getClass(); c != null && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : Declared.methods(c)) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("createInstance") && !m.isBridge() && p.length == 3 && p[0] == com.google.gson.JsonObject.class
                        && p[1] == net.minecraft.advancements.critereon.ContextAwarePredicate.class && p[2] == LegacyDeserializationContext.class) {
                    create = m;
                    break;
                }
            }
            if (create != null) break;
        }
        if (create == null) return own;
        create.setAccessible(true);
        final java.lang.reflect.Method createFinal = create;
        ResourceLocation id = BuiltInRegistries.TRIGGER_TYPES.getKey(trigger);
        com.mojang.serialization.Codec<Object> legacy = new com.mojang.serialization.Codec<>() {
            @Override
            public <U> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<Object, U>> decode(com.mojang.serialization.DynamicOps<U> ops, U input) {
                // the mod's predicate reads (ItemPredicate.fromJson, ...) use the ops of this decode, whose registries know the tags being loaded
                com.mojang.serialization.DynamicOps<?> before = CritCompat.CURRENT.get();
                CritCompat.CURRENT.set(ops);
                try {
                    com.google.gson.JsonObject json = CritCompat.asObject(ops.convertTo(com.mojang.serialization.JsonOps.INSTANCE, input));
                    LegacyDeserializationContext context = new LegacyDeserializationContext(id);
                    Object instance = createFinal.invoke(trigger, json, CritCompat.entityFromJson(json, "player", context), context);
                    return com.mojang.serialization.DataResult.success(com.mojang.datafixers.util.Pair.of(instance, ops.empty()));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    Throwable cause = e instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : e;
                    return com.mojang.serialization.DataResult.error(() -> "Cannot read the conditions of replaced trigger " + trigger.getClass().getName() + ": " + cause);
                } finally {
                    CritCompat.CURRENT.set(before);
                    if (before == null) CritCompat.CURRENT.remove();
                }
            }

            @Override
            public <U> com.mojang.serialization.DataResult<U> encode(Object input, com.mojang.serialization.DynamicOps<U> ops, U prefix) {
                return own.encode(input, ops, prefix);
            }
        };
        return legacy;
    }

    /** Vanilla triggers a mod replaced through the {@code CriteriaTriggers} field (1.20.1), to the replacement (a stand-in subclass, see below). */
    private static final java.util.Map<net.minecraft.advancements.CriterionTrigger<?>, net.minecraft.advancements.CriterionTrigger<?>> REPLACED_TRIGGERS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile LegacyEnchantedItemTrigger defaultEnchantedItem;

    /**
     * {@code CriteriaTriggers.ENCHANTED_ITEM = trigger} from a jar that extends the vanilla trigger ({@code SubclassStandIns1201}: its trigger is a
     * {@link LegacyEnchantedItemTrigger}): kept as the replacement of the vanilla trigger, as the field held it in 1.20.1. Criteria of that type read
     * their conditions through it and listen to it, and the vanilla trigger's calls reach it (layer mixins on {@code Criterion} and the trigger).
     */
    public static void keepLegacyEnchantedItemTrigger(LegacyEnchantedItemTrigger trigger) {
        keepReplacement(net.minecraft.advancements.CriteriaTriggers.ENCHANTED_ITEM, trigger, "enchanted_item");
    }

    /**
     * {@code CriteriaTriggers.ENCHANTED_ITEM} read by a jar that extends the vanilla trigger: the kept replacement, else a stand-in that forwards to the
     * vanilla trigger.
     */
    public static LegacyEnchantedItemTrigger legacyEnchantedItemTrigger() {
        net.minecraft.advancements.CriterionTrigger<?> kept = REPLACED_TRIGGERS.get(net.minecraft.advancements.CriteriaTriggers.ENCHANTED_ITEM);
        if (kept instanceof LegacyEnchantedItemTrigger t) return t;
        LegacyEnchantedItemTrigger d = defaultEnchantedItem;
        if (d == null) {
            d = new LegacyEnchantedItemTrigger() {
                @Override
                public void trigger(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.ItemStack stack, int levels) {
                    net.minecraft.advancements.CriteriaTriggers.ENCHANTED_ITEM.trigger(player, stack, levels);
                }
            };
            defaultEnchantedItem = d;
        }
        return d;
    }

    /** The trigger a criterion of {@code trigger}'s type binds to: a kept replacement, else the trigger itself. */
    public static net.minecraft.advancements.CriterionTrigger<?> replacedTrigger(net.minecraft.advancements.CriterionTrigger<?> trigger) {
        net.minecraft.advancements.CriterionTrigger<?> r = REPLACED_TRIGGERS.isEmpty() ? null : REPLACED_TRIGGERS.get(trigger);
        return r != null ? r : trigger;
    }

    private static void keptVanillaTrigger(String name, Object trigger) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("A mod replaces the vanilla advancement trigger minecraft:{} with {}; NeoForge has no registry overrides, the vanilla trigger stays",
                name, trigger == null ? null : trigger.getClass().getName());
    }

    public static java.util.Map<ResourceLocation, net.minecraft.advancements.CriterionTrigger<?>> criteriaTriggerMap() {
        net.minecraft.core.Registry<net.minecraft.advancements.CriterionTrigger<?>> registry = BuiltInRegistries.TRIGGER_TYPES;
        return new java.util.AbstractMap<>() {
            @Override public net.minecraft.advancements.CriterionTrigger<?> put(ResourceLocation key, net.minecraft.advancements.CriterionTrigger<?> value) {
                net.minecraft.advancements.CriterionTrigger<?> old = registry.get(key);
                if (old == null) registerLate((net.minecraft.core.Registry) registry, key, value);
                return old;
            }
            @Override public net.minecraft.advancements.CriterionTrigger<?> get(Object key) {
                return key instanceof ResourceLocation id ? registry.get(id) : null;
            }
            /** Removing a trigger (to replace a vanilla one): registries keep their entries, so the trigger stays; the replacement is refused later. */
            @Override public net.minecraft.advancements.CriterionTrigger<?> remove(Object key) {
                return get(key);
            }
            @Override public boolean containsKey(Object key) {
                return key instanceof ResourceLocation id && org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, id);
            }
            @Override public int size() {
                return registry.size();
            }
            @Override public java.util.Set<java.util.Map.Entry<ResourceLocation, net.minecraft.advancements.CriterionTrigger<?>>> entrySet() {
                java.util.Set<java.util.Map.Entry<ResourceLocation, net.minecraft.advancements.CriterionTrigger<?>>> out = new java.util.LinkedHashSet<>();
                for (java.util.Map.Entry<net.minecraft.resources.ResourceKey<net.minecraft.advancements.CriterionTrigger<?>>, net.minecraft.advancements.CriterionTrigger<?>> e : registry.entrySet())
                    out.add(new java.util.AbstractMap.SimpleImmutableEntry<>(e.getKey().location(), e.getValue()));
                return java.util.Collections.unmodifiableSet(out);
            }
        };
    }

    // ---- cauldron interaction maps (CauldronInteraction.WATER... were Map<Item, CauldronInteraction>, are InteractionMap records now)

    public static java.util.Map<Item, net.minecraft.core.cauldron.CauldronInteraction> cauldronMap(net.minecraft.core.cauldron.CauldronInteraction.InteractionMap map) {
        return map.map();
    }

    /** {@code ItemStack.ATTRIBUTE_MODIFIER_FORMAT}: the format of attribute tooltips (removed in 1.21). */
    private static final class AttributeFormat {
        static final java.text.DecimalFormat VALUE = net.minecraft.Util.make(new java.text.DecimalFormat("#.##"),
                f -> f.setDecimalFormatSymbols(java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)));
    }

    public static java.text.DecimalFormat attributeModifierFormat() {
        return AttributeFormat.VALUE;
    }

    public static net.minecraft.world.level.material.Fluid bucketFluid(net.minecraft.world.item.BucketItem bucket) {
        return bucket.content;
    }

    /** {@code MobEffectInstance.save(CompoundTag)}: writes the effect into the tag and returns it (1.21.1 encodes with a codec). */
    public static CompoundTag saveEffect(net.minecraft.world.effect.MobEffectInstance effect, CompoundTag tag) {
        // the base class's own save(): its codec (a call to effect.save() would reach a subclass bridge for the mod's save(CompoundTag), which calls super.save)
        Tag saved = net.minecraft.world.effect.MobEffectInstance.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, effect).getOrThrow();
        if (saved instanceof CompoundTag c) {
            if ((Object) effect instanceof EffectNbt1201.Details details) details.legacyconnector$written(c);
            tag.merge(c);
        }
        return tag;
    }

    /** {@code MobEffectInstance.load(CompoundTag)}: the 1.20.1 form (numbered from 1, as items and saves hold it) or the one {@link #saveEffect} writes. */
    public static net.minecraft.world.effect.MobEffectInstance loadEffect(CompoundTag tag) {
        net.minecraft.world.effect.MobEffectInstance effect = ItemTagKeys.effect(tag, MigrateContext.provider());
        return (Object) effect instanceof EffectNbt1201.Details details ? details.legacyconnector$read(tag) : effect;
    }

    private static int cauldronMaps;

    /** {@code CauldronInteraction.newInteractionMap()}: a map of a mod's own cauldron kind (1.21.1 names it and keeps it in {@code INTERACTIONS}). */
    public static it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<Item, net.minecraft.core.cauldron.CauldronInteraction> newCauldronMap() {
        return (it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<Item, net.minecraft.core.cauldron.CauldronInteraction>)
                net.minecraft.core.cauldron.CauldronInteraction.newInteractionMap("legacy_connector_" + cauldronMaps++).map();
    }

    // ---- round 2 of the ATM 9 blockers

    /** {@code RandomizableContainerBlockEntity.setLootTable(level, random, pos, id)} (static): now on {@code RandomizableContainer}, with a resource key. */
    public static void setBlockEntityLootTable(net.minecraft.world.level.BlockGetter level, net.minecraft.util.RandomSource random, BlockPos pos, ResourceLocation table) {
        net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, random, pos,
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table));
    }

    /** {@code setLootTable(ResourceLocation, long)} of a loot container block entity: the table key and the seed are set apart now. */
    public static void setLootTable(net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity container, ResourceLocation table, long seed) {
        container.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table));
        container.setLootTableSeed(seed);
    }

    /** {@code DataResult.get()}: the value on the left, the partial result with the error on the right. */
    public static <R> com.mojang.datafixers.util.Either<R, com.mojang.serialization.DataResult.Error<R>> dataResultGet(com.mojang.serialization.DataResult<R> result) {
        var value = result.result();
        if (value.isPresent()) return com.mojang.datafixers.util.Either.left(value.get());
        return com.mojang.datafixers.util.Either.right(result.error().get());
    }

    /** {@code Entity.canChangeDimensions()}: 1.21.1 asks for the two levels; the entity's own is the answer without a destination. */
    public static boolean canChangeDimensions(Entity entity) {
        return entity.canChangeDimensions(entity.level(), entity.level());
    }

    /** {@code EnchantmentHelper.enchantItem(random, stack, level, allowTreasure)}: the enchantments come from the server's registry now. */
    public static ItemStack enchantItem(net.minecraft.util.RandomSource random, ItemStack stack, int level, boolean allowTreasure) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return stack;
        var holders = EnchantCandidates1201.rollable(server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).holders(), allowTreasure);
        return net.minecraft.world.item.enchantment.EnchantmentHelper.enchantItem(random, stack, level, holders);
    }

    /**
     * {@code MethodHandle.invokeExact(CapabilityProvider)} on a handle for {@code CapabilityProvider.serializeCaps()} (AE2's item keys read the stack's capability NBT
     * this way): in 1.20.1 an ItemStack was a CapabilityProvider; here it is not, and it has no persisted capabilities, so the result is null.
     */
    public static net.minecraft.nbt.CompoundTag serializeCapsHandle(java.lang.invoke.MethodHandle handle, Object provider) throws Throwable {
        if (provider instanceof legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityProvider<?> cp) return (net.minecraft.nbt.CompoundTag) handle.invoke(cp);
        return null;
    }
    /** A library mixin accessor {@code getEntityRenderDispatcher()} that is applied to Minecraft: the Minecraft member itself. */
    public static net.minecraft.client.renderer.entity.EntityRenderDispatcher minecraftEntityRenderDispatcher(Object minecraft) {
        return net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher();
    }

    /**
     * The food a living entity gets from a stack, as 1.21.1's final {@code LivingEntity.eat(Level, ItemStack)} asks for it: a 1.20.1 {@code super.eat(level, stack)}
     * goes to the overridable {@code eat(level, stack, food)} of the super class with this food.
     */
    public static net.minecraft.world.food.FoodProperties foodOf(LivingEntity entity, ItemStack stack) {
        return stack.getFoodProperties(entity);
    }

    /** The 1.20.1 value of {@code RealmsPlayerScreen.OPTIONS_BACKGROUND}, which 1.21.1 removed (its realms screens draw the shared menu background). */
    public static final ResourceLocation LEGACY_REALMS_OPTIONS_BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/options_background.png");

    private static volatile ResourceLocation realmsOptionsBackground = LEGACY_REALMS_OPTIONS_BACKGROUND;

    /** {@code RealmsPlayerScreen.OPTIONS_BACKGROUND} read through a mixin accessor: the value last set, else the 1.20.1 one. */
    public static ResourceLocation realmsOptionsBackground() {
        return realmsOptionsBackground;
    }

    /**
     * {@code RealmsPlayerScreen.OPTIONS_BACKGROUND = x} through a mixin accessor (Cumulus applies a menu theme's background and the vanilla value back): kept
     * for reads, but 1.21.1 draws nothing from it, so another background is a loss, counted once on the mod that set it.
     */
    public static void setRealmsOptionsBackground(ResourceLocation texture) {
        realmsOptionsBackground = texture == null ? LEGACY_REALMS_OPTIONS_BACKGROUND : texture;
        if (texture != null && !LEGACY_REALMS_OPTIONS_BACKGROUND.equals(texture))
            org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.MIXIN_DROPPED,
                    texture.getNamespace(), "RealmsPlayerScreen.OPTIONS_BACKGROUND", "1.21.1 realms screens draw the shared menu background; " + texture + " is not shown");
    }

    /** 1.20.1's {@code ConcretePowderBlock.concrete} (the state the powder turns into in water): 1.21.1 keeps the Block, whose default state 1.20.1 stored. */
    public static net.minecraft.world.level.block.state.BlockState concretePowderSolid(net.minecraft.world.level.block.ConcretePowderBlock block) {
        return block.concrete.defaultBlockState();
    }

    /** An item where 1.21.1 takes its registry holder (the {@code LootItem} constructor). */
    public static net.minecraft.core.Holder<net.minecraft.world.item.Item> itemHolder(net.minecraft.world.item.Item item) {
        return item.builtInRegistryHolder();
    }

    // ---- translatable arguments

    /**
     * {@code Component.translatable(key, args...)}: 1.20.1 took any object as an argument and sent it as its string (the JSON serializer wrote
     * {@code String.valueOf(arg)}); 1.21.1 encodes only components, numbers, booleans and strings, and a {@code BlockPos}, an enum or a null in a
     * message makes the packet fail to encode (the client is disconnected). Other arguments become their string here, as 1.20.1 sent them.
     */
    public static net.minecraft.network.chat.MutableComponent translatable(String key, Object... args) {
        return net.minecraft.network.chat.Component.translatable(key, sendableArgs(args));
    }

    public static net.minecraft.network.chat.MutableComponent translatableWithFallback(String key, String fallback, Object... args) {
        return net.minecraft.network.chat.Component.translatableWithFallback(key, fallback, sendableArgs(args));
    }

    static Object[] sendableArgs(Object[] args) {
        if (args == null) return new Object[0];
        Object[] out = null;
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            if (a instanceof net.minecraft.network.chat.Component || a instanceof Number || a instanceof Boolean || a instanceof String) continue;
            if (out == null) out = java.util.Arrays.copyOf(args, args.length, Object[].class); // not the array's own type: a String goes in
            out[i] = String.valueOf(a);
        }
        return out == null ? args : out;
    }

    /**
     * {@code Item.Properties.durability(max)} as 1.20.1 meant it: the maximum damage, and a stack of one. 0 meant "not damageable" (some mods pass it to
     * get the stack size of one); 1.21.1 stores 0 as a max_damage component, which no codec accepts (encoding the item failed: "Value must be
     * positive: 0") and which makes the item count as damageable.
     */
    public static net.minecraft.world.item.Item.Properties durability(net.minecraft.world.item.Item.Properties properties, int max) {
        if (max > 0) return properties.durability(max);
        properties.component(net.minecraft.core.component.DataComponents.MAX_DAMAGE, null);
        properties.component(net.minecraft.core.component.DataComponents.DAMAGE, null);
        return properties.stacksTo(1);
    }

    /** {@code Item.Properties.defaultDurability(max)}: only when the properties have no durability yet ({@link #durability} for 0). */
    public static net.minecraft.world.item.Item.Properties defaultDurability(net.minecraft.world.item.Item.Properties properties, int max) {
        if (hasDurability(properties)) return properties;
        return durability(properties, max);
    }

    private static java.lang.reflect.Field propertiesComponents;

    /** The properties already carry a maximum damage (Forge's {@code maxDamage != 0}); read from their private component builder. */
    static boolean hasDurability(net.minecraft.world.item.Item.Properties properties) {
        try {
            java.lang.reflect.Field f = propertiesComponents;
            if (f == null) {
                f = net.minecraft.world.item.Item.Properties.class.getDeclaredField("components");
                f.setAccessible(true);
                propertiesComponents = f;
            }
            Object builder = f.get(properties);
            if (builder == null) return false;
            Integer max = ((net.minecraft.core.component.DataComponentMap.Builder) builder).build().get(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
            return max != null && max > 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** {@code Scoreboard.getDisplaySlotNames()}: the slot names commands took, in slot order ({@code belowName} is {@code below_name} now). */
    public static String[] displaySlotNames() {
        net.minecraft.world.scores.DisplaySlot[] slots = net.minecraft.world.scores.DisplaySlot.values();
        String[] names = new String[slots.length];
        for (int n = 0; n < slots.length; n++) {
            String name = slots[n].getSerializedName();
            names[n] = name.equals("below_name") ? "belowName" : name;
        }
        return names;
    }

    /** 1.20.1's {@code AnimalPanic(float, Predicate)}: starts for a hurt mob the predicate names (HURT_BY had to be present), where 1.21.1 only takes a damage tag. */
    public static <E extends net.minecraft.world.entity.PathfinderMob> net.minecraft.world.entity.ai.behavior.AnimalPanic<E> animalPanic(float speed,
            java.util.function.Predicate<E> shouldPanic) {
        return new net.minecraft.world.entity.ai.behavior.AnimalPanic<E>(speed) {
            @Override
            protected boolean checkExtraStartConditions(ServerLevel level, E owner) {
                return owner.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.HURT_BY) && shouldPanic.test(owner);
            }
        };
    }

    /** 1.15's {@code noCollision(entity, box, ignored)}: blocks, the world border and every entity in the box that is not in {@code ignored}. */
    public static boolean noCollision(net.minecraft.world.level.LevelAccessor level, Entity entity, net.minecraft.world.phys.AABB box,
            java.util.Set<Entity> ignored) {
        if (!level.noBlockCollision(entity, box)) return false;
        java.util.function.Predicate<Entity> solid = entity == null ? net.minecraft.world.entity.EntitySelector.CAN_BE_COLLIDED_WITH
                : net.minecraft.world.entity.EntitySelector.NO_SPECTATORS.and(entity::canCollideWith);
        for (Entity other : level.getEntities(entity, box.inflate(1.0E-7), solid)) {
            if (!ignored.contains(other)) return false;
        }
        if (entity == null) return true;
        net.minecraft.world.level.border.WorldBorder border = level.getWorldBorder();
        return !border.isInsideCloseToBorder(entity, box) || !net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(border.getCollisionShape(),
                net.minecraft.world.phys.shapes.Shapes.create(box), net.minecraft.world.phys.shapes.BooleanOp.AND);
    }

    /** Forge's {@code potion.isFoil(stack)}: a potion with effects glints, the rule of 1.20.1's potion item. */
    public static boolean potionFoil(net.minecraft.world.item.alchemy.Potion potion, ItemStack stack) {
        return !potion.getEffects().isEmpty();
    }

    /** 1.20.1's {@code preset.possibleBiomes()}. */
    public static java.util.stream.Stream<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> presetBiomes(
            net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList.Preset preset) {
        return preset.usedBiomes();
    }

    /** The faces of a cube that does not say which: all of them. */
    public static java.util.Set<net.minecraft.core.Direction> allFaces() {
        return java.util.EnumSet.allOf(net.minecraft.core.Direction.class);
    }
}
