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

    /** How it shows in the advancements screen (null for a hidden-root or recipe advancement without display). */
    public DisplayInfo getDisplay() {
        if (holder == null) return display;
        return DisplayInfo.mcc$of(holder.value().display().orElse(null));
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
