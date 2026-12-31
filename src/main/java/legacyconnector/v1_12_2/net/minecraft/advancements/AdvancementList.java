package legacyconnector.v1_12_2.net.minecraft.advancements;

import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * A tree of advancements: on the client, a view of the game's client advancement tree ({@code connection.getAdvancementManager()}).
 * The server's is {@link ServerAdvancementList}.
 */
public class AdvancementList {
    private final net.minecraft.advancements.AdvancementTree tree;

    public AdvancementList() {
        this(new net.minecraft.advancements.AdvancementTree());
    }

    public AdvancementList(net.minecraft.advancements.AdvancementTree tree) {
        this.tree = tree;
    }

    public net.minecraft.advancements.AdvancementTree mcc$modern() {
        return tree;
    }

    /** The roots as 1.12 handed them out: the tree's own set, so a mod can empty it and add them back in its own order (the tab order). */
    public Iterable<Advancement> getRoots() {
        return new Roots(mcc$modern());
    }

    public Iterable<Advancement> getAdvancements() {
        List<Advancement> out = new ArrayList<>();
        for (var node : mcc$modern().nodes()) out.add(Advancement.mcc$of(node.holder()));
        return out;
    }

    public Advancement getAdvancement(ResourceLocation id) {
        var node = id == null ? null : mcc$modern().get(id.mcc$modern());
        return node == null ? null : Advancement.mcc$of(node.holder());
    }

    /**
     * Makes the advancements of these builders, each below its parent; what was made leaves the map. One whose parent is nowhere stays in it and is
     * reported. A name the list has already gets the new advancement, and keeps what hangs on it.
     */
    public void loadAdvancements(java.util.Map<ResourceLocation, Advancement.Builder> builders) {
        var tree = mcc$modern();
        var waiting = new java.util.LinkedHashMap<ResourceLocation, net.minecraft.advancements.AdvancementHolder>();
        builders.forEach((id, builder) -> {
            var made = id == null || builder == null ? null : mcc$make(id, builder);
            if (made != null) waiting.put(id, made);
        });
        var known = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
        for (var node : tree.nodes()) known.add(node.holder().id());
        List<net.minecraft.advancements.AdvancementHolder> ready = new ArrayList<>();
        for (boolean more = true; more;) {
            more = false;
            for (var it = waiting.entrySet().iterator(); it.hasNext();) {
                var entry = it.next();
                var parent = entry.getValue().value().parent();
                if (parent.isPresent() && !known.contains(parent.get())) continue;
                it.remove();
                builders.remove(entry.getKey());
                known.add(entry.getValue().id());
                ready.add(entry.getValue());
                more = true;
            }
        }
        for (var id : builders.keySet()) LOGGER.error("Couldn't load advancement {}: {}", id, builders.get(id));
        if (!ready.isEmpty()) mcc$add(ready);
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Advancements1122");

    /** The modern advancement of a builder, or null when it cannot be made (reported). */
    net.minecraft.advancements.AdvancementHolder mcc$make(ResourceLocation id, Advancement.Builder builder) {
        return builder.mcc$modern(id);
    }

    /** Puts these into the tree, each after its parent. */
    void mcc$add(List<net.minecraft.advancements.AdvancementHolder> made) {
        var tree = mcc$modern();
        var all = new java.util.LinkedHashMap<net.minecraft.resources.ResourceLocation, net.minecraft.advancements.AdvancementHolder>();
        for (var holder : made) all.put(holder.id(), holder);
        Set<net.minecraft.resources.ResourceLocation> replaced = new java.util.LinkedHashSet<>();
        for (var id : List.copyOf(all.keySet())) {
            var node = tree.get(id);
            if (node == null) continue;
            replaced.add(id);
            for (var below : mcc$below(node)) all.putIfAbsent(below.id(), below);
        }
        mcc$remove(tree, replaced);
        tree.addAll(all.values());
    }

    /** Everything that hangs on it. */
    static List<net.minecraft.advancements.AdvancementHolder> mcc$below(net.minecraft.advancements.AdvancementNode node) {
        List<net.minecraft.advancements.AdvancementHolder> out = new ArrayList<>();
        for (var child : node.children()) {
            out.add(child.holder());
            out.addAll(mcc$below(child));
        }
        return out;
    }

    /** Takes these out, with everything that hangs on them. */
    public void removeAll(Set<ResourceLocation> ids) {
        Set<net.minecraft.resources.ResourceLocation> modern = new java.util.LinkedHashSet<>();
        for (var id : ids) modern.add(id.mcc$modern());
        mcc$remove(mcc$modern(), modern);
    }

    private static void mcc$remove(net.minecraft.advancements.AdvancementTree tree, Set<net.minecraft.resources.ResourceLocation> ids) {
        for (var id : ids) {
            var node = tree.get(id);
            if (node == null) continue; // unknown, or gone with the one above it
            tree.remove(Set.of(id));
            if (node.parent() != null && node.parent().children() instanceof java.util.Collection<?> children) children.remove(node);
        }
    }

    public void clear() {
        mcc$modern().clear();
    }

    public void setListener(Listener listener) {
        mcc$modern().setListener(listener == null ? null : mcc$listener(listener));
    }

    /** A legacy listener as the game's tree listener (not a 1.12 method). */
    public static net.minecraft.advancements.AdvancementTree.Listener mcc$listener(Listener l) {
        return new net.minecraft.advancements.AdvancementTree.Listener() {
            @Override
            public void onAddAdvancementRoot(net.minecraft.advancements.AdvancementNode node) {
                l.rootAdvancementAdded(Advancement.mcc$of(node.holder()));
            }

            @Override
            public void onRemoveAdvancementRoot(net.minecraft.advancements.AdvancementNode node) {
                l.rootAdvancementRemoved(Advancement.mcc$of(node.holder()));
            }

            @Override
            public void onAddAdvancementTask(net.minecraft.advancements.AdvancementNode node) {
                l.nonRootAdvancementAdded(Advancement.mcc$of(node.holder()));
            }

            @Override
            public void onRemoveAdvancementTask(net.minecraft.advancements.AdvancementNode node) {
                l.nonRootAdvancementRemoved(Advancement.mcc$of(node.holder()));
            }

            @Override
            public void onAdvancementsCleared() {
                l.advancementsCleared();
            }
        };
    }

    private static final class Roots extends AbstractSet<Advancement> {
        private final net.minecraft.advancements.AdvancementTree tree;
        private final Set<net.minecraft.advancements.AdvancementNode> roots;

        @SuppressWarnings("unchecked")
        Roots(net.minecraft.advancements.AdvancementTree tree) {
            this.tree = tree;
            this.roots = (Set<net.minecraft.advancements.AdvancementNode>) tree.roots();
        }

        @Override
        public Iterator<Advancement> iterator() {
            Iterator<net.minecraft.advancements.AdvancementNode> it = roots.iterator();
            return new Iterator<>() {
                @Override
                public boolean hasNext() {
                    return it.hasNext();
                }

                @Override
                public Advancement next() {
                    return Advancement.mcc$of(it.next().holder());
                }

                @Override
                public void remove() {
                    it.remove();
                }
            };
        }

        @Override
        public int size() {
            return roots.size();
        }

        @Override
        public boolean add(Advancement advancement) {
            var node = advancement == null ? null : tree.get(advancement.mcc$modern().id());
            return node != null && roots.add(node);
        }

        @Override
        public void clear() {
            roots.clear();
        }
    }

    public interface Listener {
        void rootAdvancementAdded(Advancement advancement);

        void rootAdvancementRemoved(Advancement advancement);

        void nonRootAdvancementAdded(Advancement advancement);

        void nonRootAdvancementRemoved(Advancement advancement);

        void advancementsCleared();
    }
}
