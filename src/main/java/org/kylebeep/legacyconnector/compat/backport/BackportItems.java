package org.kylebeep.legacyconnector.compat.backport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.PotionContents;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Brewing1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;

/**
 * Saved stacks of the copies become the game's items, wherever they are: containers, players, item frames, trades, stacks inside stacks. The registry alias
 * of the old id ({@code core/MissingContent}) would be enough for a plain item; a potion's number, a banner's pattern and a hive's bees are kept
 * differently, an enchantment the game does not know makes it drop the whole stack, and an item its mod still registers has no alias.
 */
public final class BackportItems {
    private static final String META = "legacyconnector:legacy_meta", DATA = "minecraft:custom_data", BLOCK_DATA = "BlockEntityTag";
    /** The items that keep something in their damage or tag which the game keeps elsewhere. */
    private static final String ARROW = "etfuturum:tipped_arrow", LINGERING = "etfuturum:lingering_potion", BANNER = "etfuturum:banner";
    private static final Set<String> HIVES = Set.of("etfuturum:beehive", "etfuturum:bee_nest");
    /** The mod's enchantments and effect under the ids the layer gave them. */
    static final Map<String, String> RENAMED = Map.of("etfuturum:frost_walker", "minecraft:frost_walker", "etfuturum:mending", "minecraft:mending",
            "etfuturum:swift_sneak", "minecraft:swift_sneak", "etfuturum:levitation", "minecraft:levitation", "etfuturum:legacy_potion_27", "minecraft:levitation");

    private BackportItems() {}

    /**
     * Rewrites every stack, entity, block state, enchantment and effect of the copies inside {@code tag}. The data a legacy tile entity keeps for itself is
     * left alone: its stacks are in the old form, which is translated when the mod reads it.
     *
     * @return whether anything changed
     */
    static boolean walk(Tag tag, HolderLookup.Provider registries) {
        boolean changed = false;
        if (tag instanceof ListTag list) {
            if (list.getElementType() != Tag.TAG_COMPOUND && list.getElementType() != Tag.TAG_LIST) return false;
            for (Tag t : list) changed |= walk(t, registries);
            return changed;
        }
        if (!(tag instanceof CompoundTag c)) return false;
        String id = c.contains("id", Tag.TAG_STRING) ? c.getString("id") : "";
        if (id.equals(BackportWorlds.TILE)) return false;
        for (String key : List.copyOf(c.getAllKeys())) {
            changed |= walk(c.get(key), registries);
            String now = RENAMED.get(key);
            if (now == null) continue;
            Tag level = c.get(key);
            c.remove(key);
            if (!c.contains(now)) c.put(now, level);
            changed = true;
        }
        if (c.contains("Name", Tag.TAG_STRING) && (c.size() == 1 || c.size() == 2 && c.contains("Properties", Tag.TAG_COMPOUND))) {
            var state = BackportWorlds.convert(c);
            if (state != null) {
                c.remove("Properties");
                c.merge(NbtUtils.writeBlockState(state));
                changed = true;
            }
        }
        if (id.isEmpty()) return changed;
        if (c.contains("count", Tag.TAG_ANY_NUMERIC)) return stack(c, id, registries) | changed;
        String effect = RENAMED.get(id);
        if (effect != null && c.contains("duration", Tag.TAG_ANY_NUMERIC)) {
            c.putString("id", effect);
            return true;
        }
        return BackportEntities.convert(c, id, registries) | changed;
    }

    /** A stack in the game's form. */
    private static boolean stack(CompoundTag c, String id, HolderLookup.Provider registries) {
        String egg = egg(id);
        if (egg != null) {
            c.putString("id", egg);
            return true;
        }
        BackportWorlds.Named n = BackportWorlds.savedItem(id);
        if (n == null) return false;
        CompoundTag components = c.getCompound("components");
        int damage = components.contains(META, Tag.TAG_ANY_NUMERIC) ? components.getInt(META) : Math.max(0, n.meta());
        ResourceLocation to = target(n.name(), damage, components.getCompound(DATA));
        if (to == null) return false; // the pack keeps this copy, or it is the mod's own
        components.remove(META);
        special(n.name(), damage, components, registries);
        c.putString("id", to.toString());
        if (components.isEmpty()) c.remove("components");
        else c.put("components", components);
        return true;
    }

    /** The game's spawn egg for the egg the layer made of a mob the mod no longer registers ({@code LegacySpawnEggs}), or null. */
    private static String egg(String id) {
        if (!id.startsWith("etfuturum:") || !id.endsWith("_spawn_egg")) return null;
        String mob = id.substring(0, id.length() - "_spawn_egg".length()), now = BackportEntities.id(mob);
        return !now.equals(mob) && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(now + "_spawn_egg")) ? now + "_spawn_egg" : null;
    }

    private static ResourceLocation target(String name, int damage, CompoundTag data) {
        if (name.equals(BackportBoxes.NAME)) return BackportBoxes.item(data);
        CompoundTag block = data.getCompound(BLOCK_DATA);
        if (name.equals(BANNER) && block.contains("Base")) damage = block.getInt("Base");
        return BackportWorlds.idOf(false, name, damage);
    }

    private static boolean isSpecial(String name) {
        return name.equals(ARROW) || name.equals(LINGERING) || name.equals(BANNER) || HIVES.contains(name) || name.equals(BackportBoxes.NAME);
    }

    /** Moves what the mod kept in the damage and the tag ({@code minecraft:custom_data} of {@code components}) to the game's own components. */
    private static void special(String name, int damage, CompoundTag components, HolderLookup.Provider registries) {
        if (!isSpecial(name)) return;
        CompoundTag data = components.getCompound(DATA), block = data.getCompound(BLOCK_DATA);
        if (name.equals(ARROW) || name.equals(LINGERING)) {
            boolean arrow = name.equals(ARROW);
            if (!components.contains("minecraft:potion_contents")) {
                PotionContents contents = contents(damage, data, arrow);
                if (!contents.equals(PotionContents.EMPTY)) components.put("minecraft:potion_contents", PotionContents.CODEC.encodeStart(NbtOps.INSTANCE, contents).getOrThrow());
            }
            if (arrow) data.remove("Potion");
            data.remove("CustomPotionEffects");
        } else if (name.equals(BANNER)) {
            ListTag patterns = BackportTiles.patterns(block.getList("Patterns", Tag.TAG_COMPOUND));
            if (!patterns.isEmpty()) components.put("minecraft:banner_patterns", patterns);
            data.remove(BLOCK_DATA);
        } else if (name.equals(BackportBoxes.NAME)) {
            BackportBoxes.contents(components, data, registries);
        } else {
            if (block.contains("Bees")) components.put("minecraft:bees", BackportTiles.bees(block.getList("Bees", Tag.TAG_COMPOUND), registries));
            if (block.contains("honeyLevel")) {
                CompoundTag state = new CompoundTag();
                state.putString("honey_level", Integer.toString(Math.clamp(block.getInt("honeyLevel"), 0, 5)));
                components.put("minecraft:block_state", state);
            }
            data.remove(BLOCK_DATA);
        }
        if (data.isEmpty()) components.remove(DATA);
    }

    /**
     * The potion of an arrow or a lingering potion: the effects of its tag, else those of its number. The game itself shortens a named potion, to an eighth in
     * an arrow and a quarter in a cloud, as the mod did; effects listed one by one last as long as they say, in the mod and in the game.
     */
    static PotionContents contents(int damage, CompoundTag data, boolean arrow) {
        ListTag own = data.getList("CustomPotionEffects", Tag.TAG_COMPOUND);
        if (arrow && data.contains("Potion", Tag.TAG_COMPOUND)) {
            own = new ListTag();
            own.add(data.getCompound("Potion"));
        }
        if (!own.isEmpty()) {
            List<MobEffectInstance> effects = new ArrayList<>();
            for (int i = 0; i < own.size(); i++) {
                CompoundTag e = own.getCompound(i);
                Holder<MobEffect> effect = PotionBridge.effectOrNull(e.getByte("Id") & 255);
                if (effect != null) effects.add(new MobEffectInstance(effect, e.getInt("Duration"), e.getByte("Amplifier"), e.getBoolean("Ambient"), true));
            }
            return new PotionContents(Optional.empty(), Optional.empty(), effects);
        }
        if (arrow && damage == 0) return PotionContents.EMPTY;
        PotionContents of = Brewing1710.stackOf(damage).getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (of.customEffects().isEmpty()) return of;
        List<MobEffectInstance> shorter = new ArrayList<>();
        for (MobEffectInstance e : of.customEffects()) {
            int duration = e.getEffect().value().isInstantenous() ? e.getDuration() : Math.max(1, e.getDuration() / (arrow ? 8 : 4));
            shorter.add(new MobEffectInstance(e.getEffect(), duration, e.getAmplifier()));
        }
        return new PotionContents(of.potion(), of.customColor(), shorter);
    }

    /** A stack in the old form ({@code ItemBridge.writeLegacyNBT}) of one of the items that keep something elsewhere now; null for every other. */
    public static ItemStack legacy(NBTTagCompound old, java.util.function.Supplier<? extends HolderLookup.Provider> world) {
        if (!BackportSwitches.any()) return null;
        CompoundTag tag = old.mcc$modern();
        String egg = egg(tag.getString("mcc:item")); // its number is the mob's of that time
        if (egg != null) {
            var made = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(egg)), Math.max(1, org.kylebeep.legacyconnector.core.SavedCounts.read(tag)));
            ItemStack out = ItemStack.mcc$wrap(made);
            if (tag.contains("tag", Tag.TAG_COMPOUND)) out.setTagCompound(new NBTTagCompound(tag.getCompound("tag").copy()));
            ItemStack.mcc$set$stackSize(out, org.kylebeep.legacyconnector.core.SavedCounts.read(tag));
            return out;
        }
        String name = tag.contains("mcc:legacy") ? tag.getString("mcc:legacy") : tag.contains("id", Tag.TAG_STRING) ? tag.getString("id") : "";
        if (!isSpecial(name)) return null;
        CompoundTag data = tag.getCompound("tag").copy();
        int damage = Math.max(0, tag.getShort("Damage"));
        ResourceLocation to = target(name, damage, data);
        if (to == null) return null;
        HolderLookup.Provider registries = world.get();
        CompoundTag components = new CompoundTag(), made = new CompoundTag();
        if (!data.isEmpty()) components.put(DATA, data);
        special(name, damage, components, registries);
        CompoundTag rest = components.getCompound(DATA);
        components.remove(DATA);
        made.putString("id", to.toString());
        made.putInt("count", 1);
        if (!components.isEmpty()) made.put("components", components);
        var modern = net.minecraft.world.item.ItemStack.parse(registries, made).orElse(null);
        if (modern == null) return null;
        ItemStack out = ItemStack.mcc$wrap(modern);
        if (!rest.isEmpty()) {
            // the old keys that are left (a name, enchantments), on top of what the stack shows of its new components
            CompoundTag all = out.hasTagCompound() ? out.getTagCompound().mcc$modern().copy() : new CompoundTag();
            out.setTagCompound(new NBTTagCompound(all.merge(rest)));
        }
        ItemStack.mcc$set$stackSize(out, org.kylebeep.legacyconnector.core.SavedCounts.read(tag));
        return out;
    }

    /** Everything a player carries, before the game reads it. */
    public static void player(CompoundTag tag, HolderLookup.Provider registries) {
        if (BackportWorlds.active()) walk(tag, registries);
    }

    /** What a mod or the game keeps for the whole world. */
    public static void savedData(CompoundTag tag, HolderLookup.Provider registries) {
        if (BackportWorlds.active()) walk(tag, registries);
    }

    static boolean registered(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
    }
}
