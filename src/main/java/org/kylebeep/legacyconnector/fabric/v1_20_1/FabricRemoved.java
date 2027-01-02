package org.kylebeep.legacyconnector.fabric.v1_20_1;

import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.fabricmc.fabric.api.item.v1.EquipmentSlotProvider;
import net.fabricmc.fabric.impl.tag.convention.TagRegistration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPortalInfo;

/** Small parts of Fabric API 1.20.1 that are gone in 1.21.1, on what the game has instead. */
public final class FabricRemoved {
    private static final String LEVEL = "needs_tool_level_";

    private FabricRemoved() {}

    /** {@code FabricDimensions.teleport}: a move to a place, inside a level too; no portal is made. */
    public static Entity teleport(Entity entity, ServerLevel level, LegacyPortalInfo target) {
        if (target == null) throw new NullPointerException("A target must be provided");
        return entity.changeDimension(new DimensionTransition(level, target.pos, target.speed, target.yRot, target.xRot, DimensionTransition.DO_NOTHING));
    }

    /** {@code MiningLevelManager.getRequiredMiningLevel}: -1 for a block any tool will do for. */
    public static int getRequiredMiningLevel(BlockState state) {
        int level = state.getTags().mapToInt(tag -> level(tag.location())).max().orElse(-1);
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return Math.max(level, 3);
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) return Math.max(level, 2);
        return state.is(BlockTags.NEEDS_STONE_TOOL) ? Math.max(level, 1) : level;
    }

    /** The level a tag {@code fabric:needs_tool_level_N} asks for, or -1. */
    static int level(ResourceLocation tag) {
        String path = tag.getPath();
        if (!tag.getNamespace().equals("fabric") || !path.startsWith(LEVEL)) return -1;
        String number = path.substring(LEVEL.length());
        return number.matches("[0-9]{1,9}") ? Integer.parseInt(number) : -1;
    }

    public static TagKey<Block> getBlockTag(int level) {
        if (level <= 0) throw new IllegalArgumentException("No tag available for mining level " + level);
        return switch (level) {
            case 1 -> BlockTags.NEEDS_STONE_TOOL;
            case 2 -> BlockTags.NEEDS_IRON_TOOL;
            case 3 -> BlockTags.NEEDS_DIAMOND_TOOL;
            default -> block(LEVEL + level);
        };
    }

    public static TagKey<Block> swordMineable() {
        return block("mineable/sword");
    }

    public static TagKey<Block> shearsMineable() {
        return block("mineable/shears");
    }

    private static TagKey<Block> block(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("fabric", path));
    }

    /** {@code TagRegistration.registerCommon}: a common tag, under its 1.21.1 name. */
    public static TagKey<?> registerCommon(TagRegistration<?> tags, String path) {
        return common(tags.registerC(path));
    }

    private static <T> TagKey<T> common(TagKey<T> tag) {
        return FabricConventionTags.create(tag.registry(), tag.location());
    }

    /** {@code RegistryAttribute.PERSISTED}: a mod's registry was saved with the world by this attribute; the attribute every modded registry has stands in. */
    public static RegistryAttribute persisted() {
        return RegistryAttribute.MODDED;
    }

    /** The provider of an item without the wearer it is asked for now. */
    public static EquipmentSlot getPreferredEquipmentSlot(EquipmentSlotProvider provider, ItemStack stack) {
        return provider.getPreferredEquipmentSlot(null, stack);
    }

    /** {@code FabricShaderProgram.rewriteAsId(input, containingPath)}: the input with the path's namespace in front, as a string. */
    public static String rewriteAsId(String input, String containingPath) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.parse(containingPath);
        return id.withPath(input.replace(containingPath, id.getPath())).toString();
    }
}
