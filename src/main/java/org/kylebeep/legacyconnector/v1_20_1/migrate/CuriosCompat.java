package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.CuriosTriggers;
import top.theillusivec4.curios.api.SlotAttribute;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotPredicate;
import top.theillusivec4.curios.api.event.CurioAttributeModifierEvent;
import top.theillusivec4.curios.api.event.CurioCanEquipEvent;
import top.theillusivec4.curios.api.event.CurioCanUnequipEvent;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.data.IEntitiesData;
import top.theillusivec4.curios.api.type.data.ISlotData;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.api.type.util.ICuriosHelper;

/**
 * Curios 5.x (Minecraft 1.20.1) against the installed Curios 9.x (1.21.1), called from the rewritten code of a translated Forge 1.20.1 mod
 * (rows of {@code forward/1.20.1/lib-*.tsv}). The API kept its shape; what changed is {@code LazyOptional} to {@code Optional}, capabilities to
 * the NeoForge keys, attribute modifier UUIDs to {@code ResourceLocation} ids and attribute keys to {@code Holder}s.
 */
public final class CuriosCompat {
    private CuriosCompat() {
    }

    private static Capability<ICuriosItemHandler> inventory;
    private static Capability<ICurio> item;

    /** {@code CuriosCapability.INVENTORY}: the facade key that carries the NeoForge entity capability. */
    public static synchronized Capability<ICuriosItemHandler> inventoryCapability() {
        if (inventory == null) inventory = new Capability<>("curios:inventory", null, CuriosCapability.INVENTORY, null);
        return inventory;
    }

    /** {@code CuriosCapability.ITEM}. */
    public static synchronized Capability<ICurio> itemCapability() {
        if (item == null) item = new Capability<>("curios:item", null, null, CuriosCapability.ITEM);
        return item;
    }

    public static LazyOptional<ICuriosItemHandler> getCuriosInventory(LivingEntity entity) {
        ICuriosItemHandler handler = CuriosApi.getCuriosInventory(entity).orElse(null);
        // 1.20.1 Curios gave every player an inventory and mods call resolve().get() on it (Blood Magic's HUD every frame); 1.21.1 Curios answers none
        // while the entity has no slots yet (a client player before the slots arrive): a player gets an inventory with no slots, as an empty 1.20.1 one
        if (handler == null && entity instanceof net.minecraft.world.entity.player.Player) handler = emptyInventory(entity);
        return LazyOptional.ofNullable(handler);
    }

    /** A Curios inventory without slots: every query answers nothing (empty maps, lists, options; no-op writes), {@code getWearer} the entity. */
    static ICuriosItemHandler emptyInventory(LivingEntity wearer) {
        return (ICuriosItemHandler) java.lang.reflect.Proxy.newProxyInstance(ICuriosItemHandler.class.getClassLoader(), new Class<?>[] {ICuriosItemHandler.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getWearer": return wearer;
                        case "equals": return proxy == args[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        case "toString": return "empty Curios inventory of " + wearer;
                        default: return emptyValue(method.getReturnType());
                    }
                });
    }

    private static Object emptyValue(Class<?> t) {
        if (t == void.class) return null;
        if (t == boolean.class) return false;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0f;
        if (t == double.class) return 0d;
        if (t == short.class) return (short) 0;
        if (t == byte.class) return (byte) 0;
        if (t == char.class) return (char) 0;
        if (t == java.util.Optional.class) return java.util.Optional.empty();
        if (t == Map.class) return Map.of();
        if (Multimap.class.isAssignableFrom(t)) return com.google.common.collect.ImmutableMultimap.of();
        if (t == List.class || t == Collection.class || t == Iterable.class) return List.of();
        if (t == Set.class) return Set.of();
        if (t.isAssignableFrom(net.neoforged.neoforge.items.ItemStackHandler.class)) return new net.neoforged.neoforge.items.ItemStackHandler(0);
        if (t == ItemStack.class) return ItemStack.EMPTY;
        if (!t.isInterface() && !java.lang.reflect.Modifier.isAbstract(t.getModifiers())) {
            try {
                return t.getConstructor().newInstance(); // ListTag, CompoundTag
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    public static LazyOptional<ICurio> getCurio(ItemStack stack) {
        return LazyOptional.ofNullable(CuriosApi.getCurio(stack).orElse(null));
    }

    /** The 1.20.1 per-slot UUID: stable name based UUID of the slot id. */
    public static UUID slotUuid(SlotContext context) {
        return uuid(CuriosApi.getSlotId(context));
    }

    /** A modifier id as the UUID the legacy code expects (and gets back from {@link #id}). */
    public static UUID uuid(ResourceLocation id) {
        return AccessoryModifiers.uuid(id);
    }

    /** The modifier id for a legacy UUID: the one {@code new AttributeModifier(uuid, ...)} gets, so a modifier added as an object is found again by its UUID. */
    public static ResourceLocation id(UUID uuid) {
        return HolderCompat.modifierId(uuid);
    }

    /** The tooltip lines a curio may add to: 1.20.1 handed over a list that takes more, Curios 9 one that may not. */
    public static List<?> mutable(List<?> lines) {
        return new java.util.ArrayList<>(lines);
    }

    /** Multimap keys to {@code Holder<Attribute>} (the legacy code put raw attributes in; Curios' own entries already are holders). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Multimap holderKeys(Multimap legacy) {
        if (legacy == null) return null;
        Multimap out = LinkedHashMultimap.create();
        for (Object o : legacy.entries()) {
            Map.Entry e = (Map.Entry) o;
            Object k = e.getKey();
            out.put(k instanceof Attribute a ? holder(a) : k, e.getValue());
        }
        return out;
    }

    /** Curios keeps slot attributes out of the registry, each with a holder of its own. */
    private static Holder<Attribute> holder(Attribute attribute) {
        return attribute instanceof SlotAttribute slot ? SlotAttribute.getOrCreate(slot.getIdentifier()) : BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
    }

    /** The reverse for what Curios hands to legacy code. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Multimap rawKeys(Multimap modern) {
        if (modern == null) return null;
        Multimap out = LinkedHashMultimap.create();
        for (Object o : modern.entries()) {
            Map.Entry e = (Map.Entry) o;
            Object k = e.getKey();
            out.put(k instanceof Holder<?> h ? h.value() : k, e.getValue());
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Multimap getAttributeModifiers(SlotContext context, UUID uuid, ItemStack stack) {
        return rawKeys(CuriosApi.getAttributeModifiers(context, id(uuid), stack));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addSlotModifier(Multimap legacy, String identifier, UUID uuid, double amount, AttributeModifier.Operation operation) {
        Multimap tmp = LinkedHashMultimap.create();
        CuriosApi.addSlotModifier(tmp, identifier, id(uuid), amount, operation);
        legacy.putAll(rawKeys(tmp));
    }

    // ---- the helper object (CuriosApi.getCuriosHelper()) of 5.x: its methods became static CuriosApi ones

    public static LazyOptional<ICuriosItemHandler> getCuriosHandler(ICuriosHelper helper, LivingEntity entity) {
        return getCuriosInventory(entity);
    }

    public static LazyOptional<net.neoforged.neoforge.items.IItemHandlerModifiable> getEquippedCurios(ICuriosHelper helper, LivingEntity entity) {
        return LazyOptional.ofNullable(CuriosApi.getCuriosInventory(entity).map(ICuriosItemHandler::getEquippedCurios).orElse(null));
    }

    public static void addSlotModifier(ICuriosHelper helper, Multimap legacy, String identifier, UUID uuid, double amount, AttributeModifier.Operation operation) {
        addSlotModifier(legacy, identifier, uuid, amount, operation);
    }

    /** {@code ICuriosItemHandler.getLootingLevel(source, target, base)}: what the worn items add. 9 asks with the loot context. */
    public static int lootingLevel(ICuriosItemHandler handler, DamageSource source, LivingEntity target, int base) {
        return handler.getLootingLevel(killed(source, target));
    }

    /** What the killer's worn items add to the looting level. 5 added it in a {@code LootingLevelEvent} listener; 9 only where a loot table asks. */
    public static int wornLooting(LivingEntity killer, LivingEntity target, DamageSource source, int base) {
        return CuriosApi.getCuriosInventory(killer).map(handler -> lootingLevel(handler, source, target, base)).orElse(0);
    }

    /** The loot context of a kill, or null without a source or off the server. */
    private static LootContext killed(DamageSource source, LivingEntity target) {
        if (source == null || !(target.level() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, target)
                .withParameter(LootContextParams.ORIGIN, target.position()).withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
        return new LootContext.Builder(params).create(java.util.Optional.empty());
    }

    /** {@code DropRulesEvent.getLootingLevel()}: 9 hands out 0. */
    public static int lootingLevel(top.theillusivec4.curios.api.event.DropRulesEvent event) {
        return dropLooting(event.getEntity(), event.getSource());
    }

    /** {@code CurioDropsEvent.getLootingLevel()}: 9 hands out 0. */
    public static int lootingLevel(top.theillusivec4.curios.api.event.CurioDropsEvent event) {
        return dropLooting(event.getEntity(), event.getSource());
    }

    /** The looting level a worn item's {@code getDropRule} is given ({@code CurioDropRules1201}). */
    public static int ruleLooting(SlotContext context, DamageSource source, int given) {
        return given != 0 ? given : dropLooting(context.entity(), source);
    }

    private static int dropLooting(LivingEntity dead, DamageSource source) {
        return legacyconnector.v1_20_1.ForgeApiTail1201.commonHooksLootingLevel(dead, source == null ? null : source.getEntity(), source);
    }

    /** {@code ICurioItem.playRightClickEquipSound(entity, stack)}: the item's own equip sound, for everybody near the wearer. */
    public static void playRightClickEquipSound(ICurioItem item, LivingEntity entity, ItemStack stack) {
        play(entity, item.getEquipSound(new SlotContext("", entity, 0, false, true), stack));
    }

    /** {@code ICurio.playRightClickEquipSound(entity)}. */
    public static void playRightClickEquipSound(ICurio curio, LivingEntity entity) {
        play(entity, curio.getEquipSound(new SlotContext("", entity, 0, false, true)));
    }

    private static void play(LivingEntity entity, ICurio.SoundInfo sound) {
        entity.level().playSound(null, entity.blockPosition(), sound.soundEvent(), entity.getSoundSource(), sound.volume(), sound.pitch());
    }

    // ---- defaults of 5's ICurioItem that asked the item or its stack; 9's ask an empty curio instead. The loader passes a library's types as Object (mc-defaults.tsv)

    /** {@code ICurioItem.onEquipFromUse(context, stack)}. */
    public static void equipFromUse(Object item, Object context, ItemStack stack) {
        playRightClickEquipSound((ICurioItem) item, ((SlotContext) context).entity(), stack);
    }

    /** {@code ICurioItem.getLootingLevel}: the worn stack's looting enchantment. */
    public static int ownLooting(Object item, Object context, LootContext loot, ItemStack stack) {
        return enchantment((SlotContext) context, net.minecraft.world.item.enchantment.Enchantments.LOOTING, stack);
    }

    /** {@code ICurioItem.getFortuneLevel}: the worn stack's fortune enchantment. */
    public static int ownFortune(Object item, Object context, LootContext loot, ItemStack stack) {
        return enchantment((SlotContext) context, net.minecraft.world.item.enchantment.Enchantments.FORTUNE, stack);
    }

    private static int enchantment(SlotContext context, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, ItemStack stack) {
        if (stack.isEmpty()) return 0;
        return context.entity().level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getHolder(key)
                .map(stack::getEnchantmentLevel).orElse(0);
    }

    // ---- arguments of the 1.21.1 hooks the bridge methods hand to the mod's 1.20.1 ones

    public static DamageSource damageSource(LootContext context) {
        return context == null ? null : context.getParamOrNull(LootContextParams.DAMAGE_SOURCE);
    }

    public static LivingEntity looter(LootContext context) {
        return context != null && context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof LivingEntity l ? l : null;
    }

    /** {@code baseLooting}: the looting enchantment of the killer's own gear. */
    public static int baseLooting(LootContext context) {
        return context != null && context.getParamOrNull(LootContextParams.ATTACKING_ENTITY) instanceof LivingEntity killer
                ? legacyconnector.v1_20_1.ForgeApiTail1201.lootingEnchantment(killer) : 0;
    }

    public static int zero(LootContext context) {
        return 0;
    }

    public static String slotId(SlotContext context) {
        return context.identifier();
    }

    public static int slotIndex(SlotContext context) {
        return context.index();
    }

    public static LivingEntity wearer(SlotContext context) {
        return context.entity();
    }

    public static ItemStack curioStack(Object curio) {
        return ((ICurio) curio).getStack();
    }

    // ---- curios attached to a stack as a capability

    /** {@code CuriosApi.createCurioProvider(curio)}: what a mod attaches to a stack or answers from {@code initCapabilities}. */
    public static ICapabilityProvider createCurioProvider(ICurio curio) {
        return new ICapabilityProvider() {
            private final LazyOptional<ICurio> held = LazyOptional.of(() -> curio);

            @Override
            @SuppressWarnings("unchecked")
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                return cap == (Object) itemCapability() ? (LazyOptional<T>) held : LazyOptional.empty();
            }
        };
    }

    /**
     * Curios 5 asked the stack for the capability, so it found what mods attached ({@code AttachCapabilitiesEvent}, {@code initCapabilities}). Curios 9
     * asks NeoForge's item capability: every item answers it with the attached provider (any item can get one through the event).
     */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (var item : BuiltInRegistries.ITEM) {
            event.registerItem(CuriosCapability.ITEM, (stack, context) -> {
                ICapabilityProvider attached = Caps1201.itemProvider(stack);
                ICurio curio = attached == null ? null : attached.getCapability(itemCapability(), null).resolve().orElse(null);
                if (curio instanceof CurioAnimated) animate();
                return curio;
            }, item);
            if (item instanceof CurioItemAnimated) animate();
        }
    }

    // ---- curioAnimate: Curios 5 called it for every worn curio each client tick, Curios 9 has no such call

    private static final Map<Item, CurioItemAnimated> ANIMATED = new ConcurrentHashMap<>();
    private static volatile boolean animating;

    /** {@code CuriosApi.registerCurio(item, curio)}: a curio for an item that is none itself. */
    public static void registerCurio(Item item, ICurioItem curio) {
        CuriosApi.registerCurio(item, curio);
        if (curio instanceof CurioItemAnimated animated) {
            ANIMATED.put(item, animated);
            animate();
        }
    }

    /** Starts the client tick listener, only once a mod has a curio that wants it. */
    private static synchronized void animate() {
        if (animating) return;
        animating = true;
        if (FMLEnvironment.dist.isClient()) NeoForge.EVENT_BUS.addListener(CuriosCompat::onEntityTick);
    }

    private static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || !entity.level().isClientSide) return;
        CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> inventory.getCurios().forEach((slot, handler) -> {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack stack = handler.getStacks().getStackInSlot(i);
                if (stack.isEmpty()) continue;
                CurioItemAnimated item = stack.getItem() instanceof CurioItemAnimated own ? own : ANIMATED.get(stack.getItem());
                if (item != null) item.curioAnimate(slot, i, entity, stack);
                else if (CuriosApi.getCurio(stack).orElse(null) instanceof CurioAnimated curio) curio.curioAnimate(slot, i, entity);
            }
        }));
    }

    // ---- data generators and triggers

    public static JsonObject serializeSlot(ISlotData data) {
        return data.serialize(MigrateContext.provider());
    }

    public static JsonObject serializeEntities(IEntitiesData data) {
        return data.serialize(MigrateContext.provider());
    }

    public static CriterionTriggerInstance buildTrigger(CuriosTriggers.EquipBuilder builder) {
        return builder.build().triggerInstance();
    }

    public static CriterionTriggerInstance equipTrigger(ItemPredicate.Builder item) {
        return CuriosTriggers.equip().withItem(item).build().triggerInstance();
    }

    public static CriterionTriggerInstance equipTrigger(ItemPredicate.Builder item, LocationPredicate.Builder location) {
        return CuriosTriggers.equip().withItem(item).withLocation(location).build().triggerInstance();
    }

    // ---- modifiers named by UUID

    public static void addModifier(ItemStack stack, Attribute attribute, String name, UUID uuid, double amount, AttributeModifier.Operation operation, String slot) {
        CuriosApi.addModifier(stack, holder(attribute), idOrNew(uuid), amount, operation, slot);
    }

    public static void addModifier(ICuriosHelper helper, ItemStack stack, Attribute attribute, String name, UUID uuid, double amount,
            AttributeModifier.Operation operation, String slot) {
        addModifier(stack, attribute, name, uuid, amount, operation, slot);
    }

    public static void addSlotModifier(ItemStack stack, String identifier, String name, UUID uuid, double amount, AttributeModifier.Operation operation, String slot) {
        CuriosApi.addSlotModifier(stack, identifier, idOrNew(uuid), amount, operation, slot);
    }

    public static void addSlotModifier(ICuriosHelper helper, ItemStack stack, String identifier, String name, UUID uuid, double amount,
            AttributeModifier.Operation operation, String slot) {
        addSlotModifier(stack, identifier, name, uuid, amount, operation, slot);
    }

    /** Curios 5 let a mod leave the UUID out and made one up when it read the stack. */
    private static ResourceLocation idOrNew(UUID uuid) {
        return id(uuid == null ? UUID.randomUUID() : uuid);
    }

    public static LazyOptional<ICurio> getCurio(ICuriosHelper helper, ItemStack stack) {
        return getCurio(stack);
    }

    @SuppressWarnings("rawtypes")
    public static Multimap getAttributeModifiers(ICuriosHelper helper, SlotContext context, UUID uuid, ItemStack stack) {
        return getAttributeModifiers(context, uuid, stack);
    }

    @SuppressWarnings("rawtypes")
    public static Multimap getAttributeModifiers(ICuriosHelper helper, String identifier, ItemStack stack) {
        SlotContext context = new SlotContext(identifier, null, 0, false, true);
        return getAttributeModifiers(context, slotUuid(context), stack);
    }

    public static SlotAttribute slotAttribute(String identifier) {
        return (SlotAttribute) SlotAttribute.getOrCreate(identifier).value();
    }

    public static void addTransientSlotModifier(ICuriosItemHandler handler, String slot, UUID uuid, String name, double amount, AttributeModifier.Operation operation) {
        handler.addTransientSlotModifier(slot, id(uuid), amount, operation);
    }

    public static void addPermanentSlotModifier(ICuriosItemHandler handler, String slot, UUID uuid, String name, double amount, AttributeModifier.Operation operation) {
        handler.addPermanentSlotModifier(slot, id(uuid), amount, operation);
    }

    public static void removeSlotModifier(ICuriosItemHandler handler, String slot, UUID uuid) {
        handler.removeSlotModifier(slot, id(uuid));
    }

    /** Curios 9 applies the bonus itself when loot is rolled. */
    public static int lootingBonus(ICuriosItemHandler handler) {
        return 0;
    }

    public static void removeModifier(ICurioStacksHandler handler, UUID uuid) {
        handler.removeModifier(id(uuid));
    }

    /** {@code ICurioStacksHandler.getModifiers()}: keyed by UUID in 1.20.1. */
    @SuppressWarnings("rawtypes")
    public static Map stackModifiers(ICurioStacksHandler handler) {
        Map<UUID, AttributeModifier> out = new LinkedHashMap<>();
        handler.getModifiers().forEach((id, modifier) -> out.put(uuid(id), modifier));
        return out;
    }

    public static CompoundTag serializeStacks(IDynamicStackHandler handler) {
        return handler.serializeNBT(MigrateContext.provider());
    }

    public static void deserializeStacks(IDynamicStackHandler handler, CompoundTag tag) {
        handler.deserializeNBT(MigrateContext.provider(), tag);
    }

    // ---- events

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static CurioAttributeModifierEvent newAttributeEvent(ItemStack stack, SlotContext context, UUID uuid, Multimap modifiers) {
        return new CurioAttributeModifierEvent(stack, context, id(uuid), holderKeys(modifiers));
    }

    @SuppressWarnings("rawtypes")
    public static Multimap eventModifiers(CurioAttributeModifierEvent event) {
        return rawKeys(event.getModifiers());
    }

    @SuppressWarnings("rawtypes")
    public static Multimap eventOriginalModifiers(CurioAttributeModifierEvent event) {
        return rawKeys(event.getOriginalModifiers());
    }

    public static boolean eventAddModifier(CurioAttributeModifierEvent event, Attribute attribute, AttributeModifier modifier) {
        return event.addModifier(holder(attribute), modifier);
    }

    public static boolean eventRemoveModifier(CurioAttributeModifierEvent event, Attribute attribute, AttributeModifier modifier) {
        return event.removeModifier(holder(attribute), modifier);
    }

    @SuppressWarnings("rawtypes")
    public static Collection eventRemoveAttribute(CurioAttributeModifierEvent event, Attribute attribute) {
        return event.removeAttribute(holder(attribute));
    }

    public static UUID eventUuid(CurioAttributeModifierEvent event) {
        return uuid(event.getId());
    }

    /** {@code CurioEquipEvent.setResult}: the event is {@code CurioCanEquipEvent} now and carries a {@code TriState}. */
    public static void setResult(CurioCanEquipEvent event, Event$Result result) {
        event.setEquipResult(triState(result));
    }

    public static Event$Result getResult(CurioCanEquipEvent event) {
        return result(event.getEquipResult());
    }

    public static void setResult(CurioCanUnequipEvent event, Event$Result result) {
        event.setUnequipResult(triState(result));
    }

    public static Event$Result getResult(CurioCanUnequipEvent event) {
        return result(event.getUnequipResult());
    }

    static TriState triState(Event$Result result) {
        return result == Event$Result.ALLOW ? TriState.TRUE : result == Event$Result.DENY ? TriState.FALSE : TriState.DEFAULT;
    }

    static Event$Result result(TriState state) {
        return state == TriState.TRUE ? Event$Result.ALLOW : state == TriState.FALSE ? Event$Result.DENY : Event$Result.DEFAULT;
    }

    // ---- slot predicates (advancement triggers)

    public static SlotPredicate anySlot() {
        return new SlotPredicate(List.of(), MinMaxBounds.Ints.ANY);
    }

    public static SlotPredicate slotPredicate(Set<String> slots, MinMaxBounds.Ints index) {
        return new SlotPredicate(List.copyOf(slots), index);
    }

    public static SlotPredicate slotPredicateFromJson(JsonElement json) {
        return json == null || json.isJsonNull() ? anySlot() : SlotPredicate.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    public static JsonElement slotPredicateToJson(SlotPredicate predicate) {
        return SlotPredicate.CODEC.encodeStart(JsonOps.INSTANCE, predicate).getOrThrow();
    }
}
