package legacyconnector.v1_7_10.minetweaker.api.item;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.minetweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_7_10.minetweaker.api.player.IPlayer;

/** Any of several ingredients. MineTweaker kept the conditions put on the whole but never asked them; those of the parts count. */
public class IngredientOr implements IIngredient {
    private final IIngredient[] elements;
    private final String mark;
    private final List<IItemTransformer> transformers;

    public IngredientOr(IIngredient[] elements) { this(elements, null, List.of()); }
    public IngredientOr(IIngredient first, IIngredient second) { this(new IIngredient[] {first, second}); }

    private IngredientOr(IIngredient[] elements, String mark, List<IItemTransformer> transformers) {
        this.elements = elements;
        this.mark = mark;
        this.transformers = transformers;
    }

    @Override public String getMark() { return mark; }
    @Override public int getAmount() { return elements[0].getAmount(); }

    @Override
    public List<IItemStack> getItems() {
        List<IItemStack> out = new ArrayList<>();
        for (IIngredient element : elements) out.addAll(element.getItems());
        return out;
    }

    @Override
    public List<ILiquidStack> getLiquids() {
        List<ILiquidStack> out = new ArrayList<>();
        for (IIngredient element : elements) out.addAll(element.getLiquids());
        return out;
    }

    @Override
    public IIngredient amount(int amount) {
        IIngredient[] out = new IIngredient[elements.length];
        for (int i = 0; i < out.length; i++) out[i] = elements[i].amount(amount);
        return new IngredientOr(out);
    }

    @Override
    public IIngredient or(IIngredient ingredient) {
        IIngredient[] out = java.util.Arrays.copyOf(elements, elements.length + 1);
        out[elements.length] = ingredient;
        return new IngredientOr(out);
    }

    @Override public IIngredient transform(IItemTransformer transformer) { return new IngredientOr(elements, mark, IngredientItem.with(transformers, transformer)); }
    @Override public IIngredient only(IItemCondition condition) { return this; }
    @Override public IIngredient marked(String mark) { return new IngredientOr(elements, mark, transformers); }

    @Override
    public boolean matches(IItemStack item) {
        for (IIngredient element : elements) if (element.matches(item)) return true;
        return false;
    }

    @Override
    public boolean matchesExact(IItemStack item) {
        for (IIngredient element : elements) if (element.matchesExact(item)) return true;
        return false;
    }

    @Override
    public boolean matches(ILiquidStack liquid) {
        for (IIngredient element : elements) if (element.matches(liquid)) return true;
        return false;
    }

    @Override
    public IItemStack applyTransform(IItemStack item, IPlayer byPlayer) {
        for (IItemTransformer transformer : transformers) item = transformer.transform(item, byPlayer);
        return item;
    }

    @Override public boolean hasTransformers() { return !transformers.isEmpty(); }
    @Override public Object getInternal() { return null; }
}
