package org.kylebeep.legacyconnector.compat.rple;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The light colors of 1.7.10's RPLE (colored lighting) for the modern Colorful Lighting: the user's RPLE color files, the defaults in the
 * user's RPLE jar and the colors legacy mods register through its API become {@code light/emitters.json} and {@code light/filters.json} of
 * the generated resource pack. A block no source knows gets nothing: Colorful Lighting takes its color from the texture.
 */
public final class LightColors {
    static final String MOD = "colorful_lighting";
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Light");

    private LightColors() {}

    public static void register() {
        if (!FMLEnvironment.getDist().isClient() || !NativeMods.isLoaded(MOD)) return;
        Path game = FMLPaths.GAMEDIR.get();
        Path mods = FMLPaths.MODSDIR.get();
        // searching the jars takes a moment the first time: done while the game loads
        HostedRple.registerProviders(); // colors legacy blocks, entities and items work out while the game runs
        CompletableFuture<ColorJars> jars = CompletableFuture.supplyAsync(() -> ColorJars.scan(List.of(mods, mods.resolve("1.7.10")),
                game.resolve(".legacyconnector").resolve("light-color-jars.txt")));
        GeneratedPack.addLateContributor((type, out) -> {
            if (type != PackType.CLIENT_RESOURCES) return;
            // Made when Colorful Lighting reads them: only then are the other packs of this reload known, whose colors come first.
            LightFiles files = new LightFiles(game.resolve("config").resolve("rple"), jars);
            out.put("assets/legacyconnector/light/emitters.json", () -> files.make("emitters.json", t -> t.brightness, LightRules::emitter));
            out.put("assets/legacyconnector/light/filters.json", () -> files.make("filters.json", t -> t.translucency, LightRules::filter));
        });
    }

    /** The two files of one resource reload. */
    private static final class LightFiles {
        private final Path config;
        private final CompletableFuture<ColorJars> jars;
        private BlockColors.Table user;
        private BlockColors.Table other;

        LightFiles(Path config, CompletableFuture<ColorJars> jars) {
            this.config = config;
            this.jars = jars;
        }

        synchronized byte[] make(String file, Function<BlockColors.Table, Map<String, BlockColors>> part, IntFunction<String> value) {
            JsonObject json = new JsonObject();
            try {
                if (user == null) load();
                LightPacks set = new LightPacks(file);
                LightRules chosen = new LightRules(part.apply(user), new HostedBlocks());
                LightRules rest = new LightRules(part.apply(other), new HostedBlocks());
                json = merge(chosen, rest, set.packs, set.builtIn, value);
                if (!chosen.blocks().isEmpty() || !rest.blocks().isEmpty()) {
                    LOG.info("Legacy light colors, {}: {} block(s) colored ({} found before resource packs and Colorful Lighting's own colors), {} legacy block(s) not in the game",
                            file, json.size(), chosen.blocks().size() + rest.blocks().size(), chosen.missing.size() + rest.missing.size());
                }
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("The light colors of legacy blocks ({}) cannot be made", file, ex);
            }
            return json.toString().getBytes(StandardCharsets.UTF_8);
        }

        private void load() {
            BlockColors.Table custom = read(config.resolve("custom_colors.json"), false);
            BlockColors.Table rest = read(config.resolve("generated_colors.json"), true);
            ColorJars scanned = jars.join();
            // the mods' registration events first (run once, after every mod loaded), then the calls read from the jars
            rest.fillFrom(HostedRple.postRegistrations(scanned.palette));
            BlockColors.Table registered = table(scanned.calls, HostedBlocks::idOfField);
            registered.unreadable += scanned.unreadable;
            rest.fillFrom(registered);
            rest.removeAll(custom);
            HostedRple.setConfigured(custom, rest);
            int skipped = custom.unreadable + rest.unreadable;
            if (scanned.rple != null || !custom.brightness.isEmpty() || !rest.brightness.isEmpty() || skipped > 0) {
                LOG.info("Legacy light colors: {} light source(s) in custom_colors.json, {} in generated_colors.json and the jars ({}); {} entries skipped (vanilla's own blocks, unknown names, values made at run time)",
                        custom.brightness.size(), rest.brightness.size(), jarNames(scanned), skipped);
            }
            other = rest;
            user = custom;
        }

        private static String jarNames(ColorJars scanned) {
            String rple = scanned.rple == null ? "no RPLE" : scanned.rple.getFileName().toString();
            return scanned.registering.isEmpty() ? rple : rple + ", " + String.join(", ", scanned.registering);
        }

        private static BlockColors.Table read(Path file, boolean dump) {
            if (!Files.isRegularFile(file)) return new BlockColors.Table();
            try {
                return ColorConfig.parse(Files.readString(file), dump);
            } catch (IOException | RuntimeException ex) {
                LOG.warn("{} cannot be read, its light colors are not used: {}", file, ex.toString());
                return new BlockColors.Table();
            }
        }
    }

    /** The calls as a table, the later one winning; {@code fieldIds} names the block a static field holds, or null. */
    static BlockColors.Table table(List<ColorizerCalls.Call> calls, BiFunction<String, String, String> fieldIds) {
        BlockColors.Table out = new BlockColors.Table();
        for (ColorizerCalls.Call c : calls) {
            BlockColors.BlockId id = c.id();
            if (id == null) {
                String name = fieldIds.apply(c.owner(), c.field());
                if (name == null) {
                    out.unreadable++;
                    continue;
                }
                id = new BlockColors.BlockId(name, c.fieldMeta());
            }
            if (c.brightness() != BlockColors.NONE) BlockColors.Table.set(out.brightness, id, c.brightness());
            if (c.translucency() != BlockColors.NONE) BlockColors.Table.set(out.translucency, id, c.translucency());
        }
        return out;
    }

    /** {@code packs} win over everything; the user's colors win over {@code builtIn}, which wins over the rest. */
    static JsonObject merge(LightRules user, LightRules other, Set<String> packs, Set<String> builtIn, IntFunction<String> value) {
        JsonObject out = new JsonObject();
        user.write(out, packs, value);
        Set<String> taken = new HashSet<>(packs);
        taken.addAll(builtIn);
        taken.addAll(user.blocks());
        other.write(out, taken, value);
        return out;
    }
}
