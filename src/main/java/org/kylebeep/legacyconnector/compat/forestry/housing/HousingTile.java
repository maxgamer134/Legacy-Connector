package org.kylebeep.legacyconnector.compat.forestry.housing;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousingInventory;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeekeepingLogic;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.core.IErrorLogic;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSidedInventoryTile;

/**
 * An apiary or bee house of Forestry CE as the old tile entity: in Forestry 4 it was {@code IBeeHousing} and {@code ISidedInventory} at once, and
 * add-ons cast the tile they find to either.
 */
public final class HousingTile extends VanillaSidedInventoryTile implements IBeeHousing {
    private Housings.LegacyView housing;

    private HousingTile(BlockEntity be) {
        super((WorldlyContainer) be);
        housing = new Housings.LegacyView((forestry.api.apiculture.IBeeHousing) be);
    }

    /** What it shows, for an add-on that hands the tile back to the bee API. */
    forestry.api.apiculture.IBeeHousing modern() {
        return housing.modern;
    }

    /** The tile of a block entity of Forestry's that houses bees; null for any other. */
    public static TileEntity of(BlockEntity be) {
        return be instanceof forestry.api.apiculture.IBeeHousing && be instanceof WorldlyContainer ? new HousingTile(be) : null;
    }

    @Override
    public void mcc$show(BlockEntity be) {
        super.mcc$show(be);
        if (be instanceof forestry.api.apiculture.IBeeHousing modern) housing = new Housings.LegacyView(modern);
    }

    @Override public Iterable getBeeModifiers() { return housing.getBeeModifiers(); }
    @Override public Iterable getBeeListeners() { return housing.getBeeListeners(); }
    @Override public IBeeHousingInventory getBeeInventory() { return housing.getBeeInventory(); }
    @Override public IBeekeepingLogic getBeekeepingLogic() { return housing.getBeekeepingLogic(); }
    @Override public int getBlockLightValue() { return housing.getBlockLightValue(); }
    @Override public boolean canBlockSeeTheSky() { return housing.canBlockSeeTheSky(); }
    @Override public World getWorld() { return housing.getWorld(); }
    @Override public GameProfile getOwner() { return housing.getOwner(); }
    @Override public Vec3 getBeeFXCoordinates() { return housing.getBeeFXCoordinates(); }
    @Override public ChunkCoordinates getCoordinates() { return housing.getCoordinates(); }
    @Override public BiomeGenBase getBiome() { return housing.getBiome(); }
    @Override public EnumTemperature getTemperature() { return housing.getTemperature(); }
    @Override public EnumHumidity getHumidity() { return housing.getHumidity(); }
    @Override public IErrorLogic getErrorLogic() { return housing.getErrorLogic(); }
}
