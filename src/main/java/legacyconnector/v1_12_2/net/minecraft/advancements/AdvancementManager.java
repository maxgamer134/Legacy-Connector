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
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Advancements1122");
    /** The folder of advancements beside those of the jars; null for none. */
    private java.io.File advancementsDir;
    private boolean hasErrored;

    public AdvancementManager() {
    }

    /** {@code loadCustomAdvancements}: the files below the folder, {@code <mod>/<name>.json}. One of them counts before a jar's of the same name. */
    private java.util.Map<ResourceLocation, Advancement.Builder> loadCustomAdvancements() {
        java.util.Map<ResourceLocation, Advancement.Builder> all = new java.util.HashMap<>();
        if (advancementsDir == null) return all;
        advancementsDir.mkdirs();
        for (java.io.File file : mcc$files()) {
            String name = org.apache.commons.io.FilenameUtils.removeExtension(advancementsDir.toURI().relativize(file.toURI()).toString());
            String[] parts = name.split("/", 2);
            if (parts.length != 2) continue;
            ResourceLocation id = new ResourceLocation(parts[0], parts[1]);
            try {
                var builder = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.gsonDeserialize(GSON,
                        org.apache.commons.io.FileUtils.readFileToString(file, java.nio.charset.StandardCharsets.UTF_8), Advancement.Builder.class);
                if (builder == null) LOGGER.error("Couldn't load custom advancement {} from {} as it's empty or null", id, file);
                else all.put(id, builder);
            } catch (IllegalArgumentException | com.google.gson.JsonParseException e) {
                LOGGER.error("Parsing error loading custom advancement {}", id, e);
                hasErrored = true;
            } catch (java.io.IOException e) {
                LOGGER.error("Couldn't read custom advancement {} from {}", id, file, e);
                hasErrored = true;
            }
        }
        return all;
    }

    private java.util.Collection<java.io.File> mcc$files() {
        return advancementsDir != null && advancementsDir.isDirectory()
                ? org.apache.commons.io.FileUtils.listFiles(advancementsDir, new String[] {"json"}, true) : java.util.List.of();
    }

    /** 1.12 made the manager with the overworld, for the folder {@code data/advancements} of that world. Without files there the game's list stays as read. */
    public static void mcc$worldOpens(net.minecraft.server.MinecraftServer server) {
        INSTANCE.advancementsDir = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve("advancements").toFile();
        INSTANCE.advancementsDir.mkdirs();
        if (!INSTANCE.mcc$files().isEmpty()) INSTANCE.reload();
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

    /** 1.12's constructor: what the folder holds comes beside what the game has read. */
    public AdvancementManager(java.io.File advancementsFolder) {
        advancementsDir = advancementsFolder;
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
        if (server != null && manager != null && (manager.getClass() != AdvancementManager.class || !manager.mcc$files().isEmpty())) manager.reload();
    }

    public boolean isLoaded() {
        return mcc$modern() != null;
    }
}
