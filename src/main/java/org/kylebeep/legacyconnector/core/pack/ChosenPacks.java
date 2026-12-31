package org.kylebeep.legacyconnector.core.pack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The resource packs the player chose (not the game's own, a mod's or the generated ones), for old mods that read files through their version's
 * resource manager. There a chosen pack lay above the mods' jars, also for a texture a mod cuts or colours itself. Today such sprites are made while
 * the packs of a reload are still being opened, when the game's resource manager answers from the packs of the reload before: so the chosen packs
 * are opened here as each build of the generated pack begins, and stay open until the next one.
 */
public final class ChosenPacks {
    /** A file of a chosen pack; {@code mcmeta} is the file beside it, or null. */
    public record Found(String pack, byte[] bytes, byte[] mcmeta) {}

    /** Topmost first. */
    private static volatile List<PackResources> open = List.of();

    private ChosenPacks() {}

    /** Whether a pack of this id is one the player chose, or a server sent, rather than part of the game, a mod or this layer. */
    public static boolean chosen(String id) {
        if (id.equals("vanilla") || id.equals("mod_resources") || id.startsWith("legacyconnector")) return false;
        // a mod's jar is "mod/<id>"; a pack a mod offers in the list is "mod/<namespace>:<path>"
        return !id.startsWith("mod/") || id.indexOf(':') >= 0;
    }

    /** A build of the generated resource pack begins: from now on the packs selected for this reload answer. */
    static void reopen() {
        List<PackResources> opened = new ArrayList<>();
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var repository = mc == null ? null : mc.getResourcePackRepository();
            if (repository != null) for (var pack : repository.getSelectedPacks()) if (chosen(pack.getId())) opened.add(0, pack.open());
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pack").warn("Cannot open the chosen resource packs for old mods' own textures", e);
        }
        replace(opened);
    }

    static synchronized void replace(List<PackResources> topmostFirst) {
        List<PackResources> before = open;
        open = List.copyOf(topmostFirst);
        for (PackResources pack : before) {
            try {
                pack.close();
            } catch (RuntimeException e) {
                // nothing reads it any more
            }
        }
    }

    /** The file of the topmost chosen pack that has it, or null; {@code null} ids (names today's game cannot spell) are in no pack. */
    public static Found find(ResourceLocation id) {
        if (id == null) return null;
        for (PackResources pack : open) {
            Found found = read(pack, id);
            if (found != null) return found;
        }
        return null;
    }

    /** The file of every chosen pack that has it, lowest pack first. */
    public static List<Found> all(ResourceLocation id) {
        List<Found> out = new ArrayList<>();
        if (id != null) for (PackResources pack : open) {
            Found found = read(pack, id);
            if (found != null) out.add(0, found);
        }
        return out;
    }

    /**
     * A file as the packs of the reload now running hold it. While the generated pack is built the game's manager still answers with the packs chosen
     * before: the newly chosen ones are asked first then, and the old ones are passed over.
     */
    public static Optional<byte[]> current(ResourceManager game, ResourceLocation id) throws IOException {
        return current(game, id, GeneratedPack.building());
    }

    static Optional<byte[]> current(ResourceManager game, ResourceLocation id, boolean building) throws IOException {
        Resource answer = null;
        if (!building) {
            answer = game.getResource(id).orElse(null);
        } else {
            Found found = find(id);
            if (found != null) return Optional.of(found.bytes());
            List<Resource> stack = game.getResourceStack(id); // lowest pack first
            for (int i = stack.size() - 1; i >= 0; i--) {
                if (chosen(stack.get(i).sourcePackId())) continue;
                answer = stack.get(i);
                break;
            }
        }
        if (answer == null) return Optional.empty();
        try (var in = answer.open()) {
            return Optional.of(in.readAllBytes());
        }
    }

    private static Found read(PackResources pack, ResourceLocation id) {
        try {
            byte[] bytes = bytes(pack, id);
            return bytes == null ? null : new Found(pack.packId(), bytes, bytes(pack, id.withPath(id.getPath() + ".mcmeta")));
        } catch (IOException | RuntimeException e) {
            return null; // a damaged pack serves nothing: the file below it is read
        }
    }

    private static byte[] bytes(PackResources pack, ResourceLocation id) throws IOException {
        var supplier = pack.getResource(PackType.CLIENT_RESOURCES, id);
        if (supplier == null) return null;
        try (var in = supplier.get()) {
            return in.readAllBytes();
        }
    }
}
