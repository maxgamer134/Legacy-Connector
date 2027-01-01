package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;

/**
 * The 1.12.2 ore dictionary's view of modern item tags, as the 1.7.10 one has it: a name's tag ({@code ingotCopper} ->
 * {@code c:ingots/copper}) adds the modern items carrying it to {@code getOres}, and a stack's tags add their names to {@code getOreIDs}.
 * A modern mod's copper ingot then counts as {@code ingotCopper} to 1.12.2 machines and recipes, the same item of every mod as one. Items of
 * the isolated namespaces stay out. Remembered per name until the tags are bound again.
 */
public final class ModernOres1122 {
    private record Cached(int generation, List<net.minecraft.world.item.ItemStack> stacks) {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/OreDictionary");
    private static final ConcurrentHashMap<String, Cached> BY_NAME = new ConcurrentHashMap<>();
    private static volatile int generation;
    private static volatile boolean listening;

    private ModernOres1122() {}

    private static void listen() {
        if (listening) return;
        synchronized (ModernOres1122.class) {
            if (listening) return;
            listening = true;
            NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> {
                generation++;
                BY_NAME.clear();
                GameRecipes1122.tagsBound();
                publish();
            });
        }
    }

    /** Modern stacks in the tag of {@code name} (empty until tags are bound). */
    static List<net.minecraft.world.item.ItemStack> tagged(String name) {
        listen();
        int gen = generation;
        Cached known = BY_NAME.get(name);
        if (known != null && known.generation() == gen) return known.stacks();
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        try {
            TagKey<Item> key = TagKey.create(Registries.ITEM, OreDictBridge.tagFor(name));
            BuiltInRegistries.ITEM.getTag(key).ifPresent(set -> {
                for (var holder : set) if (!OreDictBridge.isolated(holder.value())) out.add(new net.minecraft.world.item.ItemStack(holder));
            });
        } catch (RuntimeException e) {
            // a name with no tag form
        }
        List<net.minecraft.world.item.ItemStack> stacks = List.copyOf(out);
        if (gen == generation) BY_NAME.put(name, new Cached(gen, stacks));
        return stacks;
    }

    /** Starts following tag reloads (mod construction: the first tags bound already publish the modern ores). */
    public static void init() {
        listen();
    }

    /**
     * Once tags are bound: modern ore blocks (the game's and modern mods', {@code c:ores/copper}) are registered under the legacy ore names,
     * as the 1.7.10 dictionary does. {@code getOres} answers them anyway, but a mod that keeps its own list from {@code OreRegisterEvent}
     * (an ore scanner, a miner, an ore processing registry) only hears of what is registered.
     */
    static synchronized void publish() {
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.12.2")) return;
        int added = 0;
        for (String name : legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreNames()) {
            if (name.length() < 4 || !name.startsWith("ore") || !Character.isUpperCase(name.charAt(3))) continue;
            try {
                added += publish(name);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Modern ores could not be registered as {}", name, e);
            }
        }
        if (added > 0) LOG.info("Registered {} modern ore block(s) in the 1.12.2 ore dictionary", added);
    }

    /** Registers the ore blocks of one name's tag; one a mod or script took out of the name's list stays out. */
    static int publish(String name) {
        var registered = legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.mcc$registrations().get(name);
        int added = 0;
        for (var m : tagged(name)) {
            if (!(m.getItem() instanceof net.minecraft.world.item.BlockItem)) continue;
            var s = Stacks1122.fromModern(m.copy());
            // legacy mods register their own items themselves
            if (s == null || s.isEmpty() || s.getItem().mcc$vanillaModern == null) continue;
            boolean have = legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.mcc$tookOut(name, s);
            if (registered != null) for (var r : registered) have |= legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.itemMatches(r, s, false);
            if (have) continue;
            legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.registerOre(name, s);
            added++;
        }
        return added;
    }

    private record Legacy(List<net.minecraft.world.item.ItemStack> of, List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks) {}

    /** The 1.12.2 stacks of {@link #tagged}, by name, for {@link #matches} only: nobody else gets these objects. */
    private static final ConcurrentHashMap<String, Legacy> LEGACY = new ConcurrentHashMap<>();

    /** Whether a modern item tagged for {@code name} is the stack's. */
    public static boolean matches(String name, legacyconnector.v1_12_2.net.minecraft.item.ItemStack input) {
        if (name == null) return false;
        List<net.minecraft.world.item.ItemStack> modern = tagged(name);
        if (modern.isEmpty()) return false;
        Legacy known = LEGACY.get(name);
        if (known == null || known.of() != modern) {
            List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks = new ArrayList<>();
            for (var m : modern) {
                var s = Stacks1122.fromModern(m.copy());
                if (s != null && !s.isEmpty()) stacks.add(s);
            }
            LEGACY.put(name, known = new Legacy(modern, stacks));
        }
        for (var s : known.stacks()) if (legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.itemMatches(s, input, false)) return true;
        return false;
    }

    /** Adds the modern items tagged for {@code name} to a getOres result, as 1.12.2 stacks, skipping items it already holds. */
    public static void addTagged(String name, List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> out) {
        if (name == null) return;
        List<net.minecraft.world.item.ItemStack> modern = tagged(name);
        if (modern.isEmpty()) return;
        Set<Object> wildcard = new java.util.HashSet<>();
        Set<Object> have = new java.util.HashSet<>();
        for (var s : out) {
            if (s == null || s.isEmpty()) continue;
            if (s.mcc$rawDamage() == legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) wildcard.add(s.getItem());
            else have.add(List.of(s.getItem(), s.mcc$rawDamage()));
        }
        for (var m : modern) {
            var s = Stacks1122.fromModern(m.copy());
            if (s == null || s.isEmpty() || wildcard.contains(s.getItem())) continue;
            if (have.add(List.of(s.getItem(), s.mcc$rawDamage()))) out.add(s);
        }
    }

    /** The ore names of a 1.12.2 stack's modern item tags. */
    public static Set<String> namesOf(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        Set<String> out = new LinkedHashSet<>();
        if (stack == null || stack.isEmpty()) return out;
        var modern = Stacks1122.toModern(stack.mcc$rawDamage() == legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE
                ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(stack.getItem(), 1, 0) : stack);
        if (modern.isEmpty() || OreDictBridge.isolated(modern.getItem())) return out;
        modern.getTags().forEach(t -> {
            String name = OreDictBridge.oreNameFor(t.location());
            if (name != null) out.add(name);
        });
        return out;
    }
}
