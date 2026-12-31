package legacyconnector.v1_12_2.net.minecraft.advancements;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * An advancement: a view over the modern one the server loaded, or one a mod built itself with 1.12's constructor (kept as given: such an
 * object was never registered by its constructor in 1.12 either).
 */
public class Advancement {
    private final net.minecraft.advancements.AdvancementHolder holder;
    private final ResourceLocation id;
    private final Advancement parent;
    private final DisplayInfo display;
    private final AdvancementRewards rewards;
    private final java.util.Map<String, Criterion> criteria;
    private final String[][] requirements;

    public Advancement(net.minecraft.advancements.AdvancementHolder holder) {
        this.holder = holder;
        this.id = null;
        this.parent = null;
        this.display = null;
        this.rewards = null;
        this.criteria = null;
        this.requirements = null;
    }

    /** 1.12's constructor (id, parent, display, rewards, criteria by name, requirements). */
    public Advancement(ResourceLocation id, Advancement parent, DisplayInfo display, AdvancementRewards rewards, java.util.Map<String, Criterion> criteria,
            String[][] requirements) {
        this.holder = null;
        this.id = id;
        this.parent = parent;
        this.display = display;
        this.rewards = rewards;
        this.criteria = criteria == null ? java.util.Map.of() : criteria;
        this.requirements = requirements == null ? new String[0][] : requirements;
    }

    public String[][] getRequirements() {
        if (holder == null) return requirements;
        var list = holder.value().requirements().requirements();
        String[][] out = new String[list.size()][];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).toArray(new String[0]);
        return out;
    }

    public static Advancement mcc$of(net.minecraft.advancements.AdvancementHolder holder) {
        return holder == null ? null : new Advancement(holder);
    }

    public net.minecraft.advancements.AdvancementHolder mcc$modern() {
        return holder;
    }

    public ResourceLocation getId() {
        if (holder == null) return id;
        return new ResourceLocation(holder.id().getNamespace(), holder.id().getPath());
    }

    public Advancement getParent() {
        if (holder == null) return parent;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var parent = holder.value().parent().orElse(null);
        return parent == null || server == null ? null : mcc$of(server.getAdvancements().get(parent));
    }

    /** The parent's id; unlike the parent itself a client has it too. */
    private ResourceLocation mcc$parentId() {
        if (holder == null) return parent == null ? null : parent.getId();
        return holder.value().parent().map(p -> new ResourceLocation(p.getNamespace(), p.getPath())).orElse(null);
    }

    /** A builder with this advancement's parts; the parent is named by its id. */
    public Builder copy() {
        Builder b = new Builder(mcc$parentId(), getDisplay(), getRewards(), getCriteria(), getRequirements());
        b.mcc$holder = holder;
        return b;
    }

    /** The advancements whose parent this is: 1.12 kept them on the advancement, 1.21 on the server's advancement tree. */
    public Iterable<Advancement> getChildren() {
        java.util.List<Advancement> out = new java.util.ArrayList<>();
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (holder == null || server == null) return out;
        var node = server.getAdvancements().tree().get(holder);
        if (node != null) for (var child : node.children()) out.add(mcc$of(child.holder()));
        return out;
    }

    /** The criteria by name (each names its modern trigger). */
    public java.util.Map<String, Criterion> getCriteria() {
        if (holder == null) return criteria;
        java.util.Map<String, Criterion> out = new java.util.LinkedHashMap<>();
        holder.value().criteria().forEach((name, c) -> out.put(name, Criterion.mcc$of(c)));
        return out;
    }

    public AdvancementRewards getRewards() {
        if (holder == null) return rewards;
        return new AdvancementRewards(holder.value().rewards());
    }

    public int getRequirementCount() {
        if (holder == null) return requirements.length;
        return holder.value().requirements().size();
    }

    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayText() {
        if (holder == null) {
            return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(display != null && display.getTitle() != null
                    ? display.getTitle().getUnformattedText() : String.valueOf(id));
        }
        return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(holder.value().name().map(c -> c.getString()).orElse(getId().toString()));
    }

    /** Its place in the tab: of its own display, and of the game's, which the server sends to the players. */
    void mcc$place(float x, float y) {
        DisplayInfo shown = getDisplay();
        if (shown != null) shown.setPosition(x, y);
        if (holder != null) holder.value().display().ifPresent(d -> d.setLocation(x, y));
    }

    /** How it shows in the advancements screen (null for a hidden-root or recipe advancement without display). */
    public DisplayInfo getDisplay() {
        if (holder == null) return display;
        DisplayInfo own = org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122.display(holder.id().toString());
        if (own != null) return own;
        return DisplayInfo.mcc$of(holder.value().display().orElse(null));
    }

    /**
     * 1.12's advancement builder: parent, display, rewards, criteria and requirements, before the advancement is made. Mods build them in code or read
     * them from 1.12 JSON ({@link AdvancementManager#GSON}); the layer gives the ones the game is loading as views of their files and loads the ones a mod
     * puts in their place (the coremod hook "advancements about to be built") as converted 1.12 advancements.
     */
    public static class Builder {
        private ResourceLocation parentId;
        private Advancement parent;
        private final DisplayInfo display;
        private final AdvancementRewards rewards;
        private java.util.Map<String, Criterion> criteria;
        private final String[][] requirements;
        /** The 1.12 JSON this builder was read from, or null. */
        private com.google.gson.JsonObject mcc$source;
        /** The (modern) file this builder is a view of, while the game loads it, or null. */
        private com.google.gson.JsonElement mcc$file;
        /** The modern advancement this builder is a copy of, or null. */
        private net.minecraft.advancements.AdvancementHolder mcc$holder;

        public Builder(ResourceLocation parentIdIn, DisplayInfo displayIn, AdvancementRewards rewardsIn, java.util.Map<String, Criterion> criteriaIn,
                String[][] requirementsIn) {
            this.parentId = parentIdIn;
            this.display = displayIn;
            this.rewards = rewardsIn == null ? AdvancementRewards.EMPTY : rewardsIn;
            this.criteria = criteriaIn;
            this.requirements = requirementsIn;
        }

        /** A builder of 1.12 JSON (its parts are read when asked). */
        public static Builder mcc$read(com.google.gson.JsonObject json) {
            ResourceLocation parent = json.has("parent") && json.get("parent").isJsonPrimitive() ? new ResourceLocation(json.get("parent").getAsString()) : null;
            Builder b = new Builder(parent, null, AdvancementRewards.EMPTY, null, null);
            b.mcc$source = json;
            return b;
        }

        /** The view of a file the game is loading (modern JSON). */
        public static Builder mcc$view(com.google.gson.JsonElement file) {
            ResourceLocation parent = null;
            if (file != null && file.isJsonObject() && file.getAsJsonObject().has("parent") && file.getAsJsonObject().get("parent").isJsonPrimitive()) {
                parent = new ResourceLocation(file.getAsJsonObject().get("parent").getAsString());
            }
            Builder b = new Builder(parent, null, AdvancementRewards.EMPTY, null, null);
            b.mcc$file = file;
            return b;
        }

        public static Builder deserialize(com.google.gson.JsonObject json, com.google.gson.JsonDeserializationContext context) {
            return mcc$read(json);
        }

        /**
         * The builder of 1.12's network form: parent id, display, the criteria's names (the server keeps what they ask for) and the requirement groups;
         * the first two follow a flag telling whether they are there.
         */
        public static Builder readFrom(legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer buf) throws java.io.IOException {
            ResourceLocation parent = buf.readBoolean() ? buf.readResourceLocation() : null;
            DisplayInfo shown = buf.readBoolean() ? DisplayInfo.read(buf) : null;
            java.util.Map<String, Criterion> named = new java.util.LinkedHashMap<>();
            for (int left = buf.readVarInt(); left > 0; left--) named.put(buf.readString(32767), new Criterion());
            // lists, not arrays of the announced size: a broken packet must not allocate what it merely claims
            java.util.List<String[]> groups = new java.util.ArrayList<>();
            for (int left = buf.readVarInt(); left > 0; left--) {
                java.util.List<String> group = new java.util.ArrayList<>();
                for (int names = buf.readVarInt(); names > 0; names--) group.add(buf.readString(32767));
                groups.add(group.toArray(new String[0]));
            }
            return new Builder(parent, shown, AdvancementRewards.EMPTY, named, groups.toArray(new String[0][]));
        }

        /** Writes the form {@link #readFrom} reads. */
        public void writeTo(legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer buf) {
            buf.writeBoolean(parentId != null);
            if (parentId != null) buf.writeResourceLocation(parentId);
            DisplayInfo shown = mcc$shown();
            buf.writeBoolean(shown != null);
            if (shown != null) shown.write(buf);
            Criterion.serializeToNetwork(getCriteria(), buf);
            String[][] groups = mcc$groups();
            buf.writeVarInt(groups.length);
            for (String[] group : groups) {
                buf.writeVarInt(group.length);
                for (String name : group) buf.writeString(name);
            }
        }

        /** The display given to the constructor, or the one of the 1.12 JSON this builder was read from. */
        private DisplayInfo mcc$shown() {
            if (display != null || mcc$source == null || !mcc$source.has("display")) return display;
            return DisplayInfo.deserialize(mcc$source.getAsJsonObject("display"), null);
        }

        /** The requirement groups; JSON without any asks for each criterion by itself, as in 1.12. */
        private String[][] mcc$groups() {
            if (requirements != null) return requirements;
            com.google.gson.JsonObject json = mcc$source != null ? mcc$source : mcc$file != null && mcc$file.isJsonObject() ? mcc$file.getAsJsonObject() : null;
            java.util.List<String[]> groups = new java.util.ArrayList<>();
            if (json != null && json.has("requirements")) {
                for (var group : json.getAsJsonArray("requirements")) {
                    java.util.List<String> names = new java.util.ArrayList<>();
                    for (var name : group.getAsJsonArray()) names.add(name.getAsString());
                    groups.add(names.toArray(new String[0]));
                }
            }
            if (groups.isEmpty()) for (String name : getCriteria().keySet()) groups.add(new String[] {name});
            return groups.toArray(new String[0][]);
        }

        /** What the client is told of this advancement (the criteria stay on the server; the client knows them by the requirement groups). */
        public net.minecraft.advancements.AdvancementHolder mcc$modern(ResourceLocation id) {
            if (mcc$holder != null) return mcc$holder;
            java.util.List<java.util.List<String>> groups = new java.util.ArrayList<>();
            for (String[] group : mcc$groups()) groups.add(java.util.List.of(group));
            DisplayInfo shown = mcc$shown();
            ResourceLocation parentName = mcc$parentId();
            return new net.minecraft.advancements.AdvancementHolder(id.mcc$modern(), new net.minecraft.advancements.Advancement(
                    java.util.Optional.ofNullable(parentName == null ? null : parentName.mcc$modern()),
                    java.util.Optional.ofNullable(shown == null ? null : shown.mcc$modern()), rewards.mcc$modern(), java.util.Map.of(),
                    new net.minecraft.advancements.AdvancementRequirements(groups), false));
        }

        /** Looks the parent up by its id: false when it has a parent id that names nothing. */
        public boolean resolveParent(java.util.function.Function<ResourceLocation, Advancement> lookup) {
            if (parentId == null) return true;
            if (parent == null) parent = lookup.apply(parentId);
            return parent != null;
        }

        public Advancement build(ResourceLocation id) {
            return new Advancement(id, parent, display, rewards, getCriteria(), requirements);
        }

        /** The criteria by name: a mod's own, or read from the 1.12 JSON through the triggers' deserializers. */
        public java.util.Map<String, Criterion> getCriteria() {
            if (criteria != null) return criteria;
            java.util.Map<String, Criterion> out = new java.util.LinkedHashMap<>();
            com.google.gson.JsonObject json = mcc$source != null ? mcc$source : mcc$file != null && mcc$file.isJsonObject() ? mcc$file.getAsJsonObject() : null;
            if (json != null && json.has("criteria") && json.get("criteria").isJsonObject()) {
                for (var e : json.getAsJsonObject("criteria").entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    var c = e.getValue().getAsJsonObject();
                    String trigger = c.has("trigger") ? c.get("trigger").getAsString() : "impossible";
                    ICriterionInstance instance = null;
                    var known = CriteriaTriggers.get(new ResourceLocation(trigger));
                    if (known != null && mcc$source != null) {
                        try {
                            instance = known.deserializeInstance(c.has("conditions") ? c.getAsJsonObject("conditions") : new com.google.gson.JsonObject(), null);
                        } catch (RuntimeException ignored) {
                            // a condition the trigger cannot read: the criterion keeps its trigger only
                        }
                    }
                    out.put(e.getKey(), new Criterion(instance != null ? instance
                            : new legacyconnector.v1_12_2.net.minecraft.advancements.critereon.AbstractCriterionInstance(new ResourceLocation(trigger))));
                }
            }
            criteria = out;
            return out;
        }

        public ResourceLocation mcc$parentId() {
            return parentId != null ? parentId : parent == null ? null : parent.getId();
        }

        public DisplayInfo mcc$display() {
            return display;
        }

        public AdvancementRewards mcc$rewards() {
            return rewards;
        }

        public String[][] mcc$requirements() {
            return requirements;
        }

        /** The modern advancement this builder is a copy of, or null. */
        net.minecraft.advancements.AdvancementHolder mcc$holder() {
            return mcc$holder;
        }

        /** The criteria a mod gave the constructor (null for a builder of JSON). */
        public java.util.Map<String, Criterion> mcc$givenCriteria() {
            return mcc$source != null || mcc$file != null ? null : criteria;
        }

        public com.google.gson.JsonObject mcc$source() {
            return mcc$source;
        }

        public com.google.gson.JsonElement mcc$file() {
            return mcc$file;
        }

        @Override
        public String toString() {
            return "Task Advancement{parentId=" + mcc$parentId() + ", display=" + display + ", rewards=" + rewards + ", criteria=" + criteria + '}';
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Advancement a && java.util.Objects.equals(a.getId(), getId());
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hashCode(getId());
    }

    @Override
    public String toString() {
        return "SimpleAdvancement{id=" + getId() + '}';
    }
}
