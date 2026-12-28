package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.util.Locale;
import java.util.Map;
import net.minecraft.CrashReport;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.model.animal.cow.CowModel;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.object.leash.LeashKnotModel;
import net.minecraft.client.model.object.cart.MinecartModel;
import net.minecraft.client.model.animal.pig.PigModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.model.monster.slime.SlimeModel;
import net.minecraft.client.model.monster.spider.SpiderModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.RandomSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * 1.16 client calls whose shape 1.17 to 1.21 changed (rendering and client, session mc1165-render, round 3): {@code Minecraft} members, the inventory
 * click of the game mode, and the vanilla models 1.16 built in code (1.17 bakes them from layer definitions: the root comes from the same definition the
 * game registers, so the part names and boxes are vanilla's).
 */
public final class ClientCalls1165 {
    private ClientCalls1165() {}

    private static java.util.function.IntSupplier brandBackground;

    /**
     * {@code LoadingOverlay.BRAND_BACKGROUND} (1.16: the loading screen's background colour, an {@code int}; 1.21.1: a private {@code IntSupplier}, as
     * the colour follows the monochrome-logo option): the colour now. A loading screen mod's static accessor of the field reads it here.
     */
    public static int brandBackground() {
        java.util.function.IntSupplier s = brandBackground;
        if (s == null) {
            s = net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.client.gui.screens.LoadingOverlay.class, null, "BRAND_BACKGROUND");
            brandBackground = s;
        }
        return s.getAsInt();
    }

    // ---- Minecraft

    /** {@code Minecraft.getResourcePackDirectory()}: a {@code File} in 1.16, a {@code Path} since 1.18. */
    public static File resourcePackDirectory(Minecraft mc) {
        return mc.getResourcePackDirectory().toFile();
    }

    /** {@code Minecraft.loadLevel(id)}: 1.19 moved opening a saved world to {@code WorldOpenFlows}; a failure goes back to the title screen. */
    public static void loadLevel(Minecraft mc, String levelId) {
        mc.createWorldOpenFlows().openWorld(levelId, () -> mc.setScreen(new TitleScreen()));
    }

    /** {@code Minecraft.setLevel(level)}: 1.20.5 added why the level changes. */
    public static void setLevel(Minecraft mc, ClientLevel level) {
        mc.setLevel(level, ReceivingLevelScreen.Reason.OTHER);
    }

    /** {@code Minecraft.crash(report)}: static since 1.20.2, with the game and its folder. */
    public static void crash(CrashReport report) {
        Minecraft mc = Minecraft.getInstance();
        Minecraft.crash(mc, mc.gameDirectory, report);
    }

    // ---- sounds, the main menu

    /** {@code =args} token of 1.16's {@code AbstractSoundInstance(sound, source)}: 1.19 takes the random source; an unseeded one, as vanilla's sounds use. */
    public static RandomSource soundRandom() {
        return SoundInstance.createUnseededRandom();
    }

    /** {@code =args} token of 1.16's {@code EntityBoundSoundInstance} constructors: 1.19 takes the seed of the sound's variant pick. */
    public static long soundSeed() {
        return SoundInstance.createUnseededRandom().nextLong();
    }

    /** {@code SimpleSoundInstance.forRecord(sound, x, y, z)}: 1.21 named it {@code forJukeboxSong} and takes a position vector. */
    public static SimpleSoundInstance forRecord(SoundEvent sound, double x, double y, double z) {
        return SimpleSoundInstance.forJukeboxSong(sound, new Vec3(x, y, z));
    }

    /**
     * {@code =args} token of Forge 36's {@code renderMainMenu(screen, poseStack, font, width, height)}: NeoForge adds the title screen's fade as the alpha
     * of the text colour (shifted into the top byte); 1.16 drew the lines opaque.
     */
    public static int opaqueText() {
        return 0xFF000000;
    }

    /** {@code =args} token of 1.16's {@code ItemPropertyFunction.call(stack, level, entity)}: 1.17 added the seed; 0 is what vanilla passes for none. */
    public static int noSeed() {
        return 0;
    }

    // ---- ClientLevel, LanguageInfo

    /** {@code ClientLevel.onChunkLoaded(x, z)}: 1.17 takes a {@code ChunkPos}. */
    public static void onChunkLoaded(ClientLevel level, int x, int z) {
        level.onChunkLoaded(new ChunkPos(x, z));
    }

    /**
     * {@code LanguageInfo.getJavaLocale()}: 1.19.3 made the language a record without its code; the code is the key the language manager lists it under,
     * and the locale is built from it as 1.16 did ({@code en_us} -> language {@code en}, country {@code us}). The game's current locale when the language
     * is not listed.
     */
    @SuppressWarnings("deprecation")
    public static Locale javaLocale(LanguageInfo info) {
        if (org.kylebeep.legacyconnector.v1_19_2.migrate.ClientMisc1192.ownCode(info) != null) {
            return org.kylebeep.legacyconnector.v1_19_2.migrate.ClientMisc1192.javaLocale(info);   // one a mod made
        }
        LanguageManager languages = Minecraft.getInstance().getLanguageManager();
        for (Map.Entry<String, LanguageInfo> e : languages.getLanguages().entrySet()) {
            if (e.getValue().equals(info)) {
                String[] parts = e.getKey().split("_", 2);
                return parts.length == 1 ? new Locale(e.getKey()) : new Locale(parts[0], parts[1]);
            }
        }
        return languages.getJavaLocale();
    }

    // ---- MultiPlayerGameMode

    /**
     * {@code handleInventoryMouseClick(...)} returned the menu's click result in 1.16 (1.17 made it void): what 1.16's {@code slotClick} answered for
     * that click type ({@link ClickResult1165}); empty when the click is not for the open menu (1.21.1 then makes no click).
     */
    public static ItemStack handleInventoryMouseClick(MultiPlayerGameMode gameMode, int containerId, int slot, int button, ContainerInput type, Player player) {
        AbstractContainerMenu menu = player != null ? player.containerMenu : null;
        if (menu == null || menu.containerId != containerId) menu = null;
        return ClickResult1165.around(menu, slot, button, type, () -> gameMode.handleContainerInput(containerId, slot, button, type, player));
    }

    // ---- vanilla models built in code (=args tokens of their constructors)

    /** {@code new ElytraModel()}: the root of vanilla's elytra layer. */
    public static ModelPart elytraRoot() {
        return Parts1165.bake(ElytraModel.createLayer());
    }

    /** {@code new BoatModel()}: the root of vanilla's boat layer. */
    public static ModelPart boatRoot() {
        return Parts1165.bake(BoatModel.createBoatModel());
    }

    /** {@code new SpiderModel()}. */
    public static ModelPart spiderRoot() {
        return Parts1165.bake(SpiderModel.createSpiderBodyLayer());
    }

    /** {@code new PigModel()} (1.16's {@code PigModel(0.0F)}). */
    public static ModelPart pigRoot() {
        return Parts1165.bake(PigModel.createBodyLayer(CubeDeformation.NONE));
    }

    /** {@code new BeeModel()}. */
    public static ModelPart beeRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.bee.BeeModel.createBodyLayer());
    }

    /** {@code new ShulkerBulletModel()}. */
    public static ModelPart shulkerBulletRoot() {
        return Parts1165.bake(net.minecraft.client.model.object.projectile.ShulkerBulletModel.createBodyLayer());
    }

    /** {@code new CowModel()}. */
    public static ModelPart cowRoot() {
        return Parts1165.bake(CowModel.createBodyLayer());
    }

    /** {@code new MinecartModel()}. */
    public static ModelPart minecartRoot() {
        return Parts1165.bake(MinecartModel.createBodyLayer());
    }

    /** {@code new LeashKnotModel()}. */
    public static ModelPart leashKnotRoot() {
        return Parts1165.bake(LeashKnotModel.createBodyLayer());
    }

    /**
     * {@code new EndermanModel(inflate)}: vanilla's enderman layer with the inflation on every box but the head's (1.16 built the enderman on a humanoid
     * body made with inflation 0 and replaced every part but the head with boxes of its own, inflated).
     */
    public static ModelPart endermanRoot(float inflate) {
        MeshDefinition mesh = EndermanModel.createBodyLayer().mesh;
        mesh.getRoot().children.forEach((name, part) -> {
            if (!name.equals("head")) inflate(part, inflate);
        });
        return Parts1165.bake(LayerDefinition.create(mesh, 64, 32));
    }

    /**
     * {@code new SlimeModel(texOffsetY)}: 1.16 built the body cube at texture offset (0, texOffsetY): the inner body with its eyes and mouth for an
     * offset above 0 (vanilla: 16), the outer cube otherwise (vanilla: 0); vanilla's layer with the cube moved to that offset.
     */
    public static ModelPart slimeRoot(int texOffsetY) {
        MeshDefinition mesh = (texOffsetY > 0 ? SlimeModel.createInnerBodyLayer() : SlimeModel.createOuterBodyLayer()).mesh;
        texOffs(mesh.getRoot().getChild("cube"), 0, texOffsetY);
        return Parts1165.bake(LayerDefinition.create(mesh, 64, 32));
    }

    /** {@code new SkeletonModel()}: 1.16's {@code SkeletonModel(0.0F, false)}. */
    public static ModelPart skeletonRoot() {
        return skeletonRoot(0.0F, false);
    }

    /**
     * {@code new SkeletonModel(inflate, armor)}: the armor variant is a plain humanoid body with the inflation on a 64 x 32 texture (1.16 skipped the thin
     * limbs for it); otherwise vanilla's skeleton layer with the inflation on every box.
     */
    public static ModelPart skeletonRoot(float inflate, boolean armor) {
        if (armor) return Parts1165.bake(LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(inflate), 0.0F), 64, 32));
        // 1.16's skeleton: a humanoid body with the inflation, its thin arms and legs inflated too
        MeshDefinition mesh = SkeletonModel.createBodyLayer().mesh;
        inflate(mesh.getRoot(), inflate);
        return Parts1165.bake(LayerDefinition.create(mesh, 64, 32));
    }

    /** {@code new HorseModel(inflate)}: vanilla's horse mesh with the inflation (64 x 64). */
    public static ModelPart horseRoot(float inflate) {
        return Parts1165.bake(LayerDefinition.create(HorseModel.createBodyMesh(new CubeDeformation(inflate)), 64, 64));
    }

    /** {@code new SkullModel()}: 1.16's default head (the wither skull's: texture offset 0, 35 on a 64 x 64 texture). */
    public static ModelPart skullRoot() {
        return skullRoot(0, 35, 64, 64);
    }

    /** {@code new SkullModel(u, v, texWidth, texHeight)}: 1.16's head part, an 8 x 8 x 8 box at the texture offset, as vanilla's head mesh places it. */
    public static ModelPart skullRoot(int u, int v, int texWidth, int texHeight) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().texOffs(u, v).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
        return Parts1165.bake(LayerDefinition.create(mesh, texWidth, texHeight));
    }

    /** {@code new VillagerModel(inflate)}: 1.16's {@code this(inflate, 64, 64)}. */
    public static ModelPart villagerRoot(float inflate) {
        return villagerRoot(inflate, 64, 64);
    }

    /** 1.16's {@code VillagerModel.leg0}: the right leg (1.16 placed it at x -2, as 1.21.1's {@code right_leg}). */
    public static ModelPart villagerLeg0(VillagerModel<?> model) {
        return model.root().getChild("right_leg");
    }

    /** 1.16's {@code VillagerModel.arms}: the crossed arms, the root's child {@code arms} since 1.17. */
    public static ModelPart villagerArms(VillagerModel<?> model) {
        return model.root().getChild("arms");
    }

    /** 1.16's {@code SquidModel.body}: the body part, since 1.17 the root's child {@code body} (the tentacles are its siblings, as before). */
    public static ModelPart squidBody(net.minecraft.client.model.animal.squid.SquidModel<?> model) {
        return model.root().getChild("body");
    }

    /** 1.16's {@code VillagerModel.leg1}: the left leg ({@code left_leg}). */
    public static ModelPart villagerLeg1(VillagerModel<?> model) {
        return model.root().getChild("left_leg");
    }

    /**
     * 1.16's {@code LiquidBlockRenderer.shouldRenderFace(level, pos, fluid, state, side)}: 1.17 passes the neighbour's fluid; 1.16 read it from the block
     * on that side, as here.
     */
    public static boolean fluidShouldRenderFace(net.minecraft.client.renderer.block.BlockAndTintGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.material.FluidState fluid, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side) {
        return net.minecraft.client.renderer.block.LiquidBlockRenderer.shouldRenderFace(level, pos, fluid, state, side,
                level.getFluidState(pos.relative(side)));
    }

    /**
     * 1.16's {@code MobRenderer.renderSide(consumer, matrix, dx, dy, dz, entityBlock, holderBlock, entitySky, holderSky, width, height, xOffset, zOffset)}:
     * one side of a leash, 24 segments from the mob to the holder, its light blended between the two ends (mods drawing their own leashes call it).
     * 1.21.1 draws leashes with another vertex pair; this is 1.16's, on 1.21.1's vertex calls.
     */
    public static void leashSide(com.mojang.blaze3d.vertex.VertexConsumer consumer, org.joml.Matrix4f matrix, float x, float y, float z, int entityBlock,
            int holderBlock, int entitySky, int holderSky, float width, float height, float xOffset, float zOffset) {
        for (int j = 0; j < 24; ++j) {
            float f = (float) j / 23.0F;
            int block = (int) net.minecraft.util.Mth.lerp(f, (float) entityBlock, (float) holderBlock);
            int sky = (int) net.minecraft.util.Mth.lerp(f, (float) entitySky, (float) holderSky);
            int light = legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture.pack(block, sky);
            leashVertexPair(consumer, matrix, light, x, y, z, width, height, 24, j, false, xOffset, zOffset);
            leashVertexPair(consumer, matrix, light, x, y, z, width, height, 24, j + 1, true, xOffset, zOffset);
        }
    }

    /** 1.16's {@code MobRenderer.addVertexPair}: two vertices of a leash segment (darker on even steps). */
    public static void leashVertexPair(com.mojang.blaze3d.vertex.VertexConsumer consumer, org.joml.Matrix4f matrix, int light, float x, float y, float z,
            float width, float height, int steps, int step, boolean reverse, float xOffset, float zOffset) {
        float r = 0.5F, g = 0.4F, b = 0.3F;
        if (step % 2 == 0) {
            r *= 0.7F;
            g *= 0.7F;
            b *= 0.7F;
        }
        float t = (float) step / (float) steps;
        float px = x * t;
        float py = y > 0.0F ? y * t * t : y - y * (1.0F - t) * (1.0F - t);
        float pz = z * t;
        if (!reverse) consumer.addVertex(matrix, px + xOffset, py + width - height, pz - zOffset).setColor(r, g, b, 1.0F).setLight(light);
        consumer.addVertex(matrix, px - xOffset, py + height, pz + zOffset).setColor(r, g, b, 1.0F).setLight(light);
        if (reverse) consumer.addVertex(matrix, px + xOffset, py + width - height, pz - zOffset).setColor(r, g, b, 1.0F).setLight(light);
    }

    /** {@code VillagerModel(inflate, texWidth, texHeight)}: vanilla's villager mesh with the inflation on every box (1.16 inflated them all). */
    public static ModelPart villagerRoot(float inflate, int texWidth, int texHeight) {
        MeshDefinition mesh = VillagerModel.createBodyModel();
        inflate(mesh.getRoot(), inflate);
        return Parts1165.bake(LayerDefinition.create(mesh, texWidth, texHeight));
    }

    /**
     * {@code IllagerModel(inflate, yOffset, texWidth, texHeight)} (a subclass's super call; vanilla used 0, 0, 64, 64): vanilla's illager mesh with the
     * inflation on every box, and the parts 1.16 placed at {@code yOffset} moved down by it: the parts of the root, and the nose, which 1.16 placed at
     * {@code yOffset - 2} below the head that already carried the offset.
     */
    public static ModelPart illagerRoot(float inflate, float yOffset, int texWidth, int texHeight) {
        MeshDefinition mesh = net.minecraft.client.model.monster.illager.IllagerModel.createBodyLayer().mesh;
        inflate(mesh.getRoot(), inflate);
        ModelPart root = Parts1165.bake(LayerDefinition.create(mesh, texWidth, texHeight));
        if (yOffset != 0.0F) {
            for (ModelPart part : root.children.values()) moveDown(part, yOffset);
            moveDown(root.getChild("head").getChild("nose"), yOffset);
        }
        return root;
    }

    // ---- layer meshes with 1.16's constructor arguments (1.17's layer definitions have none; the access transformer opens their builder state)

    /** Adds {@code grow} to the deformation of every cube of the part and its children (1.16's inflation argument, added to each box's own). */
    static void inflate(net.minecraft.client.model.geom.builders.PartDefinition part, float grow) {
        if (grow == 0.0F) return;
        java.util.List<net.minecraft.client.model.geom.builders.CubeDefinition> cubes = new java.util.ArrayList<>(part.cubes.size());
        for (net.minecraft.client.model.geom.builders.CubeDefinition c : part.cubes) {
            cubes.add(new net.minecraft.client.model.geom.builders.CubeDefinition(c.comment, c.texCoord.u(), c.texCoord.v(), c.origin.x(), c.origin.y(),
                    c.origin.z(), c.dimensions.x(), c.dimensions.y(), c.dimensions.z(), c.grow.extend(grow), c.mirror, c.texScale.u(), c.texScale.v(),
                    c.visibleFaces));
        }
        part.cubes = java.util.List.copyOf(cubes);
        for (net.minecraft.client.model.geom.builders.PartDefinition child : part.children.values()) inflate(child, grow);
    }

    /** Moves the texture offset of every cube of the part (not its children) to {@code (u, v)}. */
    static void texOffs(net.minecraft.client.model.geom.builders.PartDefinition part, int u, int v) {
        java.util.List<net.minecraft.client.model.geom.builders.CubeDefinition> cubes = new java.util.ArrayList<>(part.cubes.size());
        for (net.minecraft.client.model.geom.builders.CubeDefinition c : part.cubes) {
            cubes.add(new net.minecraft.client.model.geom.builders.CubeDefinition(c.comment, u, v, c.origin.x(), c.origin.y(), c.origin.z(),
                    c.dimensions.x(), c.dimensions.y(), c.dimensions.z(), c.grow, c.mirror, c.texScale.u(), c.texScale.v(), c.visibleFaces));
        }
        part.cubes = java.util.List.copyOf(cubes);
    }

    /** Moves a baked part's pivot (and the pose it resets to) down by {@code dy}. */
    private static void moveDown(ModelPart part, float dy) {
        part.y += dy;
        part.setInitialPose(part.storePose());
    }

    // ---- 1.16 entity model constructors (session mc1165-render, 2026-12-18): 1.17 bakes them from layer definitions; each root below is vanilla's
    // layer with the 1.16 constructor's inflation and texture size, so a mod's renderer (or its model subclass's super call) gets the same geometry.

    /** {@code new ZombieModel(inflate, armor)}: the humanoid mesh, 64 x 32 for armor, else 64 x 64 (1.16's {@code this(inflate, 0, 64, armor ? 32 : 64)}). */
    public static ModelPart zombieRoot(float inflate, boolean armor) {
        return zombieRoot(inflate, 0.0F, 64, armor ? 32 : 64);
    }

    /** {@code ZombieModel(inflate, yOffset, texWidth, texHeight)} (a subclass's super call). */
    public static ModelPart zombieRoot(float inflate, float yOffset, int texWidth, int texHeight) {
        return Parts1165.bake(LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(inflate), yOffset), texWidth, texHeight));
    }

    /**
     * {@code QuadrupedModel(legHeight, inflate, ...)}: vanilla's four-legged body mesh with that leg height and inflation on 1.16's default 64 x 32
     * texture; the baby-head arguments pass on to 1.21.1's constructor unchanged.
     */
    public static ModelPart quadrupedRoot(int legHeight, float inflate) {
        return Parts1165.bake(LayerDefinition.create(net.minecraft.client.model.QuadrupedModel.createBodyMesh(legHeight, new CubeDeformation(inflate)), 64, 32));
    }

    /** {@code new SheepModel()}. */
    public static ModelPart sheepRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.sheep.SheepModel.createBodyLayer());
    }

    /** {@code new SheepWoolModel()} (Mojang: {@code SheepFurModel}). */
    public static ModelPart sheepFurRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.sheep.SheepFurModel.createFurLayer());
    }

    /** {@code new SilverfishModel()}. */
    public static ModelPart silverfishRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.silverfish.SilverfishModel.createBodyLayer());
    }

    /** {@code new WitherModel(inflate)} (Mojang: {@code WitherBossModel}; 0.5 is the armor overlay). */
    public static ModelPart witherRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.monster.wither.WitherBossModel.createBodyLayer(new CubeDeformation(inflate)));
    }

    /** {@code new ArmorStandArmorModel(inflate)}: 1.16's {@code this(inflate, 64, 32)}. */
    public static ModelPart armorStandArmorRoot(float inflate) {
        return armorStandArmorRoot(inflate, 64, 32);
    }

    /**
     * {@code ArmorStandArmorModel(inflate, texWidth, texHeight)}: 1.16 built a plain biped ({@code BipedModel(inflate, 0, w, h)}) whose setupAnim put the
     * head at y 1 and the legs at y 11; vanilla's 1.17+ mesh has those pivots and shrinks the legs by 0.1, which 1.16 did not: the legs get it back.
     */
    public static ModelPart armorStandArmorRoot(float inflate, int texWidth, int texHeight) {
        MeshDefinition mesh = net.minecraft.client.model.object.armorstand.ArmorStandArmorModel.createBodyLayer(new CubeDeformation(inflate)).mesh;
        inflate(mesh.getRoot().getChild("right_leg"), 0.1F);
        inflate(mesh.getRoot().getChild("left_leg"), 0.1F);
        return Parts1165.bake(LayerDefinition.create(mesh, texWidth, texHeight));
    }

    /** {@code new ArmorStandModel()} and {@code new ArmorStandModel(inflate)}: vanilla's armour-stand mesh with the inflation on every box (1.16 inflated all). */
    public static ModelPart armorStandRoot(float inflate) {
        MeshDefinition mesh = net.minecraft.client.model.object.armorstand.ArmorStandModel.createBodyLayer().mesh;
        inflate(mesh.getRoot(), inflate);
        return Parts1165.bake(LayerDefinition.create(mesh, 64, 64));
    }

    /** {@code new ArmorStandModel()} (1.16's {@code this(0.0F)}). */
    public static ModelPart armorStandRoot() {
        return armorStandRoot(0.0F);
    }

    /** {@code new ChickenModel()}. */
    public static ModelPart chickenRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.chicken.ChickenModel.createBodyLayer());
    }

    /** {@code new TurtleModel(scale)}: 1.16's body scale (0 for the vanilla turtle) is the cube inflation of vanilla's layer, which has none: its baked root. */
    public static ModelPart turtleRoot(float scale) {
        return Parts1165.bake(net.minecraft.client.model.animal.turtle.TurtleModel.createBodyLayer());
    }

    /**
     * {@code new DrownedModel(inflate, armor)}: 1.16 called {@code ZombieModel(inflate, 0, 64, armor ? 32 : 64)} only, a plain zombie body (the
     * drowned's own arm and leg are on its 64 x 64 skin, not on an armour texture).
     */
    public static ModelPart drownedRoot(float inflate, boolean armor) {
        return zombieRoot(inflate, armor);
    }

    /**
     * {@code DrownedModel(inflate, yOffset, texWidth, texHeight)}: 1.16's zombie body with its right arm (texture 32, 48, box x -3 to 1, pivot -5,
     * 2 + yOffset) and right leg (texture 16, 48, pivot -1.9, 12 + yOffset) rebuilt from the skin's lower half. 1.17 moved that arm and leg to the
     * left side; a 1.16 subclass draws them where 1.16 did.
     */
    public static ModelPart drownedRoot(float inflate, float yOffset, int texWidth, int texHeight) {
        CubeDeformation grow = new CubeDeformation(inflate);
        MeshDefinition mesh = HumanoidModel.createMesh(grow, yOffset);
        mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, grow),
                PartPose.offset(-5.0F, 2.0F + yOffset, 0.0F));
        mesh.getRoot().addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, grow),
                PartPose.offset(-1.9F, 12.0F + yOffset, 0.0F));
        return Parts1165.bake(LayerDefinition.create(mesh, texWidth, texHeight));
    }

    /** {@code new CatModel(inflate)}: the ocelot mesh with the inflation (64 x 32; 0.01 is the collar). */
    public static ModelPart catRoot(float inflate) {
        return Parts1165.bake(LayerDefinition.create(net.minecraft.client.model.OcelotModel.createBodyMesh(new CubeDeformation(inflate)), 64, 32));
    }

    /** {@code new MagmaCubeModel()} (Mojang: {@code LavaSlimeModel}). */
    public static ModelPart lavaSlimeRoot() {
        return Parts1165.bake(net.minecraft.client.model.LavaSlimeModel.createBodyLayer());
    }

    /** {@code new ShieldModel()}. */
    public static ModelPart shieldRoot() {
        return Parts1165.bake(net.minecraft.client.model.object.equipment.ShieldModel.createLayer());
    }

    /** {@code new ShulkerModel()}. */
    public static ModelPart shulkerRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.shulker.ShulkerModel.createBodyLayer());
    }

    /** {@code new TropicalFishBModel(inflate)} (Mojang: {@code TropicalFishModelB}; 0.008 is the pattern layer). */
    public static ModelPart tropicalFishBRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.TropicalFishModelB.createBodyLayer(new CubeDeformation(inflate)));
    }

    // round 10 (session mc1165-render): the other vanilla models 1.16 mods build or extend

    /** {@code new CreeperModel()}. */
    public static ModelPart creeperRoot() {
        return creeperRoot(0.0F);
    }

    /** {@code new CreeperModel(inflate)} (2.0 is the charge overlay). */
    public static ModelPart creeperRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.monster.creeper.CreeperModel.createBodyLayer(new CubeDeformation(inflate)));
    }

    /** {@code new LlamaModel(inflate)} (0.5 is the decor overlay). */
    public static ModelPart llamaRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.animal.llama.LlamaModel.createBodyLayer(new CubeDeformation(inflate)));
    }

    /** {@code new WitchModel(inflate)}: vanilla's witch layer (1.17's takes no inflation; vanilla passed 0). */
    public static ModelPart witchRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.monster.witch.WitchModel.createBodyLayer());
    }

    /** {@code new DragonHeadModel(inflate)}: vanilla's dragon head layer (vanilla passed 0). */
    public static ModelPart dragonHeadRoot(float inflate) {
        return Parts1165.bake(net.minecraft.client.model.object.skull.DragonHeadModel.createHeadLayer());
    }

    /** {@code new SignTileEntityRenderer.SignModel()} (Mojang: {@code SignRenderer.SignModel}). */
    public static ModelPart signRoot() {
        return Parts1165.bake(net.minecraft.client.renderer.blockentity.SignRenderer.createSignLayer());
    }

    /** {@code new EvokerFangsModel()}. */
    public static ModelPart evokerFangsRoot() {
        return Parts1165.bake(net.minecraft.client.model.effects.EvokerFangsModel.createBodyLayer());
    }

    /** {@code new LlamaSpitModel()}. */
    public static ModelPart llamaSpitRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.llama.LlamaSpitModel.createBodyLayer());
    }

    /** {@code new ParrotModel()}. */
    public static ModelPart parrotRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.parrot.ParrotModel.createBodyLayer());
    }

    /** {@code new CodModel()}. */
    public static ModelPart codRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.fish.CodModel.createBodyLayer());
    }

    /** {@code new EndermiteModel()}. */
    public static ModelPart endermiteRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.endermite.EndermiteModel.createBodyLayer());
    }

    /** {@code new GhastModel()}. */
    public static ModelPart ghastRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.ghast.GhastModel.createBodyLayer());
    }

    /** {@code new HoglinModel()}. */
    public static ModelPart hoglinRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.hoglin.HoglinModel.createBodyLayer());
    }

    /** {@code new PhantomModel()}. */
    public static ModelPart phantomRoot() {
        return Parts1165.bake(net.minecraft.client.model.monster.phantom.PhantomModel.createBodyLayer());
    }

    /** {@code new PufferfishBigModel()}. */
    public static ModelPart pufferfishBigRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.fish.PufferfishBigModel.createBodyLayer());
    }

    /** {@code new PufferfishMediumModel()} (Mojang: {@code PufferfishMidModel}). */
    public static ModelPart pufferfishMidRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.fish.PufferfishMidModel.createBodyLayer());
    }

    /** {@code new PufferfishSmallModel()}. */
    public static ModelPart pufferfishSmallRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.fish.PufferfishSmallModel.createBodyLayer());
    }

    /** {@code new SquidModel()}. */
    public static ModelPart squidRoot() {
        return Parts1165.bake(net.minecraft.client.model.animal.squid.SquidModel.createBodyLayer());
    }

    /**
     * The block entity item renderer 1.17 added to {@code BlockRenderDispatcher(shaper, colors)}: the game's own (the item renderer's), so a 1.16
     * dispatcher a mod builds or subclasses draws block entity items as the game's does.
     */
    public static net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer blockEntityItemRenderer() {
        return Minecraft.getInstance().getItemRenderer().getBlockEntityRenderer();
    }

    /** 1.16's {@code WeightedBakedModel.WeightedModel.model}: 1.17's weighted wrapper holds the model as its data. */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel weightedEntryModel(net.minecraft.util.random.WeightedEntry.Wrapper<?> entry) {
        return entry.data() instanceof legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel model ? model : null;
    }

    /**
     * Forge 36's {@code RenderTypeLookup.setRenderLayer(block, predicate)}: the chunk layers the predicate accepts become the block's render type set, as
     * NeoForge's own setter does, but at any time (Forge 36 had no loading-phase check; mods reset layers in resource reload listeners). A block no chunk layer
     * takes ({@code translucentNoCrumbling()}) is not drawn with the chunk, but still by itself: see {@link #drawnAlone}.
     */
    public static void setBlockRenderLayer(net.minecraft.world.level.block.Block block, java.util.function.Predicate<net.minecraft.client.renderer.rendertype.RenderType> predicate) {
        net.minecraft.client.renderer.rendertype.RenderType[] types = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.chunkBufferLayers().stream().filter(predicate)
                .toArray(net.minecraft.client.renderer.rendertype.RenderType[]::new);
        legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet set = legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet.of(types);
        synchronized (legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.class) {
            legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.BLOCK_RENDER_TYPES.put(block, set);
            if (types.length == 0) NO_CHUNK_LAYER.add(block);
            else NO_CHUNK_LAYER.remove(block);
        }
    }

    private static final java.util.Set<net.minecraft.world.level.block.Block> NO_CHUNK_LAYER = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Whether a mod's render layer left the block without a chunk layer. {@code BlockRenderDispatcher.renderSingleBlock} (a block an enderman or a minecart
     * carries) drew any block once up to 1.19.2, on the cutout sheet unless it was translucent; 1.21.1 draws it once per chunk layer, so never.
     */
    public static boolean drawnAlone(net.minecraft.world.level.block.state.BlockState state) {
        return !NO_CHUNK_LAYER.isEmpty() && NO_CHUNK_LAYER.contains(state.getBlock());
    }

    /** Forge 36's {@code RenderTypeLookup.setRenderLayer(block, type)}, at any time. */
    public static void setBlockRenderLayer(net.minecraft.world.level.block.Block block, net.minecraft.client.renderer.rendertype.RenderType type) {
        setBlockRenderLayer(block, type::equals);
    }

    /**
     * Forge 36 to 40's {@code setRenderLayer(fluid, type)}, at any time like the block setters (NeoForge's own refuses after client loading). Those took any
     * type and drew a fluid of one that is no chunk layer ({@code translucentNoCrumbling()}) not at all. The section compiler of 1.21.1 needs a chunk layer,
     * so such a fluid is drawn as a translucent one here; no known mod has one.
     */
    public static void setFluidRenderLayer(net.minecraft.world.level.material.Fluid fluid, net.minecraft.client.renderer.rendertype.RenderType type) {
        net.minecraft.client.renderer.rendertype.RenderType layer = type.getChunkLayerId() >= 0 ? type : legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
        synchronized (legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.class) {
            legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.TYPE_BY_FLUID.put(fluid, layer);
        }
    }

    /**
     * Forge 36's {@code IForgeBakedModel.getBakedModel()} (Forge 37 made it private): the model itself, Forge 36's default, unless the model's class
     * declares the method (a wrapper answering the model it wraps).
     */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel getBakedModel(legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel model) {
        java.lang.invoke.MethodHandle own = OWN_BAKED_MODEL.get(model.getClass());
        if (own == null) return model;
        try {
            return (legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel) own.invoke(model);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** {@code super.getBakedModel()} of a model class: Forge 36's default, the model itself. */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel baseGetBakedModel(legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel model) {
        return model;
    }

    private static final ClassValue<java.lang.invoke.MethodHandle> OWN_BAKED_MODEL = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = k.getDeclaredMethod("getBakedModel");
                    if (java.lang.reflect.Modifier.isStatic(m.getModifiers())
                            || !legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel.class.isAssignableFrom(m.getReturnType())) continue;
                    m.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException ignored) {
                    // not on this class
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    // ---- round 10 (session mc1165-render): parts of vanilla models by their 1.16 accessors

    /**
     * 1.16's {@code SegmentedModel.parts()} of a model that 1.17 made hierarchical (minecart, ghast, slime, pufferfish, villager...): the parts
     * directly under the root, the ones 1.16 listed. A model class that still declares {@code parts()} is asked it.
     */
    @SuppressWarnings("unchecked")
    public static Iterable<ModelPart> hierarchicalParts(net.minecraft.client.model.HierarchicalModel<?> model) {
        java.lang.invoke.MethodHandle own = OWN_PARTS.get(model.getClass());
        if (own != null) {
            try {
                return (Iterable<ModelPart>) own.invoke(model);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        return baseHierarchicalParts(model);
    }

    /** {@code super.parts()} of such a model: the parts directly under its root. */
    public static Iterable<ModelPart> baseHierarchicalParts(net.minecraft.client.model.HierarchicalModel<?> model) {
        return java.util.List.copyOf(model.root().children.values());
    }

    private static final ClassValue<java.lang.invoke.MethodHandle> OWN_PARTS = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != net.minecraft.client.model.HierarchicalModel.class; k = k.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = k.getDeclaredMethod("parts");
                    if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) || !Iterable.class.isAssignableFrom(m.getReturnType())) continue;
                    m.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException ignored) {
                    // not on this class
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /** 1.16's {@code WitherModel.heads}: the center, right and left head, in 1.16's order. */
    public static ModelPart[] witherHeads(net.minecraft.client.model.monster.wither.WitherBossModel<?> model) {
        ModelPart root = model.root();
        return new ModelPart[] {root.getChild("center_head"), root.getChild("right_head"), root.getChild("left_head")};
    }

    /** 1.16's {@code ShulkerModel.getBase()}: the first of its parts (base, lid). */
    public static ModelPart shulkerBase(net.minecraft.client.model.monster.shulker.ShulkerModel<?> model) {
        return model.parts().iterator().next();
    }

    // ---- round 10 (session mc1165-render): vanilla renderers 1.17 gave more than the provider context (the layer 1.16's renderer always used)

    /** {@code new LlamaRenderer(dispatcher)}: llamas and trader llamas share the llama layer. */
    public static net.minecraft.client.model.geom.ModelLayerLocation llamaLayer() {
        return net.minecraft.client.model.geom.ModelLayers.LLAMA;
    }

    /** {@code ChestedHorseRenderer(dispatcher, scale)}: donkeys and mules share the donkey's mesh. */
    public static net.minecraft.client.model.geom.ModelLayerLocation donkeyLayer() {
        return net.minecraft.client.model.geom.ModelLayers.DONKEY;
    }

    /** {@code new UndeadHorseRenderer(dispatcher)}: zombie and skeleton horses share the horse mesh. */
    public static net.minecraft.client.model.geom.ModelLayerLocation undeadHorseLayer() {
        return net.minecraft.client.model.geom.ModelLayers.ZOMBIE_HORSE;
    }

    /** {@code new PiglinRenderer(dispatcher, zombified)}: the body layer. */
    public static net.minecraft.client.model.geom.ModelLayerLocation piglinLayer(boolean zombified) {
        return zombified ? net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN : net.minecraft.client.model.geom.ModelLayers.PIGLIN;
    }

    /** ... its inner armor layer. */
    public static net.minecraft.client.model.geom.ModelLayerLocation piglinInnerArmorLayer(boolean zombified) {
        return zombified ? net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN_INNER_ARMOR : net.minecraft.client.model.geom.ModelLayers.PIGLIN_INNER_ARMOR;
    }

    /** ... its outer armor layer. */
    public static net.minecraft.client.model.geom.ModelLayerLocation piglinOuterArmorLayer(boolean zombified) {
        return zombified ? net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN_OUTER_ARMOR : net.minecraft.client.model.geom.ModelLayers.PIGLIN_OUTER_ARMOR;
    }

    /** ... 1.17's "no right ear" argument: zombified piglins lack it (as 1.16's constructor did with the same flag). */
    public static boolean piglinNoRightEar(boolean zombified) {
        return zombified;
    }

    /** The game, for a 1.16 {@code EntityRendererManager} a mod builds itself. */
    public static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    /** ... its block renderer (1.17 added it to the dispatcher). */
    public static net.minecraft.client.renderer.block.BlockRenderDispatcher blockRenderer() {
        return Minecraft.getInstance().getBlockRenderer();
    }

    /** 1.16's {@code EntityRenderer.getDispatcher()} (1.17: the protected field): the game's entity render dispatcher, the one every renderer gets. */
    public static net.minecraft.client.renderer.entity.EntityRenderDispatcher getDispatcher(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) {
        return Minecraft.getInstance().getEntityRenderDispatcher();
    }

    /** 1.16's {@code EntityRendererManager.playerRenderer} (Mojang: {@code defaultPlayerRenderer}): the renderer of the wide ("default") skin. */
    public static net.minecraft.client.renderer.entity.player.PlayerRenderer defaultPlayerRenderer(net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher) {
        return dispatcher.getPlayerRenderers().get(net.minecraft.world.entity.player.PlayerSkin.Model.WIDE)
                instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer player ? player : null;
    }

    /** 1.16's {@code TileEntityRendererDispatcher.textureManager}: the game's texture manager. */
    public static net.minecraft.client.renderer.texture.TextureManager blockEntityTextureManager(
            net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().getTextureManager();
    }

    /** 1.16's {@code RenderType.asOptional()}: the type itself, wrapped (1.17 dropped the cached optional). */
    public static java.util.Optional<net.minecraft.client.renderer.rendertype.RenderType> renderTypeAsOptional(net.minecraft.client.renderer.rendertype.RenderType type) {
        return java.util.Optional.of(type);
    }

    // ------------------------------------------------------------------ a mod's own block renderer dispatcher (1.16 renderModel)

    /**
     * Forge 36 {@code dispatcher.renderModel(state, pos, level, pose, consumer, checkSides, random, modelData)}: 1.21.1's batched render of the current
     * layer. On a mod's dispatcher that is the mod's own override (through its bridge), as in 1.16; a mod's {@code super.renderModel} comes here
     * marked ({@code SuperCalls}), so the bridge passes it to Minecraft's own renderBatched. Where Minecraft's body answers (a super call, a
     * dispatcher without an override), a state of another render shape than MODEL draws nothing and answers false, as 1.16's body did.
     */
    public static boolean renderModel(net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.BlockPos pos, net.minecraft.client.renderer.block.BlockAndTintGetter level, com.mojang.blaze3d.vertex.PoseStack pose,
            com.mojang.blaze3d.vertex.VertexConsumer consumer, boolean checkSides, java.util.Random random, net.neoforged.neoforge.model.data.ModelData data) {
        boolean minecrafts = !OWN_RENDER_MODEL.get(dispatcher.getClass())
                || org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.pending(dispatcher, RENDER_MODEL_KEY);
        if (minecrafts && state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return false;
        // a section mesher that tesselates models itself drew Minecraft's part already (DispatcherSections1165): only the mod's own draw is added
        if (minecrafts && org.kylebeep.legacyconnector.v1_16_5.client.DispatcherSections1165.inPass()) return true;
        dispatcher.renderBatched(state, pos, level, pose, consumer, checkSides, RandomSource.create(),
                data != null ? data : net.neoforged.neoforge.model.data.ModelData.EMPTY, Render1165.getRenderLayer());
        return true;
    }

    /** The super call key of Forge 36's {@code renderModel} (the loader marks {@code super.renderModel} with its old name and descriptor). */
    private static final String RENDER_MODEL_KEY = "renderModel(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLjava/util/Random;"
            + "Lnet/neoforged/neoforge/client/model/data/ModelData;)Z";

    /** Whether a dispatcher (a mod's subclass) declares its own 1.16 {@code renderModel} below Minecraft's dispatcher. */
    public static boolean ownsRenderModel(net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher) {
        return OWN_RENDER_MODEL.get(dispatcher.getClass());
    }

    /** Whether a dispatcher (a mod's subclass) declares its own 1.16 {@code renderFluid} ({@code renderLiquid(pos, level, consumer, fluid)}). */
    public static boolean ownsRenderLiquid(net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher) {
        return OWN_RENDER_LIQUID.get(dispatcher.getClass());
    }

    private static final ClassValue<Boolean> OWN_RENDER_LIQUID = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != net.minecraft.client.renderer.block.BlockRenderDispatcher.class; k = k.getSuperclass()) {
                try {
                    k.getDeclaredMethod("renderLiquid", net.minecraft.core.BlockPos.class, net.minecraft.client.renderer.block.BlockAndTintGetter.class,
                            com.mojang.blaze3d.vertex.VertexConsumer.class, net.minecraft.world.level.material.FluidState.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // not this class
                }
            }
            return false;
        }
    };

    /** Whether a dispatcher class (a mod's) declares its own 1.16 {@code renderModel} below Minecraft's dispatcher. */
    private static final ClassValue<Boolean> OWN_RENDER_MODEL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != net.minecraft.client.renderer.block.BlockRenderDispatcher.class; k = k.getSuperclass()) {
                try {
                    k.getDeclaredMethod("renderModel", net.minecraft.world.level.block.state.BlockState.class, net.minecraft.core.BlockPos.class,
                            net.minecraft.client.renderer.block.BlockAndTintGetter.class, com.mojang.blaze3d.vertex.PoseStack.class,
                            com.mojang.blaze3d.vertex.VertexConsumer.class, boolean.class, java.util.Random.class,
                            net.neoforged.neoforge.model.data.ModelData.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // not this class
                }
            }
            return false;
        }
    };

    /**
     * 1.16's {@code RenderType.Type.state} (the composite state of a render type built from one), read on {@code RenderType} since the 1.16.5 class
     * rows make {@code RenderType$Type} the render type itself: 1.21.1's composite type's state, null for a type that has none.
     */
    public static net.minecraft.client.renderer.rendertype.RenderType.CompositeState renderTypeState(net.minecraft.client.renderer.rendertype.RenderType type) {
        return type instanceof net.minecraft.client.renderer.rendertype.RenderType.CompositeRenderType composite ? composite.state() : null;
    }

    /**
     * 1.16 {@code TextureManager.getTexture(id)}: the texture registered under the id, or null (Forge 36 read its map and nothing else). 1.17+
     * creates and loads a {@code SimpleTexture} reading the id itself as a file when nothing is registered, so a mod that registers its own texture
     * under a made-up key when the lookup answers null (the usual 1.16 lazy-load) had its key loaded as a missing file and drew with an empty texture.
     */
    public static net.minecraft.client.renderer.texture.AbstractTexture getTexture(net.minecraft.client.renderer.texture.TextureManager manager,
            net.minecraft.resources.Identifier id) {
        return manager.getTexture(id, null);
    }

    /** {@code Matrix4f.orthographic(width, height, near, far)}: up to 1.16.5 the vertical shift was -1 (y grows upwards), since 1.17 it is +1. */
    public static org.joml.Matrix4f orthographic(float width, float height, float near, float far) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.MathFacade1192.orthographic(width, height, near, far).m31(-1.0F);
    }
}
