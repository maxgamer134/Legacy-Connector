package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager;
import legacyconnector.v1_12_2.net.minecraft.client.util.SuffixArray;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.registry.IRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Places of 1.12.2 coremods in the pictures of the block atlas, the baked models and the colour of the armour's glint, and the word lists of the item search a
 * coremod puts its own class in. Nothing is done without such a hook.
 */
public final class CoremodSitesPictures1122 {
    private static final String CLIENT = "net/minecraft/client/";
    private static final Class<?> SPRITE = TextureAtlasSprite.class;

    /**
     * TextureAtlasSprite.makeAtlasSprite, end: the hook answers the sprite. 1.12.2 made one for every picture of a model; the legacy method runs the hooks, so
     * here only the pictures have to be registered ({@link #registerPictures}). Values: sprite, location.
     */
    public static final Site SPRITE_MADE = CoremodSites.site("atlas sprite made (1.12.2)", new Class<?>[] {SPRITE, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class},
            CLIENT + "renderer/texture/TextureAtlasSprite.func_176604_a(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;#tail")
            .returns(SPRITE).besideShim();

    /** ModelLoader.setupModelRegistry, end: the hooks change the baked models, before ModelBakeEvent. Values: registry. */
    public static final Site MODELS = CoremodSites.site("baked models (1.12.2)", new Class<?>[] {IRegistry.class},
            "net/minecraftforge/client/model/ModelLoader.func_177570_a()Lnet/minecraft/util/registry/IRegistry;#tail").returns(IRegistry.class);

    /**
     * The same method, when the block state files are read and the textures are not stitched yet: the hooks look through the loader's table of state models
     * ({@link StateModels1122}), to name pictures of their own in TextureStitchEvent.Pre. Values: loader.
     */
    public static final Site STATES_READ = CoremodSites.site("block state models read (1.12.2)",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.class},
            "net/minecraftforge/client/model/ModelLoader.func_177570_a()Lnet/minecraft/util/registry/IRegistry;#after:invokeinterface java/util/Set.addAll(Ljava/util/Collection;)Z");

    private static final String GLINT = CLIENT + "renderer/entity/layers/LayerArmorBase.func_188364_a(Lnet/minecraft/client/renderer/entity/RenderLivingBase;"
            + "Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/model/ModelBase;FFFFFFF)V#after:ldc ";

    private static Site glint(String part, String number) {
        return CoremodSites.site("armour glint's " + part + " (1.12.2)", new Class<?>[] {float.class, EntityLivingBase.class}, GLINT + number).returns(float.class).besideShim();
    }

    /** LayerArmorBase.renderEnchantedGlint, the three parts of its colour: the hooks answer others. Values: part, entity. */
    public static final Site GLINT_RED = glint("red", "0.38"), GLINT_GREEN = glint("green", "0.19"), GLINT_BLUE = glint("blue", "0.608");

    private CoremodSitesPictures1122() {}

    /** Loads the class, so its sites are registered. */
    public static void touch() {}

    private static void failed(String what, Throwable t) {
        CoremodSitesRender1122.failed(what, t);
    }

    /** Registers the block and item pictures of the 1.12.2 mods, as their models did in 1.12.2, when a hook may answer another sprite for one. */
    static void registerPictures(TextureMap atlas) {
        if (!SPRITE_MADE.listed() || !SPRITE_MADE.active()) return;
        for (String namespace : namespaces()) {
            for (String path : org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths(namespace)) {
                String name = picture(path);
                if (name == null) continue;
                try {
                    atlas.registerSprite(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(namespace, name));
                } catch (RuntimeException | LinkageError e) {
                    failed("atlas sprite", e);
                }
            }
        }
    }

    static java.util.Set<String> namespaces() {
        java.util.Set<String> namespaces = new java.util.HashSet<>();
        for (var mod : LegacyMods.all()) if ("1.12.2".equals(mod.version)) namespaces.add(mod.modernId.toLowerCase(java.util.Locale.ROOT));
        return namespaces;
    }

    /** The sprite name of a block's or item's picture file, or null for another file. */
    static String picture(String path) {
        int at = path.indexOf("textures/");
        if (at < 0 || !path.endsWith(".png")) return null;
        String name = path.substring(at + 9, path.length() - 4);
        return name.startsWith("blocks/") || name.startsWith("items/") || name.startsWith("block/") || name.startsWith("item/") ? name : null;
    }

    /** The block state files are read; before the event of the stitch. */
    static void statesRead() {
        if (!STATES_READ.listed() || !STATES_READ.active()) return;
        try {
            var loader = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.VanillaLoader.INSTANCE.getLoader();
            StateModels1122.during(loader, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$instance().getBlockModelShapes()
                    .getBlockStateMapper(), () -> STATES_READ.fire(loader));
        } catch (RuntimeException | LinkageError e) {
            failed("block state models", e);
        }
    }

    /** The baked models, before ModelBakeEvent. */
    static void models(IRegistry<ModelResourceLocation, IBakedModel> registry) {
        if (!MODELS.listed() || !MODELS.active()) return;
        Object answer = MODELS.modify(0, registry);
        if (answer == registry || !(answer instanceof IRegistry<?, ?>)) return;
        @SuppressWarnings("unchecked")
        var other = (IRegistry<ModelResourceLocation, IBakedModel>) answer;
        for (ModelResourceLocation key : other.getKeys()) registry.putObject(key, other.getObject(key));
    }

    // ------------------------------------------------------------------ armour glint

    /** HumanoidArmorLayer's glint of a piece: the tinted buffer when the hooks answer another colour, else null. */
    public static VertexConsumer glint(net.minecraft.world.entity.LivingEntity entity, MultiBufferSource source) {
        RenderType tinted = TintedGlint1122.tinted(RenderType.armorEntityGlint(), source);
        if (tinted == null || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return null;
        try {
            float red = part(GLINT_RED, 0.38F, view), green = part(GLINT_GREEN, 0.19F, view), blue = part(GLINT_BLUE, 0.608F, view);
            return red == 0.38F && green == 0.19F && blue == 0.608F ? null : TintedGlint1122.consumer(source.getBuffer(tinted), glintColor(red, green, blue));
        } catch (RuntimeException | LinkageError e) {
            failed("armour glint colour", e);
            return null;
        }
    }

    private static float part(Site site, float own, EntityLivingBase view) {
        return site.listed() && site.active() && site.modify(0, own, view) instanceof Float f ? f : own;
    }

    /** The colour for the tinted glint, whose full strength is the item glint's 0x8040CC: 1.12.2 drew the armour's as 0.76 of that. */
    static int glintColor(float red, float green, float blue) {
        return 0xFF000000 | channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    private static int channel(float part) {
        return Math.max(0, Math.min(255, Math.round(part / 0.76F * 255)));
    }

    // ------------------------------------------------------------------ the item search

    private static final ClassSwaps.Swap WORDS = ClassSwaps.find("1.12.2", CLIENT + "util/SuffixArray");

    /** What SearchTree makes for its words: a coremod's own class where it put that in the place of the game's. */
    @SuppressWarnings("unchecked")
    public static <T> SuffixArray<T> words() {
        if (WORDS != null) {
            for (var mod : LegacyMods.all()) {
                if (mod.mainClass == null) continue;
                try {
                    var made = Class.forName(WORDS.mod().replace('/', '.'), true, mod.mainClass.getClassLoader()).getDeclaredConstructor();
                    made.setAccessible(true);
                    return (SuffixArray<T>) made.newInstance();
                } catch (ClassNotFoundException e) {
                    // another mod's
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    failed("item search", e);
                    break;
                }
            }
        }
        return new SuffixArray<>();
    }

    /** The creative inventory's search: what the game found, and what the coremod's word list finds besides. */
    public static java.util.List<net.minecraft.world.item.ItemStack> search(String text, java.util.List<net.minecraft.world.item.ItemStack> found) {
        if (WORDS == null) return found;
        try {
            var tree = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getSearchTree(SearchTreeManager.ITEMS);
            if (tree == null) return found;
            var all = net.minecraft.world.item.ItemStackLinkedSet.createTypeAndComponentsSet();
            all.addAll(found);
            java.util.List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>(found);
            for (var stack : tree.search(text)) {
                var modern = Stacks1122.toModern(stack);
                if (!modern.isEmpty() && all.add(modern)) out.add(modern);
            }
            return out;
        } catch (RuntimeException | LinkageError e) {
            failed("item search", e);
            return found;
        }
    }

    /** 1.12.2 asked its word list for the search tab only (other tabs with a search box looked through their own items), and knew no search by tag. */
    public static boolean asks(net.minecraft.world.item.CreativeModeTab tab, String typed) {
        return tab == net.minecraft.world.item.CreativeModeTabs.searchTab() && !typed.startsWith("#");
    }

    public static boolean searches() {
        return WORDS != null;
    }
}
