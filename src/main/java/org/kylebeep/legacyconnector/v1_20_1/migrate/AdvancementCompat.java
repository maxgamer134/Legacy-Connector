package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 1.20.1's {@code Advancement} became the data record {@code Advancement} plus the {@code AdvancementHolder} that pairs it with its id; the class rename maps
 * the old class to the holder, and what the old class answered itself is read from the record here.
 */
public final class AdvancementCompat {
    private AdvancementCompat() {}

    /**
     * 1.20.1's {@code new Advancement(id, parent, display, rewards, criteria, requirements, sendsTelemetry)}: the record with the
     * parent's id and the requirement lists, in the holder that gives it its id. Mods build client-side stand-ins this way (an advancement
     * query's answers made one for every reply, and each failed on the client thread).
     */
    public static AdvancementHolder newAdvancement(ResourceLocation id, @Nullable AdvancementHolder parent, @Nullable DisplayInfo display,
            @Nullable net.minecraft.advancements.AdvancementRewards rewards, @Nullable Map<String, Criterion<?>> criteria,
            @Nullable String[][] requirements, boolean sendsTelemetry) {
        java.util.List<java.util.List<String>> lists = new java.util.ArrayList<>();
        if (requirements != null) {
            for (String[] any : requirements) if (any != null) lists.add(java.util.List.of(any));
        }
        Advancement advancement = new Advancement(java.util.Optional.ofNullable(parent).map(AdvancementHolder::id),
                java.util.Optional.ofNullable(display), rewards == null ? net.minecraft.advancements.AdvancementRewards.EMPTY : rewards,
                criteria == null ? Map.of() : criteria, new net.minecraft.advancements.AdvancementRequirements(lists), sendsTelemetry);
        return new AdvancementHolder(id, advancement);
    }

    public static LegacyAdvancementList clientList(ClientAdvancements advancements) {
        return new LegacyAdvancementList(advancements.getTree());
    }

    public static AdvancementHolder nodeHolder(AdvancementNode node) {
        return node.holder();
    }

    @Nullable
    public static DisplayInfo getDisplay(AdvancementHolder holder) {
        return holder.value().display().orElse(null);
    }

    public static Map<String, Criterion<?>> getCriteria(AdvancementHolder holder) {
        return holder.value().criteria();
    }

    /** {@code Advancement.requirements} (field read, 1.20.1 and older: OR-groups of criterion names, all of which must hold): 1.21.1's lists as arrays. */
    public static String[][] getRequirements(AdvancementHolder holder) {
        java.util.List<java.util.List<String>> groups = holder.value().requirements().requirements();
        String[][] out = new String[groups.size()][];
        for (int i = 0; i < out.length; i++) out[i] = groups.get(i).toArray(new String[0]);
        return out;
    }

    /**
     * {@code Advancement.criteria = map} (field write, 1.20.1 and older; mods add a criterion to a loaded advancement). The record's criteria are
     * replaced in place ({@link org.kylebeep.legacyconnector.mixin.AdvancementFieldsAccess}), so the holder the manager, its tree and the players'
     * progress share sees them, as the old in-place write was seen. Requirements naming a criterion the map lacks are left for the mod to write next.
     */
    @SuppressWarnings("unchecked")
    public static void setCriteria(AdvancementHolder holder, Map<String, ?> criteria) {
        Map<String, Criterion<?>> copy = new java.util.LinkedHashMap<>();
        if (criteria != null) {
            for (Map.Entry<String, ?> e : criteria.entrySet()) {
                if (e.getValue() instanceof Criterion<?> c) copy.put(e.getKey(), c);
                else throw new ClassCastException("advancement criterion " + e.getKey() + " of " + holder.id() + " is "
                        + (e.getValue() == null ? "null" : e.getValue().getClass().getName()) + ", not a Criterion");
            }
        }
        access(holder).legacyconnector$setCriteria(java.util.Collections.unmodifiableMap(copy));
    }

    /** {@code Advancement.requirements = arrays} (field write): OR-groups of criterion names, all of which must hold, as 1.21.1's requirement lists. */
    public static void setRequirements(AdvancementHolder holder, String[][] requirements) {
        access(holder).legacyconnector$setRequirements(new net.minecraft.advancements.AdvancementRequirements(requirementLists(requirements)));
    }

    /** 1.20.1's {@code progress.update(criteria, requirements)}: the requirements name the criteria, 1.21.1 takes them alone. */
    public static void updateProgress(net.minecraft.advancements.AdvancementProgress progress, java.util.Map<?, ?> criteria, String[][] requirements) {
        progress.update(new net.minecraft.advancements.AdvancementRequirements(requirementLists(requirements)));
    }

    /** 1.20.1's {@code CriterionProgress.getObtained()} answered a {@code Date}, 1.21.1's answers an {@code Instant}. */
    public static java.util.Date obtained(net.minecraft.advancements.CriterionProgress progress) {
        java.time.Instant at = progress.getObtained();
        return at == null ? null : java.util.Date.from(at);
    }

    /** The requirement arrays of 1.20.1 as 1.21.1's lists (null groups and null names are dropped, as the old codec never wrote them). */
    static java.util.List<java.util.List<String>> requirementLists(String[][] requirements) {
        java.util.List<java.util.List<String>> lists = new java.util.ArrayList<>();
        if (requirements != null) {
            for (String[] any : requirements) {
                if (any == null) continue;
                java.util.List<String> group = new java.util.ArrayList<>();
                for (String name : any) if (name != null) group.add(name);
                lists.add(java.util.List.copyOf(group));
            }
        }
        return java.util.List.copyOf(lists);
    }

    private static org.kylebeep.legacyconnector.mixin.AdvancementFieldsAccess access(AdvancementHolder holder) {
        return (org.kylebeep.legacyconnector.mixin.AdvancementFieldsAccess) (Object) holder.value();
    }

    public static Component getChatComponent(AdvancementHolder holder) {
        return Advancement.name(holder);
    }

    /** The chat line of an earned advancement ({@code AdvancementType.createAnnouncement}) with the name a mod's hook answered. */
    public static net.minecraft.network.chat.MutableComponent announcement(Component name, net.minecraft.advancements.AdvancementType type,
            AdvancementHolder holder, net.minecraft.server.level.ServerPlayer player) {
        return Component.translatable("chat.type.advancement." + type.getSerializedName(), player.getDisplayName(), name);
    }

    /** {@code Operation} of 1.20.1's {@code advancement.getChatComponent()} over the wrapped {@code AdvancementType.createAnnouncement}: the name in its line. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Component> nameIn(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.network.chat.MutableComponent> original,
            net.minecraft.advancements.AdvancementType type, net.minecraft.server.level.ServerPlayer player) {
        return args -> announcedName(original.call(type, args[0], player));
    }

    /** The advancement's name in the chat line 1.21.1 makes (its second argument); the line itself where another mod made it differently. */
    public static Component announcedName(net.minecraft.network.chat.MutableComponent line) {
        Object[] args = lineArguments(line);
        return args == null ? line : (Component) args[1];
    }

    /** {@code line} with the name a mod's hook answered. */
    public static net.minecraft.network.chat.MutableComponent renamed(Component name, net.minecraft.network.chat.MutableComponent line) {
        Object[] args = lineArguments(line);
        if (args == null) return name == line ? line : name.copy();
        if (name == args[1]) return line;
        Object[] now = args.clone();
        now[1] = name;
        var made = Component.translatable(((net.minecraft.network.chat.contents.TranslatableContents) line.getContents()).getKey(), now).setStyle(line.getStyle());
        line.getSiblings().forEach(made::append);
        return made;
    }

    @Nullable
    private static Object[] lineArguments(Component line) {
        return line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().startsWith("chat.type.advancement.")
                && t.getArgs().length == 2 && t.getArgs()[1] instanceof Component ? t.getArgs() : null;
    }

    /** The parent advancement, looked up where the holder lives: the connected client's tree, else the server's advancement manager. */
    @Nullable
    public static AdvancementHolder getParent(AdvancementHolder holder) {
        ResourceLocation parent = holder.value().parent().orElse(null);
        if (parent == null) return null;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getAdvancements().get(parent);
        return Client.get(parent);
    }

    /** The root of the tree this advancement is in (the node's root), or itself. */
    public static AdvancementHolder getRoot(AdvancementHolder holder) {
        AdvancementHolder at = holder;
        for (int guard = 0; guard < 64; guard++) {
            AdvancementHolder parent = getParent(at);
            if (parent == null) return at;
            at = parent;
        }
        return at;
    }

    /** The id an advancement is built with only to read its parts back (the network and JSON forms of a builder carry no id). */
    private static final ResourceLocation BUILDER_ID = ResourceLocation.fromNamespaceAndPath("legacyconnector", "advancement_builder");

    /**
     * {@code Advancement.deconstruct()} (the holder's, after the class rename): a builder holding the advancement's parent id, display, rewards, criteria,
     * requirements and telemetry flag, as 1.20.1's did.
     */
    public static Advancement.Builder deconstruct(AdvancementHolder holder) {
        return deconstruct(holder.value());
    }

    static Advancement.Builder deconstruct(Advancement advancement) {
        Advancement.Builder builder = Advancement.Builder.recipeAdvancement();
        advancement.parent().ifPresent(p -> builder.parent(p));
        advancement.display().ifPresent(builder::display);
        builder.rewards(advancement.rewards());
        advancement.criteria().forEach(builder::addCriterion);
        builder.requirements(advancement.requirements());
        if (advancement.sendsTelemetryEvent()) builder.sendsTelemetryEvent();
        return builder;
    }

    /** {@code Builder.parent(id)}: 1.20.1 took null to clear the parent (a guide book making a stand-alone copy of an advancement); 1.21.1 threw on it. */
    public static Advancement.Builder builderParent(Advancement.Builder builder, @Nullable ResourceLocation parent) {
        builder.parent = java.util.Optional.ofNullable(parent);
        return builder;
    }

    /**
     * {@code Builder.getCriteria()}: the criteria added so far, by name (a recipe builder of a library checks that its recipe has an unlock criterion and
     * copies them; another changes them there). 1.21.1 keeps them in a private map builder (opened by the layer's access transformer); a later one of the
     * same name wins, as it did.
     */
    public static Map<String, Criterion<?>> builderCriteria(Advancement.Builder builder) {
        return AdvancementFields1201.criteria(builder);
    }

    /** {@code Builder.addCriterion(key, triggerInstance)}: 1.21.1 takes the criterion record, which also names the trigger ({@link Round6Compat#newCriterion}). */
    public static Advancement.Builder addCriterion(Advancement.Builder builder, String key, net.minecraft.advancements.CriterionTriggerInstance instance) {
        return builder.addCriterion(key, Round6Compat.newCriterion(instance));
    }

    /**
     * {@code Builder.serializeToNetwork(buf)}: the advancement the builder makes, in 1.21.1's network form (parent, display, requirements, telemetry flag;
     * 1.20.1 sent the criterion names, which the receiving side only used as requirement keys). Read back by {@link #builderFromNetwork}.
     */
    public static void builderToNetwork(Advancement.Builder builder, net.minecraft.network.FriendlyByteBuf buf) {
        Advancement.STREAM_CODEC.encode(MigrateContext.registryBuf(buf), builder.build(BUILDER_ID).value());
    }

    /** {@code Builder.fromNetwork(buf)}: a builder of what {@link #builderToNetwork} wrote. */
    public static Advancement.Builder builderFromNetwork(net.minecraft.network.FriendlyByteBuf buf) {
        return deconstruct(Advancement.STREAM_CODEC.decode(MigrateContext.registryBuf(buf)));
    }

    /** {@code Builder.serializeToJson()}: the advancement the builder makes, in the data pack form of 1.21.1 (data generation writes it as a file). */
    public static com.google.gson.JsonObject builderToJson(Advancement.Builder builder) {
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, MigrateContext.registries());
        return Advancement.CODEC.encodeStart(ops, builder.build(BUILDER_ID).value()).getOrThrow().getAsJsonObject();
    }

    /**
     * {@code Builder.fromJson(json, context)}: a builder of an advancement file's content. The file is read with 1.21.1's codec, after the icon's item key took
     * its 1.21.1 name; an icon's {@code nbt} is left out (the icon shows the plain item). {@link AdvancementJson1201#fromJson} is the mixin side of this method.
     */
    public static Advancement.Builder builderFromJson(com.google.gson.JsonObject json, LegacyDeserializationContext context) {
        com.google.gson.JsonObject copy = json.deepCopy();
        if (copy.get("display") instanceof com.google.gson.JsonObject display && display.get("icon") instanceof com.google.gson.JsonObject icon && !icon.has("id")) {
            if (icon.has("item")) icon.add("id", icon.remove("item"));
            icon.remove("nbt");
        }
        Advancement advancement = CritCompat.decode(Advancement.CODEC, copy);
        if (advancement == null) throw new com.google.gson.JsonSyntaxException("Invalid advancement " + context.getAdvancementId());
        return deconstruct(advancement);
    }

    /** Kept apart so the dedicated server never loads the client classes. */
    private static final class Client {
        @Nullable
        static AdvancementHolder get(ResourceLocation id) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection == null) return null;
            AdvancementNode node = connection.getAdvancements().getTree().get(id);
            return node == null ? null : node.holder();
        }
    }
}
