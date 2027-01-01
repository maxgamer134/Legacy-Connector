package legacyconnector.v1_12_2.net.minecraft.advancements;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** The server's advancements: a view over the modern server advancement manager. */
public class AdvancementManager {
    public static final AdvancementManager INSTANCE = new AdvancementManager();
    /** 1.12's Gson of advancement files: builders, text components and their styles, enums by lower-case name. */
    public static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder()
            .registerTypeHierarchyAdapter(Advancement.Builder.class, (com.google.gson.JsonDeserializer<Advancement.Builder>) (json, type, context) ->
                    Advancement.Builder.deserialize(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "advancement"), context))
            .registerTypeHierarchyAdapter(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent.class,
                    new legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent.Serializer())
            .registerTypeHierarchyAdapter(legacyconnector.v1_12_2.net.minecraft.util.text.Style.class,
                    new legacyconnector.v1_12_2.net.minecraft.util.text.Style.Serializer())
            .registerTypeAdapterFactory(new legacyconnector.v1_12_2.net.minecraft.util.EnumTypeAdapterFactory())
            .create();

    /** The server's own (a mod takes it by reflection to add or remove advancements, or to load them all again). */
    private static final AdvancementList ADVANCEMENT_LIST = new ServerAdvancementList();
    private boolean hasErrored;

    public AdvancementManager() {
    }

    /** {@code loadCustomAdvancements}: the files of the advancements folder of the world. Those are data packs today, which the game has read with the others. */
    private java.util.Map<ResourceLocation, Advancement.Builder> loadCustomAdvancements() {
        return new java.util.HashMap<>();
    }

    /** {@code loadBuiltInAdvancements}: what the game has read, the game's own and every mod's. */
    private void loadBuiltInAdvancements(java.util.Map<ResourceLocation, Advancement.Builder> into) {
        ServerAdvancementList.read(into);
    }

    /** What the jars of the mods brought ({@code ForgeHooks.loadAdvancements}). */
    public static void mcc$readMods(java.util.Map<ResourceLocation, Advancement.Builder> into) {
        var mods = net.neoforged.fml.ModList.get();
        if (mods != null) ServerAdvancementList.read(into, namespace -> !namespace.equals("minecraft") && mods.isLoaded(namespace));
    }

    /** 1.12's constructor (the advancements folder): the data packs of the server are used, not this folder. */
    public AdvancementManager(java.io.File advancementsFolder) {
        reload();
    }

    private static net.minecraft.server.ServerAdvancementManager mcc$modern() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getAdvancements();
    }

    public Advancement getAdvancement(ResourceLocation id) {
        return ADVANCEMENT_LIST.getAdvancement(id);
    }

    public Iterable<Advancement> getAdvancements() {
        return ADVANCEMENT_LIST.getAdvancements();
    }

    /** Fills the list again with what the game read from its data; a manager of a mod adds its own to it. */
    public void reload() {
        hasErrored = false;
        ADVANCEMENT_LIST.clear();
        var all = loadCustomAdvancements();
        loadBuiltInAdvancements(all);
        ADVANCEMENT_LIST.loadAdvancements(all);
    }

    public boolean hasErrored() {
        return hasErrored;
    }

    /** The game has read its data again: 1.12 asked the world's manager to do that, which may be a mod's. */
    public static void mcc$gameHasRead(net.minecraft.server.MinecraftServer server) {
        var manager = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance().getAdvancementManager();
        if (server != null && manager != null && manager.getClass() != AdvancementManager.class) manager.reload();
    }

    public boolean isLoaded() {
        return mcc$modern() != null;
    }
}
