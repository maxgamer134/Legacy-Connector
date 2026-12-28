package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.ComponentScatteredFeaturePieces;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureMineshaftPieces;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureNetherBridgePieces;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureStrongholdPieces;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureVillagePieces;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.LoggerFactory;

/**
 * {@link CoremodSitesWorld#CHEST_FILLED}: 1.7.10 coremods were told after the game filled a dungeon or structure chest, with the generator or piece
 * that filled it (they tell the chest kind from its class) and the chest. 1.21 fills those chests from loot tables, so for the tables of the 1.7.10
 * chests this modifier hands the rolled items to the hooks in a legacy inventory, with a piece of the matching 1.7.10 class, and keeps what the
 * inventory holds afterwards. Modern-only chests (no 1.7.10 counterpart) are left alone.
 */
public final class CoremodChestLoot extends LootModifier {
    public static final MapCodec<CoremodChestLoot> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, CoremodChestLoot::new));
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<CoremodChestLoot>> SERIALIZER =
            LegacyFishingLoot.REGISTER.register("coremod_chest_hooks", () -> CODEC);
    public static final String MODIFIER_JSON = "{\"type\":\"legacyconnector:coremod_chest_hooks\",\"conditions\":[]}";

    /** The 1.7.10 class that filled each vanilla chest table (as many slots as the chest had). */
    private static final Map<String, Supplier<Object>> STRUCTURES = Map.of(
            "chests/simple_dungeon", legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDungeons::new,
            "chests/abandoned_mineshaft", StructureMineshaftPieces.Corridor::new,
            "chests/stronghold_corridor", StructureStrongholdPieces.ChestCorridor::new,
            "chests/stronghold_crossing", StructureStrongholdPieces.RoomCrossing::new,
            "chests/stronghold_library", StructureStrongholdPieces.Library::new,
            "chests/jungle_temple", ComponentScatteredFeaturePieces.JunglePyramid::new,
            "chests/desert_pyramid", ComponentScatteredFeaturePieces.DesertPyramid::new,
            "chests/village/village_weaponsmith", StructureVillagePieces.House2::new,
            "chests/nether_bridge", FortressPiece::new);

    public CoremodChestLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!CoremodSitesWorld.CHEST_FILLED.active()) return loot;
        Identifier id = context.getQueriedLootTableId();
        Supplier<Object> structure = id != null && id.getNamespace().equals("minecraft") ? STRUCTURES.get(id.getPath()) : null;
        if (structure == null) return loot;
        try {
            InventoryBasic chest = new InventoryBasic("Chest", false, Math.max(27, loot.size()));
            for (int i = 0; i < loot.size(); i++) chest.setInventorySlotContents(i, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(loot.get(i)));
            CoremodSitesWorld.CHEST_FILLED.fire(structure.get(), chest);
            ObjectArrayList<ItemStack> out = new ObjectArrayList<>();
            for (int i = 0; i < chest.getSizeInventory(); i++) {
                var stack = chest.getStackInSlot(i);
                ItemStack modern = stack == null ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(stack);
                if (modern != null && !modern.isEmpty()) out.add(modern);
            }
            return out;
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector").warn("A coremod chest hook failed; the chest keeps its loot ({})", id, e);
            return loot;
        }
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    /** A nether fortress piece (1.7.10 hooks tell the fortress by the piece class it extends). */
    private static final class FortressPiece extends StructureNetherBridgePieces.Piece {
        @Override
        protected void writeStructureToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        }

        @Override
        protected void readStructureFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        }

        @Override
        public boolean addComponentParts(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random rand,
                legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureBoundingBox box) {
            return false;
        }
    }
}
