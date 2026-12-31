package org.kylebeep.legacyconnector.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which of today's blocks a legacy mod's block is a kind of, for the one question whether a liquid that flows washes it away: a mod's candle, lantern or
 * ladder stays as the game's own does now. The kind is told by the name the block was registered with, or its class's ({@code water-kinds.tsv}), then by the
 * old vanilla class it extends. A block whose mod answers what the old game asked (its material, whether that blocks movement) has no name here. A data pack overrules both with the block tags {@link #STAYS} and {@link #WASHED_AWAY}.
 */
public final class WaterKinds {
    public static final TagKey<Block> STAYS = tag("stays_in_flowing_liquid"), WASHED_AWAY = tag("washed_away_by_liquid");

    /** What a legacy block is told by: its names, the registered one first, and today's blocks for the vanilla blocks of its vanilla class and material. */
    public record Known(List<String> names, Supplier<List<Block>> ofItsClass) {
        /** {@code name}: the registered one, or null. {@code answersItself}: the mod wrote the answer to what the old game asked, which no name overrules. */
        public static Known of(String name, Class<?> type, boolean answersItself, Supplier<List<Block>> ofItsClass) {
            String own = className(type);
            return new Known(answersItself ? List.of() : name == null ? List.of(own) : List.of(name, own), ofItsClass);
        }
    }

    private record Kind(List<String> words, boolean anywhere, Block today) {}

    private record Found(int from, int to, Block today) {}

    private static final List<Kind> KINDS = load();
    private static final Map<FluidProof, List<Block>> TODAY = new ConcurrentHashMap<>();

    private WaterKinds() {}

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("legacyconnector", path));
    }

    /** Whether every one of today's blocks of its kind stays where a liquid flows; false without such a block. {@code game}: whether a liquid flows into a state of the game's own. */
    static boolean stays(FluidProof block, Predicate<BlockState> game) {
        if (PathCost.count) PathCost.kinds++;
        List<Block> today = TODAY.computeIfAbsent(block, b -> today(b.mcc$waterKind()));
        for (Block one : today) if (!(one instanceof LiquidBlockContainer) && game.test(one.defaultBlockState())) return false;
        return !today.isEmpty();
    }

    static List<Block> today(Known known) {
        for (String name : known.names()) {
            List<Block> named = named(name);
            if (named != null) return named;
        }
        List<Block> out = new ArrayList<>(known.ofItsClass().get());
        out.removeIf(b -> b instanceof FluidProof); // a mod's block in the place of a vanilla one
        return out;
    }

    /** The block of the kind a name tells; empty when it tells two (a candle in a flower pot), null when it tells none. */
    public static List<Block> named(String name) {
        List<String> words = words(name);
        List<Found> found = new ArrayList<>();
        for (Kind kind : KINDS) {
            int n = kind.words.size();
            for (int i = kind.anywhere ? 0 : Math.max(0, words.size() - n); i + n <= words.size(); i++) {
                if (matches(kind.words, words.subList(i, i + n))) found.add(new Found(i, i + n, kind.today));
            }
        }
        // the longer name counts: a candle cake is no cake
        List<Block> kinds = found.stream().filter(f -> found.stream().noneMatch(g -> g.from <= f.from && g.to >= f.to && g.to - g.from > f.to - f.from))
                .map(Found::today).distinct().toList();
        return kinds.isEmpty() ? null : kinds.size() == 1 ? kinds : List.of();
    }

    private static boolean matches(List<String> kind, List<String> words) {
        int last = kind.size() - 1;
        return kind.subList(0, last).equals(words.subList(0, last)) && (words.get(last).equals(kind.get(last)) || words.get(last).equals(kind.get(last) + "s"));
    }

    private static final List<String> SAYS_NOTHING = List.of("block", "tile", "lit", "unlit", "on", "off");

    /** The words of {@code mod:blockIronCandle_2}: iron, candle. */
    private static List<String> words(String name) {
        String path = name.substring(Math.max(name.lastIndexOf(':'), name.lastIndexOf('/')) + 1).replaceAll("([a-z0-9])([A-Z])", "$1_$2").replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2");
        List<String> out = new ArrayList<>(Arrays.asList(path.toLowerCase(Locale.ROOT).split("[^a-z]+")));
        out.removeIf(String::isEmpty);
        while (out.size() > 1 && SAYS_NOTHING.contains(out.get(out.size() - 1))) out.remove(out.size() - 1);
        return out;
    }

    /** Whether a mod's class, not the shim's, answers {@code method}. */
    public static boolean modAnswers(Class<?> type, String method, java.lang.invoke.MethodType desc) {
        var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, method, desc);
        return found != null && !found.declaredBy().getName().startsWith("legacyconnector.");
    }

    /** The simple name of a block's class; of the class it extends for one without a name. */
    public static String className(Class<?> type) {
        while (type.isAnonymousClass()) type = type.getSuperclass();
        return type.getSimpleName();
    }

    /** The old vanilla class a mod's block extends, or null where that is only the class of every block or of every one with a tile entity. */
    public static Class<?> vanillaClass(Class<?> type, String shimPackage) {
        while (type != null && !type.getName().startsWith(shimPackage)) type = type.getSuperclass();
        return type == null || type.getSimpleName().equals("Block") || type.getSimpleName().equals("BlockContainer") ? null : type;
    }

    private static List<Kind> load() {
        try (var in = new BufferedReader(new InputStreamReader(WaterKinds.class.getResourceAsStream("/legacyconnector/water-kinds.tsv"), StandardCharsets.UTF_8))) {
            List<Kind> out = new ArrayList<>();
            for (String line; (line = in.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] row = line.split("\t");
                Block today = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(row[1]));
                if (today == Blocks.AIR) throw new IllegalStateException("water-kinds.tsv: no block " + row[1]);
                out.add(new Kind(List.of(row[0].split(" ")), row[2].equals("any"), today));
            }
            return List.copyOf(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
