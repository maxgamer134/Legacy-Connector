package legacyconnector.v1_12_2.crafttweaker.mc1120.item;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.crafttweaker.CraftTweakerAPI;
import legacyconnector.v1_12_2.crafttweaker.IAction;
import legacyconnector.v1_12_2.crafttweaker.api.enchantments.IEnchantment;
import legacyconnector.v1_12_2.crafttweaker.api.item.IIngredient;
import legacyconnector.v1_12_2.crafttweaker.api.item.IItemStack;
import legacyconnector.v1_12_2.crafttweaker.api.item.WeightedItemStack;
import legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC;
import legacyconnector.v1_12_2.crafttweaker.api.oredict.IOreDictEntry;
import legacyconnector.v1_12_2.crafttweaker.mc1120.enchantments.MCEnchantment;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTPrimitive;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.LanguageMap;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * CraftTweaker 4's item stack over a legacy stack. Early 1.12 registry callbacks can create stacks before the modern registry has their flattened
 * item: the legacy stack stays as it is until a native consumer asks for it ({@link #mcc$modern()}).
 */
public class MCItemStack implements IItemStack {
    /** The only one without an item. */
    public static final IItemStack EMPTY = new MCItemStack();

    private static final int WILDCARD = OreDictionary.WILDCARD_VALUE;

    private final ItemStack stack;
    private final boolean wildcardSize;
    private final NativeSnapshot snapshot;

    private MCItemStack() {
        this.stack = ItemStack.EMPTY;
        this.wildcardSize = false;
        this.snapshot = null;
    }

    public MCItemStack(ItemStack stack) {
        this(stack, false);
    }

    public MCItemStack(ItemStack stack, boolean wildcardSize) {
        this(stack.copy(), wildcardSize, null);
    }

    private MCItemStack(ItemStack own, boolean wildcardSize, NativeSnapshot snapshot) {
        if (own.isEmpty()) throw new IllegalArgumentException("stack cannot be null");
        this.stack = own;
        this.wildcardSize = wildcardSize;
        this.snapshot = snapshot;
    }

    /** A value that shares the stack with the caller; null for none. */
    public static MCItemStack createNonCopy(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : new MCItemStack(stack, false, null);
    }

    /** The stack of a value, for reading; another implementation may hold a modern stack. */
    private static ItemStack stackOf(IItemStack value) {
        return value.getInternal() instanceof ItemStack legacy ? legacy : CraftTweakerMC.getItemStack(value);
    }

    // ------------------------------------------------------------------ the item

    @Override public Object getInternal() { return stack; }
    @Override public int getAmount() { return stack.getCount(); }
    @Override public boolean isItemBlock() { return stack.getItem() instanceof ItemBlock; }
    @Override public String getName() { return stack.getTranslationKey(); }
    @Override public String getDisplayName() { return stack.getDisplayName(); }
    @Override public int getDamage() { return stack.getItemDamage(); }
    @Override public int getMetadata() { return stack.mcc$rawDamage(); }
    @Override public int getMaxDamage() { return stack.getMaxDamage(); }
    @Override public int getMaxStackSize() { return stack.getMaxStackSize(); }
    @Override public boolean getHasSubtypes() { return stack.getHasSubtypes(); }
    @Override public boolean isEmpty() { return stack.isEmpty(); }
    @Override public boolean hasTag() { return stack.hasTagCompound(); }
    @Override public float getBlockHardness() { return Block.getBlockFromItem(stack.getItem()).mcc$hardness(); }
    @Override public List<String> getToolClasses() { return new ArrayList<>(stack.getItem().getToolClasses(stack)); }
    @Override public int getItemEnchantability() { return stack.getItem().getItemEnchantability(stack); }
    /** Throws for an item without one, as the original did: ask {@link #hasContainerItem()} first. */
    @Override public IItemStack getContainerItem() { return new MCItemStack(stack.getItem().getContainerItem(stack)); }
    @Override public boolean hasContainerItem() { return stack.getItem().hasContainerItem(stack); }
    @Override public boolean isBeaconPayment() { return stack.getItem().isBeaconPayment(stack); }
    @Override public int getRepairCost() { return stack.getRepairCost(); }
    @Override public void setRepairCost(int cost) { stack.setRepairCost(cost); }
    @Override public boolean isOnItemFrame() { return stack.isOnItemFrame(); }
    @Override public boolean isItemEnchanted() { return stack.isItemEnchanted(); }
    @Override public boolean isItemDamaged() { return stack.isItemDamaged(); }
    @Override public boolean isDamageable() { return stack.isItemStackDamageable(); }
    @Override public boolean isStackable() { return stack.isStackable(); }
    @Override public boolean isItemEnchantable() { return stack.isItemEnchantable(); }
    @Override public boolean hasEffect() { return stack.hasEffect(); }
    @Override public boolean hasDisplayName() { return stack.hasDisplayName(); }
    @Override public void clearCustomName() { stack.clearCustomName(); }
    @Override public int getItemBurnTime() { return TileEntityFurnace.getItemBurnTime(stack); }
    @Override public boolean showsDurabilityBar() { return stack.getItem().showDurabilityBar(stack); }
    @Override public boolean hasCustomEntity() { return stack.getItem().hasCustomEntity(stack); }

    @Override
    public ILiquidStack getLiquid() {
        return CraftTweakerMC.getILiquidStack(FluidUtil.getFluidContained(stack));
    }

    @Override
    public List<ILiquidStack> getLiquids() {
        ILiquidStack liquid = getLiquid();
        return liquid == null ? List.of() : List.of(liquid);
    }

    @Override
    public List<IEnchantment> getEnchantments() {
        List<IEnchantment> out = new ArrayList<>();
        if (stack.isEmpty() || !stack.hasTagCompound() || !(stack.getTagCompound().getTag("ench") instanceof NBTTagList entries)) return out;
        for (int i = 0; i < entries.tagCount(); i++) {
            if (entries.get(i) instanceof NBTTagCompound entry && entry.getTag("id") instanceof NBTPrimitive id
                    && entry.getTag("lvl") instanceof NBTPrimitive level) out.add(new MCEnchantment(id.getInt(), level.getInt()));
        }
        return out;
    }

    /** Every ore name with an entry for this item. */
    @Override
    public List<IOreDictEntry> getOres() {
        List<IOreDictEntry> out = new ArrayList<>();
        for (String name : OreDictionary.getOreNames()) {
            for (ItemStack ore : OreDictionary.getOres(name)) {
                if (ore.getItem() != stack.getItem() || ore.getItemDamage() != WILDCARD && ore.getItemDamage() != stack.getItemDamage()) continue;
                out.add(CraftTweakerMC.getOreDict(name));
                break;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ other forms of the stack

    // The original's copies shared the tag object with this stack; here they get a copy, a shim stack keeps its tag in step with a modern one.
    // Capabilities and a modern stack's own marks come along; the original built a bare stack of the item.
    private ItemStack like(int count, int damage) {
        if (stack.isEmpty()) return ItemStack.EMPTY; // split away: the original's constructor refused it as well
        ItemStack copy = stack.copy();
        copy.setItemDamage(damage);
        copy.setCount(count);
        return copy;
    }

    @Override public IItemStack withDamage(int damage) { return new MCItemStack(like(stack.getCount(), damage), false, snapshot); }
    @Override public IItemStack withAmount(int amount) { return new MCItemStack(like(amount, stack.getItemDamage()), false, snapshot); }
    @Override public IItemStack anyAmount() { return new MCItemStack(like(1, stack.getItemDamage()), true, snapshot); }
    @Override public IIngredient anyDamage() { return new MCItemStack(like(stack.getCount(), WILDCARD), false, snapshot); }
    @Override public WeightedItemStack percent(float chance) { return new WeightedItemStack(this, chance * 0.01f); }
    @Override public WeightedItemStack weight(float chance) { return new WeightedItemStack(this, chance); }
    @Override public IItemStack splitStack(int amount) { return new MCItemStack(stack.splitStack(amount)); }

    @Override
    public IItemStack withEmptyTag() {
        ItemStack bare = new ItemStack(stack.getItem(), stack.getCount(), stack.getItemDamage());
        bare.setTagCompound(new NBTTagCompound());
        return new MCItemStack(bare, false, null);
    }

    @Override
    public IItemStack withDisplayName(String name) {
        return withDisplay(display -> display.setString("Name", name));
    }

    @Override
    public IItemStack withLore(String[] lore) {
        return withDisplay(display -> {
            NBTTagList lines = display.getTag("Lore") instanceof NBTTagList old ? old : new NBTTagList();
            for (String line : lore) lines.appendTag(new NBTTagString(line));
            display.setTag("Lore", lines);
        });
    }

    /** The original edits the tag of this stack when it has one, so this stack changes with the answer; a stack without a tag keeps having none. */
    private IItemStack withDisplay(java.util.function.Consumer<NBTTagCompound> change) {
        NBTTagCompound tag = stack.hasTagCompound() && stack.getTagCompound() != null ? stack.getTagCompound() : new NBTTagCompound();
        NBTTagCompound display = tag.getTag("display") instanceof NBTTagCompound old ? old : new NBTTagCompound();
        change.accept(display);
        tag.setTag("display", display);
        ItemStack copy = stack.copy();
        copy.setTagCompound(tag.copy());
        return new MCItemStack(copy, false, snapshot);
    }

    // ------------------------------------------------------------------ comparing

    @Override
    public boolean matches(IItemStack item) {
        if (item == null) return false;
        if (named(stack) != null) return matchesExact(item);
        ItemStack other = stackOf(item);
        return !other.isEmpty() && !stack.isEmpty() && other.getItem() == stack.getItem()
                && (wildcardSize || other.getCount() >= stack.getCount())
                && (stack.getItemDamage() == WILDCARD || stack.getItemDamage() == other.getItemDamage()
                        || !stack.getHasSubtypes() && !stack.getItem().isDamageable());
    }

    /** The tag without what today's game adds to a stack, which no script can name. */
    private static NBTTagCompound named(ItemStack stack) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(stack.getTagCompound());
    }

    /** Same item, same damage unless the asked stack is the wildcard, and the asked stack's tag has everything this one's has. The count is not looked at. */
    @Override
    public boolean matchesExact(IItemStack item) {
        if (item == null) return false;
        ItemStack other = stackOf(item);
        NBTTagCompound tag = named(stack), otherTag = named(other);
        if ((otherTag == null) != (tag == null) || stack.getItem() != other.getItem()) return false;
        if (other.mcc$rawDamage() != WILDCARD && stack.mcc$rawDamage() != other.mcc$rawDamage()) return false;
        return tag == null || otherTag == null ? tag == otherTag : TagData.contains(otherTag, tag);
    }

    /** Item, damage and count; the original's test of the tags never held anything apart. */
    @Override
    public boolean equals(Object other) {
        return other != null && other.getClass() == getClass() && other instanceof MCItemStack o && stack.getItem() == o.stack.getItem()
                && stack.getItemDamage() == o.stack.getItemDamage() && stack.getCount() == o.stack.getCount() && wildcardSize == o.wildcardSize;
    }

    /** With the tag, which {@link #equals} does not look at: in a hash map stacks of different tags are different keys, as they were. */
    @Override
    public int hashCode() {
        int hash = 41 * (41 * (41 * 7 + stack.getItem().hashCode()) + stack.getItemDamage()) + stack.getCount();
        return 41 * (41 * hash + Objects.hashCode(stack.getTagCompound())) + (wildcardSize ? 1 : 0);
    }

    /** As a script writes it: {@code <minecraft:wool:14> * 3}. */
    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("<").append(Item.REGISTRY.getNameForObject(stack.getItem()));
        if (stack.getItemDamage() == WILDCARD) out.append(":*");
        else if (stack.getItemDamage() > 0) out.append(':').append(stack.getItemDamage());
        out.append('>');
        if (stack.getTagCompound() != null) out.append(".withTag(").append(TagData.text(stack.getTagCompound())).append(')');
        if (!wildcardSize && stack.getCount() > 1) out.append(" * ").append(stack.getCount());
        return out.toString();
    }

    // ------------------------------------------------------------------ changes to the item itself, through CraftTweaker's actions

    private record Change(Supplier<String> text, BooleanSupplier possible, Runnable change) implements IAction {
        @Override public void apply() { if (possible.getAsBoolean()) change.run(); }
        @Override public String describe() { return text.get(); }
    }

    // The game's own copy of an item takes its stack size and durability while mods load (the legacy lifecycle): a change after that is seen by legacy
    // code only. A native mod's or vanilla's item does not follow either.
    @Override
    public void setMaxStackSize(int amount) {
        CraftTweakerAPI.apply(new Change(() -> "Setting max stack size of " + getDisplayName() + " to " + amount,
                () -> !stack.isEmpty(), () -> stack.getItem().setMaxStackSize(amount)));
    }

    @Override
    public void setMaxDamage(int damage) {
        CraftTweakerAPI.apply(new Change(() -> "Setting max damage of " + getDisplayName() + " to " + damage,
                () -> !stack.isEmpty(), () -> stack.getItem().setMaxDamage(damage)));
    }

    @Override
    public void setBlockHardness(float hardness) {
        BooleanSupplier isBlock = () -> !stack.isEmpty() && Block.getBlockFromItem(stack.getItem()) != Blocks.AIR;
        CraftTweakerAPI.apply(new Change(() -> isBlock.getAsBoolean() ? "Setting hardness of " + getDisplayName() + " to " + hardness
                : "Unable to set hardness of " + getDisplayName() + " because it is an Item",
                isBlock, () -> Block.getBlockFromItem(stack.getItem()).setHardness(hardness)));
    }

    /**
     * Names the item for every stack of it. The legacy language table is not rebuilt when the game's languages reload, so the original's list of
     * translations to repeat after a reload is not needed.
     */
    @Override
    public void setDisplayName(String name) {
        String key = getName() + ".name";
        CraftTweakerAPI.apply(new Change(() -> "Translating " + key + " to " + name, () -> true,
                () -> LanguageMap.inject(new ByteArrayInputStream((key + "=" + name.replace("\\\"", "\"")).getBytes(StandardCharsets.UTF_8)))));
    }

    // ------------------------------------------------------------------ the modern stack

    /** The legacy value of a modern stack, which {@link #mcc$modern()} gives back with everything 1.12 has no form for; null for an empty one. */
    public static MCItemStack mcc$fromModern(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ItemStack legacy = Stacks1122.fromModern(stack);
        var name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) legacy.setStackDisplayName(name.getString());
        return new MCItemStack(legacy, false, new NativeSnapshot(stack.copy(), Stacks1122.toModern(legacy).getComponentsPatch()));
    }

    public net.minecraft.world.item.ItemStack mcc$modern() {
        var converted = Stacks1122.toModern(stack.copy());
        return converted.isEmpty() || snapshot == null ? converted : snapshot.restore(converted);
    }

    // Native components can have no 1.12 representation (a rich-text custom name, enchantments, mod data).
    // Keep those from the source and overlay only changes the legacy consumer actually made.
    private record NativeSnapshot(net.minecraft.world.item.ItemStack source, DataComponentPatch originalProjection) {
        net.minecraft.world.item.ItemStack restore(net.minecraft.world.item.ItemStack converted) {
            var result = source.transmuteCopy(converted.getItem(), converted.getCount());
            var currentProjection = converted.getComponentsPatch();
            var keys = new HashSet<DataComponentType<?>>();
            originalProjection.entrySet().forEach(e -> keys.add(e.getKey()));
            currentProjection.entrySet().forEach(e -> keys.add(e.getKey()));
            for (var type : keys) {
                if (!Objects.equals(originalProjection.get(type), currentProjection.get(type))) copyComponent(converted, result, type);
            }
            return result;
        }

        private static <T> void copyComponent(net.minecraft.world.item.ItemStack from, net.minecraft.world.item.ItemStack to, DataComponentType<T> type) {
            T value = from.get(type);
            if (value == null) to.remove(type);
            else to.set(type, value);
        }
    }
}
