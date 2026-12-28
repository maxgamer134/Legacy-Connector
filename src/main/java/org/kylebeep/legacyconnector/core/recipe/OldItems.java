package org.kylebeep.legacyconnector.core.recipe;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * The items of today's game that 1.7.10 and 1.12.2 had ({@code legacyconnector/old-items.tsv}, written by {@code tools/gen_old_items.py}). Not what legacy
 * code reads a modern item as: that also gives deepslate or a stripped log an old name.
 */
public final class OldItems {
    private static Set<Item> v1710;
    private static Set<Item> v1122;

    private OldItems() {}

    public static synchronized Set<Item> of1710() {
        if (v1710 == null) read();
        return v1710;
    }

    /** 1.12.2's items, 1.7.10's among them. */
    public static synchronized Set<Item> of1122() {
        if (v1122 == null) read();
        return v1122;
    }

    private static void read() {
        Set<Item> older = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Item> all = Collections.newSetFromMap(new IdentityHashMap<>());
        try (InputStream in = OldItems.class.getResourceAsStream("/legacyconnector/old-items.tsv")) {
            if (in == null) throw new IllegalStateException("old-items.tsv is missing");
            BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = lines.readLine()) != null;) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] cols = line.split("\t");
                Item item = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(cols[0])).orElse(null);
                if (item == null) continue; // a later game renamed it
                all.add(item);
                if (cols[1].equals("1.7.10")) older.add(item);
            }
        } catch (IOException e) {
            throw new IllegalStateException("old-items.tsv", e);
        }
        v1710 = Collections.unmodifiableSet(older);
        v1122 = Collections.unmodifiableSet(all);
    }
}
