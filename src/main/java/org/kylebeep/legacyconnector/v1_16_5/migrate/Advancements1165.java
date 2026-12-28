package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.TreeNodePosition;
import net.minecraft.advancements.criterion.EffectsChangedTrigger;
import net.minecraft.advancements.criterion.RecipeUnlockedTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDeserializationContext;

/**
 * 1.16's advancement API where 1.20.2 changed its shape (the loader renames 1.16's {@code Advancement} to {@code AdvancementHolder}):
 * <ul>
 * <li>the tree: 1.16's advancement held its children ({@code getChildren}, {@code addChild}) and the layout ran on it
 * ({@code TreeNodePosition.run(root)}); 1.20.2 keeps them in an {@code AdvancementTree} of nodes. The node is the one of the server's tree or, on
 * the client, of the client's tree that holds this advancement;</li>
 * <li>{@code getMaxCriteraRequired()}: the number of requirement groups;</li>
 * <li>rewards: 1.16's {@code AdvancementRewards} kept loot tables and recipes in arrays (a record of lists now, loot tables as keys), its builder in lists
 * (immutable list builders now): the arrays are copies, the builder lists views that read the builder's current lists and add through it;</li>
 * <li>{@code Criterion.criteriaFromJson(json, context)}: the criteria of an advancement's JSON, through the criterion codec;</li>
 * <li>triggers whose arguments changed: {@code EffectsChangedTrigger.trigger(player)} (no source entity) and
 * {@code RecipeUnlockedTrigger.trigger(player, recipe)} (the recipe's holder from the server's recipes).</li>
 * </ul>
 */
public final class Advancements1165 {
    private Advancements1165() {}

    // ---- tree --------------------------------------------------------------------------------------------------------------------------------

    static AdvancementNode node(AdvancementHolder holder) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        AdvancementNode node = server == null ? null : of(server.getAdvancements().tree(), holder);
        if (node == null && net.neoforged.fml.loading.FMLEnvironment.getDist() != null && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) node = AdvancementsClient1165.node(holder);
        return node;
    }

    /** The tree's node of this very advancement (a tree of the other side may hold another object with the same id). */
    public static AdvancementNode of(AdvancementTree tree, AdvancementHolder holder) {
        AdvancementNode node = tree.get(holder.id());
        return node != null && node.holder().value() == holder.value() ? node : null;
    }

    public static Iterable<AdvancementHolder> getChildren(AdvancementHolder holder) {
        AdvancementNode node = node(holder);
        List<AdvancementHolder> out = new ArrayList<>();
        if (node != null) for (AdvancementNode child : node.children()) out.add(child.holder());
        return out;
    }

    public static void addChild(AdvancementHolder holder, AdvancementHolder child) {
        AdvancementNode node = node(holder);
        if (node == null) return;
        AdvancementNode childNode = node(child);
        node.addChild(childNode != null ? childNode : new AdvancementNode(child, node));
    }

    public static int getMaxCriteraRequired(AdvancementHolder holder) {
        return holder.value().requirements().size();
    }

    public static void runTreeLayout(AdvancementHolder root) {
        AdvancementNode node = node(root);
        if (node != null) TreeNodePosition.run(node);
    }

    // ---- rewards -----------------------------------------------------------------------------------------------------------------------------

    public static Identifier[] rewardLoot(AdvancementRewards rewards) {
        return rewards.loot().stream().map(ResourceKey::identifier).toArray(Identifier[]::new);
    }

    public static Identifier[] rewardRecipes(AdvancementRewards rewards) {
        return rewards.recipes().toArray(Identifier[]::new);
    }

    public static List<Identifier> builderLoot(AdvancementRewards.Builder builder) {
        return new BuilderList(() -> builder.build().loot().stream().map(ResourceKey::identifier).toList(),
                id -> builder.addLootTable(ResourceKey.create(Registries.LOOT_TABLE, id)));
    }

    public static List<Identifier> builderRecipes(AdvancementRewards.Builder builder) {
        return new BuilderList(() -> builder.build().recipes(), builder::addRecipe);
    }

    /** A list over a builder that only adds (1.21.1's builders keep immutable list builders): reads its current entries, adds through it. */
    private static final class BuilderList extends AbstractList<Identifier> {
        private final java.util.function.Supplier<List<Identifier>> current;
        private final Consumer<Identifier> add;

        BuilderList(java.util.function.Supplier<List<Identifier>> current, Consumer<Identifier> add) {
            this.current = current;
            this.add = add;
        }

        @Override
        public Identifier get(int index) {
            return current.get().get(index);
        }

        @Override
        public int size() {
            return current.get().size();
        }

        @Override
        public boolean add(Identifier id) {
            add.accept(id);
            return true;
        }
    }

    // ---- criteria and triggers -----------------------------------------------------------------------------------------------------------------

    public static Map<String, Criterion<?>> criteriaFromJson(JsonObject json, LegacyDeserializationContext context) {
        Map<String, Criterion<?>> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            Criterion<?> criterion = CritCompat.decode(Criterion.CODEC, e.getValue());
            if (criterion == null) throw new com.google.gson.JsonSyntaxException("Invalid criterion " + e.getKey() + " of " + context.getAdvancementId());
            out.put(e.getKey(), criterion);
        }
        return out;
    }

    public static void effectsChanged(EffectsChangedTrigger trigger, ServerPlayer player) {
        trigger.trigger(player, null);
    }

    public static void recipeUnlocked(RecipeUnlockedTrigger trigger, ServerPlayer player, Recipe<?> recipe) {
        for (RecipeHolder<?> holder : player.server.getRecipeManager().getRecipes()) {
            if (holder.value() == recipe) {
                trigger.trigger(player, holder);
                return;
            }
        }
    }
}
