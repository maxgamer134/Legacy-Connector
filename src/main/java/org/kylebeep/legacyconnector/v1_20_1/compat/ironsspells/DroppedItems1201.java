package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import io.redspace.ironsspellbooks.item.ArcaneSalvageItem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.util.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.slf4j.LoggerFactory;

/**
 * Arcane salvage and arcane debris: Iron's Spells 'n Spellbooks 1.20.1 registered them, its 1.21.1 build does not (it still ships their textures, models and
 * names), and 1.20.1 add-ons craft with them, hand them out or list them. Each is registered under its old id when all of this holds: the native build is
 * installed, a translated jar names the item (marker of the loader's {@code DroppedLibraryItems1201}), and no mod registered the id itself.
 *
 * <p>Properties are those of 1.20.1 (3.16.5): the defaults, no creative tab. Debris was a block's item there; here it is an item only. The layer adds no way
 * to get either: they come from the add-ons' own recipes and loot.
 *
 * <p>The markers depend on the installed jars alone, so a server and a client with the same mods agree. When the server has the item and the client does not,
 * NeoForge's registry check refuses the connection and names the entry, as for any missing item; one the client alone has does no harm.
 */
public final class DroppedItems1201 {
    private DroppedItems1201() {}

    static final String MOD = "irons_spellbooks";
    static final Identifier SALVAGE = Identifier.fromNamespaceAndPath(MOD, "arcane_salvage");
    static final Identifier DEBRIS = Identifier.fromNamespaceAndPath(MOD, "arcane_debris");

    /** After every mod's own items (listener of the lowest priority). */
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.ITEM) || !NativeMods.isLoaded(MOD)) return;
        Map<Identifier, List<String>> named = named();
        named.keySet().removeIf(event.getRegistry()::containsKey);
        if (named.isEmpty()) return;
        named.keySet().forEach(id -> event.register(Registries.ITEM, id, () -> create(id)));
        LoggerFactory.getLogger("LegacyConnector/Forge1201").info("Legacy Connector: items the installed {} no longer has, kept for the 1.20.1 add-ons that name them: {}",
                MOD, line(named));
    }

    static String line(Map<Identifier, List<String>> named) {
        List<String> parts = new ArrayList<>();
        named.forEach((id, files) -> parts.add(id + " (" + String.join(", ", files) + ")"));
        return String.join("; ", parts);
    }

    private static Map<Identifier, List<String>> named() {
        Map<Identifier, List<String>> out = new TreeMap<>();
        for (IModFileInfo info : ModList.get().getModFiles()) {
            Path marker = info.getFile().findResource("META-INF", "legacyconnector", "dropped-items.txt");
            if (!Files.isRegularFile(marker)) continue;
            try {
                String owner = info.getMods().isEmpty() ? info.getFile().getFileName() : info.getMods().get(0).getModId();
                read(Files.readAllLines(marker), owner, out);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        return out;
    }

    static void read(List<String> marker, String owner, Map<Identifier, List<String>> out) {
        for (String line : marker) {
            Identifier id = Identifier.tryParse(line.trim());
            if (SALVAGE.equals(id) || DEBRIS.equals(id)) out.computeIfAbsent(id, k -> new ArrayList<>()).add(owner);
        }
    }

    static Item create(Identifier id) {
        if (id.equals(DEBRIS)) return new Named(Util.makeDescriptionId("block", id));
        try {
            return Own.salvage();
        } catch (LinkageError e) {
            return new Item(new Item.Properties());
        }
    }

    /**
     * The mod's own class, which its 1.21.1 build still has (the line of its tooltip). In a class of its own: the layer links the outer class at every start,
     * and the verifier then loads what its methods return, which is not there without the mod.
     */
    private static final class Own {
        static Item salvage() {
            return new ArcaneSalvageItem();
        }
    }

    /** An item with the name of the block it was. */
    private static final class Named extends Item {
        private final String key;

        Named(String key) {
            super(new Item.Properties());
            this.key = key;
        }

        @Override
        public String getDescriptionId() {
            return key;
        }
    }
}
