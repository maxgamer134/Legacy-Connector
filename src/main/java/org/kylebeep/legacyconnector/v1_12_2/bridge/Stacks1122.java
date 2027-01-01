package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/** Converts between 1.12.2 stacks (item, count, metadata, tag) and modern ones (flattened item, count, components). */
public final class Stacks1122 {
    private Stacks1122() {}

    /** The modern stack to put into the world: the raw metal for an ore block that only stands for it ({@link ItemStack#mcc$shownAsOre}). */
    public static net.minecraft.world.item.ItemStack dropped(ItemStack stack) {
        var modern = toModern(stack);
        return stack != null && stack.mcc$shownAsOre ? org.kylebeep.legacyconnector.core.OldOreDrops.asNow(modern) : modern;
    }

    public static net.minecraft.world.item.ItemStack toModern(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
        Item item = stack.getItem();
        net.minecraft.world.item.Item modern = ItemBridge1122.modern(item, stack.mcc$rawDamage());
        // a mod's own plain item of later vanilla is the vanilla item (LaterVanilla1122)
        net.minecraft.world.item.Item later = LaterVanilla1122.ITEMS.modern(item);
        if (later != null) modern = later;
        // Forge's universal bucket (not a registered item): the modern bucket of the fluid in its tag
        if (modern == null && item instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket) return FluidBridge1122.modernUniversalBucket(stack);
        if (modern == null) return net.minecraft.world.item.ItemStack.EMPTY;
        if (stack.mcc$deepslate) {
            var twin = TwinOres1122.deepslateForm(modern);
            if (twin != null) modern = twin;
        }
        var out = new net.minecraft.world.item.ItemStack(modern, stack.getCount());
        // a subtype item that merely claims isDamageable (CoFH's multi-tier items, for the charge bar) has its metadata in the item, not in a damage the
        // modern item would clamp to its durability (every tier above Hardened became Hardened, #311)
        boolean subtypeItem = item.mcc$vanillaModern == null && item.getHasSubtypes() && ItemBridge1122.hasVariant(item, stack.mcc$rawDamage());
        if (item.mcc$stackView != null) {
            if (stack.getTagCompound() != null) item.mcc$stackView.write(stack.getTagCompound().mcc$modern());
        } else if ((item.isDamageable() || item.mcc$vanillaModern != null && modern.components().has(DataComponents.MAX_DAMAGE)) && stack.mcc$rawDamage() > 0
                && !(subtypeItem && !modern.components().has(DataComponents.MAX_DAMAGE))) {
            storeDamage(out, stack.mcc$rawDamage());
        }
        // 1.12 kept a filled map's id in its metadata
        if (modern == net.minecraft.world.item.Items.FILLED_MAP) out.set(DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(stack.mcc$rawDamage()));
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) {
            var data = tag.mcc$modern().copy();
            restoreComponents(item, data, out);
            data = ItemTags1122.PARTS.strip(out, data);
            if (!data.isEmpty()) out.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        }
        // an item with subtypes that also uses its damage as a value (Galacticraft's canisters: damage = how empty, 0-1001, with two listed
        // subtypes): the modern variant stands for the listed subtype nearest the base, so the actual value rides along in the stack's data
        if (item.mcc$vanillaModern == null && item.getHasSubtypes() && item.getMaxDamage() > 0 && stack.mcc$rawDamage() > 0
                && !ItemBridge1122.hasVariant(item, stack.mcc$rawDamage())) {
            int value = stack.mcc$rawDamage();
            net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.putInt(DAMAGE_VALUE, value));
        }
        // a metadata value no subtype stands for on an item without durability (IC2 Classic's mower: getSubItems lists only the off state, the
        // mod sets damage 1 for on): the value rides along as the legacy-meta component, 1.12's stack kept any damage
        if (legacyMetaType() != null && item.mcc$vanillaModern == null && stack.mcc$rawDamage() > 0 && stack.mcc$rawDamage() < Short.MAX_VALUE && !ItemBridge1122.hasVariant(item, stack.mcc$rawDamage())
                && item.getMaxDamage() <= 0 && !item.isDamageable() && !out.isDamageableItem())
            out.set(legacyMetaType(), stack.mcc$rawDamage());
        var backing = stack.mcc$backing();
        addModernOnly(backing != null && !backing.isEmpty() ? modernOnly(backing) : stack.mcc$modernExtra, out);
        boolean bookChanged = backing != null ? stack.mcc$bookFieldsChanged()
                : stack.mcc$bookBaseline == null || !WrittenBooks1122.sameFields(stack.mcc$bookBaseline, tag == null ? null : tag.mcc$modern());
        if (tag != null && (!out.has(DataComponents.WRITTEN_BOOK_CONTENT) || bookChanged))
            WrittenBooks1122.toModern(tag.mcc$modern(), out);
        if (bookChanged && out.is(net.minecraft.world.item.Items.WRITTEN_BOOK)
                && (backing != null || stack.mcc$bookBaseline != null)
                && WrittenBooks1122.missingRequiredField(tag == null ? null : tag.mcc$modern()))
            out.remove(DataComponents.WRITTEN_BOOK_CONTENT);
        if (modern == net.minecraft.world.item.Items.ENCHANTED_BOOK && tag != null) {
            if (StoredEnchantments1122.toModern(tag.mcc$modern(), out)) StoredEnchantments1122.dropExpressed(out);
        }
        // what 1.12 code enchanted (loot, trades, mob gear, rewards): the modern enchantments, so they glint and work
        else if (tag != null && tag.mcc$modern().contains("ench", 9)) {
            if (StoredEnchantments1122.enchToModern(tag.mcc$modern(), out)) StoredEnchantments1122.dropExpressed(out);
        }
        if (tag != null && out.getItem() instanceof net.minecraft.world.item.SpawnEggItem) out = spawnEggToModern(tag.mcc$modern(), out);
        if (item.mcc$vanillaModern != null) out = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.withForeignDamage("1.12.2", out, stack.mcc$rawDamage());
        tagToModern(tag == null ? new net.minecraft.nbt.CompoundTag() : tag.mcc$modern(), out);
        var capsType = org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
        var caps = capsType == null ? null : stack.mcc$capsToNbt();
        if (caps != null) out.set(capsType, caps.mcc$modern());
        for (Hook hook : HOOKS) out = hook.toModern(stack, out);
        return out;
    }

    /** The tag's vanilla keys as components, over those the stack came with: what the tag says as they do stays as it is, what it no longer has goes. */
    private static void tagToModern(net.minecraft.nbt.CompoundTag tag, net.minecraft.world.item.ItemStack out) {
        CustomData held = out.get(DataComponents.CUSTOM_DATA);
        var data = held == null ? new net.minecraft.nbt.CompoundTag() : held.copyTag();
        ItemTags1122.PARTS.write(out, tag, null, null, null, data);
        if (!data.isEmpty()) out.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    /** Components the conversion itself carries between the two forms (tag, damage, map id). */
    private static final java.util.Set<net.minecraft.core.component.DataComponentType<?>> CONVERTED =
            java.util.Set.of(DataComponents.CUSTOM_DATA, DataComponents.DAMAGE, DataComponents.MAP_ID);

    private static boolean converted(net.minecraft.core.component.DataComponentType<?> type) {
        return CONVERTED.contains(type) || type == legacyMetaType() || type == org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
    }

    /**
     * The changed components of a modern stack that its legacy form has no place for. Without carrying them every round trip through legacy
     * code dropped them: right-clicking an enchanted mod bow, which hands the held stack back as the result, removed its enchantments.
     * What the tag says too is written over it again ({@link #tagToModern}). Null when there is nothing to carry.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.core.component.DataComponentPatch modernOnly(net.minecraft.world.item.ItemStack stack) {
        var patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return null;
        var out = net.minecraft.core.component.DataComponentPatch.builder();
        boolean any = false;
        for (var e : patch.entrySet()) {
            var type = e.getKey();
            if (e.getValue().isEmpty() || converted(type)) continue;
            out.set((net.minecraft.core.component.DataComponentType<Object>) type, (Object) e.getValue().get());
            any = true;
        }
        return any ? out.build() : null;
    }

    /** Puts carried components on a converted stack, leaving what the conversion set itself. */
    @SuppressWarnings("unchecked")
    private static void addModernOnly(net.minecraft.core.component.DataComponentPatch extra, net.minecraft.world.item.ItemStack out) {
        if (extra == null) return;
        var set = out.getComponentsPatch();
        for (var e : extra.entrySet()) {
            if (e.getValue().isPresent() && set.get(e.getKey()) == null) {
                out.set((net.minecraft.core.component.DataComponentType<Object>) e.getKey(), (Object) e.getValue().get());
            }
        }
    }

    /** The data key under which a subtype item keeps a damage value no variant stands for. */
    private static final String DAMAGE_VALUE = "mcc$damageValue";

    /** Stack conversion for items of modern mods that stand in for a legacy library (Patchouli's guide book keeps its book as a data component). */
    public interface Hook {
        /** The modern stack for a legacy one; {@code converted} is the default conversion (the hook may return another stack). */
        net.minecraft.world.item.ItemStack toModern(ItemStack legacy, net.minecraft.world.item.ItemStack converted);

        /** Called with the legacy stack made for a modern one. */
        void fromModern(net.minecraft.world.item.ItemStack modern, ItemStack legacy);
    }

    private static final java.util.List<Hook> HOOKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addHook(Hook hook) {
        HOOKS.add(hook);
    }

    /**
     * 1.12's {@code display} tag (Name, Lore: strings with section-sign codes) as the modern custom name and lore components, so the name and
     * the extra tooltip lines of a stack a mod labelled in code (a written report, a renamed item) show. The tag itself stays for legacy code.
     */
    public static void displayToModern(net.minecraft.nbt.CompoundTag data, net.minecraft.world.item.ItemStack out) {
        if (!data.contains("display", 10)) return;
        var display = data.getCompound("display");
        if (display.contains("Name", 8)) out.set(DataComponents.CUSTOM_NAME, legacyText(display.getString("Name")));
        if (display.contains("Lore", 9)) {
            var list = display.getList("Lore", 8);
            java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
            for (int i = 0; i < list.size(); i++) lines.add(legacyText(list.getString(i)));
            if (!lines.isEmpty()) out.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
        }
    }

    /**
     * 1.12's spawn egg was one item whose {@code EntityTag} named the entity (ItemMonsterPlacer.applyEntityIdToItemStack): the egg of that entity, or the
     * same stack when there is none. What else the tag says is {@link PlacedData1122.Entity}'s.
     */
    static net.minecraft.world.item.ItemStack spawnEggToModern(net.minecraft.nbt.CompoundTag data, net.minecraft.world.item.ItemStack out) {
        var type = PlacedData1122.entityType(data.getCompound("EntityTag").getString("id"));
        var egg = type == null ? null : net.minecraft.world.item.SpawnEggItem.byId(type);
        return egg == null || egg == out.getItem() ? out : out.transmuteCopy(egg, out.getCount());
    }

    /** A string with section-sign formatting codes as a styled component. */
    public static net.minecraft.network.chat.Component legacyText(String text) {
        if (org.kylebeep.legacyconnector.core.PrivateUseColors.has(text)) return org.kylebeep.legacyconnector.core.PrivateUseColors.decode(text);
        if (text.indexOf('§') < 0) return net.minecraft.network.chat.Component.literal(text);
        var root = net.minecraft.network.chat.Component.empty();
        net.minecraft.network.chat.Style style = net.minecraft.network.chat.Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                var f = net.minecraft.ChatFormatting.getByCode(Character.toLowerCase(text.charAt(++i)));
                if (f == null) continue;
                if (run.length() > 0) {
                    root.append(net.minecraft.network.chat.Component.literal(run.toString()).withStyle(style));
                    run.setLength(0);
                }
                style = f == net.minecraft.ChatFormatting.RESET ? net.minecraft.network.chat.Style.EMPTY
                        : f.isColor() ? net.minecraft.network.chat.Style.EMPTY.applyFormat(f) : style.applyFormat(f);
            } else {
                run.append(c);
            }
        }
        if (run.length() > 0) root.append(net.minecraft.network.chat.Component.literal(run.toString()).withStyle(style));
        return root;
    }

    /** Views of stacks that cannot carry them ({@link org.kylebeep.legacyconnector.core.LegacyViewHolder}): only in a unit test, where no mixin runs. */
    private static final java.util.Map<net.minecraft.world.item.ItemStack, ItemStack> VIEWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static ItemStack known(net.minecraft.world.item.ItemStack stack) {
        return (Object) stack instanceof org.kylebeep.legacyconnector.core.LegacyViewHolder h ? (ItemStack) h.legacyconnector$legacyView() : VIEWS.get(stack);
    }

    private static void know(net.minecraft.world.item.ItemStack stack, ItemStack view) {
        if ((Object) stack instanceof org.kylebeep.legacyconnector.core.LegacyViewHolder h) h.legacyconnector$legacyView(view);
        else VIEWS.put(stack, view);
    }

    /**
     * Views whose tag legacy code may have changed since the last flush, by the thread that touched them. A tag is a plain map: when the server's thread
     * wrote back a stack the player's screen was just filling, the screen's write failed or was lost (a bag's contents, #311).
     */
    private static final java.util.Set<ItemStack> SERVER_TOUCHED = views(), CLIENT_TOUCHED = views();
    /** Those of every other thread (chunk workers, the search of a recipe viewer), a set each. */
    private static final java.util.Map<Thread, java.util.Set<ItemStack>> WORKERS_TOUCHED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(SERVER_TOUCHED::clear);
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(CLIENT_TOUCHED::clear);
        // Pool threads can remain live indefinitely, even if no further tick flushes their views.
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(WORKERS_TOUCHED::clear);
    }

    private static java.util.Set<ItemStack> views() {
        return java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    }

    private static java.util.Set<ItemStack> ownTouched() {
        if (net.neoforged.fml.util.thread.EffectiveSide.get().isServer()) return SERVER_TOUCHED;
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT && GameThread.is()) return CLIENT_TOUCHED;
        return WORKERS_TOUCHED.computeIfAbsent(Thread.currentThread(), t -> views());
    }

    /** A class of its own: a dedicated server has no client. */
    private static final class GameThread {
        static boolean is() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game != null && game.isSameThread();
        }
    }

    /** Set while the damage a modern stack stores is read or written itself, past the legacy item's own {@code getDamage}/{@code setDamage}. */
    private static final ThreadLocal<Boolean> STORED_DAMAGE = new ThreadLocal<>();

    /** Whether the item is asked for the stored damage value: the legacy item's own answer comes from it. */
    public static boolean storedDamageAsked() {
        return STORED_DAMAGE.get() != null;
    }

    public static int storedDamage(net.minecraft.world.item.ItemStack stack) {
        Boolean outer = STORED_DAMAGE.get();
        STORED_DAMAGE.set(Boolean.TRUE);
        try {
            return stack.getDamageValue();
        } finally {
            if (outer == null) STORED_DAMAGE.remove();
        }
    }

    public static void storeDamage(net.minecraft.world.item.ItemStack stack, int damage) {
        Boolean outer = STORED_DAMAGE.get();
        STORED_DAMAGE.set(Boolean.TRUE);
        try {
            stack.setDamageValue(damage);
        } finally {
            if (outer == null) STORED_DAMAGE.remove();
        }
    }

    /**
     * A live view of a modern stack: the same legacy object for the same modern stack, so a mod that changes the count, damage or tag
     * of a held or stored stack changes the real one (counts and damage at once, tags at the next {@link #flushViews}).
     */
    public static ItemStack view(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack view = known(stack);
        if (view != null && view.getItem() == legacyOf(stack.getItem())) {
            if (view.mcc$backing() != stack) view.mcc$rebind(stack); // it followed another stack (its capabilities)
            return view;
        }
        view = fromModern(stack);
        if (view.isEmpty()) return view;
        view.mcc$bind(stack);
        know(stack, view);
        return view;
    }

    /** Makes a legacy stack the live view of a modern one: what {@link #view} answers for it from now on, unless another legacy stack is already. */
    public static void bind(ItemStack legacy, net.minecraft.world.item.ItemStack stack) {
        var old = legacy.mcc$backing();
        if (old != null && old != stack) {
            legacy.mcc$commit();
            if (known(old) == legacy) know(old, null); // that stack gets a view of its own when it is asked for again
        }
        legacy.mcc$bind(stack);
        if (known(stack) == null) know(stack, legacy);
    }

    /** The legacy item a modern item stands for (null when it has none). */
    private static Item legacyOf(net.minecraft.world.item.Item item) {
        Item later = LaterVanilla1122.ITEMS.legacy(item);
        if (later != null) return later;
        if (item instanceof Legacy1122Item i) return i.legacy();
        if (item instanceof Legacy1122BlockItem b) return b.legacy();
        Object[] variant = Vanilla1122.legacyVariant(item);
        return variant != null ? (Item) variant[0] : Vanilla1122.legacyOf(item);
    }

    /** The modern stack for a legacy one: a view's own modern stack (its tag written back first), a new stack otherwise. */
    public static net.minecraft.world.item.ItemStack toModernLive(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
        var backing = stack.mcc$backing();
        if (backing != null && !backing.isEmpty()) {
            stack.mcc$commit();
            return backing;
        }
        return toModern(stack);
    }

    /** {@link #toModernLive} for slots the game reads many times per tick and frame: a view's tag is looked at only when something was written to it. */
    public static net.minecraft.world.item.ItemStack toModernRead(ItemStack stack) {
        var backing = stack == null ? null : stack.mcc$backing();
        if (backing == null || backing.isEmpty() || stack.isEmpty()) return toModernLive(stack);
        stack.mcc$commitWrites();
        return backing;
    }

    /** The legacy-meta component type, or null while the registry is not bound (unit tests, early loading). */
    private static net.minecraft.core.component.DataComponentType<Integer> legacyMetaType() {
        var holder = org.kylebeep.legacyconnector.core.data.CompatComponents.LEGACY_META;
        return holder.isBound() ? holder.get() : null;
    }

    /**
     * A legacy mod that sets the damage of a stack of a subtype item (IC2 Classic's mower and Nano saber switch on and off that way) selects
     * another subtype, which is another modern item: the stack the view stands for becomes that item in place (1.12 changed the stack
     * the slot held, and the modern stack's item is final, so it goes through the accessor, as 1.7.10's ItemStack.setItem does).
     */
    public static void followSubtype(ItemStack view, net.minecraft.world.item.ItemStack backing, int meta) {
        Item item = view.getItem();
        if (item == null || item.isDamageable() || item.getMaxDamage() > 0) return;
        if (item.mcc$vanillaModern != null) {
            followVanillaSubtype(item, backing, meta);
            return;
        }
        var meta$ = legacyMetaType();
        if (meta$ == null) return;
        if (!ItemBridge1122.hasVariant(item, meta)) {
            // no subtype for this value: it stays on the stack as a component
            if (meta > 0 && meta < Short.MAX_VALUE) backing.set(meta$, meta); else backing.remove(meta$);
            return;
        }
        backing.remove(meta$);
        net.minecraft.world.item.Item variant = ItemBridge1122.modern(item, meta);
        if (variant != null && variant != backing.getItem()) become(backing, variant);
    }

    /** The same for the game's own items (white wool set to 14 is red wool) and the number of a map. A value no item of today stands for changes nothing. */
    private static void followVanillaSubtype(Item item, net.minecraft.world.item.ItemStack backing, int meta) {
        if (meta < 0 || meta == Short.MAX_VALUE) return;
        if (backing.is(net.minecraft.world.item.Items.FILLED_MAP)) {
            backing.set(DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(meta));
            return;
        }
        var variant = Vanilla1122.modernVariant(item, meta);
        if (variant != backing.getItem() && vanillaNumber(item, variant) == meta) become(backing, variant);
    }

    /** Makes a modern stack another item in place, with its own components kept. */
    private static void become(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item item) {
        var patch = stack.getComponentsPatch();
        var access = (org.kylebeep.legacyconnector.mixin.ItemStackItemAccess) (Object) stack;
        access.legacyconnector$setItem(item);
        access.legacyconnector$setComponents(net.minecraft.core.component.PatchedDataComponentMap.fromPatch(item.components(), patch));
    }

    /** What a modern stack keeps beside its item that a view reads as metadata: a value no subtype stands for, or the number of a map. Null for neither. */
    public static Object numberValue(net.minecraft.world.item.ItemStack stack) {
        var type = legacyMetaType();
        Object value = type == null ? null : stack.get(type);
        return value != null ? value : stack.get(DataComponents.MAP_ID);
    }

    /** The metadata a modern stack stands for as a stack of this legacy item without durability, as {@link #fromModern} reads it; -1 when it says nothing. */
    public static int storedNumber(Item item, net.minecraft.world.item.ItemStack stack) {
        if (item.isDamageable() || item.getMaxDamage() > 0 || legacyOf(stack.getItem()) != item) return -1;
        var type = legacyMetaType();
        Integer value = type == null ? null : stack.get(type);
        if (value != null && value > 0) return value;
        var map = stack.get(DataComponents.MAP_ID);
        if (map != null) return map.id();
        int variant = variantMeta(stack.getItem());
        return variant >= 0 ? variant : vanillaNumber(item, stack.getItem());
    }

    /** The metadata under which a modern item is the legacy one, -1 when it is another item's or no subtype. */
    private static int vanillaNumber(Item item, net.minecraft.world.item.Item modern) {
        Object[] variant = Vanilla1122.legacyVariant(modern);
        return variant != null && variant[0] == item ? (Integer) variant[1] : -1;
    }

    /**
     * A mod of 1.8 to 1.11.2 gave the stack a slot holds another item ({@code stack.setItem}): the modern stack becomes that item in place and keeps its
     * tag and other components, also while the mod has its count at 0 (used up, turned into the other item, count raised again).
     */
    public static void followItem(ItemStack view, net.minecraft.world.item.ItemStack backing) {
        if (backing == net.minecraft.world.item.ItemStack.EMPTY) return;
        int count = backing.getCount();
        if (count <= 0) backing.setCount(1); // a stack of 0 hides its item and components
        try {
            if (backing.isEmpty()) return;
            net.minecraft.world.item.ItemStack now = toModern(new ItemStack(view.getItem(), 1, view.mcc$rawDamage()));
            if (now.isEmpty() || now.getItem() == backing.getItem()) return;
            become(backing, now.getItem());
            var meta = legacyMetaType();
            if (meta != null) {
                Integer value = now.get(meta);
                if (value == null) backing.remove(meta);
                else backing.set(meta, value);
            }
        } finally {
            if (count <= 0) backing.setCount(count);
        }
    }

    public static void touched(ItemStack view) {
        ownTouched().add(view);
    }

    /** Writes the tags of the views legacy code read on this thread since the last flush back into their modern stacks. */
    public static void flushViews() {
        flush(ownTouched());
    }

    /** {@link #flushViews} at the end of a level tick: the server's also takes what worker threads left, which have no tick of their own. */
    public static void flushTick() {
        flushViews();
        if (WORKERS_TOUCHED.isEmpty() || !net.neoforged.fml.util.thread.EffectiveSide.get().isServer()) return;
        java.util.List<java.util.Set<ItemStack>> workers;
        synchronized (WORKERS_TOUCHED) {
            workers = new java.util.ArrayList<>(WORKERS_TOUCHED.values());
        }
        for (var touched : workers) flush(touched);
    }

    private static void flush(java.util.Set<ItemStack> touched) {
        if (touched.isEmpty()) return;
        ItemStack[] views;
        synchronized (touched) {
            views = touched.toArray(new ItemStack[0]);
            touched.clear();
        }
        for (ItemStack v : views) {
            try {
                v.mcc$commit();
            } catch (RuntimeException e) {
                // a tag a modern component cannot hold stays with the legacy view
            }
        }
    }

    /**
     * A recipe's item that no 1.12.2 mod registered, named as the 1.12.2 release of another version's mod names it ({@code botania:managlasspane}
     * for 1.7.10 Botania's {@code manaGlassPane}): that item's stack, or null.
     */
    public static ItemStack foreign(String name, int data, int count) {
        var id = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name);
        var modern = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignStack("1.12.2", id.getNamespace(), id.getResourcePath(),
                data == 32767 ? 0 : data);
        if (modern.isEmpty()) return null;
        ItemStack out = fromModern(modern.copyWithCount(Math.max(1, count)));
        return out == null || out.isEmpty() ? null : out;
    }

    public static ItemStack fromModern(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        Item legacy;
        int meta;
        boolean standIn = false;
        // the game's own deepslate ore is the stone ore to legacy code, marked so it converts back to the deepslate one
        var stoneOre = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.stoneOreItem(stack.getItem());
        Item oreView = stoneOre == null ? null : Vanilla1122.legacyOf(stoneOre);
        if (oreView != null) {
            legacy = oreView;
            meta = 0;
        } else if (stack.getItem() instanceof Legacy1122Item i) {
            legacy = i.legacy();
            meta = i.meta();
        } else if (stack.getItem() instanceof Legacy1122BlockItem b) {
            legacy = b.legacy();
            meta = b.meta();
        } else if (LaterVanilla1122.ITEMS.legacy(stack.getItem()) != null) {
            // a vanilla item a mod's own plain item stands for (LaterVanilla1122): that mod item, so the mod's own checks match
            legacy = LaterVanilla1122.ITEMS.legacy(stack.getItem());
            meta = 0;
        } else {
            Object[] variant = Vanilla1122.legacyVariant(stack.getItem());
            legacy = variant != null ? (Item) variant[0] : Vanilla1122.legacyOf(stack.getItem());
            if (legacy == null) {
                // a generated bucket of a 1.12.2 fluid: Forge's universal bucket holding it
                ItemStack bucket = FluidBridge1122.legacyBucketStack(stack);
                if (bucket != null) return bucket;
                // an item 1.12.2 never had (a post-1.12 vanilla item, a modern mod's): its legacy stand-in, so legacy code can hold, move and hand it back
                standIn = true;
                legacy = Vanilla1122.standIn(org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignBase("1.12.2", stack.getItem()));
            }
            meta = variant != null ? (Integer) variant[1] : 0;
        }
        // a damageable item's metadata is its damage; but an item with subtypes that only claims to be damageable (CoFH's multi-tier energy items
        // report isDamageable() for the charge bar) keeps its subtype in the variant, not in a durability the modern item does not have
        if (!standIn && legacy.getHasSubtypes() && stack.getMaxDamage() <= 0 && variantMeta(stack.getItem()) >= 0) {
            // keeps the variant's subtype
        } else if (legacy.isDamageable() || stack.isDamageableItem()) {
            meta = storedDamage(stack);
        }
        if (standIn) {
            int foreign = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignDamage("1.12.2", stack);
            if (foreign >= 0) meta = foreign;
        }
        var mapId = stack.get(DataComponents.MAP_ID);
        if (mapId != null) meta = mapId.id();
        var legacyMetaType = legacyMetaType();
        var legacyMeta = standIn || legacyMetaType == null ? null : stack.get(legacyMetaType);
        if (legacyMeta != null && legacyMeta > 0) meta = legacyMeta;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag dataTag = data == null ? null : data.copyTag();
        dataTag = WrittenBooks1122.mergeFromModern(stack, dataTag);
        if (dataTag != null && !standIn && dataTag.contains(DAMAGE_VALUE, 3)) {
            meta = dataTag.getInt(DAMAGE_VALUE);
            dataTag.remove(DAMAGE_VALUE);
            if (dataTag.isEmpty()) dataTag = null;
        }
        dataTag = ItemTags1122.PARTS.show(stack, dataTag == null ? new net.minecraft.nbt.CompoundTag() : dataTag);
        if (data == null && dataTag.isEmpty()) dataTag = null;
        ItemStack out = new ItemStack(legacy, stack.getCount(), meta);
        if (dataTag != null && legacy.mcc$stackView != null) legacy.mcc$stackView.read(dataTag);
        if (dataTag != null) out.setTagCompound(new NBTTagCompound(dataTag));
        if (stack.getItem() == net.minecraft.world.item.Items.WRITTEN_BOOK && stack.has(DataComponents.WRITTEN_BOOK_CONTENT))
            out.mcc$bookBaseline = dataTag == null ? new net.minecraft.nbt.CompoundTag() : dataTag.copy();
        if (stack.getItem() == net.minecraft.world.item.Items.ENCHANTED_BOOK) StoredEnchantments1122.fromModern(stack, out);
        // the item's modern enchantments (enchanting table, anvil, modern loot) as its ench list, which 1.12 code reads
        else if (stack.isEnchanted() || stack.getComponentsPatch().get(DataComponents.ENCHANTMENTS) != null) StoredEnchantments1122.enchFromModern(stack, out);
        if (standIn) keepComponents(stack, out);
        else out.mcc$modernExtra = modernOnly(stack);
        out.mcc$capKey(stack);
        out.mcc$deepslate = oreView != null || stack.getItem() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreItem1122;
        for (Hook hook : HOOKS) hook.fromModern(stack, out);
        // last: what neither the old keys nor a hook shows
        if (!standIn && out.mcc$modernExtra != null) out.mcc$putParts(partsTag(stack, legacy, out.mcc$rawDamage(), out.getTagCompound()));
        return out;
    }

    /** The subtype of a mod item's variant (-1 for anything else). */
    private static int variantMeta(net.minecraft.world.item.Item item) {
        if (item instanceof Legacy1122Item i) return i.meta();
        if (item instanceof Legacy1122BlockItem b) return b.meta();
        return -1;
    }

    /** The registries saved stacks are written with: the running server's, else the client level's, else the built-in ones. */
    public static net.minecraft.core.HolderLookup.Provider registries() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        if (net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            var client = StacksClient1122.registries();
            if (client != null) return client;
        }
        return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    }

    /**
     * The key under which a legacy tag carries the components neither damage nor the old keys say; never part of the modern stack's data. A legacy stack
     * was its item, damage and tag, and a mod's storage may keep just those and build the stack from them again. An item of the old game or of a mod has
     * the key only when something would be missing without it; a stand-in's holds all its changed components. Saves of earlier builds have the key beside
     * the tag ({@link ItemStack#mcc$takeParts}).
     */
    public static final String COMPONENTS = "mcc$components";

    /** A stand-in's stack keeps the modern stack's component changes (enchantments, contents, names...) in its tag, so they come back unchanged. */
    private static void keepComponents(net.minecraft.world.item.ItemStack stack, ItemStack out) {
        out.mcc$putParts(standInParts(stack, out.mcc$rawDamage()));
    }

    /** Null when there is nothing, or nothing that can be written: the stack still travels with its item and count. */
    private static net.minecraft.nbt.Tag standInParts(net.minecraft.world.item.ItemStack stack, int damage) {
        var patch = org.kylebeep.legacyconnector.core.LegacyStackData.withoutCaps(stack.getComponentsPatch());
        // the wear is the legacy stack's metadata, which legacy code changes: a second copy of it here put the old wear back
        if (stack.getItem().components().has(DataComponents.MAX_DAMAGE) && damage == stack.getDamageValue()) patch = patch.forget(t -> t == DataComponents.DAMAGE);
        return org.kylebeep.legacyconnector.core.data.PatchTags.write(patch);
    }

    /** Whether a legacy item stands for one the old game never had and no mod asked the number of yet: {@link #fromModern} makes its stacks with {@link #keepComponents}. */
    private static boolean standsIn(Item item) {
        return item != null && item.mcc$vanillaModern instanceof net.minecraft.world.item.Item modern && legacyOf(modern) == null;
    }

    /**
     * What a legacy stack of {@code item} that stands for {@code stack} carries under {@link #COMPONENTS}, or null for nothing.
     *
     * @param tag the legacy tag as it is otherwise; a {@link #COMPONENTS} in it does not count
     */
    public static net.minecraft.nbt.Tag partsTag(net.minecraft.world.item.ItemStack stack, Item item, int damage, NBTTagCompound tag) {
        if (stack.getComponentsPatch().isEmpty()) return null;
        if (standsIn(item)) return standInParts(stack, damage);
        var extra = modernOnly(stack);
        if (extra == null) return null;
        var shown = withoutParts(tag == null ? null : tag.mcc$modern());
        extra = extra.forget(t -> shown(stack, t, shown));
        if (extra.isEmpty()) return null;
        if (asked(extra)) {
            try {
                ItemStack old = new ItemStack(item, 1, damage);
                if (shown != null) old.setTagCompound(new NBTTagCompound(shown.copy()));
                var said = toModern(old);
                extra = extra.forget(t -> java.util.Objects.equals(said.get(t), stack.get(t)));
            } catch (RuntimeException | LinkageError e) {
                // nothing is known of what the tag says: said twice is better than lost
            }
        }
        return org.kylebeep.legacyconnector.core.data.PatchTags.write(extra);
    }

    /** Whether an old key of the tag says the whole component; the question for most changed stacks (a name, enchantments), so it makes no stack. */
    private static boolean shown(net.minecraft.world.item.ItemStack stack, net.minecraft.core.component.DataComponentType<?> type, net.minecraft.nbt.CompoundTag tag) {
        if (type == StoredEnchantments1122.typeFor(stack)) return StoredEnchantments1122.shown(stack, tag);
        var part = ItemTags1122.PARTS.of(stack, type);
        return part != null && part.saysAll(stack);
    }

    /** Whether the tag, or a mod's hook, may say one of these in a way only the conversion knows. Of the game's other components nothing does. */
    private static boolean asked(net.minecraft.core.component.DataComponentPatch parts) {
        for (var e : parts.entrySet()) {
            var type = e.getKey();
            var id = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id == null || !id.getNamespace().equals("minecraft") || ItemTags1122.PARTS.knows(type) || type == DataComponents.WRITTEN_BOOK_CONTENT
                    || type == DataComponents.ENCHANTMENTS || type == DataComponents.STORED_ENCHANTMENTS) return true;
        }
        return false;
    }

    public static boolean hasParts(NBTTagCompound tag) {
        return tag != null && tag.mcc$modern().contains(COMPONENTS);
    }

    /** The tag without {@link #COMPONENTS}: the same object when it has none, null when it is there for that alone. */
    public static net.minecraft.nbt.CompoundTag withoutParts(net.minecraft.nbt.CompoundTag tag) {
        if (tag == null || !tag.contains(COMPONENTS)) return tag;
        if (tag.size() == 1) return null;
        var out = tag.copy();
        out.remove(COMPONENTS);
        return out;
    }

    /** {@link #withoutParts(net.minecraft.nbt.CompoundTag)} of a legacy tag. */
    public static NBTTagCompound withoutParts(NBTTagCompound tag) {
        if (!hasParts(tag)) return tag;
        var out = withoutParts(tag.mcc$modern());
        return out == null ? null : new NBTTagCompound(out);
    }

    /** The stack as a mod made it, for a question about its kind: a copy without today's parts, the same stack when it has none. */
    public static ItemStack withoutParts(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (!hasParts(tag)) return stack;
        ItemStack out = stack.copy();
        out.mcc$modernExtra = null;
        out.setTagCompound(withoutParts(tag));
        return out;
    }

    /** A copy of the tag with these parts beside the ones it has; those win. */
    public static NBTTagCompound withParts(NBTTagCompound tag, net.minecraft.nbt.CompoundTag parts) {
        var out = tag == null ? new net.minecraft.nbt.CompoundTag() : tag.mcc$modern().copy();
        var all = parts.copy();
        if (out.get(COMPONENTS) instanceof net.minecraft.nbt.CompoundTag own) for (String key : own.getAllKeys()) all.put(key, own.get(key));
        out.put(COMPONENTS, all);
        return new NBTTagCompound(out);
    }

    /** What a tag's {@link #COMPONENTS} say that an item of the old game or of a mod keeps beside its tag too; null for none, and for a stand-in. */
    public static net.minecraft.core.component.DataComponentPatch partsOf(Item item, NBTTagCompound tag) {
        if (!hasParts(tag) || standsIn(item)) return null;
        var parts = readExtra(tag);
        parts = parts == null ? null : parts.forget(Stacks1122::converted);
        return parts == null || parts.isEmpty() ? null : parts;
    }

    /** Puts the parts of a tag on the modern stack a view stands for. */
    public static void applyParts(net.minecraft.nbt.Tag parts, net.minecraft.world.item.ItemStack stack) {
        stack.applyComponents(org.kylebeep.legacyconnector.core.data.PatchTags.read(parts).forget(Stacks1122::converted));
    }

    /**
     * Beside a saved stack: the components {@link #modernOnly} carries that its tag does not (a mod gave the stack a tag of its own). What the written tag
     * says itself is left out: a mod that takes a name or an enchantment out of the saved tag means it.
     *
     * <p>For a mod's own item the parts stand beside the tag as well: releases up to 0.6.4 read them only there ({@code toModern} took the key out of such
     * an item's tag unread), so a world that goes back to one keeps them.</p>
     */
    public static void writeExtra(ItemStack stack, NBTTagCompound tag) {
        net.minecraft.nbt.CompoundTag modern = tag.mcc$modern();
        if (modern.contains(COMPONENTS)) modern.remove(COMPONENTS); // a mod writes into a tag it read
        var backing = stack.mcc$backing();
        var extra = backing != null && !backing.isEmpty() ? modernOnly(backing) : stack.mcc$modernExtra;
        if (extra == null || stack.isEmpty()) return;
        var encoded = org.kylebeep.legacyconnector.core.data.PatchTags.write(unsaid(extra, stack.getItem().mcc$vanillaModern == null ? withoutPartsInside(modern) : modern));
        if (encoded != null) modern.put(COMPONENTS, encoded);
    }

    /** A saved stack as a release that does not read {@link #COMPONENTS} in its tag sees it. */
    private static net.minecraft.nbt.CompoundTag withoutPartsInside(net.minecraft.nbt.CompoundTag written) {
        if (!(written.get("tag") instanceof net.minecraft.nbt.CompoundTag tag) || !tag.contains(COMPONENTS)) return written;
        var out = written.copy();
        out.getCompound("tag").remove(COMPONENTS);
        return out;
    }

    /** The components of {@code extra} that the saved stack {@code written} does not say itself. */
    private static net.minecraft.core.component.DataComponentPatch unsaid(net.minecraft.core.component.DataComponentPatch extra, net.minecraft.nbt.CompoundTag written) {
        try {
            var said = toModern(new ItemStack(new NBTTagCompound(written.copy()))).getComponentsPatch();
            return extra.forget(t -> said.get(t) != null);
        } catch (RuntimeException | LinkageError e) {
            return extra; // nothing is known of what the tag says: said twice is better than lost
        }
    }

    /** What is under {@link #COMPONENTS} in a saved stack (beside its tag) or in a tag; null for nothing. */
    public static net.minecraft.core.component.DataComponentPatch readExtra(NBTTagCompound tag) {
        var saved = org.kylebeep.legacyconnector.core.data.PatchTags.read(tag.mcc$modern().get(COMPONENTS));
        return saved.isEmpty() ? null : saved;
    }

    /** Applies the components the tag carries, and takes them out of the custom data. */
    private static void restoreComponents(Item item, net.minecraft.nbt.CompoundTag data, net.minecraft.world.item.ItemStack out) {
        var saved = data.get(COMPONENTS);
        if (saved == null) return;
        data.remove(COMPONENTS);
        if (standsIn(item)) out.applyComponents(org.kylebeep.legacyconnector.core.data.PatchTags.read(saved));
        else applyParts(saved, out);
    }
}
