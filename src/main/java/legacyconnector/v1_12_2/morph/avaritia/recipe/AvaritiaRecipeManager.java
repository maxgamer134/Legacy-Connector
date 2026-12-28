package legacyconnector.v1_12_2.morph.avaritia.recipe;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import committee.nova.mods.avaritia.api.common.crafting.ITierCraftingRecipe;
import legacyconnector.v1_12_2.morph.avaritia.recipe.extreme.IExtremeRecipe;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122;

public class AvaritiaRecipeManager {
    /**
     * The recipes of the 9x9 table. What a mod puts here becomes a recipe of the native mod's table, through the generated data pack; it can be taken out
     * again. The native mod's own recipes are listed too, but only data packs change those: removing one here throws, as it did.
     */
    public static final Map<ResourceLocation, IExtremeRecipe> EXTREME_RECIPES = new Recipes();

    private static final RecipeBridge1122.Table TABLE = new RecipeBridge1122.Table("avaritia:shaped_table", "avaritia:shapeless_table", "extreme",
            Map.of("tier", 4), Recipes::exported, AvaritiaRecipeManager::read);

    static {
        RecipeBridge1122.addTable(TABLE);
    }

    private static RecipeBridge1122.TableRecipe read(Object registered) {
        IExtremeRecipe r = (IExtremeRecipe) registered;
        return r.isShapedRecipe() ? new RecipeBridge1122.TableRecipe(r.getWidth(), r.getHeight(), r.getIngredients(), r.getRecipeOutput())
                : new RecipeBridge1122.TableRecipe(0, 0, r.getIngredients(), r.getRecipeOutput());
    }

    private static final class Recipes extends AbstractMap<ResourceLocation, IExtremeRecipe> {
        private static final Map<ResourceLocation, IExtremeRecipe> REGISTERED = new LinkedHashMap<>();
        private Collection<RecipeHolder<?>> previous;
        private Map<ResourceLocation, IExtremeRecipe> current = Map.of();

        /** What mods registered, for the data pack. */
        static Map<ResourceLocation, Object> exported() {
            synchronized (REGISTERED) {
                return new LinkedHashMap<>(REGISTERED);
            }
        }

        /** The native table's recipes without those made from a registered one, which are listed as what the mod registered. */
        private synchronized Map<ResourceLocation, IExtremeRecipe> natives() {
            Level level = currentLevel();
            if (level == null) {
                previous = null;
                current = Map.of();
                return current;
            }
            // RecipeManager replaces its immutable by-name table on reload.
            var entries = level.getRecipeManager().getRecipes();
            if (entries != previous) {
                var rebuilt = new LinkedHashMap<ResourceLocation, IExtremeRecipe>();
                for (var holder : entries) {
                    if (holder.value() instanceof ITierCraftingRecipe tier && tier.getTier() == 4 && !RecipeBridge1122.isGenerated(TABLE, holder.id())) {
                        var id = new ResourceLocation(holder.id().toString());
                        rebuilt.put(id, new NativeExtremeRecipe(id, tier));
                    }
                }
                current = java.util.Collections.unmodifiableMap(rebuilt);
                previous = entries;
            }
            return current;
        }

        @Override
        public IExtremeRecipe get(Object key) {
            synchronized (REGISTERED) {
                IExtremeRecipe own = REGISTERED.get(key);
                if (own != null) return own;
            }
            return natives().get(key);
        }

        @Override public boolean containsKey(Object key) { return get(key) != null; }

        @Override
        public IExtremeRecipe put(ResourceLocation key, IExtremeRecipe value) {
            java.util.Objects.requireNonNull(key, "name");
            java.util.Objects.requireNonNull(value, "recipe");
            IExtremeRecipe before = get(key);
            synchronized (REGISTERED) {
                REGISTERED.put(key, value);
            }
            return before;
        }

        @Override
        public Set<Entry<ResourceLocation, IExtremeRecipe>> entrySet() {
            Map<ResourceLocation, IExtremeRecipe> all = new LinkedHashMap<>(natives());
            synchronized (REGISTERED) {
                all.putAll(REGISTERED);
            }
            return new AbstractSet<>() {
                @Override public int size() { return all.size(); }

                @Override
                public Iterator<Entry<ResourceLocation, IExtremeRecipe>> iterator() {
                    var entries = java.util.List.copyOf(all.entrySet()).iterator();
                    return new Iterator<>() {
                        private ResourceLocation last;

                        @Override public boolean hasNext() { return entries.hasNext(); }

                        @Override
                        public Entry<ResourceLocation, IExtremeRecipe> next() {
                            var entry = entries.next();
                            last = entry.getKey();
                            return entry;
                        }

                        @Override
                        public void remove() {
                            synchronized (REGISTERED) {
                                if (REGISTERED.remove(last) == null) throw new UnsupportedOperationException("The native recipe " + last + " belongs to a data pack");
                            }
                            all.remove(last);
                        }
                    };
                }
            };
        }
    }

    static Level currentLevel() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.overworld();
        return FMLEnvironment.getDist() == Dist.CLIENT ? Client.level() : null;
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static class Client {
        static Level level() {
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            return minecraft == null ? null : minecraft.level;
        }
    }
}
