package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;

/**
 * The default methods the layer's own mixins give game classes (an interface of the layer put on them). A mod's interface mixed in with a default of the
 * same name and descriptor leaves the class with two, as with NeoForge's extension interfaces: the call throws (Porting Lib's {@code getStepHeight}
 * against the layer's {@code ForgeStepHeight1201}, on every player). {@code LayerDefaults1201Test} reads the layer's mixins and keeps this list complete.
 */
public final class LayerDefaults1201 {
    /** Class and method of each. */
    public static final String LIST = """
            net/minecraft/client/gui/screens/inventory/BookViewScreen$BookAccess getPage(I)Lnet/minecraft/network/chat/FormattedText;
            net/minecraft/server/level/ChunkMap legacyconnector$watched()Ljava/util/Map;
            net/minecraft/server/packs/repository/FolderRepositorySource loadPacks(Ljava/util/function/Consumer;)V
            net/minecraft/world/entity/Entity getCapability(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;
            net/minecraft/world/entity/Entity getStepHeight()F
            net/minecraft/world/entity/boss/enderdragon/EnderDragon func_70965_a(Lnet/minecraft/world/entity/boss/EnderDragonPart;Lnet/minecraft/world/damagesource/DamageSource;F)Z
            net/minecraft/world/entity/boss/enderdragon/EnderDragon func_82194_d()Lnet/minecraft/world/level/Level;
            net/minecraft/world/entity/player/Player canReach(Lnet/minecraft/core/BlockPos;D)Z
            net/minecraft/world/entity/player/Player canReach(Lnet/minecraft/world/entity/Entity;D)Z
            net/minecraft/world/entity/player/Player canReach(Lnet/minecraft/world/phys/Vec3;D)Z
            net/minecraft/world/entity/player/Player canReachRaw(Lnet/minecraft/core/BlockPos;D)Z
            net/minecraft/world/entity/player/Player canReachRaw(Lnet/minecraft/world/entity/Entity;D)Z
            net/minecraft/world/entity/player/Player getAttackRange()D
            net/minecraft/world/entity/player/Player getBlockReach()D
            net/minecraft/world/entity/player/Player getEntityReach()D
            net/minecraft/world/entity/player/Player getReachDistance()D
            net/minecraft/world/entity/player/Player isCloseEnough(Lnet/minecraft/world/entity/Entity;D)Z
            net/minecraft/world/item/ItemStack getCapability(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;
            net/minecraft/world/item/ItemStack legacyconnector$built()Z
            net/minecraft/world/item/crafting/ShapedRecipe getHeight()I
            net/minecraft/world/item/crafting/ShapedRecipe getWidth()I
            net/minecraft/world/level/Level getCapability(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;
            net/minecraft/world/level/Level legacyconnector$built()Z
            net/minecraft/world/level/block/BushBlock getPlant(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;
            net/minecraft/world/level/block/BushBlock getPlantType(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Llegacyconnector/v1_20_1/net/minecraftforge/common/PlantType;
            net/minecraft/world/level/block/CactusBlock getPlant(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;
            net/minecraft/world/level/block/SugarCaneBlock getPlant(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;
            net/minecraft/world/level/block/entity/BlockEntity getCapability(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;
            net/minecraft/world/level/block/entity/BlockEntity legacyconnector$built()Z
            net/minecraft/world/level/chunk/LevelChunk getCapability(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;
            net/minecraft/world/level/chunk/LevelChunk legacyconnector$built()Z
            net/neoforged/neoforge/energy/EnergyStorage serializeNBT()Lnet/minecraft/nbt/Tag;
            net/neoforged/neoforge/energy/EnergyStorage deserializeNBT(Lnet/minecraft/nbt/Tag;)V
            net/neoforged/neoforge/items/ItemStackHandler serializeNBT()Lnet/minecraft/nbt/Tag;
            net/neoforged/neoforge/items/ItemStackHandler deserializeNBT(Lnet/minecraft/nbt/Tag;)V
            net/neoforged/neoforge/energy/EnergyStorage serializeNBT(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;
            net/neoforged/neoforge/energy/EnergyStorage deserializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)V
            net/neoforged/neoforge/items/ItemStackHandler serializeNBT(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;
            net/neoforged/neoforge/items/ItemStackHandler deserializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)V
            """;

    private static final Set<String> ROWS = new HashSet<>(LIST.strip().lines().map(String::strip).toList());

    private LayerDefaults1201() {
    }

    /**
     * Whether {@code target}, a subclass or a superclass of it gets {@code nameDesc} as a default from the layer, and no class of {@code target}'s own
     * chain declares it (a class method wins over both).
     */
    static boolean gives(String target, String nameDesc, Mc1201Hierarchy h) {
        for (String row : ROWS) {
            int space = row.indexOf(' ');
            String type = row.substring(0, space);
            if (!row.substring(space + 1).equals(nameDesc)) continue;
            if (!(type.equals(target) || h.isSubclassOf(target, type) || h.isSubclassOf(type, target))) continue;
            for (String c = target; c != null; ) {
                McMembers1201.Members m = McMembers1201.get(c);
                if (m == null) break;
                if (m.methods().contains(nameDesc)) return false;
                var supers = Mc1201Hierarchy.gameSupers(c);
                c = supers.isEmpty() || Boolean.TRUE.equals(h.isInterface(supers.get(0))) ? null : supers.get(0);
            }
            return true;
        }
        return false;
    }
}
