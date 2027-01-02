package org.kylebeep.legacyconnector.v1_15_2.client;

import java.util.Map;
import java.util.WeakHashMap;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Forge 31's {@code CompositeModel.SubmodelModelData}: made empty and filled with {@code putSubmodelData} by a block entity for the parts of a composite
 * model. NeoForge's {@link CompositeModel.Data}, which its composite model reads, is made by a builder; the builder's map is the built object's own, so a
 * part put into the builder later is seen in it.
 */
public final class Submodels1152 {
    private static final Map<CompositeModel.Data, CompositeModel.Data.Builder> BUILDERS = new WeakHashMap<>();

    private Submodels1152() {}

    /** {@code new SubmodelModelData()}. */
    public static CompositeModel.Data create() {
        CompositeModel.Data.Builder builder = CompositeModel.Data.builder();
        CompositeModel.Data data = builder.build();
        synchronized (BUILDERS) {
            BUILDERS.put(data, builder);
        }
        return data;
    }

    /** {@code data.putSubmodelData(name, modelData)}; data the game made itself takes no more parts. */
    public static void put(CompositeModel.Data data, String name, ModelData part) {
        CompositeModel.Data.Builder builder;
        synchronized (BUILDERS) {
            builder = BUILDERS.get(data);
        }
        if (builder != null) builder.with(name, part);
    }
}
