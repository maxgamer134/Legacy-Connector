package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylebeep.legacyconnector.core.registry.ArmorMaterialEntries;

/**
 * Stands in for 1.20.1's {@code HorseArmorItem(int protection, String | ResourceLocation texture, Item.Properties)}. 1.21.1's {@code AnimalArmorItem} takes an
 * armour material instead; this class registers one that carries the protection, and keeps answering {@code getProtection()} and the texture the mod named.
 */
public class LegacyHorseArmorItem extends AnimalArmorItem {
    private static final String TEXTURE_PREFIX = "textures/entity/horse/armor/horse_armor_";

    private final int protection;
    private final ResourceLocation texture;
    /** {@code AnimalArmorItem} builds it from the material's key, which names the entry and not the texture here. */
    private final ResourceLocation overlayTexture;

    public LegacyHorseArmorItem(int protection, String name, Item.Properties properties) {
        this(protection, ResourceLocation.withDefaultNamespace(TEXTURE_PREFIX + name + ".png"), properties, false);
    }

    public LegacyHorseArmorItem(int protection, ResourceLocation texture, Item.Properties properties) {
        this(protection, texture, properties, false);
    }

    LegacyHorseArmorItem(int protection, ResourceLocation texture, Item.Properties properties, boolean overlay) {
        super(material(protection, texture), AnimalArmorItem.BodyType.EQUESTRIAN, overlay, properties);
        this.protection = protection;
        this.texture = texture;
        this.overlayTexture = overlay ? textureId(texture).withPath(p -> TEXTURE_PREFIX + p + "_overlay.png") : null;
    }

    /** The path 1.21.1's texture and overlay are built from: the texture the mod named, without vanilla's folder, prefix and ending. */
    private static ResourceLocation textureId(ResourceLocation texture) {
        String path = texture.getPath();
        if (path.startsWith(TEXTURE_PREFIX)) path = path.substring(TEXTURE_PREFIX.length());
        if (path.endsWith(".png")) path = path.substring(0, path.length() - 4);
        return texture.withPath(path);
    }

    /**
     * The material of a legacy horse armour: BODY defence = the protection. It is registered under the mod, because {@code AnimalArmorItem} is an
     * {@code ArmorItem} and native mods look its material up like any other ({@link ArmorMaterialEntries}).
     */
    private static Holder<ArmorMaterial> material(int protection, ResourceLocation texture) {
        ResourceLocation id = textureId(texture);
        ArmorMaterial material = new ArmorMaterial(Map.of(ArmorItem.Type.BODY, protection), 0, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.HORSE_ARMOR), () -> Ingredient.EMPTY,
                List.of(new ArmorMaterial.Layer(id)), 0.0F, 0.0F);
        ResourceLocation entry = ArmorCompat.entryId(ArmorCompat.callingMod(), "horse_armor/" + id.getPath());
        return ArmorMaterialEntries.withKey(ArmorMaterialEntries.register(entry, material), entry);
    }

    public int getProtection() {
        return protection;
    }

    @Override
    public ResourceLocation getTexture() {
        return texture;
    }

    @Override
    public ResourceLocation getOverlayTexture() {
        return overlayTexture;
    }
}
