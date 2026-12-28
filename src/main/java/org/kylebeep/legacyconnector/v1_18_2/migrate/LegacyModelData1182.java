package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.neoforged.neoforge.model.data.ModelProperty;

/**
 * A mod's own Forge 1.18.2 {@code IModelData} class (Forge 41 made model data one final {@code ModelData} class, which nothing can implement): forward
 * stage B gives such a class this interface instead ({@code ModelData1182Pass} of the loader), and {@link ModelDataBox1182} carries it inside a
 * {@code ModelData} wherever 1.21.1 takes one.
 */
public interface LegacyModelData1182 {
    boolean has(ModelProperty<?> property);

    <T> T get(ModelProperty<T> property);

    <T> T setData(ModelProperty<?> property, T value);
}
