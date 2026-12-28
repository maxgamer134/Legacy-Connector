package org.kylebeep.legacyconnector.api.internal;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.api.LegacyApi;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/** {@code LegacyOreDictionary}: read-only views of the legacy ore dictionaries as modern stacks. */
public final class OreViews {
    private static final int WILDCARD = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE;

    private OreViews() {}

    /** True for the versions that have an ore dictionary (1.4.7 to 1.7.10 share the 1.7.10 shim's one, 1.12.2 has its own). */
    public static boolean has(LegacyVersion version) {
        return version != null && (is1122(version) || shimFamily(version));
    }

    private static boolean is1122(LegacyVersion v) {
        return v == LegacyVersion.V1_12_2 || v == LegacyVersion.V1_11_2 || v == LegacyVersion.V1_10_2 || v == LegacyVersion.V1_9_4 || v == LegacyVersion.V1_8_9;
    }

    private static boolean shimFamily(LegacyVersion v) {
        return v == LegacyVersion.V1_7_10 || v == LegacyVersion.V1_6_4 || v == LegacyVersion.V1_5_2 || v == LegacyVersion.V1_4_7 || v == LegacyVersion.V1_2_5 || v == LegacyVersion.V1_3_2 || v == LegacyVersion.V1_1 || v == LegacyVersion.V1_0 || v == LegacyVersion.V1_7_2;
    }

    public static List<String> names(LegacyVersion version) {
        if (!has(version)) return List.of();
        TreeSet<String> out = new TreeSet<>();
        if (is1122(version)) {
            for (var e : legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.mcc$registrations().entrySet()) if (!e.getValue().isEmpty()) out.add(e.getKey());
        } else {
            for (var e : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$registrations().entrySet()) if (!e.getValue().isEmpty()) out.add(e.getKey());
        }
        return List.copyOf(out);
    }

    public static List<ItemStack> stacks(String oreName, LegacyVersion version) {
        if (oreName == null || !has(version)) return List.of();
        List<ItemStack> out = new ArrayList<>();
        if (is1122(version)) {
            var list = legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.mcc$registrations().get(oreName);
            if (list == null) return List.of();
            for (var s : new ArrayList<>(list)) {
                if (s == null || s.isEmpty()) continue;
                var one = s.mcc$rawDamage() == WILDCARD ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(s.getItem(), 1, 0) : s;
                add(out, Stacks1122.toModern(one));
            }
        } else {
            Map<String, List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack>> all = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$registrations();
            var list = all.get(oreName);
            if (list == null) return List.of();
            for (var s : new ArrayList<>(list)) {
                if (s == null || s.getItem() == null) continue;
                add(out, ItemBridge.toModern(s.getItem(), 1, s.getItemDamage() == WILDCARD ? 0 : s.getItemDamage()));
            }
        }
        return List.copyOf(out);
    }

    private static void add(List<ItemStack> out, ItemStack modern) {
        if (modern == null || modern.isEmpty()) return;
        for (ItemStack have : out) if (ItemStack.isSameItemSameComponents(have, modern)) return;
        out.add(modern);
    }

    public static List<String> namesOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        LegacyVersion version = LegacyApi.versionOf(stack).orElse(null);
        if (!has(version)) return List.of();
        TreeSet<String> out = new TreeSet<>();
        if (is1122(version)) {
            var legacy = Stacks1122.fromModern(stack);
            if (legacy.isEmpty()) return List.of();
            for (int id : legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) out.add(legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreName(id));
        } else {
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack.copy());
            if (legacy == null || legacy.getItem() == null) return List.of();
            for (int id : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) out.add(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(id));
        }
        out.remove("Unknown");
        return List.copyOf(out);
    }

    private static volatile Field iconString;

    /** The texture name ({@code setTextureName}) of a 1.4.7 to 1.7.10 item; later versions name textures in model files, not in code. */
    public static Optional<Identifier> iconOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        LegacyVersion version = LegacyApi.versionOf(stack).orElse(null);
        if (version == null || !shimFamily(version)) return Optional.empty();
        try {
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack.copy());
            if (legacy == null || legacy.getItem() == null) return Optional.empty();
            Field f = iconString;
            if (f == null) {
                f = legacyconnector.v1_7_10.net.minecraft.item.Item.class.getDeclaredField("iconString");
                f.setAccessible(true);
                iconString = f;
            }
            Object name = f.get(legacy.getItem());
            if (!(name instanceof String s) || s.isBlank()) return Optional.empty();
            return Optional.ofNullable(Identifier.tryParse(s.indexOf(':') < 0 ? "minecraft:" + s.toLowerCase(java.util.Locale.ROOT) : s));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }
}
