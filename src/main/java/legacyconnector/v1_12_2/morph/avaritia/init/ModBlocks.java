package legacyconnector.v1_12_2.morph.avaritia.init;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.morph.avaritia.block.BlockExtremeCraftingTable;
import legacyconnector.v1_12_2.morph.avaritia.block.BlockResource;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

public class ModBlocks {
    public static final BlockExtremeCraftingTable extremeCraftingTable = new BlockExtremeCraftingTable();
    public static final BlockResource resource = resource();

    /** One legacy block and item over the three native ones: a stack of a subtype is the native item, a placed one the native block. */
    private static BlockResource resource() {
        String[] names = { // in the order of BlockResource.Type
                "neutron", "infinity", "crystal_matrix"};
        Map<Integer, BlockState> states = new LinkedHashMap<>();
        Map<Integer, net.minecraft.world.item.Item> items = new LinkedHashMap<>();
        for (int meta = 0; meta < names.length; meta++) {
            var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("avaritia", names[meta]);
            int subtype = meta;
            BuiltInRegistries.BLOCK.getOptional(id).ifPresent(b -> states.put(subtype, b.defaultBlockState()));
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(i -> items.put(subtype, i));
        }
        BlockResource block = new BlockResource();
        ResourceLocation name = block.getRegistryName();
        if (!states.isEmpty()) StatesBridge1122.bindStates(block, states);
        if (!items.isEmpty()) {
            ItemBlock item = new ItemBlock(block);
            item.setHasSubtypes(true);
            item.setRegistryName(name);
            ItemBridge1122.bindVariants(item, items);
            Registries1122.ITEMS.answer(name, item);
        }
        if (!states.isEmpty()) Registries1122.BLOCKS.answer(name, block);
        return block;
    }
}
