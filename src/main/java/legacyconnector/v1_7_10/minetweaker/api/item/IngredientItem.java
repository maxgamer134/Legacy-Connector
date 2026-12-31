package legacyconnector.v1_7_10.minetweaker.api.item;

import java.util.List;
import legacyconnector.v1_7_10.minetweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_7_10.minetweaker.api.player.IPlayer;

/** An ingredient with a mark, conditions the found item has to meet and transformers that make what is left of it. */
class IngredientItem implements IIngredient {
    private final IIngredient base;
    private final String mark;
    private final List<IItemCondition> conditions;
    private final List<IItemTransformer> transformers;

    IngredientItem(IIngredient base, String mark) {
        this(base, mark, List.of(), List.of());
    }

    private IngredientItem(IIngredient base, String mark, List<IItemCondition> conditions, List<IItemTransformer> transformers) {
        this.base = base;
        this.mark = mark;
        this.conditions = conditions;
        this.transformers = transformers;
    }

    static <T> List<T> with(List<T> list, T more) {
        var out = new java.util.ArrayList<>(list);
        out.add(more);
        return out;
    }

    private boolean allowed(IItemStack item) {
        for (IItemCondition condition : conditions) if (!condition.matches(item)) return false;
        return true;
    }

    @Override public String getMark() { return mark; }
    @Override public int getAmount() { return base.getAmount(); }
    @Override public List<IItemStack> getItems() { return base.getItems(); }
    @Override public List<ILiquidStack> getLiquids() { return base.getLiquids(); }
    @Override public IIngredient amount(int amount) { return new IngredientStack(this, amount); }
    @Override public IIngredient transform(IItemTransformer transformer) { return new IngredientItem(base, mark, conditions, with(transformers, transformer)); }
    @Override public IIngredient only(IItemCondition condition) { return new IngredientItem(base, mark, with(conditions, condition), transformers); }
    @Override public IIngredient marked(String mark) { return new IngredientItem(base, mark, conditions, transformers); }
    @Override public boolean matches(IItemStack item) { return base.matches(item) && allowed(item); }
    @Override public boolean matchesExact(IItemStack item) { return base.matchesExact(item) && allowed(item); }
    @Override public boolean matches(ILiquidStack liquid) { return base.matches(liquid); }

    @Override
    public IItemStack applyTransform(IItemStack item, IPlayer byPlayer) {
        for (IItemTransformer transformer : transformers) item = transformer.transform(item, byPlayer);
        return item;
    }

    @Override public boolean hasTransformers() { return !transformers.isEmpty(); }
    @Override public Object getInternal() { return base.getInternal(); }
    @Override public String toString() { return "(Ingredient) " + base; }
}
