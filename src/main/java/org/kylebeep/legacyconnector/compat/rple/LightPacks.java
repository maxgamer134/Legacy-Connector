package org.kylebeep.legacyconnector.compat.rple;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.fml.ModList;

/** Client only: the blocks whose light the resource packs of the current reload, or Colorful Lighting itself, already color. */
final class LightPacks {
    final Set<String> builtIn = new HashSet<>();
    final Set<String> packs = new HashSet<>();

    /** @param file {@code emitters.json} or {@code filters.json} */
    LightPacks(String file) {
        // its own file is loaded from the jar even with its resource pack switched off
        Path own = ModList.get().getModFileById(LightColors.MOD).getFile()
                .findResource("resourcepacks", "colorful_lighting_assets", "assets", LightColors.MOD, "light", file);
        if (Files.isRegularFile(own)) read(() -> Files.newBufferedReader(own), builtIn);
        Minecraft.getInstance().getResourceManager().listResourceStacks("light", l -> l.getPath().equals("light/" + file)).values().stream()
                .flatMap(List::stream).forEach(this::add);
    }

    private void add(Resource resource) {
        String pack = resource.sourcePackId();
        if (pack.equals("legacyconnector_legacy_assets")) return; // the file being made
        read(resource::openAsReader, pack.contains(LightColors.MOD) ? builtIn : packs);
    }

    private interface Source {
        Reader open() throws IOException;
    }

    private static void read(Source source, Set<String> out) {
        try (Reader in = source.open()) {
            for (String key : JsonParser.parseReader(in).getAsJsonObject().keySet()) {
                Identifier id = Identifier.tryParse(key);
                if (id != null) out.add(id.toString());
            }
        } catch (IOException | RuntimeException ex) {
            // Colorful Lighting reads the same file and reports it
        }
    }
}
