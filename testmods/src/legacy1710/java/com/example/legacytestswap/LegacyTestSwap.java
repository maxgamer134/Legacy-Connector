package com.example.legacytestswap;

import com.example.legacytest.LegacyTestMod;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * An add-on of the fixture mod, written the way 1.7.10 add-ons extended another mod's block: it builds an instance of a subclass and writes
 * it into the block registry's raw tables (the id map's object -> id and id -> object tables, the registry's object -> name BiMap), the
 * item block's block field and the owner's static field. It does so in postInit, after the registries are frozen.
 */
@Mod(modid = LegacyTestSwap.MODID, name = "Legacy Test Swap Add-on", version = "1.0", acceptedMinecraftVersions = "[1.7.10]",
        dependencies = "required-after:LegacyTest")
public class LegacyTestSwap {
    public static final String MODID = "LegacyTestSwap";
    static final Logger LOG = LogManager.getLogger(MODID);

    static Block original;
    static Block extended;
    static int id = -1;

    @Mod.EventHandler
    public void preInit(cpw.mods.fml.common.event.FMLPreInitializationEvent event) {
        cpw.mods.fml.common.registry.GameRegistry.registerTileEntity(TileEntityCounterExtended.class, "LegacyTestCounterExtended");
    }

    @Mod.EventHandler
    @SuppressWarnings("unchecked")
    public void postInit(FMLPostInitializationEvent event) {
        original = LegacyTestMod.machine;
        extended = new BlockMachineExtended().setBlockName("legacytest.machine");
        try {
            RegistryNamespaced registry = Block.blockRegistry;
            id = registry.getIDForObject(original);
            String name = registry.getNameForObject(original);
            ObjectIntIdentityMap ids = ReflectionHelper.getPrivateValue(RegistryNamespaced.class, registry, "field_148759_a", "underlyingIntegerMap");
            Map<Object, Integer> objectToId = (Map<Object, Integer>) field(ObjectIntIdentityMap.class, "field_148749_a").get(ids);
            List<Object> idToObject = (List<Object>) field(ObjectIntIdentityMap.class, "field_148748_b").get(ids);
            objectToId.put(extended, id);
            idToObject.set(id, extended);
            objectToId.remove(original);
            Map<Object, Object> objectToName = (Map<Object, Object>) field(RegistryNamespaced.class, "field_148758_b").get(registry);
            ((com.google.common.collect.BiMap<Object, Object>) objectToName).forcePut(extended, name);
            Item item = Item.getItemFromBlock(original);
            if (item instanceof ItemBlock) field(ItemBlock.class, "field_150939_a").set(item, extended);
            LegacyTestMod.machine = extended;
            LOG.info("LegacyTestSwap: swapped " + name + " (id " + id + ") for " + extended.getClass().getName());
        } catch (Exception e) {
            LOG.error("LegacyTestSwap: swap failed", e);
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        SwapSelfTest.run(LOG);
    }
}
