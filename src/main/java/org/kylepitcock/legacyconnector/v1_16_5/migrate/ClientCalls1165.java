package org.kylepitcock.legacyconnector.v1_16_5.migrate;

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
import net.minecraft.client.model.BoatModel;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.LeashKnotModel;
import net.minecraft.client.model.MinecartModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.VillagerModel;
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
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/**
 * 1.16 client calls whose shape 1.17 to 1.21 changed (rendering and client, session mc1165-render, round 3): {@code Minecraft} members, the inventory
 * click of the game mode, and the vanilla models 1.16 built in code (1.17 bakes them from layer definitions: the root comes from the same definition the
 * game registers, so the part names and boxes are vanilla's).
 */
public final class ClientCalls1165 {
    private ClientCalls1165() {}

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

    /** {@code =args} token: a 1.16 {@code double} parameter that 1.17 made a {@code float} (the ash particle's gravity). */
    public static float narrow(double value) {
        return (float) value;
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
     * {@code handleInventoryMouseClick(...)} returned the menu's click result in 1.16 (1.17 made it void): the stack the clicked slot held before the click,
     * as 1.16's {@code Container.clicked} reported it for a plain click; empty for a click outside the slots.
     */
    public static ItemStack handleInventoryMouseClick(MultiPlayerGameMode gameMode, int containerId, int slot, int button, ClickType type, Player player) {
        AbstractContainerMenu menu = player != null ? player.containerMenu : null;
        ItemStack before = menu != null && slot >= 0 && slot < menu.slots.size() ? menu.getSlot(slot).getItem().copy() : ItemStack.EMPTY;
        gameMode.handleInventoryMouseClick(containerId, slot, button, type, player);
        return before;
    }

    // ---- vanilla models built in code (=args tokens of their constructors)

    /** {@code new ElytraModel()}: the root of vanilla's elytra layer. */
    public static ModelPart elytraRoot() {
        return ElytraModel.createLayer().bakeRoot();
    }

    /** {@code new BoatModel()}: the root of vanilla's boat layer. */
    public static ModelPart boatRoot() {
        return BoatModel.createBodyModel().bakeRoot();
    }

    /** {@code new SpiderModel()}. */
    public static ModelPart spiderRoot() {
        return SpiderModel.createSpiderBodyLayer().bakeRoot();
    }

    /** {@code new PigModel()} (1.16's {@code PigModel(0.0F)}). */
    public static ModelPart pigRoot() {
        return PigModel.createBodyLayer(CubeDeformation.NONE).bakeRoot();
    }

    /** {@code new CowModel()}. */
    public static ModelPart cowRoot() {
        return CowModel.createBodyLayer().bakeRoot();
    }

    /** {@code new MinecartModel()}. */
    public static ModelPart minecartRoot() {
        return MinecartModel.createBodyLayer().bakeRoot();
    }

    /** {@code new LeashKnotModel()}. */
    public static ModelPart leashKnotRoot() {
        return LeashKnotModel.createBodyLayer().bakeRoot();
    }

    /** {@code new EndermanModel(inflate)}: vanilla's enderman layer (1.17's has no inflation; vanilla built it with 0). */
    public static ModelPart endermanRoot(float inflate) {
        return EndermanModel.createBodyLayer().bakeRoot();
    }

    /** {@code new SlimeModel(texOffsetY)}: 1.16 built the inner body for an offset above 0 (vanilla: 16), the outer cube for 0. */
    public static ModelPart slimeRoot(int texOffsetY) {
        return (texOffsetY > 0 ? SlimeModel.createInnerBodyLayer() : SlimeModel.createOuterBodyLayer()).bakeRoot();
    }

    /** {@code new SkeletonModel()}: 1.16's {@code SkeletonModel(0.0F, false)}. */
    public static ModelPart skeletonRoot() {
        return skeletonRoot(0.0F, false);
    }

    /**
     * {@code new SkeletonModel(inflate, armor)}: the armor variant is a plain humanoid body with the inflation on a 64 x 32 texture (1.16 skipped the thin
     * limbs for it); otherwise vanilla's skeleton layer.
     */
    public static ModelPart skeletonRoot(float inflate, boolean armor) {
        if (armor) return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(inflate), 0.0F), 64, 32).bakeRoot();
        return SkeletonModel.createBodyLayer().bakeRoot();
    }

    /** {@code new HorseModel(inflate)}: vanilla's horse mesh with the inflation (64 x 64). */
    public static ModelPart horseRoot(float inflate) {
        return LayerDefinition.create(HorseModel.createBodyMesh(new CubeDeformation(inflate)), 64, 64).bakeRoot();
    }

    /** {@code new SkullModel()}: 1.16's default head (the wither skull's: texture offset 0, 35 on a 64 x 64 texture). */
    public static ModelPart skullRoot() {
        return skullRoot(0, 35, 64, 64);
    }

    /** {@code new SkullModel(u, v, texWidth, texHeight)}: 1.16's head part, an 8 x 8 x 8 box at the texture offset, as vanilla's head mesh places it. */
    public static ModelPart skullRoot(int u, int v, int texWidth, int texHeight) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().texOffs(u, v).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, texWidth, texHeight).bakeRoot();
    }

    /**
     * {@code new VillagerModel(inflate)}: the root of vanilla's villager layer (64 x 64). 1.17's villager body has no inflation: a model built with a
     * non-zero value (none of the vanilla ones) gets the plain body.
     */
    public static ModelPart villagerRoot(float inflate) {
        return LayerDefinition.create(VillagerModel.createBodyModel(), 64, 64).bakeRoot();
    }
}
