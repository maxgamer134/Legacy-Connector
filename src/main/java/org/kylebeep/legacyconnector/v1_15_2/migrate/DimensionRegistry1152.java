package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

/**
 * Minecraft 1.15's {@code Registry.DIMENSION_TYPE}: the registry of the dimensions' identities ({@link LegacyDimensionType1152}, a level key here). The
 * registry itself is empty; every read answers from the server's levels, as 1.21.1 has no static list of dimensions.
 */
public final class DimensionRegistry1152 extends MappedRegistry<LegacyDimensionType1152> {
    private static DimensionRegistry1152 instance;

    private DimensionRegistry1152() {
        super(ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacyconnector", "dimension_type_1152")), Lifecycle.stable());
    }

    /** The {@code Registry.DIMENSION_TYPE} read of a 1.15 jar (mc-fields.tsv). */
    public static synchronized Registry<LegacyDimensionType1152> registry() {
        if (instance == null) instance = new DimensionRegistry1152();
        return instance;
    }

    private static List<LegacyDimensionType1152> all() {
        List<LegacyDimensionType1152> out = new ArrayList<>();
        LegacyDimensionType1152.getAllTypes().forEach(out::add);
        return out;
    }

    @Override
    public Identifier getKey(LegacyDimensionType1152 type) {
        return LegacyDimensionType1152.getName(type);
    }

    /** 1.15's registry ids were the type's id plus one (-1, 0, 1 became 0, 1, 2). */
    @Override
    public int getId(LegacyDimensionType1152 type) {
        return type == null ? -1 : type.getId() + 1;
    }

    @Override
    public LegacyDimensionType1152 byId(int id) {
        return LegacyDimensionType1152.getById(id - 1);
    }

    @Override
    public LegacyDimensionType1152 getValue(Identifier name) {
        return LegacyDimensionType1152.getByName(name);
    }

    @Override
    public boolean containsKey(Identifier name) {
        return getValue(name) != null;
    }

    @Override
    public Set<Identifier> keySet() {
        Set<Identifier> out = new LinkedHashSet<>();
        for (LegacyDimensionType1152 t : all()) out.add(t.getRegistryName());
        return out;
    }

    @Override
    public Iterator<LegacyDimensionType1152> iterator() {
        return all().iterator();
    }

    @Override
    public int size() {
        return all().size();
    }

    @Override
    public boolean isEmpty() {
        return false;
    }
}
