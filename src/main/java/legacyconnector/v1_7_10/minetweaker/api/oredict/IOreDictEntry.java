package legacyconnector.v1_7_10.minetweaker.api.oredict;

import legacyconnector.v1_7_10.minetweaker.api.item.IIngredient;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemStack;

/** An ore dictionary name used as an ingredient. */
public interface IOreDictEntry extends IIngredient {
    String getName();
    boolean isEmpty();
    IItemStack getFirstItem();
    void add(IItemStack item);
    void addItems(IItemStack[] items);
    void addAll(IOreDictEntry other);
    void remove(IItemStack item);
    void removeItems(IItemStack[] items);
    boolean contains(IItemStack item);
    void mirror(IOreDictEntry other);
}
