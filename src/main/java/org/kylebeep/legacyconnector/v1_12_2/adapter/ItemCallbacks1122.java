package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * The item hooks a 1.12.2 item overrides, forwarded from its modern item (plain items and block items alike). Which hooks the mod
 * overrides is looked up once per item; the others keep the modern behaviour. Stacks are passed as live views, flushed after each call.
 */
public final class ItemCallbacks1122 {
    private final Item legacy;
    final boolean rightClick;
    final boolean use;
    final boolean useFirst;
    final boolean update;
    final boolean useFinish;
    final boolean foodEaten;
    final boolean stoppedUsing;
    final boolean usingTick;
    final boolean useDuration;
    final boolean useAction;
    final boolean hit;
    final boolean swing;
    final boolean reequip;
    final boolean destroyed;
    final boolean destroySpeed;
    final boolean interact;
    final boolean effect;
    final boolean durabilityBar;
    final boolean durability;
    final boolean durabilityColor;
    final boolean created;
    final boolean tooltip;
    final boolean entityItemUpdate;
    final boolean sneakBypass;
    final boolean creativeDestroy;
    final boolean startBreak;
    final boolean breakReset;
    final boolean continueUsing;
    final boolean burn;
    final boolean repair;
    final boolean leftClick;
    final boolean dropped;
    final boolean enchantTable;
    final boolean bookEnchant;
    final boolean enchantable;
    final boolean highlightTip;
    final boolean creatorModId;
    final boolean fontRenderer;
    final boolean placeOnSide;
    final boolean stackLimit;
    final boolean lifespan;
    final boolean readDamage;
    final boolean writeDamage;
    /** An item of a 1.8 mod: there {@code InventoryPlayer.decrementAnimations} ticked the main inventory only; 1.9 brought the armour and the offhand. */
    boolean mainSlotsOnly;
    private int failures;

    ItemCallbacks1122(Item legacy) {
        this.legacy = legacy;
        mainSlotsOnly = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(legacy.getClass()).startsWith("1.8");
        Class<?> S = ItemStack.class, W = World.class, P = EntityPlayer.class, L = EntityLivingBase.class, H = EnumHand.class, F = EnumFacing.class,
                B = BlockPos.class, f = float.class;
        rightClick = o("onItemRightClick", W, P, H);
        Class<?> T = legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.class;
        tooltip = o("addInformation", S, W, java.util.List.class, T) || legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock ib
                && ib.getBlock() != null && Legacy1122Block.overrides(ib.getBlock(), "addInformation", S, W, java.util.List.class, T);
        use = o("onItemUse", P, W, B, H, F, f, f, f) || o("placeBlockAt", S, P, W, B, F, f, f, f, IBlockState.class);
        useFirst = o("onItemUseFirst", P, W, B, F, f, f, f, H);
        update = o("onUpdate", S, W, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, int.class, boolean.class);
        // food is eaten through its modern food component; only a mod's own onItemUseFinish replaces that, not the one the shim's ItemFood has for super calls
        useFinish = legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood
                ? LegacyOverrideLookup1122.overridesBeforeConnectorBase(legacy.getClass(), "onItemUseFinish", S, W, L) : o("onItemUseFinish", S, W, L);
        foodEaten = o("onFoodEaten", S, W, P);
        stoppedUsing = o("onPlayerStoppedUsing", S, W, L, int.class);
        usingTick = o("onUsingTick", S, L, int.class);
        useDuration = o("getMaxItemUseDuration", S);
        useAction = o("getItemUseAction", S);
        hit = o("hitEntity", S, L, L);
        swing = o("onEntitySwing", L, S);
        reequip = o("shouldCauseReequipAnimation", S, S, boolean.class);
        destroyed = o("onBlockDestroyed", S, W, IBlockState.class, B, L);
        destroySpeed = o("getDestroySpeed", S, IBlockState.class);
        interact = o("itemInteractionForEntity", S, P, L, H);
        effect = o("hasEffect", S);
        // an item with subtypes that also has a maximum damage (Galacticraft's canisters: damage = how empty) is not a modern damageable item, so
        // its modern stacks draw no bar by themselves; 1.12's defaults (damage / max damage) answer through the legacy methods
        // so does an item that answers its damage or maximum per stack and leaves the bar to 1.12's defaults, which ask those methods
        boolean damageBar = legacy.getHasSubtypes() && legacy.getMaxDamage() > 0 || o("isDamaged", S) || o("getDamage", S) || o("getMaxDamage", S);
        durabilityBar = damageBar || o("showDurabilityBar", S);
        // an item that decides itself when the bar shows (showDurabilityBar) may keep its damage elsewhere (a maximum per stack, a tag), so it
        // may have no modern max damage to size the bar from: the width is 1.12's getDurabilityForDisplay (default: damage / max damage of the stack)
        durability = durabilityBar || o("getDurabilityForDisplay", S);
        // 1.12 colours the bar from getDurabilityForDisplay; an item that answers that itself (charge) has no modern max damage to colour from
        durabilityColor = durabilityBar || durability || o("getRGBDurabilityForDisplay", S);
        created = o("onCreated", S, W, P);
        entityItemUpdate = o("onEntityItemUpdate", legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class);
        sneakBypass = o("doesSneakBypassUse", S, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, B, P);
        creativeDestroy = o("canDestroyBlockInCreative", W, B, S, P) || legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword;
        startBreak = o("onBlockStartBreak", S, B, P);
        breakReset = o("shouldCauseBlockBreakReset", S, S);
        continueUsing = o("canContinueUsing", S, S);
        burn = o("getItemBurnTime", S);
        repair = o("getIsRepairable", S, S);
        leftClick = o("onLeftClickEntity", S, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        dropped = o("onDroppedByPlayer", S, P);
        enchantTable = o("canApplyAtEnchantingTable", S, legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class);
        bookEnchant = o("isBookEnchantable", S, S);
        enchantable = o("isEnchantable", S);
        highlightTip = o("getHighlightTip", S, String.class);
        creatorModId = o("getCreatorModId", S);
        fontRenderer = o("getFontRenderer", S);
        stackLimit = o("getItemStackLimit", S);
        lifespan = o("getEntityLifespan", S, W);
        readDamage = o("getDamage", S);
        writeDamage = o("setDamage", S, int.class);
        placeOnSide = legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock && o("canPlaceBlockOnSide", W, B, F, P, S);
    }

    /**
     * Forge's ItemBlock.canPlaceBlockOnSide: 1.12's PlayerControllerMP asked it before the item was used on a block and refused the click
     * when it said no (slab and layer items that stack into a block, items that may only go on some faces).
     */
    boolean placeOnSide(UseOnContext context) {
        EntityPlayer p = player(context.getPlayer());
        if (p == null) return true;
        try {
            return ((legacyconnector.v1_12_2.net.minecraft.item.ItemBlock) legacy).canPlaceBlockOnSide(world(context.getLevel()), BlockPos.mcc$of(context.getClickedPos()),
                    EnumFacing.mcc$of(context.getClickedFace()), p, Stacks1122.fromModern(context.getItemInHand()));
        } catch (RuntimeException | LinkageError e) {
            failure("canPlaceBlockOnSide", e);
            return true;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** Forge's Item.getFontRenderer: the stack's own font for its tooltip and count (null: the game's). */
    legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer fontRenderer(net.minecraft.world.item.ItemStack stack) {
        try {
            return legacy.getFontRenderer(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            failure("getFontRenderer", e);
            return null;
        }
    }

    /** Forge's Item.getHighlightTip: the name shown above the hotbar when the stack is selected (the modern name, kept with its style, when unchanged). */
    net.minecraft.network.chat.Component highlightTip(net.minecraft.world.item.ItemStack stack, net.minecraft.network.chat.Component shown) {
        try {
            String name = shown.getString();
            String tip = legacy.getHighlightTip(Stacks1122.fromModern(stack), name);
            return tip == null || tip.equals(name) ? shown : net.minecraft.network.chat.Component.literal(tip);
        } catch (RuntimeException | LinkageError e) {
            failure("getHighlightTip", e);
            return shown;
        }
    }

    /** Forge's Item.getCreatorModId: the mod named as the stack's maker (in tooltips and JEI); null keeps the registry namespace. */
    String creatorModId(net.minecraft.world.item.ItemStack stack) {
        try {
            String id = legacy.getCreatorModId(Stacks1122.fromModern(stack));
            // the mod's id as the mod writes it (capitals) is not the one the game's list of mods has
            return id == null || id.isEmpty() ? null : org.kylebeep.legacyconnector.core.CreatorMods.modern(id,
                    org.kylebeep.legacyconnector.v1_12_2.UnitIds1122::modernModId, mod -> org.kylebeep.legacyconnector.core.LegacyMods.find(mod) != null);
        } catch (RuntimeException | LinkageError e) {
            failure("getCreatorModId", e);
            return null;
        }
    }

    /** Forge's Item.getItemBurnTime: the item's own furnace burn time, -1 for the usual rules (fuel data maps, fuel handlers). */
    int burnTime(net.minecraft.world.item.ItemStack stack) {
        try {
            return legacy.getItemBurnTime(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            failure("getItemBurnTime", e);
            return -1;
        }
    }

    /** Whether two damaged ones make a better one in the crafting grid: the mod's {@code isRepairable} ({@code setNoRepair}, electric tools). */
    boolean combinable() {
        try {
            return legacy.isRepairable();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * What {@code TileEntityFurnace.getItemBurnTime} answered by class and material, for an item no data map or tag names: any block of wood, wooden
     * tools, bows, fishing rods and boats. 0 when it is no fuel (the fuel handlers are asked next).
     */
    int classBurnTime() {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock block) {
            try {
                return block.getBlock() != null && block.getBlock().getDefaultState().getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WOOD ? 300 : 0;
            } catch (RuntimeException | LinkageError e) {
                failure("getMaterial", e);
                return 0;
            }
        }
        String material = legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemTool tool ? tool.getToolMaterialName()
                : legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword sword ? sword.getToolMaterialName()
                : legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemHoe hoe ? hoe.getMaterialName() : null;
        if (material != null) return "WOOD".equals(material) ? 200 : 0;
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow || legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFishingRod) return 300;
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBoat ? 400 : 0;
    }

    /** The anvil repairs the item with what its getIsRepairable accepts (its tool or armor material's repair item, a mod's own rule). */
    /** Forge's Item.isBookEnchantable: the anvil asks the item whether the book may be applied. */
    /** {@code Item.isEnchantable}, for items that override it: whether the enchanting table takes the stack (a wand that never wears); null when the item failed. */
    Boolean enchantable(net.minecraft.world.item.ItemStack stack) {
        try {
            return legacy.isEnchantable(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            failure("isEnchantable", e);
            return null;
        }
    }

    boolean bookEnchantable(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack book) {
        try {
            return legacy.isBookEnchantable(Stacks1122.fromModern(stack), Stacks1122.fromModern(book));
        } catch (RuntimeException | LinkageError e) {
            failure("isBookEnchantable", e);
            return true;
        }
    }

    /** Forge's Item.canDisableShield (an axe by default): whether a blow with the item knocks the target's shield down for a while. */
    boolean disablesShield(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack shield, net.minecraft.world.entity.LivingEntity holder,
            net.minecraft.world.entity.LivingEntity attacker) {
        try {
            return legacy.canDisableShield(Stacks1122.fromModern(stack), Stacks1122.fromModern(shield),
                    EntityBridge1122.wrap(holder) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase h ? h : null,
                    EntityBridge1122.wrap(attacker) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase a ? a : null);
        } catch (RuntimeException | LinkageError e) {
            failure("canDisableShield", e);
            return legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemAxe;
        }
    }

    boolean repairable(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack candidate) {
        try {
            return legacy.getIsRepairable(Stacks1122.fromModern(stack), Stacks1122.fromModern(candidate));
        } catch (RuntimeException | LinkageError e) {
            failure("getIsRepairable", e);
            return false;
        }
    }

    /** Forge's Item.onLeftClickEntity: true cancels the attack. */
    boolean leftClickEntity(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity target) {
        try {
            var p = player(player);
            var t = EntityBridge1122.wrap(target);
            return p != null && t != null && legacy.onLeftClickEntity(Stacks1122.view(stack), p, t);
        } catch (RuntimeException | LinkageError e) {
            failure("onLeftClickEntity", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** Forge's Item.onDroppedByPlayer: false keeps the item in the inventory (asked on the server, as in 1.12). */
    boolean droppedByPlayer(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player) {
        if (player.level().isClientSide()) return true;
        try {
            var p = player(player);
            return p == null || legacy.onDroppedByPlayer(Stacks1122.view(stack), p);
        } catch (RuntimeException | LinkageError e) {
            failure("onDroppedByPlayer", e);
            return true;
        } finally {
            Stacks1122.flushViews();
        }
    }

    private static volatile java.util.Map<net.minecraft.resources.ResourceLocation, legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment> legacyEnchantments;

    /** The 1.12 enchantment behind a modern one (vanilla ids, mods' ids as {@code Enchantments1122} registers them), or null. */
    public static legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment legacyEnchantment(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        var key = holder.unwrapKey().orElse(null);
        if (key == null) return null;
        var map = legacyEnchantments;
        if (map == null || !map.containsKey(key.location()) && map.size() < legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY.getKeys().size()) {
            java.util.Map<net.minecraft.resources.ResourceLocation, legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment> built = new java.util.HashMap<>();
            for (var name : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY.getKeys()) {
                var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.modernId(name);
                var e = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY.getObject(name);
                if (id != null && e != null) built.put(id, e);
            }
            legacyEnchantments = map = built;
        }
        return map.get(key.location());
    }

    /**
     * The enchanting table's question for a modern enchantment on an item that answers it itself: Forge asks the enchantment
     * ({@code Enchantment.canApplyAtEnchantingTable}), which asks the item unless a mod overrides it. Null when the enchantment has no 1.12 counterpart.
     */
    Boolean enchantingTable(net.minecraft.world.item.ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        var legacyEnchantment = legacyEnchantment(enchantment);
        if (legacyEnchantment == null) return null;
        try {
            return legacyEnchantment.canApplyAtEnchantingTable(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            failure("canApplyAtEnchantingTable", e);
            return null;
        }
    }

    private boolean o(String name, Class<?>... params) {
        return Legacy1122Block.overrides(legacy, name, params);
    }

    /**
     * Forge's stack-aware container item (ForgeHooks.getContainerItem): what crafting leaves for a used-up ingredient. Works on a copy
     * of the stack, so a legacy getContainerItem that damages "its" stack (tools) or returns it as is (infinite use) cannot touch the real one.
     */
    boolean hasRemainder(net.minecraft.world.item.ItemStack stack) {
        try {
            ItemStack view = Stacks1122.fromModern(stack);
            return !view.isEmpty() && legacy.hasContainerItem(view);
        } catch (RuntimeException | LinkageError e) {
            failure("hasContainerItem", e);
            return false;
        }
    }

    net.minecraft.world.item.ItemStack remainder(net.minecraft.world.item.ItemStack stack) {
        try {
            ItemStack view = Stacks1122.fromModern(stack);
            if (view.isEmpty() || !legacy.hasContainerItem(view)) return net.minecraft.world.item.ItemStack.EMPTY;
            ItemStack out = legacy.getContainerItem(view);
            if (out == null || out.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
            // a damageable remainder worn past its maximum is used up (Forge's check)
            if (out.isItemStackDamageable() && out.mcc$rawDamage() > out.getMaxDamage()) return net.minecraft.world.item.ItemStack.EMPTY;
            return Stacks1122.toModern(out);
        } catch (RuntimeException | LinkageError e) {
            failure("getContainerItem", e);
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    void failure(String callback, Throwable e) {
        if (failures++ < 3) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").error("{} of {} threw; the call is skipped{}", callback, legacy.getClass().getName(),
                    failures == 3 ? " (further failures of this item are not logged)" : "", e);
        }
    }

    /** The stack's {@code BlockEntityTag} into the tile entity just placed; whether it changed anything. */
    static boolean placedData(Level level, Player player, net.minecraft.core.BlockPos pos, net.minecraft.world.item.ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraft.item.ItemBlock.setTileEntityNBT(world(level), player(player),
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), Stacks1122.fromModern(stack));
    }

    static World world(Level level) {
        return WorldBridge1122.wrap(level);
    }

    static EntityPlayer player(Player p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer e ? e : null;
    }

    static EntityLivingBase living(LivingEntity l) {
        return l != null && EntityBridge1122.wrap(l) instanceof EntityLivingBase e ? e : null;
    }

    static EnumHand hand(InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
    }

    static InteractionResult result(EnumActionResult r, Level level) {
        if (r == null) return InteractionResult.PASS;
        return switch (r) {
            case SUCCESS -> InteractionResult.sidedSuccess(level.isClientSide);
            case FAIL -> InteractionResult.FAIL;
            default -> InteractionResult.PASS;
        };
    }

    /** onItemRightClick: the result's stack goes into the hand (a view of the held stack stays the held stack). */
    InteractionResultHolder<net.minecraft.world.item.ItemStack> rightClick(Level level, Player player, InteractionHand hand) {
        net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
        EntityPlayer p = player(player);
        if (p == null) return InteractionResultHolder.pass(held);
        int countBefore = held.getCount();
        int damageBefore = held.getDamageValue();
        var snapshot = held.copy();
        try {
            var r = org.kylebeep.legacyconnector.core.worldgen.LegacySearches.click(player, () -> legacy.onItemRightClick(world(level), p, hand(hand)));
            if (r == null) return InteractionResultHolder.pass(held);
            net.minecraft.world.item.ItemStack out = held;
            // the held stack handed back stays the modern stack in the hand (its changes written to it), not a converted copy of it
            if (r.getResult() instanceof ItemStack s) out = s == p.getHeldItem(hand(hand)) ? player.getItemInHand(hand) : Stacks1122.toModernLive(s);
            if (player.isCreative() && !snapshot.isEmpty()) {
                Stacks1122.flushViews();
                org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll();
                // 1.12's PlayerInteractionManager gave a creative player's stack its old size and damage back (IC2's scrap box was used up)
                if (out.isEmpty() && snapshot.getItem() != net.minecraft.world.item.Items.AIR && player.getItemInHand(hand).isEmpty()) {
                    out = snapshot;
                } else if (out.getItem() == snapshot.getItem()) {
                    if (out.getCount() < countBefore) out.setCount(countBefore);
                    if (out.isDamageableItem()) out.setDamageValue(damageBefore);
                }
            }
            // 1.12 never swung the arm for a successful right click in the air (processRightClick only reset the equip animation); a
            // modern SUCCESS swings it, and the swing called onEntitySwing: items that switch modes on a swing (Cavern's bow) switched on every shot
            return switch (r.getType()) {
                case SUCCESS -> InteractionResultHolder.consume(out);
                case FAIL -> InteractionResultHolder.fail(out);
                default -> InteractionResultHolder.pass(out);
            };
        } catch (RuntimeException | LinkageError e) {
            failure("onItemRightClick", e);
            return InteractionResultHolder.pass(held);
        } finally {
            Stacks1122.flushViews();
        }
    }

    private interface UseCall {
        EnumActionResult call(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z);
    }

    private InteractionResult useCall(String name, UseOnContext context, UseCall call) {
        Level level = context.getLevel();
        EntityPlayer p = player(context.getPlayer());
        if (p == null) return InteractionResult.PASS;
        var pos = context.getClickedPos();
        var hit = context.getClickLocation();
        var heldBefore = context.getPlayer().getItemInHand(context.getHand());
        int countBefore = heldBefore.getCount();
        var snapshot = heldBefore.copy();
        AutoCloseable aim = org.kylebeep.legacyconnector.core.ClickAim.begin(context.getPlayer(), hit);
        try {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.FailedClick1122.answered(result(org.kylebeep.legacyconnector.core.worldgen.LegacySearches.click(context.getPlayer(),
                    () -> call.call(p, world(level), BlockPos.mcc$of(pos), hand(context.getHand()), EnumFacing.mcc$of(context.getClickedFace()),
                            (float) (hit.x - pos.getX()), (float) (hit.y - pos.getY()), (float) (hit.z - pos.getZ()))), level), level.isClientSide);
        } catch (RuntimeException | LinkageError e) {
            failure(name, e);
            return InteractionResult.PASS;
        } finally {
            org.kylebeep.legacyconnector.core.ClickAim.end(aim);
            Stacks1122.flushViews();
            // the held stack the legacy code shrank or replaced goes back to its slot now: left until the end of the tick, it was applied to
            // whatever stack the slot held by then (two placements in one tick lost the second one's held item)
            org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll();
            // 1.12's PlayerInteractionManager gave a creative player's stack its old size back after the item's onItemUse (ItemBlock shrinks it itself)
            var player = context.getPlayer();
            if (player != null && player.isCreative()) {
                var now = player.getItemInHand(context.getHand());
                if (!snapshot.isEmpty() && now.getCount() < countBefore) {
                    if (now.getItem() == snapshot.getItem()) now.setCount(countBefore);
                    else if (now.isEmpty()) player.setItemInHand(context.getHand(), snapshot);
                }
            }
        }
    }

    /** The click runs this legacy item's {@code onItemUse}, whatever item is held (what a vanilla item places when a mod replaced its block). */
    public static InteractionResult use(Item legacy, UseOnContext context) {
        return new ItemCallbacks1122(legacy).use(context);
    }

    InteractionResult use(UseOnContext context) {
        return useCall("onItemUse", context, legacy::onItemUse);
    }

    InteractionResult useFirst(UseOnContext context) {
        return useCall("onItemUseFirst", context, (pl, w, pos, hand, side, x, y, z) -> legacy.onItemUseFirst(pl, w, pos, side, x, y, z, hand));
    }

    void update(net.minecraft.world.item.ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (mainSlotsOnly && entity instanceof Player player && slot >= player.getInventory().items.size()) return;
        try {
            ItemStack view = tickView(stack, entity, slot);
            legacy.onUpdate(view, world(level), EntityBridge1122.wrap(entity), org.kylebeep.legacyconnector.core.CompartmentSlots.slot(stack, entity, slot),
                    org.kylebeep.legacyconnector.core.CompartmentSlots.selected(stack, entity, slot, selected));
            if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemMapBase map && entity instanceof net.minecraft.server.level.ServerPlayer holder) {
                org.kylebeep.legacyconnector.v1_12_2.bridge.Maps1122.send(map, view, world(level), holder);
            }
        } catch (RuntimeException | LinkageError e) {
            failure("onUpdate", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    /**
     * The stack onUpdate gets. For a player's inventory slot it is the very object {@code player.inventory.mainInventory.get(slot)}
     * answers, because 1.12 mods compare it with the stacks they iterate ({@code if (other == stack) continue;}, {@code stack.equals(other)}):
     * with a separate view the item charged itself through the other view and the energy vanished.
     */
    private static ItemStack tickView(net.minecraft.world.item.ItemStack stack, Entity entity, int slot) {
        if (entity instanceof Player player && slot >= 0 && slot < 41 && !stack.isEmpty()) {
            var inv = player.getInventory();
            if (inv.getItem(slot) == stack) {
                ItemStack live = org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.view(player,
                        org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.InventorySlot.key(slot),
                        new org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.InventorySlot(inv, slot));
                if (!live.isEmpty()) return live;
            }
        }
        return Stacks1122.view(stack);
    }

    net.minecraft.world.item.ItemStack useFinish(net.minecraft.world.item.ItemStack stack, Level level, LivingEntity entity) {
        try {
            ItemStack out = org.kylebeep.legacyconnector.core.worldgen.LegacySearches.click(entity instanceof Player user ? user : null,
                    () -> legacy.onItemUseFinish(Stacks1122.view(stack), world(level), living(entity)));
            return out == null ? stack : Stacks1122.toModernLive(out);
        } catch (RuntimeException | LinkageError e) {
            failure("onItemUseFinish", e);
            return stack;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** ItemFood.onFoodEaten after the modern eating (hunger, saturation, effects): mods add their own effects here. */
    void foodEaten(net.minecraft.world.item.ItemStack eaten, Level level, LivingEntity entity) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood food) || !(entity instanceof Player player)) return;
        EntityPlayer p = player(player);
        if (p == null) return;
        try {
            food.mcc$onFoodEaten(Stacks1122.fromModern(eaten), world(level), p);
        } catch (RuntimeException | LinkageError e) {
            failure("onFoodEaten", e);
        }
    }

    void stoppedUsing(net.minecraft.world.item.ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        try {
            legacy.onPlayerStoppedUsing(Stacks1122.view(stack), world(level), living(entity), timeLeft);
        } catch (RuntimeException | LinkageError e) {
            failure("onPlayerStoppedUsing", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    void usingTick(net.minecraft.world.item.ItemStack stack, LivingEntity entity, int count) {
        try {
            legacy.onUsingTick(Stacks1122.view(stack), living(entity), count);
        } catch (RuntimeException | LinkageError e) {
            failure("onUsingTick", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    int useDuration(net.minecraft.world.item.ItemStack stack, int fallback) {
        try {
            return legacy.getMaxItemUseDuration(Stacks1122.view(stack));
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    net.minecraft.world.item.UseAnim useAction(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.UseAnim fallback) {
        try {
            var a = legacy.getItemUseAction(Stacks1122.view(stack));
            return a == null ? fallback : a.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /**
     * Whether the item's {@code getItemUseAction} is an {@code EnumAction} constant a mod added (EnumHelper): 1.21.1's {@code UseAnim} has no
     * such value, so {@link #useAction} answers NONE for it. 1.12's first-person renderer placed the item with no transform at all for an
     * unknown action (a mod then positions it itself in a RenderSpecificHandEvent handler), unlike 1.21.1 which places every use animation.
     */
    boolean customUseAction(net.minecraft.world.item.ItemStack stack) {
        try {
            var a = legacy.getItemUseAction(Stacks1122.view(stack));
            if (a == null) return false;
            return switch (a.name()) { case "NONE", "EAT", "DRINK", "BLOCK", "BOW" -> false; default -> true; };
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Forge's {@code Item.onBlockStartBreak(stack, pos, player)}: a player is about to break a block with the item; true cancels the break.
     * Area tools break their extra blocks here (CoFH hammers and excavators, Thermal's drill and saw).
     */
    boolean blockStartBreak(net.minecraft.world.item.ItemStack stack, net.minecraft.core.BlockPos pos, Player player) {
        EntityPlayer p = player(player);
        if (p == null) return false;
        try {
            return legacy.onBlockStartBreak(Stacks1122.view(stack), new BlockPos(pos.getX(), pos.getY(), pos.getZ()), p);
        } catch (RuntimeException | LinkageError e) {
            failure("onBlockStartBreak", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** Forge's {@code Item.onEntitySwing(entity, stack)}: a living entity swings the item (left click in the air, attack); true cancels the swing. */
    boolean entitySwing(net.minecraft.world.item.ItemStack stack, LivingEntity entity) {
        try {
            return legacy.onEntitySwing(living(entity), Stacks1122.view(stack));
        } catch (RuntimeException | LinkageError e) {
            failure("onEntitySwing", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /**
     * Forge's {@code Item.shouldCauseReequipAnimation(old, new, slotChanged)}: guns keeping their ammo in NBT answer false, so firing does not bob the hand.
     * The stacks are the views bound to the modern stacks (one per stack), not copies: 1.12 passed the held stack itself, and items that answer
     * {@code old != new} would otherwise see a new object every frame and keep the hand lowered out of view.
     */
    boolean reequip(net.minecraft.world.item.ItemStack oldStack, net.minecraft.world.item.ItemStack newStack, boolean slotChanged) {
        try {
            return legacy.shouldCauseReequipAnimation(Stacks1122.view(oldStack), Stacks1122.view(newStack), slotChanged);
        } catch (RuntimeException | LinkageError e) {
            failure("shouldCauseReequipAnimation", e);
            return slotChanged || !net.minecraft.world.item.ItemStack.matches(oldStack, newStack);
        } finally {
            Stacks1122.flushViews();
        }
    }

    boolean breakReset(net.minecraft.world.item.ItemStack oldStack, net.minecraft.world.item.ItemStack newStack) {
        try {
            return legacy.shouldCauseBlockBreakReset(Stacks1122.view(oldStack), Stacks1122.view(newStack));
        } catch (RuntimeException | LinkageError e) {
            failure("shouldCauseBlockBreakReset", e);
            return !net.minecraft.world.item.ItemStack.isSameItemSameComponents(oldStack, newStack);
        } finally {
            Stacks1122.flushViews();
        }
    }

    boolean continueUsing(net.minecraft.world.item.ItemStack oldStack, net.minecraft.world.item.ItemStack newStack) {
        try {
            return legacy.canContinueUsing(Stacks1122.view(oldStack), Stacks1122.view(newStack));
        } catch (RuntimeException | LinkageError e) {
            failure("canContinueUsing", e);
            return net.minecraft.world.item.ItemStack.isSameItem(oldStack, newStack);
        } finally {
            Stacks1122.flushViews();
        }
    }

    boolean hit(net.minecraft.world.item.ItemStack stack, LivingEntity target, LivingEntity attacker) {
        try {
            return legacy.hitEntity(Stacks1122.view(stack), living(target), living(attacker));
        } catch (RuntimeException | LinkageError e) {
            failure("hitEntity", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    boolean destroyed(net.minecraft.world.item.ItemStack stack, Level level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos,
            LivingEntity entity) {
        try {
            return legacy.onBlockDestroyed(Stacks1122.view(stack), world(level), StatesBridge1122.toLegacy(state), BlockPos.mcc$of(pos), living(entity));
        } catch (RuntimeException | LinkageError e) {
            failure("onBlockDestroyed", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    float destroySpeed(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.block.state.BlockState state, float fallback) {
        IBlockState legacyState = StatesBridge1122.toLegacy(state);
        if (legacyState == null) return fallback;
        try {
            return legacy.getDestroySpeed(Stacks1122.view(stack), legacyState);
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /**
     * Whether the item harvests the block (gets its drops), as Forge 1.12's ForgeHooks.canHarvestBlock decided: the item's own
     * canHarvestBlock (vanilla pickaxes, mods' overrides), else a declared tool class that mines the block at a high enough level.
     */
    boolean correctTool(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        IBlockState legacyState = StatesBridge1122.toLegacy(state);
        if (legacyState == null) return false;
        try {
            var view = Stacks1122.view(stack);
            Boolean own = legacyconnector.v1_12_2.net.minecraft.item.ItemTool.mcc$ownHarvest(legacy, view, legacyState);
            if (own != null) return own;
            return legacy.canHarvestBlock(legacyState, view)
                    || legacyconnector.v1_12_2.net.minecraft.item.ItemTool.mcc$canHarvest(legacy, view, legacyState);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    InteractionResult interact(net.minecraft.world.item.ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        EntityPlayer p = player(player);
        EntityLivingBase t = living(target);
        if (p == null || t == null) return InteractionResult.PASS;
        try {
            return legacy.itemInteractionForEntity(Stacks1122.view(stack), p, t, hand(hand)) ? InteractionResult.sidedSuccess(player.level().isClientSide)
                    : InteractionResult.PASS;
        } catch (RuntimeException | LinkageError e) {
            failure("itemInteractionForEntity", e);
            return InteractionResult.PASS;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** A stack is asked about itself while its legacy view is made: the inner question gets the modern answer. */
    private static final ThreadLocal<Boolean> ASKING_LIMIT = new ThreadLocal<>();

    /** Forge's {@code getItemStackLimit(stack)}: a filled cell or a bag with contents that does not stack, though the empty one does. */
    int stackLimit(net.minecraft.world.item.ItemStack stack, int fallback) {
        if (stack.isEmpty() || ASKING_LIMIT.get() != null) return fallback;
        ASKING_LIMIT.set(Boolean.TRUE);
        try {
            return Math.max(1, Math.min(net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE, legacy.getItemStackLimit(Stacks1122.fromModern(stack))));
        } catch (RuntimeException | LinkageError e) {
            failure("getItemStackLimit", e);
            return fallback;
        } finally {
            ASKING_LIMIT.remove();
        }
    }

    /** Forge's {@code getEntityLifespan}: how long a dropped stack stays. */
    int lifespan(net.minecraft.world.item.ItemStack stack, Level level, int fallback) {
        try {
            return legacy.getEntityLifespan(Stacks1122.fromModern(stack), world(level));
        } catch (RuntimeException | LinkageError e) {
            failure("getEntityLifespan", e);
            return fallback;
        }
    }

    /** Forge's {@code getDamage}: an item that keeps its wear in a tag; null when it failed. */
    Integer damage(net.minecraft.world.item.ItemStack stack) {
        try {
            return Math.max(0, legacy.getDamage(Stacks1122.fromModern(stack)));
        } catch (RuntimeException | LinkageError e) {
            failure("getDamage", e);
            return null;
        }
    }

    /** Forge's {@code setDamage}, asked for wear of every kind: a tool that never wears out, or that pays with its energy. False when it failed. */
    boolean setDamage(net.minecraft.world.item.ItemStack stack, int damage) {
        try {
            legacy.setDamage(Stacks1122.view(stack), damage);
            Stacks1122.flushViews();
            return true;
        } catch (RuntimeException | LinkageError e) {
            failure("setDamage", e);
            return false;
        }
    }

    boolean effect(net.minecraft.world.item.ItemStack stack, boolean fallback) {
        try {
            return legacy.hasEffect(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    Boolean durabilityBar(net.minecraft.world.item.ItemStack stack) {
        try {
            return legacy.showDurabilityBar(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The bar width (0-13) from the legacy damage fraction (1 = fully damaged). */
    Integer barWidth(net.minecraft.world.item.ItemStack stack) {
        try {
            double d = legacy.getDurabilityForDisplay(Stacks1122.fromModern(stack));
            return Math.round(13.0F - (float) d * 13.0F);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    Integer barColor(net.minecraft.world.item.ItemStack stack) {
        try {
            return legacy.getRGBDurabilityForDisplay(Stacks1122.fromModern(stack));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    void created(net.minecraft.world.item.ItemStack stack, Level level, Player player) {
        EntityPlayer p = player(player);
        try {
            legacy.onCreated(Stacks1122.view(stack), world(level), p);
        } catch (RuntimeException | LinkageError e) {
            failure("onCreated", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** The legacy tooltip lines (addInformation; a block item asks its block), added as text (section-sign formatting kept). */
    void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        // the old game asked on a client only, and a mod's tooltip calls what a dedicated server does not have
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER) return;
        try {
            // 1.12's getTooltip put the name line first, and mods insert at index 1 (below the name): the list starts with it here too
            java.util.List<String> out = new java.util.ArrayList<>();
            String name = new String(lines.isEmpty() ? stack.getHoverName().getString() : lines.get(0).getString());
            out.add(name);
            Level level = context == null ? null : context.level();
            legacy.addInformation(Stacks1122.fromModern(stack), level == null ? null : world(level), out,
                    legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.mcc$of(flag != null && flag.isAdvanced()));
            // both versions' getItemToolTip drew every line below the name in grey (a formatting code in the line still wins)
            for (String s : out) if (s != null && s != name) lines.add((org.kylebeep.legacyconnector.core.PrivateUseColors.has(s) ? org.kylebeep.legacyconnector.core.PrivateUseColors.decode(s).copy()
                    : net.minecraft.network.chat.Component.literal(s)).withStyle(net.minecraft.ChatFormatting.GRAY));
        } catch (RuntimeException | LinkageError e) {
            failure("addInformation", e);
        }
    }

    /** Forge's per-tick hook of a dropped stack's item entity: true skips the entity's own update. */
    boolean entityItemUpdate(net.minecraft.world.entity.item.ItemEntity entity) {
        try {
            return EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem e && legacy.onEntityItemUpdate(e);
        } catch (RuntimeException | LinkageError e) {
            failure("onEntityItemUpdate", e);
            return false;
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** Whether a sneaking player still activates the clicked block with this item. */
    boolean sneakBypass(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos, Player player) {
        try {
            return legacy.doesSneakBypassUse(Stacks1122.view(stack), WorldBridge1122.access(level), BlockPos.mcc$of(pos), player(player));
        } catch (RuntimeException | LinkageError e) {
            failure("doesSneakBypassUse", e);
            return false;
        }
    }

    /** Forge's canDestroyBlockInCreative: false keeps a creative player from breaking blocks with the item (swords). */
    boolean creativeDestroy(net.minecraft.world.item.ItemStack stack, Level level, net.minecraft.core.BlockPos pos, Player player) {
        try {
            return legacy.canDestroyBlockInCreative(world(level), BlockPos.mcc$of(pos), Stacks1122.view(stack), player(player));
        } catch (RuntimeException | LinkageError e) {
            failure("canDestroyBlockInCreative", e);
            return true;
        }
    }
}
