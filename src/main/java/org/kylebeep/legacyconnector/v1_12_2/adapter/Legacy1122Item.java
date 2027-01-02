package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The modern item for one metadata variant of a 1.12.2 item. */
public class Legacy1122Item extends net.minecraft.world.item.Item implements org.kylebeep.legacyconnector.core.MinedOnClient, CustomUseAction1122, OwnWear1122, org.kylebeep.legacyconnector.util.HeldStackSwap.Hosted, org.kylebeep.legacyconnector.core.CodeNames.Named, org.kylebeep.legacyconnector.core.MobGear.Weighed, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return legacy();
    }

    @Override
    public org.kylebeep.legacyconnector.core.MobGear mcc$gear() {
        return switch (legacy) {
            case legacyconnector.v1_12_2.net.minecraft.item.ItemSword sword -> org.kylebeep.legacyconnector.core.MobGear.sword(sword.getAttackDamage());
            case legacyconnector.v1_12_2.net.minecraft.item.ItemArmor armor -> org.kylebeep.legacyconnector.core.MobGear.armor(armor.damageReduceAmount);
            case legacyconnector.v1_12_2.net.minecraft.item.ItemBow bow -> org.kylebeep.legacyconnector.core.MobGear.BOW;
            case null, default -> org.kylebeep.legacyconnector.core.MobGear.OTHER;
        };
    }

    /** Volatile: a registry override rebinds it ({@link #mcc$rebind}). */
    private volatile Item legacy;
    private final int meta;

    public Legacy1122Item(Item legacy, int meta, Properties properties) {
        super(properties);
        this.legacy = legacy;
        this.meta = meta;
    }

    public Item legacy() {
        return legacy;
    }

    /** A registry override (1.12's ForgeRegistry) put another legacy item where this one's was: this modern item now runs it. */
    public void mcc$rebind(Item replacement) {
        this.legacy = replacement;
        this.callbacks = null;
    }

    public int meta() {
        return meta;
    }

    /** The item's own key; a subtype has an item of its own here, so it is the subtype's (modern lists ask the item, without a stack). */
    @Override
    public String getDescriptionId() {
        return getDescriptionId(new ItemStack(this));
    }

    /**
     * The stack's key as 1.12's getItemStackDisplayName looked it up: getUnlocalizedNameInefficiently (a subtype's own key, an
     * ItemBlock that names itself after its block's namespaced key), so vanilla and native code translating the stack find the mod's text.
     */
    @Override
    public net.minecraft.network.chat.Component mcc$codeName(ItemStack stack) {
        return ItemNames1122.byCode(legacy, stack, meta);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        String key = stackKey(legacy, stack);
        if (key != null) return org.kylebeep.legacyconnector.core.CodeNames.itemKey(this, stack, key);
        return legacy.getUnlocalizedName() + ".name";
    }

    /** The key 1.12 named a stack of {@code legacy} by ({@code getUnlocalizedNameInefficiently} + ".name"), or null when it gives none. */
    static String stackKey(legacyconnector.v1_12_2.net.minecraft.item.Item legacy, ItemStack stack) {
        try {
            var legacyStack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack);
            String name = legacyStack == null || legacyStack.isEmpty() ? null : legacy.getUnlocalizedNameInefficiently(legacyStack);
            return name == null || name.isEmpty() ? null : name + ".name";
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        Component name = ItemNames1122.name(legacy, stack, meta);
        return name != null ? name : super.getName(stack);
    }

    @Override
    public net.minecraft.world.food.FoodProperties getFoodProperties(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        return LegacyFood1122.properties(legacy, stack);
    }

    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        return cb().use ? cb().use(context) : super.useOn(context);
    }

    // ------------------------------------------------------------------ hooks the legacy item overrides (see ItemCallbacks1122)

    private volatile ItemCallbacks1122 callbacks;

    private ItemCallbacks1122 cb() {
        var c = callbacks;
        if (c == null) callbacks = c = new ItemCallbacks1122(legacy);
        return c;
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        return cb().rightClick ? cb().rightClick(level, player, hand) : super.use(level, player, hand);
    }

    @Override
    public net.minecraft.world.InteractionResult onItemUseFirst(ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        return cb().useFirst ? cb().useFirst(context) : super.onItemUseFirst(stack, context);
    }

    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (cb().update) cb().update(stack, level, entity, slot, selected);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity) {
        if (cb().useFinish) return cb().useFinish(stack, level, entity);
        ItemStack eaten = cb().foodEaten ? stack.copy() : null;
        ItemStack out = super.finishUsingItem(stack, level, entity);
        if (eaten != null) cb().foodEaten(eaten, level, entity);
        return out;
    }

    @Override
    public void releaseUsing(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity, int timeLeft) {
        if (cb().stoppedUsing) cb().stoppedUsing(stack, level, entity, timeLeft);
        else super.releaseUsing(stack, level, entity, timeLeft);
    }

    @Override
    public void onUseTick(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity, ItemStack stack, int remaining) {
        if (cb().usingTick) cb().usingTick(stack, entity, remaining);
        else super.onUseTick(level, entity, stack, remaining);
    }

    @Override
    public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        int modern = super.getUseDuration(stack, entity);
        return cb().useDuration ? cb().useDuration(stack, modern) : modern;
    }

    @Override
    public net.minecraft.world.item.UseAnim getUseAnimation(ItemStack stack) {
        var modern = super.getUseAnimation(stack);
        return cb().useAction ? cb().useAction(stack, modern) : modern;
    }

    @Override
    public boolean legacyconnector$customUseAction(ItemStack stack) {
        return cb().useAction && cb().customUseAction(stack);
    }

    /**
     * Shields: 1.12 blocked while an item with the BLOCK use action was raised (Forge's isShield for the shield item); the modern game asks
     * for the shield-block ability, so legacy shields block and wear like vanilla's.
     */
    @Override
    public boolean canPerformAction(ItemStack stack, net.neoforged.neoforge.common.ItemAbility itemAbility) {
        if (itemAbility == net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK) {
            try {
                var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
                if (legacy.isShield(view, null) || legacy.getItemUseAction(view) == legacyconnector.v1_12_2.net.minecraft.item.EnumAction.BLOCK) return true;
            } catch (RuntimeException | LinkageError e) {
                // not a shield
            }
        }
        // fishing rods: the modern hook keeps fishing while its owner holds an item that can cast
        if (itemAbility == net.neoforged.neoforge.common.ItemAbilities.FISHING_ROD_CAST && legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFishingRod) {
            return true;
        }
        // the sweep attack: 1.12.2 asked for an ItemSword in the main hand (attackTargetEntityWithCurrentItem), whatever tool class an item declares
        if (itemAbility == net.neoforged.neoforge.common.ItemAbilities.SWORD_SWEEP) {
            return legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword && !OldCombat189.fights(legacy) || super.canPerformAction(stack, itemAbility);
        }
        // legacy tools as modern tools: the shim's tool classes or a declared Forge tool class answer the matching abilities
        String toolClass = toolClassOf(itemAbility);
        if (toolClass != null && hasToolClass(toolClass, stack)) return true;
        return super.canPerformAction(stack, itemAbility);
    }

    private static String toolClassOf(net.neoforged.neoforge.common.ItemAbility a) {
        if (a == net.neoforged.neoforge.common.ItemAbilities.PICKAXE_DIG) return "pickaxe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.AXE_DIG || a == net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP
                || a == net.neoforged.neoforge.common.ItemAbilities.AXE_SCRAPE || a == net.neoforged.neoforge.common.ItemAbilities.AXE_WAX_OFF) return "axe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DIG || a == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN) return "shovel";
        if (a == net.neoforged.neoforge.common.ItemAbilities.HOE_DIG || a == net.neoforged.neoforge.common.ItemAbilities.HOE_TILL) return "hoe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SWORD_DIG) return "sword";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG || a == net.neoforged.neoforge.common.ItemAbilities.SHEARS_HARVEST) return "shears";
        return null;
    }

    private boolean hasToolClass(String toolClass, ItemStack stack) {
        switch (toolClass) {
            case "pickaxe": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemPickaxe) return true; break;
            case "axe": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemAxe) return true; break;
            case "shovel": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSpade) return true; break;
            case "hoe": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemHoe) return true; break;
            case "sword": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword) return true; break;
            case "shears": if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemShears) return true; break;
            default: break;
        }
        try {
            var classes = legacy.getToolClasses(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack));
            return classes != null && classes.contains(toolClass);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * The armor slot of the item: Forge's getEquipmentSlot(stack), else an ItemArmor's armorType. The modern game puts only items that
     * name their slot into armor slots (by hand, dispenser or /item), so legacy chestplates, leggings and boots could not be worn.
     */
    @Override
    public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot(ItemStack stack) {
        try {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
            var slot = legacy.getEquipmentSlot(view);
            if (slot == null && legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor armor) slot = armor.armorType;
            if (slot != null) {
                return switch (slot) {
                    case MAINHAND -> net.minecraft.world.entity.EquipmentSlot.MAINHAND;
                    case OFFHAND -> net.minecraft.world.entity.EquipmentSlot.OFFHAND;
                    case FEET -> net.minecraft.world.entity.EquipmentSlot.FEET;
                    case LEGS -> net.minecraft.world.entity.EquipmentSlot.LEGS;
                    case CHEST -> net.minecraft.world.entity.EquipmentSlot.CHEST;
                    case HEAD -> net.minecraft.world.entity.EquipmentSlot.HEAD;
                };
            }
        } catch (RuntimeException | LinkageError e) {
            // no slot of its own
        }
        return super.getEquipmentSlot(stack);
    }

    /** 1.12's armor slots asked {@code Item.isValidArmor(stack, slot, entity)}: an item without an armor slot of its own may be worn, an armor piece may refuse. */
    @Override
    public boolean canEquip(ItemStack stack, net.minecraft.world.entity.EquipmentSlot armorType, net.minecraft.world.entity.LivingEntity entity) {
        legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot = switch (armorType) {
            case HEAD -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD;
            case CHEST -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST;
            case LEGS -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.LEGS;
            case FEET -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.FEET;
            default -> null;
        };
        if (slot == null) return super.canEquip(stack, armorType, entity);
        try {
            return legacy.isValidArmor(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack), slot,
                    entity == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            return super.canEquip(stack, armorType, entity);
        }
    }

    /**
     * The item's attribute modifiers per slot (armor points and toughness of armor, attack damage and speed of weapons, mods' own
     * modifiers) from the legacy getAttributeModifiers(slot, stack). Without this every legacy armor gave 0 armor and every weapon
     * hit like a fist.
     */
    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        net.minecraft.world.item.component.ItemAttributeModifiers base = super.getDefaultAttributeModifiers(stack);
        try {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
            var builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
            boolean any = false;
            boolean oldCombat = OldCombat189.fights(legacy);
            boolean hurts = false;
            for (var slot : legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.values()) {
                var map = legacy.getAttributeModifiers(slot, view);
                if (map == null || map.isEmpty()) continue;
                var group = switch (slot) {
                    case MAINHAND -> net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND;
                    case OFFHAND -> net.minecraft.world.entity.EquipmentSlotGroup.OFFHAND;
                    case FEET -> net.minecraft.world.entity.EquipmentSlotGroup.FEET;
                    case LEGS -> net.minecraft.world.entity.EquipmentSlotGroup.LEGS;
                    case CHEST -> net.minecraft.world.entity.EquipmentSlotGroup.CHEST;
                    case HEAD -> net.minecraft.world.entity.EquipmentSlotGroup.HEAD;
                };
                for (var e : map.entries()) {
                    var attribute = legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute.mcc$modernByName(e.getKey());
                    if (attribute == null || e.getValue() == null) continue;
                    var modifier = e.getValue().mcc$modern();
                    // per slot: one modifier id may be used in several slots (armor uses one UUID per slot, swords one for the hand)
                    // the legacy weapon UUIDs are the player's base attack damage / speed modifiers: use the ids the tooltip
                    // recognises, so it shows "base + modifier" (1.6 attack speed, not -2.4) like the legacy one did
                    String raw = modifier.id().getPath();
                    net.minecraft.resources.ResourceLocation modId = raw.endsWith("cb3f55d3-645c-4f38-a497-9c13a33db5cf") ? BASE_ATTACK_DAMAGE_ID
                            : raw.endsWith("fa233e1c-4180-4865-b01b-bcce9785aca3") ? BASE_ATTACK_SPEED_ID
                            : modifier.id().withSuffix("/" + slot.getName());
                    if (oldCombat && modId.equals(BASE_ATTACK_SPEED_ID)) continue; // 1.12.2's class says it, 1.8.9's had none
                    hurts |= modId.equals(BASE_ATTACK_DAMAGE_ID) && modifier.amount() > 0;
                    modifier = new net.minecraft.world.entity.ai.attributes.AttributeModifier(modId, modifier.amount(), modifier.operation());
                    builder.add(attribute, modifier, group);
                    any = true;
                }
            }
            if (oldCombat && hurts && org.kylebeep.legacyconnector.core.LegacyConfig.legacyAttacks()) {
                builder.add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyCombat1710.noCooldown(),
                        net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
            }
            return any ? builder.build() : base;
        } catch (RuntimeException | LinkageError e) {
            return base;
        }
    }

    /** The enchanting table's enchantability: the legacy getItemEnchantability (tool and armor materials, mods' overrides), 0 without it. */
    @Override
    public int getEnchantmentValue(ItemStack stack) {
        try {
            return Math.max(0, legacy.getItemEnchantability(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack)));
        } catch (RuntimeException | LinkageError e) {
            return super.getEnchantmentValue(stack);
        }
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target, net.minecraft.world.entity.LivingEntity attacker) {
        return cb().hit ? cb().hit(stack, target, attacker) : super.hurtEnemy(stack, target, attacker);
    }

    /** Forge's Item.onBlockStartBreak (NeoForge has no such hook; EventBridge1122 calls it from the break event): true cancels the break. */
    public boolean mcc$blockStartBreak(ItemStack stack, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return cb().startBreak && cb().blockStartBreak(stack, pos, player);
    }

    /** Elytra flight for a chest item a legacy library's interface says glides ({@link org.kylebeep.legacyconnector.v1_12_2.bridge.ElytraProviders1122}). */
    @Override
    public boolean canElytraFly(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        return glides(stack, entity, false);
    }

    @Override
    public boolean elytraFlightTick(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, int flightTicks) {
        return glides(stack, entity, false);
    }

    private boolean glides(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, boolean stopping) {
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.ElytraProviders1122.any()) return false;
        try {
            Boolean r = org.kylebeep.legacyconnector.v1_12_2.bridge.ElytraProviders1122.flying(legacy,
                    org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack), ItemCallbacks1122.living(entity), stopping);
            return r != null && r;
        } finally {
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
        }
    }

    /** Forge's Item.onEntitySwing: NeoForge's swing hook calls it with the swinging entity; true cancels the swing. */
    @Override
    public boolean onEntitySwing(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.InteractionHand hand) {
        return cb().swing && cb().entitySwing(stack, entity);
    }

    /** Whether the hook is asked about every replaced stack (it may carry client state over), see HeldStackSwap. */
    @Override
    public boolean legacyconnector$ownReequipHook() {
        return cb().reequip;
    }

    /** Forge's Item.shouldCauseReequipAnimation: whether a changed stack in hand lowers and raises the held item. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return cb().reequip ? cb().reequip(oldStack, newStack, slotChanged) : super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
    }

    /**
     * Forge's Item.shouldCauseBlockBreakReset: whether a held stack that changed while mining starts the block over. Without it any tag change
     * did: tools that write their tag on every swing (Thermal's drill and saw mark themselves active) never broke a block.
     */
    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return cb().breakReset ? cb().breakReset(oldStack, newStack) : super.shouldCauseBlockBreakReset(oldStack, newStack);
    }

    /** Forge's Item.canContinueUsing: whether a held stack that changed while being used goes on being used. */
    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return cb().continueUsing ? cb().continueUsing(oldStack, newStack) : super.canContinueUsing(oldStack, newStack);
    }

    @Override
    public When mcc$minedOnClient() {
        return cb().destroyed ? When.BEFORE_REMOVAL : When.NEVER;
    }

    /** The legacy item has a doesSneakBypassUse of its own. */
    public boolean mcc$ownSneakBypass() {
        return cb().sneakBypass;
    }

    @Override
    public boolean mineBlock(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.LivingEntity entity) {
        return cb().destroyed ? cb().destroyed(stack, level, state, pos, entity) : super.mineBlock(stack, level, state, pos, entity);
    }

    /** Set while the legacy item answers a mining query: a mod's getDestroySpeed asking ForgeHooks.isToolEffective comes back here. */
    private static final ThreadLocal<Boolean> MINING_QUERY = new ThreadLocal<>();

    /**
     * Mining speed: the legacy getDestroySpeed of items that override it and of every legacy tool (ItemTool's Forge rules: the tool
     * classes' blocks at the material's efficiency). Legacy items have no modern Tool component, so tools mined at hand speed.
     */
    @Override
    public float getDestroySpeed(ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        float modern = super.getDestroySpeed(stack, state);
        if (!(cb().destroySpeed || legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemTool) || MINING_QUERY.get() != null) return modern;
        MINING_QUERY.set(Boolean.TRUE);
        try {
            return cb().destroySpeed(stack, state, modern);
        } finally {
            MINING_QUERY.remove();
        }
    }

    /** Drops of blocks that need the right tool (stone, ores): Forge 1.12's harvest rules on the legacy item (see ItemCallbacks1122.correctTool). */
    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        if (MINING_QUERY.get() == null) {
            MINING_QUERY.set(Boolean.TRUE);
            try {
                if (cb().correctTool(stack, state)) return true;
            } finally {
                MINING_QUERY.remove();
            }
        }
        return super.isCorrectToolForDrops(stack, state);
    }

    @Override
    public net.minecraft.world.InteractionResult interactLivingEntity(ItemStack stack, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.LivingEntity target, net.minecraft.world.InteractionHand hand) {
        return cb().interact ? cb().interact(stack, player, target, hand) : super.interactLivingEntity(stack, player, target, hand);
    }

    @Override
    public net.minecraft.network.chat.Component getHighlightTip(ItemStack stack, net.minecraft.network.chat.Component displayName) {
        return cb().highlightTip ? cb().highlightTip(stack, displayName) : super.getHighlightTip(stack, displayName);
    }

    /** The legacy item's own font for this stack (Forge's getFontRenderer), or null for the game's. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer mcc$fontRenderer(ItemStack stack) {
        return cb().fontRenderer ? cb().fontRenderer(stack) : null;
    }

    @Override
    public String getCreatorModId(ItemStack stack) {
        String id = cb().creatorModId ? cb().creatorModId(stack) : null;
        return id != null ? id : super.getCreatorModId(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        boolean modern = super.isFoil(stack);
        return cb().effect ? cb().effect(stack, modern) : modern;
    }

    /** Reading a stack-dependent maximum converts the stack, which reads its damage: nested reads answer the component's value. */
    private static final ThreadLocal<Boolean> READING_MAX = new ThreadLocal<>();

    private boolean stackDurability() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy);
    }

    /** A stack-dependent maximum ({@code Item.getMaxDamage(ItemStack)} of the legacy item): Tinkers' tools read theirs from their stats. */
    @Override
    public int getMaxDamage(ItemStack stack) {
        return maximumOf(legacy, stack, super.getMaxDamage(stack));
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        int modern = super.getMaxStackSize(stack);
        return cb().stackLimit ? cb().stackLimit(stack, modern) : modern;
    }

    @Override
    public int getEntityLifespan(ItemStack stack, net.minecraft.world.level.Level level) {
        int modern = super.getEntityLifespan(stack, level);
        return cb().lifespan ? cb().lifespan(stack, level, modern) : modern;
    }

    /** Whether the damage asked for is wear, not the value the legacy item's own answer is made from. */
    static boolean wears(Item legacy, ItemStack stack) {
        return !org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.storedDamageAsked()
                && (stack.has(net.minecraft.core.component.DataComponents.MAX_DAMAGE) || org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy));
    }

    /** 1.12.2's {@code isItemStackDamageable} for a stack whose maximum only its legacy item knows: the modern item has no durability of its own. */
    static boolean damageable(Item legacy, ItemStack stack) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy) && !stack.has(net.minecraft.core.component.DataComponents.UNBREAKABLE) && stack.getMaxDamage() > 0;
    }

    /**
     * A tool whose maximum only its stack tells never keeps a number beside its damage. One that came out of a 1.7.10 mod's storage did: its damage lay
     * there and the tool looked new. It is the tool's damage again; where the tool was used since, that is the later one and stays.
     */
    static void movedWear(Item legacy, ItemStack stack) {
        var holder = org.kylebeep.legacyconnector.core.data.CompatComponents.LEGACY_META;
        Integer number = holder.isBound() ? stack.get(holder.get()) : null;
        if (number == null || number <= 0 || number == Short.MAX_VALUE || readingMaximum() || !damageable(legacy, stack)) return;
        stack.remove(holder.get());
        if (storedDamage(stack) == 0) storeDamage(stack, number);
    }

    static Boolean wornOut(Item legacy, ItemCallbacks1122 cb, ItemStack stack) {
        boolean perStack = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy);
        if (!perStack && !cb.readDamage && !cb.writeDamage || !wears(legacy, stack)) return null;
        int damage = stack.getDamageValue(), max = stack.getMaxDamage();
        // a stack-dependent maximum is the legacy number itself, any other one is one higher (LegacyDurability)
        return perStack ? max > 0 && damage > max : damage >= max;
    }

    @Override
    public void verifyComponentsAfterLoad(ItemStack stack) {
        super.verifyComponentsAfterLoad(stack);
        movedWear(legacy, stack);
    }

    @Override
    public boolean mcc$damageable(ItemStack stack) {
        return damageable(legacy, stack);
    }

    @Override
    public boolean mcc$oneMore() {
        return !org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy);
    }

    @Override
    public Boolean mcc$wornOut(ItemStack stack) {
        return wornOut(legacy, cb(), stack);
    }

    static boolean readingMaximum() {
        return READING_MAX.get() != null;
    }

    /**
     * The maximum of a stack: the legacy number itself when only the stack has one, else that of an item with a durability of its own ({@code fixed}) whose
     * stacks may answer another one (an upgraded tool): it wears out at theirs.
     */
    static int maximumOf(Item legacy, ItemStack stack, int fixed) {
        if (readingMaximum()) return fixed;
        boolean perStack = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy);
        if (!perStack && (fixed <= 0 || !org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.ownMaxDamage(legacy))) return fixed;
        READING_MAX.set(Boolean.TRUE);
        try {
            int own = legacy.getMaxDamage(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack));
            return own <= 0 ? unbreaking(stack) : perStack ? own : org.kylebeep.legacyconnector.core.LegacyDurability.modern(own);
        } catch (RuntimeException | LinkageError e) {
            return fixed;
        } finally {
            READING_MAX.remove();
        }
    }

    /** The maximum of a stack its legacy item gives none: one it never reaches if it can wear out today, else 0. */
    private static int unbreaking(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.MAX_DAMAGE) ? org.kylebeep.legacyconnector.core.LegacyDurability.UNBREAKING : 0;
    }

    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack, int amount, @org.jetbrains.annotations.Nullable T entity,
            java.util.function.Consumer<net.minecraft.world.item.Item> onBroken) {
        return org.kylebeep.legacyconnector.core.LegacyDurability.wear(stack.getMaxDamage(), super.damageItem(stack, amount, entity, onBroken));
    }

    /** With a stack-dependent maximum the damage is kept as the legacy item set it: 1.12 stored it as it was, the legacy item clamps it itself. */
    @Override
    public int getDamage(ItemStack stack) {
        if (cb().readDamage && !readingMaximum() && wears(legacy, stack)) {
            Integer own = cb().damage(stack);
            if (own != null) return own;
        }
        // while the maximum is read the damage is not cut at it
        if (!stackDurability() && !readingMaximum()) return super.getDamage(stack);
        return storedDamage(stack);
    }

    /** The damage a stack holds, not cut at a maximum. */
    static int storedDamage(ItemStack stack) {
        return Math.max(0, stack.getOrDefault(net.minecraft.core.component.DataComponents.DAMAGE, 0));
    }

    static void storeDamage(ItemStack stack, int damage) {
        if (damage > 0) stack.set(net.minecraft.core.component.DataComponents.DAMAGE, damage);
        else stack.remove(net.minecraft.core.component.DataComponents.DAMAGE);
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        if (cb().writeDamage && wears(legacy, stack) && cb().setDamage(stack, damage)) return;
        if (stackDurability()) storeDamage(stack, damage);
        else super.setDamage(stack, damage);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        Boolean legacyBar = cb().durabilityBar ? cb().durabilityBar(stack) : null;
        return legacyBar != null ? legacyBar : stack.getMaxDamage() != org.kylebeep.legacyconnector.core.LegacyDurability.UNBREAKING && super.isBarVisible(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        Integer w = cb().durability ? cb().barWidth(stack) : null;
        return w != null ? Math.max(0, Math.min(13, w)) : super.getBarWidth(stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        Integer c = cb().durabilityColor ? cb().barColor(stack) : null;
        return c != null ? c : super.getBarColor(stack);
    }

    /** 1.12 container items (Forge, stack-aware): the tool that loses durability, the item that is never used up, the bucket left over. */
    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return cb().hasRemainder(stack);
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return cb().remainder(stack);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        Boolean own = cb().enchantable ? cb().enchantable(stack) : null;
        return own != null ? own : super.isEnchantable(stack);
    }

    @Override
    public void onCraftedBy(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player) {
        super.onCraftedBy(stack, level, player);
        if (cb().created) cb().created(stack, level, player);
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (cb().tooltip) cb().appendHoverText(stack, context, lines, flag);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        return cb().entityItemUpdate ? cb().entityItemUpdate(entity) : super.onEntityItemUpdate(stack, entity);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player) {
        return cb().sneakBypass ? cb().sneakBypass(stack, level, pos, player) : super.doesSneakBypassUse(stack, level, pos, player);
    }

    @Override
    public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player) {
        if (cb().creativeDestroy && player.isCreative() && !cb().creativeDestroy(player.getMainHandItem(), level, pos, player)) return false;
        return super.canAttackBlock(state, level, pos, player);
    }

    /** Furnace fuel: the item's own getItemBurnTime when it gives one (0 = not fuel), else the usual rules (fuel data maps, fuel handlers). */
    @Override
    public int getBurnTime(ItemStack stack, net.minecraft.world.item.crafting.RecipeType<?> recipeType) {
        if (cb().burn) {
            int t = cb().burnTime(stack);
            if (t >= 0) return t;
        }
        int t = super.getBurnTime(stack, recipeType);
        return t > 0 ? t : cb().classBurnTime();
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return cb().bookEnchant ? cb().bookEnchantable(stack, book) : super.isBookEnchantable(stack, book);
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && cb().combinable();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return cb().repair ? cb().repairable(stack, repairCandidate) : super.isValidRepairItem(stack, repairCandidate);
    }

    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.entity.LivingEntity attacker) {
        return cb().disablesShield(stack, shield, entity, attacker);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity) {
        return cb().leftClick ? cb().leftClickEntity(stack, player, entity) : super.onLeftClickEntity(stack, player, entity);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, net.minecraft.world.entity.player.Player player) {
        return cb().dropped ? cb().droppedByPlayer(stack, player) : super.onDroppedByPlayer(stack, player);
    }

    /** The enchanting table offers an enchantment as the item's canApplyAtEnchantingTable says, when the mod answers it itself. */
    @Override
    public boolean isPrimaryItemFor(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        if (cb().enchantTable) {
            Boolean r = cb().enchantingTable(stack, enchantment);
            if (r != null) return r;
        }
        return super.isPrimaryItemFor(stack, enchantment);
    }
}
