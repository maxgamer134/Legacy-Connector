package legacyconnector.v1_7_10.net.minecraftforge.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo;
import legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution;
import legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.ScoreObjective;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.ScorePlayerTeam;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_7_10.net.minecraft.util.Direction;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.util.StringUtils;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.kylebeep.legacyconnector.v1_7_10.client.HudEvents1710;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Forge 1.7.10's HUD. The one in {@code Minecraft.ingameGUI} draws the game's HUD of today; a mod's subclass in its place gets the drawing of 1.7.10, part by
 * part and in its order, so that what it overrides is asked (see ReplacedHud1710).
 */
public class GuiIngameForge extends GuiIngame {
    private static final ResourceLocation WIDGITS = new ResourceLocation("textures/gui/widgets.png");
    private static final int WHITE = 0xFFFFFF;

    public static boolean renderHelmet = true;
    public static boolean renderPortal = true;
    public static boolean renderHotbar = true;
    public static boolean renderCrosshairs = true;
    public static boolean renderBossHealth = true;
    public static boolean renderHealth = true;
    public static boolean renderArmor = true;
    public static boolean renderFood = true;
    public static boolean renderHealthMount = true;
    public static boolean renderAir = true;
    public static boolean renderExperiance = true;
    public static boolean renderJumpBar = true;
    public static boolean renderObjective = true;
    public static int left_height = 39;
    public static int right_height = 39;

    private ScaledResolution res;
    private FontRenderer fontrenderer;
    private RenderGameOverlayEvent eventParent;

    public GuiIngameForge() {}

    /** The one constructor of the original: mods extend this HUD. */
    public GuiIngameForge(Minecraft mc) {
        super(mc);
    }

    private EntityClientPlayerMP mcc$player() {
        return Minecraft.mcc$get$thePlayer(mc);
    }

    @Override
    public void renderGameOverlay(float partialTicks, boolean hasScreen, int mouseX, int mouseY) {
        if (getClass() == GuiIngameForge.class) { // the game's own
            super.renderGameOverlay(partialTicks, hasScreen, mouseX, mouseY);
            return;
        }
        var modern = net.minecraft.client.Minecraft.getInstance();
        if (modern.level == null || modern.player == null || !modern.isSameThread()) return;
        // a mod may call this on a HUD of its own outside a frame of ours (from a screen or an event)
        var graphics = RenderContext.gui();
        boolean ownFrame = graphics == null;
        if (ownFrame) {
            graphics = new net.minecraft.client.gui.GuiGraphics(modern, modern.renderBuffers().bufferSource());
            RenderContext.beginGui(graphics);
        }
        try {
            mcc$overlay(partialTicks, hasScreen, mouseX, mouseY);
        } finally {
            if (ownFrame) {
                RenderContext.end();
                graphics.flush();
            }
        }
    }

    private void mcc$overlay(float partialTicks, boolean hasScreen, int mouseX, int mouseY) {
        res = new ScaledResolution(mc, Minecraft.mcc$get$displayWidth(mc), Minecraft.mcc$get$displayHeight(mc));
        eventParent = new RenderGameOverlayEvent(partialTicks, res, mouseX, mouseY);
        int width = res.getScaledWidth();
        int height = res.getScaledHeight();
        renderHealthMount = Entity.mcc$get$ridingEntity(mcc$player()) instanceof EntityLivingBase;
        renderFood = Entity.mcc$get$ridingEntity(mcc$player()) == null;
        renderJumpBar = mcc$player().isRidingHorse();

        right_height = 39;
        left_height = 39;

        if (pre(ElementType.ALL)) return;

        fontrenderer = mc.fontRenderer;
        mc.entityRenderer.setupOverlayRendering();
        GL11.glEnable(3042); // GL_BLEND

        if (Minecraft.isFancyGraphicsEnabled()) {
            renderVignette(mcc$player().getBrightness(partialTicks), width, height);
        } else {
            OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        }

        if (renderHelmet) renderHelmet(res, partialTicks, hasScreen, mouseX, mouseY);
        if (renderPortal && !mcc$player().isPotionActive(Potion.confusion)) renderPortal(width, height, partialTicks);

        if (!mc.playerController.enableEverythingIsScrewedUpMode()) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            zLevel = -90.0F;
            rand.setSeed(GuiIngame.mcc$get$updateCounter(this) * 312871); // int product, widened after

            if (renderCrosshairs) renderCrosshairs(width, height);
            if (renderBossHealth) renderBossHealth();

            if (mc.playerController.shouldDrawHUD()) {
                if (renderHealth) renderHealth(width, height);
                if (renderArmor) renderArmor(width, height);
                if (renderFood) renderFood(width, height);
                if (renderHealthMount) renderHealthMount(width, height);
                if (renderAir) renderAir(width, height);
            }
            if (renderHotbar) renderHotbar(width, height, partialTicks);
        }

        if (renderJumpBar) {
            renderJumpBar(width, height);
        } else if (renderExperiance) {
            renderExperience(width, height);
        }

        renderSleepFade(width, height);
        renderToolHightlight(width, height);
        renderHUDText(width, height);
        renderRecordOverlay(width, height, partialTicks);

        Scoreboard board = Minecraft.mcc$get$theWorld(mc).getScoreboard();
        ScoreObjective objective = board == null ? null : board.getObjectiveInDisplaySlot(1);
        if (renderObjective && objective != null) renderScoreboard(objective, height, width, fontrenderer);

        GL11.glEnable(3042);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDisable(3008); // GL_ALPHA_TEST

        renderChat(width, height);
        renderPlayerList(width, height);

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(2896); // GL_LIGHTING
        GL11.glEnable(3008);

        post(ElementType.ALL);
    }

    public ScaledResolution getResolution() {
        // the original answered the field; before the first drawing of this HUD (the default one is never drawn here) the window is asked
        if (res != null) return res;
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        return new ScaledResolution((Minecraft) null, window.getWidth(), window.getHeight());
    }

    protected void renderHotbar(int width, int height, float partialTicks) {
        if (pre(ElementType.HOTBAR)) return;
        mc.mcProfiler.startSection("actionBar");

        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        bind(WIDGITS);

        var inv = mcc$player().inventory;
        drawTexturedModalRect(width / 2 - 91, height - 22, 0, 0, 182, 22);
        drawTexturedModalRect(width / 2 - 91 - 1 + legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(inv) * 20,
                height - 22 - 1, 0, 22, 24, 22);

        GL11.glDisable(3042);
        GL11.glEnable(32826); // GL_RESCALE_NORMAL
        RenderHelper.enableGUIStandardItemLighting();

        for (int i = 0; i < 9; ++i) {
            int x = width / 2 - 90 + i * 20 + 2;
            int z = height - 16 - 3;
            renderInventorySlot(i, x, z, partialTicks);
        }

        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(32826);

        mc.mcProfiler.endSection();
        post(ElementType.HOTBAR);
    }

    protected void renderCrosshairs(int width, int height) {
        if (pre(ElementType.CROSSHAIRS)) return;
        bind(icons);
        GL11.glEnable(3042);
        OpenGlHelper.glBlendFunc(775, 769, 1, 0);
        drawTexturedModalRect(width / 2 - 7, height / 2 - 7, 0, 0, 16, 16);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glDisable(3042);
        post(ElementType.CROSSHAIRS);
    }

    @Override
    protected void renderBossHealth() {
        if (pre(ElementType.BOSSHEALTH)) return;
        mc.mcProfiler.startSection("bossHealth");
        GL11.glEnable(3042);
        super.renderBossHealth();
        GL11.glDisable(3042);
        mc.mcProfiler.endSection();
        post(ElementType.BOSSHEALTH);
    }

    private void renderHelmet(ScaledResolution res, float partialTicks, boolean hasScreen, int mouseX, int mouseY) {
        if (pre(ElementType.HELMET)) return;

        ItemStack itemstack = mcc$player().inventory.armorItemInSlot(3);

        if (legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(Minecraft.mcc$get$gameSettings(mc)) == 0
                && itemstack != null && itemstack.getItem() != null) {
            if (itemstack.getItem() == Item.getItemFromBlock(Blocks.pumpkin)) {
                renderPumpkinBlur(res.getScaledWidth(), res.getScaledHeight());
            } else {
                itemstack.getItem().renderHelmetOverlay(itemstack, mcc$player(), res, partialTicks, hasScreen, mouseX, mouseY);
            }
        }

        post(ElementType.HELMET);
    }

    protected void renderArmor(int width, int height) {
        if (pre(ElementType.ARMOR)) return;
        mc.mcProfiler.startSection("armor");

        GL11.glEnable(3042);
        int left = width / 2 - 91;
        int top = height - left_height;

        // no bind: the sheet of renderHealth (or whatever a handler left) is drawn from, as in the original
        int level = ForgeHooks.getTotalArmorValue(mcc$player());
        for (int i = 1; level > 0 && i < 20; i += 2) {
            if (i < level) {
                drawTexturedModalRect(left, top, 34, 9, 9, 9);
            } else if (i == level) {
                drawTexturedModalRect(left, top, 25, 9, 9, 9);
            } else if (i > level) {
                drawTexturedModalRect(left, top, 16, 9, 9, 9);
            }
            left += 8;
        }
        left_height += 10;

        GL11.glDisable(3042);
        mc.mcProfiler.endSection();
        post(ElementType.ARMOR);
    }

    protected void renderPortal(int width, int height, float partialTicks) {
        if (pre(ElementType.PORTAL)) return;

        float prev = EntityPlayerSP.mcc$get$prevTimeInPortal(mcc$player());
        float f1 = prev + (EntityPlayerSP.mcc$get$timeInPortal(mcc$player()) - prev) * partialTicks;

        if (f1 > 0.0F) func_130015_b(f1, width, height);

        post(ElementType.PORTAL);
    }

    protected void renderAir(int width, int height) {
        if (pre(ElementType.AIR)) return;
        mc.mcProfiler.startSection("air");
        GL11.glEnable(3042);
        int left = width / 2 + 91;
        int top = height - right_height;

        if (mcc$player().isInsideOfMaterial(Material.water)) {
            int air = mcc$player().getAir();
            int full = MathHelper.ceiling_double_int((air - 2) * 10.0D / 300.0D);
            int partial = MathHelper.ceiling_double_int(air * 10.0D / 300.0D) - full;

            for (int i = 0; i < full + partial; ++i) {
                drawTexturedModalRect(left - i * 8 - 9, top, i < full ? 16 : 25, 18, 9, 9);
            }
            right_height += 10;
        }

        GL11.glDisable(3042);
        mc.mcProfiler.endSection();
        post(ElementType.AIR);
    }

    public void renderHealth(int width, int height) {
        bind(icons);
        if (pre(ElementType.HEALTH)) return;
        mc.mcProfiler.startSection("health");
        GL11.glEnable(3042);

        EntityClientPlayerMP player = mcc$player();
        boolean highlight = Entity.mcc$get$hurtResistantTime(player) / 3 % 2 == 1;
        if (Entity.mcc$get$hurtResistantTime(player) < 10) highlight = false;

        var attrMaxHealth = player.getEntityAttribute(SharedMonsterAttributes.maxHealth);
        int health = MathHelper.ceiling_float_int(player.getHealth());
        int healthLast = MathHelper.ceiling_float_int(EntityLivingBase.mcc$get$prevHealth(player));
        float healthMax = (float) attrMaxHealth.getAttributeValue();
        float absorb = player.getAbsorptionAmount();

        int healthRows = MathHelper.ceiling_float_int((healthMax + absorb) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (healthRows - 2), 3);

        rand.setSeed(GuiIngame.mcc$get$updateCounter(this) * 312871);

        int left = width / 2 - 91;
        int top = height - left_height;
        left_height += healthRows * rowHeight;
        if (rowHeight != 10) left_height += 10 - rowHeight;

        int regen = -1;
        if (player.isPotionActive(Potion.regeneration)) regen = GuiIngame.mcc$get$updateCounter(this) % 25;

        final int TOP = 9 * (Minecraft.mcc$get$theWorld(mc).getWorldInfo().isHardcoreModeEnabled() ? 5 : 0);
        final int BACKGROUND = highlight ? 25 : 16;
        int MARGIN = 16;
        if (player.isPotionActive(Potion.poison)) MARGIN += 36;
        else if (player.isPotionActive(Potion.wither)) MARGIN += 72;
        float absorbRemaining = absorb;

        for (int i = MathHelper.ceiling_float_int((healthMax + absorb) / 2.0F) - 1; i >= 0; --i) {
            int row = MathHelper.ceiling_float_int((float) (i + 1) / 10.0F) - 1;
            int x = left + i % 10 * 8;
            int y = top - row * rowHeight;

            if (health <= 4) y += rand.nextInt(2);
            if (i == regen) y -= 2;

            drawTexturedModalRect(x, y, BACKGROUND, TOP, 9, 9);

            if (highlight) {
                if (i * 2 + 1 < healthLast) drawTexturedModalRect(x, y, MARGIN + 54, TOP, 9, 9);
                else if (i * 2 + 1 == healthLast) drawTexturedModalRect(x, y, MARGIN + 63, TOP, 9, 9);
            }

            if (absorbRemaining > 0.0F) {
                if (absorbRemaining == absorb && absorb % 2.0F == 1.0F) drawTexturedModalRect(x, y, MARGIN + 153, TOP, 9, 9);
                else drawTexturedModalRect(x, y, MARGIN + 144, TOP, 9, 9);
                absorbRemaining -= 2.0F;
            } else {
                if (i * 2 + 1 < health) drawTexturedModalRect(x, y, MARGIN + 36, TOP, 9, 9);
                else if (i * 2 + 1 == health) drawTexturedModalRect(x, y, MARGIN + 45, TOP, 9, 9);
            }
        }

        GL11.glDisable(3042);
        mc.mcProfiler.endSection();
        post(ElementType.HEALTH);
    }

    public void renderFood(int width, int height) {
        if (pre(ElementType.FOOD)) return;
        mc.mcProfiler.startSection("food");

        GL11.glEnable(3042);
        int left = width / 2 + 91;
        int top = height - right_height;
        right_height += 10;

        FoodStats stats = mcc$player().getFoodStats();
        int level = stats.getFoodLevel();

        for (int i = 0; i < 10; ++i) {
            int idx = i * 2 + 1;
            int x = left - i * 8 - 9;
            int y = top;
            int icon = 16;
            int background = 0;

            if (mcc$player().isPotionActive(Potion.hunger)) {
                icon += 36;
                background = 13;
            }

            if (mcc$player().getFoodStats().getSaturationLevel() <= 0.0F && GuiIngame.mcc$get$updateCounter(this) % (level * 3 + 1) == 0) {
                y = top + (rand.nextInt(3) - 1);
            }

            drawTexturedModalRect(x, y, 16 + background * 9, 27, 9, 9);

            if (idx < level) drawTexturedModalRect(x, y, icon + 36, 27, 9, 9);
            else if (idx == level) drawTexturedModalRect(x, y, icon + 45, 27, 9, 9);
        }

        GL11.glDisable(3042);
        mc.mcProfiler.endSection();
        post(ElementType.FOOD);
    }

    protected void renderSleepFade(int width, int height) {
        if (mcc$player().getSleepTimer() > 0) {
            mc.mcProfiler.startSection("sleep");
            GL11.glDisable(2929); // GL_DEPTH_TEST
            GL11.glDisable(3008);
            int sleepTime = mcc$player().getSleepTimer();
            float opacity = (float) sleepTime / 100.0F;
            if (opacity > 1.0F) opacity = 1.0F - (float) (sleepTime - 100) / 10.0F;
            int color = (int) (220.0F * opacity) << 24 | 1052704;
            drawRect(0, 0, width, height, color);
            GL11.glEnable(3008);
            GL11.glEnable(2929);
            mc.mcProfiler.endSection();
        }
    }

    protected void renderExperience(int width, int height) {
        bind(icons);
        if (pre(ElementType.EXPERIENCE)) return;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);

        if (mc.playerController.gameIsSurvivalOrAdventure()) {
            mc.mcProfiler.startSection("expBar");
            int cap = mcc$player().xpBarCap();
            int left = width / 2 - 91;

            if (cap > 0) {
                int barWidth = 182;
                int filled = (int) (EntityPlayer.mcc$get$experience(mcc$player()) * (float) (barWidth + 1));
                int top = height - 32 + 3;
                drawTexturedModalRect(left, top, 0, 64, barWidth, 5);
                if (filled > 0) drawTexturedModalRect(left, top, 0, 69, filled, 5);
            }
            mc.mcProfiler.endSection();

            if (mc.playerController.gameIsSurvivalOrAdventure() && EntityPlayer.mcc$get$experienceLevel(mcc$player()) > 0) {
                mc.mcProfiler.startSection("expLevel");
                int color = 8453920;
                String text = "" + EntityPlayer.mcc$get$experienceLevel(mcc$player());
                int x = (width - fontrenderer.getStringWidth(text)) / 2;
                int y = height - 31 - 4;
                fontrenderer.drawString(text, x + 1, y, 0);
                fontrenderer.drawString(text, x - 1, y, 0);
                fontrenderer.drawString(text, x, y + 1, 0);
                fontrenderer.drawString(text, x, y - 1, 0);
                fontrenderer.drawString(text, x, y, color);
                mc.mcProfiler.endSection();
            }
        }
        GL11.glEnable(3042);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        post(ElementType.EXPERIENCE);
    }

    protected void renderJumpBar(int width, int height) {
        bind(icons);
        if (pre(ElementType.JUMPBAR)) return;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);

        mc.mcProfiler.startSection("jumpBar");
        float charge = mcc$player().getHorseJumpPower();
        final int barWidth = 182;
        int x = width / 2 - 91;
        int filled = (int) (charge * 183.0F);
        int top = height - 32 + 3;

        drawTexturedModalRect(x, top, 0, 84, barWidth, 5);
        if (filled > 0) drawTexturedModalRect(x, top, 0, 89, filled, 5);

        GL11.glEnable(3042);
        mc.mcProfiler.endSection();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        post(ElementType.JUMPBAR);
    }

    protected void renderToolHightlight(int width, int height) {
        if (!legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$heldItemTooltips(Minecraft.mcc$get$gameSettings(mc))) return;
        mc.mcProfiler.startSection("toolHighlight");

        int ticks = GuiIngame.mcc$get$remainingHighlightTicks(this);
        ItemStack stack = GuiIngame.mcc$get$highlightingItemStack(this);
        if (ticks > 0 && stack != null) {
            String name = stack.getDisplayName();

            int opacity = (int) ((float) ticks * 256.0F / 10.0F);
            if (opacity > 255) opacity = 255;

            if (opacity > 0) {
                int y = height - 59;
                if (!mc.playerController.shouldDrawHUD()) y += 14;

                GL11.glPushMatrix();
                GL11.glEnable(3042);
                OpenGlHelper.glBlendFunc(770, 771, 1, 0);
                FontRenderer font = stack.getItem().getFontRenderer(stack);
                if (font != null) {
                    int x = (width - font.getStringWidth(name)) / 2;
                    font.drawStringWithShadow(name, x, y, WHITE | opacity << 24);
                } else {
                    int x = (width - fontrenderer.getStringWidth(name)) / 2;
                    fontrenderer.drawStringWithShadow(name, x, y, WHITE | opacity << 24);
                }
                GL11.glDisable(3042);
                GL11.glPopMatrix();
            }
        }

        mc.mcProfiler.endSection();
    }

    protected void renderHUDText(int width, int height) {
        mc.mcProfiler.startSection("forgeHudText");
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        ArrayList<String> left = new ArrayList<>();
        ArrayList<String> right = new ArrayList<>();

        if (mc.isDemo()) {
            long time = Minecraft.mcc$get$theWorld(mc).getTotalWorldTime();
            if (time >= 120500L) {
                right.add(I18n.format("demo.demoExpired"));
            } else {
                right.add(I18n.format("demo.remainingTime", StringUtils.ticksToElapsedTime((int) (120500L - time))));
            }
        }

        if (legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$showDebugInfo(Minecraft.mcc$get$gameSettings(mc))
                && !pre(ElementType.DEBUG)) {
            mc.mcProfiler.startSection("debug");
            GL11.glPushMatrix();
            mcc$debugLines(left, right);
            GL11.glPopMatrix();
            mc.mcProfiler.endSection();
            post(ElementType.DEBUG);
        }

        // posted every frame, with or without the debug screen
        RenderGameOverlayEvent.Text event = new RenderGameOverlayEvent.Text(eventParent, left, right);
        if (!HudEvents1710.fireDirect(event)) {
            for (int x = 0; x < left.size(); x++) {
                String msg = left.get(x);
                if (msg == null) continue;
                fontrenderer.drawStringWithShadow(msg, 2, 2 + x * 10, WHITE);
            }
            for (int x = 0; x < right.size(); x++) {
                String msg = right.get(x);
                if (msg == null) continue;
                int w = fontrenderer.getStringWidth(msg);
                fontrenderer.drawStringWithShadow(msg, width - w - 10, 2 + x * 10, WHITE);
            }
        }

        mc.mcProfiler.endSection();
        post(ElementType.TEXT);
    }

    /** The lines renderHUDText built inline while the debug screen was open. */
    private void mcc$debugLines(List<String> left, List<String> right) {
        var world = Minecraft.mcc$get$theWorld(mc);
        EntityClientPlayerMP player = mcc$player();
        left.add("Minecraft 1.7.10 (" + Minecraft.mcc$get$debug(mc) + ")");
        left.add(mc.debugInfoRenders());
        left.add(mc.getEntityDebug());
        left.add(mc.debugInfoEntities());
        left.add(mc.getWorldProviderName());
        left.add(null);

        long max = Runtime.getRuntime().maxMemory();
        long total = Runtime.getRuntime().totalMemory();
        long free = Runtime.getRuntime().freeMemory();
        long used = total - free;
        right.add("Used memory: " + used * 100L / max + "% (" + used / 1024L / 1024L + "MB) of " + max / 1024L / 1024L + "MB");
        right.add("Allocated memory: " + total * 100L / max + "% (" + total / 1024L / 1024L + "MB)");

        int x = MathHelper.floor_double(Entity.mcc$get$posX(player));
        int y = MathHelper.floor_double(Entity.mcc$get$posY(player));
        int z = MathHelper.floor_double(Entity.mcc$get$posZ(player));
        float yaw = Entity.mcc$get$rotationYaw(player);
        int heading = MathHelper.floor_double((double) (Entity.mcc$get$rotationYaw(player) * 4.0F / 360.0F) + 0.5D) & 3;

        left.add(String.format("x: %.5f (%d) // c: %d (%d)", Entity.mcc$get$posX(player), x, x >> 4, x & 15));
        left.add(String.format("y: %.3f (feet pos, %.3f eyes pos)", Entity.mcc$get$boundingBox(player).minY, Entity.mcc$get$posY(player)));
        left.add(String.format("z: %.5f (%d) // c: %d (%d)", Entity.mcc$get$posZ(player), z, z >> 4, z & 15));
        left.add(String.format("f: %d (%s) / %f", heading, Direction.directions[heading], MathHelper.wrapAngleTo180_float(yaw)));

        if (world != null && world.blockExists(x, y, z)) {
            Chunk chunk = world.getChunkFromBlockCoords(x, z);
            left.add(String.format("lc: %d b: %s bl: %d sl: %d rl: %d", chunk.getTopFilledSegment() + 15,
                    chunk.getBiomeGenForWorldCoords(x & 15, z & 15, world.getWorldChunkManager()).biomeName,
                    chunk.getSavedLightValue(EnumSkyBlock.Block, x & 15, y, z & 15),
                    chunk.getSavedLightValue(EnumSkyBlock.Sky, x & 15, y, z & 15),
                    chunk.getBlockLightValue(x & 15, y, z & 15, 0)));
        } else {
            left.add(null);
        }

        left.add(String.format("ws: %.3f, fs: %.3f, g: %b, fl: %d", player.capabilities.getWalkSpeed(), player.capabilities.getFlySpeed(),
                Entity.mcc$get$onGround(player), world.getHeightValue(x, z)));
        if (mc.entityRenderer != null && mc.entityRenderer.isShaderActive()) {
            left.add(String.format("shader: %s", mc.entityRenderer.getShaderGroup().getShaderGroupName()));
        }
        right.add(null);
        for (String brand : FMLCommonHandler.instance().getBrandings(false)) right.add(brand);
    }

    protected void renderRecordOverlay(int width, int height, float partialTicks) {
        int upFor = GuiIngame.mcc$get$recordPlayingUpFor(this);
        if (upFor > 0) {
            mc.mcProfiler.startSection("overlayMessage");
            float hue = (float) upFor - partialTicks;
            int opacity = (int) (hue * 256.0F / 20.0F);
            if (opacity > 255) opacity = 255;

            if (opacity > 0) {
                String message = GuiIngame.mcc$get$recordPlaying(this);
                GL11.glPushMatrix();
                GL11.glTranslatef((float) (width / 2), (float) (height - 48), 0.0F);
                GL11.glEnable(3042);
                OpenGlHelper.glBlendFunc(770, 771, 1, 0);
                int color = GuiIngame.mcc$get$recordIsPlaying(this) ? java.awt.Color.HSBtoRGB(hue / 50.0F, 0.7F, 0.6F) & WHITE : WHITE;
                fontrenderer.drawString(message, -fontrenderer.getStringWidth(message) / 2, -4, color | opacity << 24);
                GL11.glDisable(3042);
                GL11.glPopMatrix();
            }

            mc.mcProfiler.endSection();
        }
    }

    protected void renderChat(int width, int height) {
        mc.mcProfiler.startSection("chat");

        RenderGameOverlayEvent.Chat event = new RenderGameOverlayEvent.Chat(eventParent, 0, height - 48);
        if (HudEvents1710.fireDirect(event)) return; // the original left the profiler section open here too

        GL11.glPushMatrix();
        GL11.glTranslatef((float) event.posX, (float) event.posY, 0.0F);
        getChatGUI().drawChat(GuiIngame.mcc$get$updateCounter(this));
        GL11.glPopMatrix();

        post(ElementType.CHAT);
        mc.mcProfiler.endSection();
    }

    protected void renderPlayerList(int width, int height) {
        Scoreboard board = Minecraft.mcc$get$theWorld(mc).getScoreboard();
        ScoreObjective objective = board == null ? null : board.getObjectiveInDisplaySlot(0);
        NetHandlerPlayClient handler = mcc$player().sendQueue;

        if (Minecraft.mcc$get$gameSettings(mc).keyBindPlayerList.getIsKeyPressed()
                && (!mc.isIntegratedServerRunning() || NetHandlerPlayClient.mcc$get$playerInfoList(handler).size() > 1 || objective != null)) {
            if (pre(ElementType.PLAYER_LIST)) return;
            mc.mcProfiler.startSection("playerList");
            List<?> players = NetHandlerPlayClient.mcc$get$playerInfoList(handler);
            int maxPlayers = NetHandlerPlayClient.mcc$get$currentServerMaxPlayers(handler);
            int rows = maxPlayers;
            int columns = 1;

            for (columns = 1; rows > 20; rows = (maxPlayers + columns - 1) / columns) columns++;

            int columnWidth = 300 / columns;
            if (columnWidth > 150) columnWidth = 150;

            int left = (width - columns * columnWidth) / 2;
            int border = 10;
            drawRect(left - 1, border - 1, left + columnWidth * columns, border + 9 * rows, Integer.MIN_VALUE);

            for (int i = 0; i < maxPlayers; ++i) {
                int xPos = left + i % columns * columnWidth;
                int yPos = border + i / columns * 9;
                drawRect(xPos, yPos, xPos + columnWidth - 1, yPos + 8, 553648127);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glEnable(3008);

                if (i < players.size()) {
                    GuiPlayerInfo player = (GuiPlayerInfo) players.get(i);
                    ScorePlayerTeam team = Minecraft.mcc$get$theWorld(mc).getScoreboard().getPlayersTeam(player.name);
                    String displayName = ScorePlayerTeam.formatPlayerName(team, player.name);
                    fontrenderer.drawStringWithShadow(displayName, xPos, yPos, 16777215);

                    if (objective != null) {
                        int endX = xPos + fontrenderer.getStringWidth(displayName) + 5;
                        int maxX = xPos + columnWidth - 12 - 5;

                        if (maxX - endX > 5) {
                            var score = objective.getScoreboard().getValueFromObjective(player.name, objective);
                            String points = EnumChatFormatting.YELLOW + "" + score.getScorePoints();
                            fontrenderer.drawStringWithShadow(points, maxX - fontrenderer.getStringWidth(points), yPos, 16777215);
                        }
                    }

                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    mc.getTextureManager().bindTexture(icons);
                    int pingIndex = 4;
                    int ping = player.responseTime;
                    if (ping < 0) pingIndex = 5;
                    else if (ping < 150) pingIndex = 0;
                    else if (ping < 300) pingIndex = 1;
                    else if (ping < 600) pingIndex = 2;
                    else if (ping < 1000) pingIndex = 3;

                    zLevel += 100.0F;
                    drawTexturedModalRect(xPos + columnWidth - 12, yPos, 0, 176 + pingIndex * 8, 10, 8);
                    zLevel -= 100.0F;
                }
            }
            post(ElementType.PLAYER_LIST);
        }
        // the original ends no profiler section here
    }

    protected void renderHealthMount(int width, int height) {
        Entity mounted = Entity.mcc$get$ridingEntity(mcc$player());
        if (!(mounted instanceof EntityLivingBase)) return;

        bind(icons);
        if (pre(ElementType.HEALTHMOUNT)) return;

        int leftAlign = width / 2 + 91;

        mc.mcProfiler.endStartSection("mountHealth");
        GL11.glEnable(3042);
        EntityLivingBase mount = (EntityLivingBase) mounted;
        int health = (int) Math.ceil(mount.getHealth());
        float healthMax = mount.getMaxHealth();
        int hearts = (int) (healthMax + 0.5F) / 2;
        if (hearts > 30) hearts = 30;

        final int MARGIN = 52;
        final int BACKGROUND = MARGIN;
        final int HALF = 97;
        final int FULL = 88;

        for (int heart = 0; hearts > 0; heart += 20) {
            int top = height - right_height;
            int rowCount = Math.min(hearts, 10);
            hearts -= rowCount;

            for (int i = 0; i < rowCount; ++i) {
                int x = leftAlign - i * 8 - 9;
                drawTexturedModalRect(x, top, BACKGROUND, 9, 9, 9);

                if (i * 2 + 1 + heart < health) drawTexturedModalRect(x, top, FULL, 9, 9, 9);
                else if (i * 2 + 1 + heart == health) drawTexturedModalRect(x, top, HALF, 9, 9, 9);
            }
            right_height += 10;
        }
        GL11.glDisable(3042);
        post(ElementType.HEALTHMOUNT);
    }

    private boolean pre(ElementType type) {
        return HudEvents1710.fireDirect(new RenderGameOverlayEvent.Pre(eventParent, type));
    }

    private void post(ElementType type) {
        HudEvents1710.fireDirect(new RenderGameOverlayEvent.Post(eventParent, type));
    }

    private void bind(ResourceLocation texture) {
        mc.getTextureManager().bindTexture(texture);
    }
}
