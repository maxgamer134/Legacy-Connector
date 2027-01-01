package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.WorldAccessContainer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler;
import legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.nbt.CompoundTag;
import org.kylebeep.legacyconnector.core.WorldNotes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What 1.7.10 mods keep in {@code level.dat} ({@code FMLCommonHandler.handleWorldDataLoad} and {@code handleWorldDataSave}, {@code ForgeModContainer}). */
public final class WorldNotes1710 implements WorldNotes.Lane {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldNotes");

    /** The world a coremod is asked about. */
    public record Target(SaveHandler handler, WorldInfo info) {}

    private final Supplier<List<ModContainer>> containers;
    private final Supplier<Target> running;
    /** What each coremod had in the file, kept if it fails to write. */
    private final Map<String, CompoundTag> last = new HashMap<>();

    public WorldNotes1710() {
        this(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader::mcc$coreContainers, WorldNotes1710::overworld);
    }

    WorldNotes1710(Supplier<List<ModContainer>> containers, Supplier<Target> running) {
        this.containers = containers;
        this.running = running;
    }

    private static Target overworld() {
        var world = DimensionManager.getWorld(0);
        if (world == null) return null;
        // a handler a mod put into the world is given on where Forge's signature takes it
        return new Target(world.getSaveHandler() instanceof SaveHandler handler ? handler : world.mcc$gameSaveHandler(), world.getWorldInfo());
    }

    @Override
    public void usedDimensions(int[] ids) {
        DimensionManager.mcc$used(ids);
    }

    @Override
    public int[] usedDimensions() {
        return DimensionManager.mcc$used();
    }

    @Override
    public Map<String, Integer> sentDimensions() {
        return DimensionManager.mcc$modernNumbers();
    }

    @Override
    public void serversDimensions(Map<String, Integer> numbers) {
        DimensionManager.mcc$serversNumbers(numbers);
    }

    /** Before any world is made, as in Forge. Not called for a new world, which has no file yet. */
    @Override
    public void read(CompoundTag file, Path world) {
        java.io.File folder = world.toFile();
        SaveHandler handler = new SaveHandler(folder, folder.getName());
        WorldInfo info = new WorldInfo(new NBTTagCompound(file.getCompound("Data")));
        Map<String, NBTBase> properties = new HashMap<>();
        info.setAdditionalProperties(properties);
        WorldInfo.mcc$properties = properties;
        for (ModContainer mod : containers.get()) {
            if (!(mod instanceof WorldAccessContainer access)) continue;
            CompoundTag saved = file.getCompound(mod.getModId());
            last.put(mod.getModId(), saved.copy());
            try {
                access.readData(handler, info, properties, new NBTTagCompound(saved.copy()));
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The coremod {} could not read its data in level.dat", mod.getModId(), e);
            }
        }
    }

    @Override
    public Map<String, CompoundTag> write() {
        Map<String, CompoundTag> out = new LinkedHashMap<>();
        Target target = null;
        for (ModContainer mod : containers.get()) {
            if (!(mod instanceof WorldAccessContainer access)) continue;
            CompoundTag old = last.get(mod.getModId());
            try {
                if (target == null) target = running.get();
                NBTTagCompound data = target == null ? null : access.getDataForWriting(target.handler, target.info);
                if (data != null) old = data.mcc$modern().copy();
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The coremod {} could not write its data for level.dat; its last data stays there", mod.getModId(), e);
            }
            if (old == null) continue;
            last.put(mod.getModId(), old);
            out.put(mod.getModId(), old.copy());
        }
        return out;
    }

    @Override
    public void clear() {
        last.clear();
        WorldInfo.mcc$properties = null;
    }

    /** {@code handleWorldDataSave}: what the coremods write into the level data of a world a mod saves itself. */
    public static void save(SaveHandler handler, WorldInfo info, NBTTagCompound tag) {
        save(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$coreContainers(), handler, info, tag);
    }

    static void save(List<ModContainer> containers, SaveHandler handler, WorldInfo info, NBTTagCompound tag) {
        for (ModContainer mod : containers) {
            if (mod instanceof WorldAccessContainer access) tag.setTag(mod.getModId(), access.getDataForWriting(handler, info));
        }
    }
}
