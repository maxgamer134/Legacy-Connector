package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: 1.12.2 add-ons' modifiers ({@code IModifier}) at the stations of Tinkers' Construct 1.7.10, as
 * one more {@code ItemModifier} there. The add-on's own code decides about the items ({@code matches}), the tool ({@code canApply}) and the effect
 * ({@code apply}); the modifier slot it uses is the 1.7.10 tool's. The station takes one item of each slot, as for every 1.7.10 modifier.
 */
public final class Modifiers1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static Method allModifiers, modifier, identifier, matches, canApply, apply, applyEffect, removeMatch;

    private Modifiers1122On1710() {}

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> registry = Class.forName(API + "library.TinkerRegistry", true, loader);
        Class<?> type = Class.forName(API + "library.modifiers.IModifier", true, loader);
        var stack = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
        allModifiers = registry.getMethod("getAllModifiers");
        modifier = registry.getMethod("getModifier", String.class);
        identifier = type.getMethod("getIdentifier");
        matches = type.getMethod("matches", NonNullList.class);
        canApply = type.getMethod("canApply", stack, stack);
        apply = type.getMethod("apply", stack);
        applyEffect = type.getMethod("applyEffect", NBTTagCompound.class, NBTTagCompound.class);
        Class<?> base = Class.forName("tconstruct.library.modifier.ItemModifier", true, loader);
        Class.forName("tconstruct.library.crafting.ModifyBuilder", true, loader).getMethod("registerModifier", base).invoke(null,
                ToolModClasses1710.create("AddonModifier1122", base, Modifiers1122On1710.class,
                        Map.of("matches", "matches", "modify", "modify", "addMatchingEffect", "noEffect"), "1.12.2"));
    }

    /** {@code ItemModifier.matches}: whether an add-on's modifier takes exactly these items for this tool. */
    public static boolean matches(ItemStack[] items, ItemStack tool) {
        return modified(items, tool) != null;
    }

    /** {@code ItemModifier.modify}. */
    public static void modify(ItemStack[] items, ItemStack tool) {
        CompoundTag tag = modified(items, tool);
        if (tag != null) tool.mcc$modern().set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** {@code ItemModifier.addMatchingEffect}: 1.7.10 draws a layer by number here; a 1.12.2 modifier has none. */
    public static void noEffect(ItemStack tool) {}

    private static CompoundTag modified(ItemStack[] items, ItemStack tool) {
        if (items == null || tool == null || tool.mcc$modern().isEmpty()) return null;
        var in = NonNullList.withSize(items.length, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        int filled = 0;
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null || items[i].mcc$modern().isEmpty()) continue;
            in.set(i, Stacks1122.fromModern(items[i].mcc$modern().copyWithCount(1)));
            filled++;
        }
        if (filled == 0) return null;
        try {
            CompoundTag before = null;
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack view = null;
            // as 1.12.2's ToolBuilder.tryModifyTool: each modifier as often as the items allow, and no item may be left over
            for (Object mod : new ArrayList<>((Collection<?>) allModifiers.invoke(null))) {
                if (ToolStandIns1122.OWN_MODIFIERS.contains((String) identifier.invoke(mod))) continue;
                Object match;
                while (filled > 0 && (match = ((Optional<?>) matches.invoke(mod, in)).orElse(null)) != null) {
                    if (view == null) {
                        var work = tool.mcc$modern().copy();
                        before = ToolStandIns1122.listed(work);
                        if (before == null) return null;
                        view = Stacks1122.fromModern(work);
                    }
                    for (int n = match.getClass().getField("amount").getInt(match); n > 0; n--) {
                        if (!(boolean) canApply.invoke(mod, view.copy(), view)) return null;
                        apply.invoke(mod, view);
                    }
                    if (removeMatch == null) removeMatch = match.getClass().getEnclosingClass().getMethod("removeMatch", NonNullList.class, match.getClass());
                    removeMatch.invoke(null, in, match);
                    int left = 0;
                    for (var s : in) if (!s.isEmpty()) left++;
                    if (left >= filled) return null;
                    filled = left;
                }
            }
            if (view == null || filled > 0) return null;
            CompoundTag after = view.getTagCompound().mcc$modern().copy();
            stats(before, after);
            ToolStats1710.keep(after);
            return after;
        } catch (InvocationTargetException e) {
            // TinkerGuiException is the add-on's "not on this tool"
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (!cause.getClass().getSimpleName().equals("TinkerGuiException") && FAILED.add(cause.toString()))
                LOG.warn("A 1.12.2 modifier failed at a 1.7.10 tool station (logged once)", cause);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (FAILED.add(e.toString())) LOG.warn("A 1.12.2 modifier could not be asked at a 1.7.10 tool station (logged once)", e);
        }
        return null;
    }

    /**
     * 1.12.2 works a tool's numbers out again from its materials after each modifier. Here they are the 1.7.10 tool's, with its own modifiers in them, so
     * the difference the 1.12.2 modifiers make on the unmodified tool, before and after, is added instead.
     */
    private static void stats(CompoundTag before, CompoundTag after) throws ReflectiveOperationException {
        CompoundTag was = effect(before), now = effect(after), stats = before.getCompoundOrEmpty(ToolStats1710.STATS).copy();
        CompoundTag changed = after.getCompoundOrEmpty(ToolStats1710.STATS);
        for (String key : changed.keySet()) if (!stats.contains(key)) stats.put(key, changed.get(key).copy());
        int slots = after.getCompoundOrEmpty("TinkerData").getIntOr("UsedModifiers", 0) - before.getCompoundOrEmpty("TinkerData").getIntOr("UsedModifiers", 0);
        add(stats, was, now, -slots);
        after.put(ToolStats1710.STATS, stats);
    }

    static void add(CompoundTag stats, CompoundTag was, CompoundTag now, int freeModifiers) {
        for (String key : new String[] {"Durability", "HarvestLevel", "FreeModifiers"}) {
            int difference = now.getIntOr(key, 0) - was.getIntOr(key, 0) + (key.equals("FreeModifiers") ? freeModifiers : 0);
            if (difference != 0) stats.putInt(key, stats.getIntOr(key, 0) + difference);
        }
        for (String key : new String[] {"MiningSpeed", "Attack", "AttackSpeedMultiplier"}) {
            float difference = now.getFloatOr(key, 0.0F) - was.getFloatOr(key, 0.0F);
            if (difference != 0) stats.putFloat(key, stats.getFloatOr(key, 0.0F) + difference);
        }
    }

    /** The unmodified tool's {@code Stats} after the effects of the modifiers the tag lists. */
    private static CompoundTag effect(CompoundTag tool) throws ReflectiveOperationException {
        CompoundTag root = tool.copy();
        root.put(ToolStats1710.STATS, root.getCompoundOrEmpty("StatsOriginal").copy());
        NBTTagCompound legacy = new NBTTagCompound(root);
        Set<String> applied = new java.util.HashSet<>();
        for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(tool.getCompoundOrEmpty("TinkerData"), "Modifiers", Tag.TAG_STRING)) applied.add(org.kylebeep.legacyconnector.core.OldNbt.string(t));
        ListTag modifiers = org.kylebeep.legacyconnector.core.OldNbt.list(tool, "Modifiers", Tag.TAG_COMPOUND);
        for (int i = 0; i < modifiers.size(); i++) {
            CompoundTag entry = modifiers.getCompoundOrEmpty(i).copy();
            if (!applied.contains(entry.getStringOr("identifier", ""))) continue; // a material's trait
            Object mod = modifier.invoke(null, entry.getStringOr("identifier", ""));
            if (mod != null) applyEffect.invoke(mod, legacy, new NBTTagCompound(entry));
        }
        return legacy.mcc$modern().getCompoundOrEmpty(ToolStats1710.STATS);
    }
}
