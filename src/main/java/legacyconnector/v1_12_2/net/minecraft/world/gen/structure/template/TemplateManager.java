package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import java.io.File;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer;

/**
 * Loads and caches structure templates: first {@code <world>/structures/<path>.nbt}, then {@code assets/<ns>/structures/<path>.nbt}
 * of the mod jars (where 1.12 mods ship theirs).
 */
public class TemplateManager {
    private final Map<String, Template> templates = new ConcurrentHashMap<>();
    private final String baseFolder;

    public TemplateManager(String baseFolder, legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer) {
        this.baseFolder = baseFolder == null ? "." : baseFolder;
    }

    /** The manager of a world's save folder. */
    public static TemplateManager mcc$forWorld(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        File dir = world.getSaveHandler().getWorldDirectory();
        return new TemplateManager(new File(dir, "structures").getPath(), null);
    }

    public Template getTemplate(MinecraftServer server, ResourceLocation id) {
        Template t = get(server, id);
        if (t == null) {
            t = new Template();
            templates.put(id.getPath(), t);
        }
        return t;
    }

    public Template get(MinecraftServer server, ResourceLocation templatePath) {
        String key = templatePath.getPath();
        Template cached = templates.get(key);
        if (cached != null) return cached;
        if (readTemplate(templatePath)) return templates.get(key);
        return null;
    }

    public boolean readTemplate(ResourceLocation server) {
        String path = server.getPath();
        File file = org.kylebeep.legacyconnector.core.SafePaths.inside(new File(baseFolder), path + ".nbt");
        if (file == null) return false; // the name may come from saved data or a client
        if (file.isFile()) {
            try (InputStream in = new java.io.FileInputStream(file)) {
                mcc$read(path, in, true);
                return true;
            } catch (Throwable e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").warn("Cannot read structure template {}: {}", file, e.toString());
                return false;
            }
        }
        return readTemplateFromJar(server);
    }

    private boolean readTemplateFromJar(ResourceLocation id) {
        String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(id.getNamespace());
        String path = id.getPath() + ".nbt";
        try {
            if (id.getNamespace().equals("minecraft") && mcc$readOfTheGame(id.getPath())) return true;
            for (var mod : net.neoforged.fml.ModList.get().getModFiles()) {
                var p = mod.getFile().findResource("assets", ns, "structures", path);
                if (p == null || !java.nio.file.Files.isRegularFile(p)) continue;
                try (InputStream in = java.nio.file.Files.newInputStream(p)) {
                    readTemplateFromStream(id.getPath(), in);
                    return true;
                }
            }
            InputStream in = TemplateManager.class.getResourceAsStream(Template.resourcePath(id));
            if (in != null) {
                try (in) {
                    readTemplateFromStream(id.getPath(), in);
                    return true;
                }
            }
        } catch (Throwable e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").warn("Cannot read structure template {}: {}", id, e.toString());
        }
        return false;
    }

    /** One of the game's own by its old name; the original too looked into its own jar before the mods'. */
    boolean mcc$readOfTheGame(String path) throws java.io.IOException {
        try (InputStream in = org.kylebeep.legacyconnector.v1_12_2.bridge.GameTemplates1122.open(path)) {
            if (in == null) return false;
            Template template = new Template();
            template.read(CompressedStreamTools.readCompressed(in));
            template.mcc$asSavedThen(org.kylebeep.legacyconnector.v1_12_2.bridge.GameTemplates1122.airFirst(path));
            templates.put(path, template);
            return true;
        }
    }

    private void readTemplateFromStream(String id, InputStream stream) throws java.io.IOException {
        mcc$read(id, stream, false);
    }

    private void mcc$read(String id, InputStream stream, boolean ofWorld) throws java.io.IOException {
        NBTTagCompound tag = mcc$fixed(CompoundDataFixer.INSTANCE, CompressedStreamTools.readCompressed(stream), ofWorld);
        Template template = new Template();
        template.read(tag);
        templates.put(id, template);
    }

    /**
     * The template after mods' data fixes, as the original ran them on every template it read. One in the world's folder without recorded versions
     * was written by the layer before it recorded them (the original always did): it is current and is left alone.
     */
    static NBTTagCompound mcc$fixed(CompoundDataFixer fixer, NBTTagCompound tag, boolean ofWorld) {
        if (!fixer.mcc$active()) return tag;
        if (ofWorld && org.kylebeep.legacyconnector.core.original.OriginalIds.untold()) return tag;
        if (ofWorld && !tag.hasKey(CompoundDataFixer.VERSIONS, 10)) {
            fixer.mcc$skippedUnstamped();
            return tag;
        }
        try {
            boolean had = tag.hasKey("DataVersion", 99);
            NBTTagCompound in = tag.copy();
            if (!had) in.setInteger("DataVersion", 500); // as vanilla
            NBTTagCompound out = fixer.process(FixTypes.STRUCTURE, in);
            if (!had) out.removeTag("DataVersion"); // Template.modernPalette reads a missing version as 1343
            return out;
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").warn("Mods' data fixes could not be run on a structure template", e);
            return tag;
        }
    }

    public boolean writeTemplate(MinecraftServer server, ResourceLocation id) {
        Template template = templates.get(id.getPath());
        File file = org.kylebeep.legacyconnector.core.SafePaths.inside(new File(baseFolder), id.getPath() + ".nbt");
        if (template == null || file == null) return false;
        file.getParentFile().mkdirs();
        try (var out = new java.io.FileOutputStream(file)) {
            CompressedStreamTools.writeCompressed(template.writeToNBT(new NBTTagCompound()), out);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public void remove(ResourceLocation id) {
        templates.remove(id.getPath());
    }
}
