package legacyconnector.v1_12_2.net.minecraft.advancements;

import com.mojang.serialization.JsonOps;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.TreeNodePosition;
import net.minecraft.server.ServerAdvancementManager;
import org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122;

/**
 * The list the advancement manager answered from: the running server's advancements themselves. What a mod takes out or puts in is gone from or in the
 * game's, until the game reads its data again. Without a server it is a list of its own.
 */
final class ServerAdvancementList extends AdvancementList {
    /** The server's advancements once a mod has changed them, with those the game had read. */
    private static final class Changed extends LinkedHashMap<net.minecraft.resources.ResourceLocation, AdvancementHolder> {
        final transient Map<net.minecraft.resources.ResourceLocation, AdvancementHolder> read;

        Changed(Map<net.minecraft.resources.ResourceLocation, AdvancementHolder> read) {
            super(read);
            this.read = read;
        }
    }

    private static ServerAdvancementManager manager() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getAdvancements();
    }

    private static Map<net.minecraft.resources.ResourceLocation, AdvancementHolder> changing(ServerAdvancementManager manager) {
        if (!(manager.advancements instanceof Changed)) manager.advancements = new Changed(manager.advancements);
        return manager.advancements;
    }

    /** Builders of everything the game has read from its data, as they were read. */
    static void read(Map<ResourceLocation, ? super Advancement.Builder> into) {
        read(into, namespace -> true);
    }

    /** The same for the namespaces asked for. */
    static void read(Map<ResourceLocation, ? super Advancement.Builder> into, java.util.function.Predicate<String> namespaces) {
        var manager = manager();
        if (manager == null) return;
        var read = manager.advancements instanceof Changed changed ? changed.read : manager.advancements;
        read.forEach((id, holder) -> {
            if (namespaces.test(id.getNamespace())) into.putIfAbsent(new ResourceLocation(id.getNamespace(), id.getPath()), Advancement.mcc$of(holder).copy());
        });
    }

    @Override
    public AdvancementTree mcc$modern() {
        var manager = manager();
        return manager == null ? super.mcc$modern() : manager.tree();
    }

    @Override
    AdvancementHolder mcc$make(ResourceLocation id, Advancement.Builder builder) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        AdvancementHolder known = builder.mcc$holder();
        if (server == null || known != null && known.id().equals(id.mcc$modern())) return builder.mcc$modern(id);
        var file = builder.mcc$file() != null ? builder.mcc$file() : BuiltAdvancements1122.toModern(id.toString(), builder);
        if (file == null) return null;
        var name = net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(id.toString()));
        var made = net.minecraft.advancements.Advancement.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), file)
                .resultOrPartial(problem -> org.slf4j.LoggerFactory.getLogger("LegacyConnector/Advancements1122").error("Cannot make the advancement {}: {}", id, problem));
        return name == null || made.isEmpty() ? null : new AdvancementHolder(name, made.get());
    }

    @Override
    void mcc$add(List<AdvancementHolder> made) {
        super.mcc$add(made);
        var manager = manager();
        if (manager == null) return;
        var all = changing(manager);
        for (var holder : made) all.put(holder.id(), holder);
        for (var root : manager.tree().roots()) if (root.holder().value().display().isPresent()) TreeNodePosition.run(root);
    }

    @Override
    public void removeAll(Set<ResourceLocation> ids) {
        var manager = manager();
        if (manager != null) {
            var all = changing(manager);
            for (var id : ids) {
                var node = manager.tree().get(id.mcc$modern());
                if (node == null) continue;
                all.remove(node.holder().id());
                for (var below : mcc$below(node)) all.remove(below.id());
            }
        }
        super.removeAll(ids);
    }

    @Override
    public void clear() {
        var manager = manager();
        if (manager != null) changing(manager).clear();
        super.clear();
    }
}
