package legacyconnector.v1_7_10.minetweaker.api.item;

import java.util.List;
import legacyconnector.v1_7_10.minetweaker.api.player.IPlayer;

/** A quantity of an ingredient; {@link #getItems} are the ingredient's own, the quantity is only in {@link #getAmount}. */
public class IngredientStack implements IIngredient {
    private final IIngredient ingredient;
    private final int amount;
    public IngredientStack(IIngredient ingredient, int amount) { this.ingredient = ingredient; this.amount = amount; }
    @Override public int getAmount() { return amount; }
    @Override public List<IItemStack> getItems() { return ingredient.getItems(); }
    @Override public IIngredient amount(int amount) { return new IngredientStack(ingredient, amount); }
    @Override public IIngredient transform(IItemTransformer transformer) { return new IngredientStack(ingredient.transform(transformer), amount); }
    @Override public IIngredient only(IItemCondition condition) { return new IngredientStack(ingredient.only(condition), amount); }
    @Override public IIngredient marked(String mark) { return new IngredientStack(ingredient.marked(mark), amount); }
    @Override public boolean matches(IItemStack item) { return item.getAmount() == amount && ingredient.matches(item); }
    @Override public boolean matchesExact(IItemStack item) { return item.getAmount() == amount && ingredient.matchesExact(item); }
    @Override public boolean contains(IIngredient other) { return ingredient.contains(other); }
    @Override public IItemStack applyTransform(IItemStack item, IPlayer byPlayer) { return ingredient.applyTransform(item, byPlayer); }
    @Override public boolean hasTransformers() { return ingredient.hasTransformers(); }
    @Override public Object getInternal() { return null; }
    @Override public String toString() { return ingredient + " * " + amount; }
}
