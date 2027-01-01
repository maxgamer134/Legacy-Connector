package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.google.gson.JsonObject;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import forestry.api.client.IForestryClientApi;
import forestry.api.client.arboriculture.ForestryLeafSprites;
import forestry.api.client.arboriculture.ILeafSprite;
import forestry.api.client.plugin.IClientRegistration;
import forestry.arboriculture.leaves.LeavesBlockEntity;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumLeafType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/** How trees look: Forestry CE's for legacy callers, and the leaves and saplings of legacy mods for Forestry CE. */
public final class TreeClient {
    private TreeClient() {}

    private static final String OAK = "minecraft:block/oak_sapling";

    private static ResourceLocation model(IAlleleTreeSpecies s, String kind) {
        ResourceLocation id = ModernTrees.speciesId(s);
        return id.withPath(kind + "/" + id.getPath() + "_sapling");
    }

    private static IIcon icon(ResourceLocation sprite) {
        return sprite == null ? null : TextureAtlasSprite.makeAtlasSprite(sprite.toString());
    }

    // ---- Forestry CE's ----

    static IIcon leaf(ResourceLocation species, boolean pollinated, boolean fancy) {
        return FMLEnvironment.dist.isClient() ? icon(Sprites.of(species, pollinated, fancy)) : null;
    }

    static IIcon leaf(EnumLeafType type, boolean pollinated, boolean fancy) {
        return FMLEnvironment.dist.isClient() ? icon(Sprites.of(type).get(pollinated, fancy)) : null;
    }

    static IIcon germling(ResourceLocation species, EnumGermlingType type, int pass) {
        if (type == EnumGermlingType.SAPLING) {
            // the saplings the game has itself are drawn with its own pictures
            ResourceLocation vanilla = ResourceLocation.withDefaultNamespace(species.getPath() + "_sapling");
            boolean own = species.getNamespace().equals("forestry") && BuiltInRegistries.BLOCK.containsKey(vanilla);
            return icon(own ? vanilla.withPrefix("block/") : species.withPath("item/" + species.getPath() + "_sapling"));
        }
        return icon(ResourceLocation.fromNamespaceAndPath("forestry", "item/pollen." + Math.min(pass, 1)));
    }

    /** Apart, for a server has none of these classes. */
    private static final class Sprites {
        static ResourceLocation of(ResourceLocation id, boolean pollinated, boolean fancy) {
            var type = ModernTrees.type();
            var species = type == null ? null : type.getSpeciesSafe(id);
            ILeafSprite sprite = species == null ? null : IForestryClientApi.INSTANCE.getTreeManager().getLeafSprite(species);
            return sprite == null ? null : sprite.get(pollinated, fancy);
        }

        static ILeafSprite of(EnumLeafType type) {
            return switch (type) {
                case DECIDUOUS -> ForestryLeafSprites.OAK;
                case CONIFERS -> ForestryLeafSprites.SPRUCE;
                case JUNGLE -> ForestryLeafSprites.JUNGLE;
                case WILLOW -> ForestryLeafSprites.WILLOW;
                case MAPLE -> ForestryLeafSprites.MAPLE;
                case PALM -> ForestryLeafSprites.PALM;
            };
        }
    }

    // ---- legacy mods' ----

    public static void register(IClientRegistration client) {
        for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) {
            ResourceLocation id = ModernTrees.speciesId(s);
            client.setSaplingModel(id, model(s, "block"), model(s, "item"));
            client.setLeafSprite(id, new Leaves(s));
            client.setLeafTint(id, (level, pos) -> s.getLeafColour(level != null && pos != null && level.getBlockEntity(pos) instanceof LeavesBlockEntity l && l.isPollinated()) & 0xffffff);
        }
    }

    /** Asked each time: the mod's icons are not there before the textures are. */
    private record Leaves(IAlleleTreeSpecies species) implements ILeafSprite {
        @Override
        public ResourceLocation get(boolean pollinated, boolean fancy) {
            ResourceLocation own = TreeTextures.sprite(species.getLeafIcon(pollinated, fancy));
            return own == null ? ForestryLeafSprites.OAK.get(pollinated, fancy) : own;
        }

        @Override public ResourceLocation getParticle() { return get(false, true); }
    }

    /** Forestry 4's sapling item asked the species, and its leaves the fruits, to register their icons. */
    public static final class Icons {
        @SubscribeEvent
        public void stitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() == 1) {
                for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) if (s.getIconProvider() != null) s.getIconProvider().registerIcons(event.map);
            } else if (event.map.getTextureType() == 0) {
                for (Object a : LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.FRUITS))
                    if (a instanceof IAlleleFruit f && f.getProvider() != null) f.getProvider().registerIcons(event.map);
            }
        }
    }

    /** The saplings' models, once the mods have named their icons: two layers with a colour each, as Forestry 4 drew them. */
    public static final GeneratedPack.Contributor MODELS = (type, out) -> {
        if (type != PackType.CLIENT_RESOURCES || TreeRoot.INSTANCE == null) return;
        for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) {
            ResourceLocation first = TreeTextures.sprite(s.getGermlingIcon(EnumGermlingType.SAPLING, 0)), second = TreeTextures.sprite(s.getGermlingIcon(EnumGermlingType.SAPLING, 1));
            String main = first != null ? first.toString() : second != null ? second.toString() : OAK;
            JsonObject item = parent("minecraft:item/generated"), textures = new JsonObject();
            textures.addProperty("layer0", main);
            if (first != null && second != null && !second.equals(first)) textures.addProperty("layer1", second.toString());
            item.add("textures", textures);
            put(out, model(s, "item"), item);
            JsonObject block = parent("minecraft:block/cross"), cross = new JsonObject();
            cross.addProperty("cross", main);
            block.add("textures", cross);
            block.addProperty("render_type", "minecraft:cutout");
            put(out, model(s, "block"), block);
        }
    };

    private static JsonObject parent(String model) {
        JsonObject out = new JsonObject();
        out.addProperty("parent", model);
        return out;
    }

    private static void put(java.util.Map<String, java.util.function.Supplier<byte[]>> out, ResourceLocation model, JsonObject json) {
        out.put("assets/" + model.getNamespace() + "/models/" + model.getPath() + ".json", SpeciesData.bytes(json));
    }
}
