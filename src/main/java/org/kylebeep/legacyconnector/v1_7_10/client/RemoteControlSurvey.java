package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.kylebeep.legacyconnector.core.client.MissingTextures;
import org.kylebeep.legacyconnector.core.client.TranslatedRenderGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The remote control's {@code survey} command: every living entity type, or every block with a block entity renderer, of the installed mods is put
 * in front of the camera one after the other, and the picture is compared with the one without it. A type that changes nothing is invisible; a
 * translated renderer that throws, a spawn that fails, errors logged meanwhile and textures that are not there are named too. {@code survey-<kind>.png}
 * is the contact sheet. For blocks, the models of all the mods' blocks are searched for the missing texture as well, with a renderer or without.
 *
 * <pre>survey entities|blocks [mods=a,b] [only=ns:id,...] [skip=ns:id,...] [known=STATUS@ns:id,...] [max=n]</pre>
 *
 * <p>Names come from the game's registries, so it works for mods of every lane. Each type is written to the log as it is done ({@code [survey]}),
 * so a run that dies still says where.</p>
 */
final class RemoteControlSurvey {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Survey");
    private static final Set<String> NOT_MODS = Set.of("minecraft", "neoforge", "forge", "c", "legacyconnector");
    /** Low enough for a flier that keeps itself under a height of its own (Ice and Fire holds a Stymphalian bird at 80), high above a flat world. */
    private static final int FLOOR = 70;
    private static final int CHANGED = 30;
    private static final int THUMB_W = 160, THUMB_H = 105, COLUMNS = 8;

    private static int frames;
    private static boolean counting;

    private final boolean blocks;
    private final List<Identifier> ids = new ArrayList<>();
    private final File out;

    private final List<BufferedImage> thumbs = new ArrayList<>();
    private final SurveyFindings findings = new SurveyFindings();
    private final List<Identifier> models = new ArrayList<>();
    /** Missing textures asked for while nothing stood on the stage (the hand, the sky): not the type's. */
    private Set<String> before = Set.of();
    private final List<String> errors = new ArrayList<>();
    private AbstractAppender appender;

    private int index = -1;
    private int phase;
    private int ticks;
    private int framesAt;
    private int tested;
    private int notDrawnByRenderer;
    private int[] empty;
    private Entity entity;
    private Object renderer;
    private boolean oldHideGui;
    private boolean waitedLonger;

    RemoteControlSurvey(String[] args, File out) {
        this.out = out;
        if (args.length == 0 || !args[0].equals("entities") && !args[0].equals("blocks"))
            throw new IllegalArgumentException("survey entities|blocks [mods=a,b] [only=ns:id] [skip=ns:id] [known=STATUS@ns:id] [max=n]");
        blocks = args[0].equals("blocks");
        Set<String> mods = new HashSet<>(), only = new HashSet<>(), skip = new HashSet<>();
        int max = Integer.MAX_VALUE;
        for (int i = 1; i < args.length; i++) {
            String[] kv = args[i].split("=", 2);
            List<String> values = Arrays.asList((kv.length > 1 ? kv[1] : "").split(","));
            switch (kv[0]) {
                case "mods" -> mods.addAll(values);
                case "only" -> only.addAll(values);
                case "skip" -> skip.addAll(values);
                case "known" -> findings.known(values);
                case "max" -> max = Integer.parseInt(kv[1]);
                default -> throw new IllegalArgumentException("survey: unknown option " + args[i]);
            }
        }
        var registry = blocks ? BuiltInRegistries.BLOCK : BuiltInRegistries.ENTITY_TYPE;
        for (Identifier id : registry.keySet().stream().sorted().toList()) {
            if (NOT_MODS.contains(id.getNamespace()) || !mods.isEmpty() && !mods.contains(id.getNamespace())) continue;
            if (!only.isEmpty() && !only.contains(id.toString()) || skip.contains(id.toString())) continue;
            if (blocks) models.add(id);
            if (blocks && !BuiltInRegistries.BLOCK.getValue(id).defaultBlockState().hasBlockEntity()) continue;
            ids.add(id);
        }
        if (ids.size() > max) ids.subList(max, ids.size()).clear();
    }

    /** One client tick; the command's answer once every type is done, else null. */
    String tick(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || mc.player == null) return "error: survey needs a single player world";
        if (index < 0) {
            start(mc, server);
            next();
            return null;
        }
        if (index >= ids.size()) return finish(mc);
        ticks++;
        // blocks rebuild their chunk section off thread; a software renderer runs several ticks per frame, so frames are counted too
        if (ticks < (blocks ? 16 : 10) || frames - framesAt < (blocks ? 8 : 4)) return null;
        Identifier id = ids.get(index);
        try {
            step(mc, server, id);
        } catch (Throwable t) {
            LOG.error("[survey] {} could not be surveyed", id, t);
            findings.add(id, "SURVEY-FAILED", t.getClass().getSimpleName());
            TranslatedRenderGuard.suppressed = null;
            next();
        }
        return null;
    }

    private void step(Minecraft mc, MinecraftServer server, Identifier id) throws Exception {
        ServerLevel level = server.overworld();
        BlockPos at = new BlockPos(0, FLOOR, 3);
        switch (phase) {
            case 0 -> { // clear the stage, place the camera for this type
                Throwable[] failed = new Throwable[1];
                server.executeBlocking(() -> {
                    clear(level, server);
                    float width = 1, height = 1;
                    entity = null;
                    if (!blocks) {
                        try {
                            entity = BuiltInRegistries.ENTITY_TYPE.getValue(id).create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                        } catch (Throwable t) {
                            failed[0] = t;
                        }
                        if (entity instanceof LivingEntity) {
                            width = entity.getBbWidth();
                            height = entity.getBbHeight();
                        }
                    }
                    camera(level, server, width, height);
                });
                if (failed[0] != null) {
                    LOG.error("[survey] {} could not be created", id, failed[0]);
                    findings.add(id, "SPAWN-FAILED", failed[0].getClass().getSimpleName());
                    next();
                } else if (!blocks && entity == null) {
                    LOG.warn("[survey] {} could not be created: the type made nothing", id);
                    findings.add(id, "NOT-CREATED", "");
                    next();
                } else if (!blocks && !(entity instanceof LivingEntity)) {
                    LOG.info("[survey] {} is not a living entity ({}), left out", id, entity.getClass().getName()); // projectiles and the like
                    next();
                } else {
                    MissingTextures.watch();
                    advance();
                }
            }
            case 1 -> { // the picture without it, then put it there
                errors.clear();
                empty = pixels(mc, null);
                before = MissingTextures.take();
                Throwable[] failed = new Throwable[1];
                server.executeBlocking(() -> {
                    try {
                        if (blocks) level.setBlock(at, BuiltInRegistries.BLOCK.getValue(id).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        else spawn(level);
                    } catch (Throwable t) {
                        failed[0] = t;
                    }
                });
                if (failed[0] != null) {
                    LOG.error("[survey] {} could not be placed", id, failed[0]);
                    findings.add(id, "SPAWN-FAILED", failed[0].getClass().getSimpleName());
                    next();
                } else {
                    advance();
                }
            }
            case 2 -> { // compare
                renderer = null;
                if (blocks) {
                    var be = mc.level.getBlockEntity(at);
                    renderer = be == null ? null : mc.getBlockEntityRenderDispatcher().getRenderer(be);
                    if (renderer == null) {
                        next(); // not a block a renderer draws
                        return;
                    }
                } else {
                    Entity client = mc.level.getEntity(entity.getId());
                    if (client != null) renderer = mc.getEntityRenderDispatcher().getRenderer(client);
                }
                BufferedImage[] thumb = new BufferedImage[1];
                int[] shot = pixels(mc, thumb);
                int changed = changed(empty, shot);
                // a mob that rises from the ground or fades in as it appears is looked at again a few seconds later
                if (!blocks && !waitedLonger && changed(empty, shot, 6) < CHANGED && !entity.isRemoved()) {
                    waitedLonger = true;
                    ticks = -50;
                    framesAt = frames;
                    return;
                }
                tested++;
                String status = "OK";
                if (renderer != null && TranslatedRenderGuard.failed(renderer.getClass())) status = "THREW";
                else if (!blocks && entity.isRemoved()) status = "GONE";
                // barely there (a mob that fades in the dark, a faint particle cloud): named in the log, not a finding
                else if (changed < CHANGED && changed(empty, shot, 6) >= CHANGED) status = "FAINT";
                else if (changed < CHANGED) status = "INVISIBLE";
                Set<String> missing = MissingTextures.take();
                missing.removeAll(before);
                thumbs.add(label(thumb[0], id, status.equals("OK") && !missing.isEmpty() ? "MISSING-TEXTURE" : status));
                if (status.equals("INVISIBLE") && !blocks) {
                    Entity seen = mc.level.getEntity(entity.getId());
                    if (seen != null) LOG.info("[survey] {} on the client: box {} (camera at {}), invisible={}, age={}", id, seen.getBoundingBox(),
                            mc.player.getEyePosition(), seen.isInvisible(), seen.tickCount);
                }
                record(id, status, changed, missing);
                if (blocks && status.equals("OK")) {
                    empty = shot;
                    TranslatedRenderGuard.suppressed = renderer;
                    advance();
                } else {
                    next();
                }
            }
            default -> { // the same block without its renderer: whether the renderer draws anything at all (a note, not a finding)
                if (changed(empty, pixels(mc, null)) == 0) {
                    notDrawnByRenderer++;
                    LOG.info("[survey] {} renderer {} adds nothing to the block's model", id, renderer.getClass().getName());
                }
                TranslatedRenderGuard.suppressed = null;
                next();
            }
        }
    }

    private void record(Identifier id, String status, int changed, Set<String> missing) {
        String error = errors.isEmpty() ? "" : " error: " + errors.get(0);
        LOG.info("[survey] {} {} changed={} renderer={}{}{}", id, status, changed, renderer == null ? "none" : renderer.getClass().getName(), error,
                missing.isEmpty() ? "" : " missing textures: " + missing);
        if (!status.equals("OK") && !status.equals("FAINT")) findings.add(id, status, "");
        else if (!errors.isEmpty()) findings.add(id, "ERRORS", "");
        if (!missing.isEmpty()) findings.add(id, "MISSING-TEXTURE", String.join(", ", missing));
    }

    /** The models of all the mods' blocks: a face with the missing texture is a finding, also on a block no renderer draws. */
    private void searchModels() {
        for (Identifier id : models) {
            try {
                BlockState state = MissingTextures.inModel(BuiltInRegistries.BLOCK.getValue(id), 512);
                if (state == null) continue;
                LOG.info("[survey] {} MISSING-TEXTURE on a face of the model of {}", id, state);
                findings.add(id, "MISSING-TEXTURE", "model");
            } catch (RuntimeException | LinkageError e) { // a model that wants more than its state
                LOG.info("[survey] the model of {} could not be searched: {}", id, e.toString());
            }
        }
    }

    private void spawn(ServerLevel level) {
        entity.snapTo(0.5, FLOOR, 0.5 + distance(entity.getBbWidth(), entity.getBbHeight()), 150.0F, 0.0F);
        if (entity instanceof Mob mob) {
            try {
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.COMMAND, null);
            } catch (Throwable t) {
                LOG.error("[survey] finalizeSpawn of {} failed", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()), t);
            }
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        LivingEntity living = (LivingEntity) entity;
        living.setYBodyRot(150.0F);
        living.setYHeadRot(150.0F);
        entity.setSilent(true);
        entity.setInvulnerable(true);
        entity.setNoGravity(true);
        level.addFreshEntity(entity);
    }

    private static double distance(float width, float height) {
        return Math.min(48.0, Math.max(3.0, 1.6 * Math.max(width, height) + 2.0));
    }

    private void camera(ServerLevel level, MinecraftServer server, float width, float height) {
        double d = distance(width, height);
        double middle = FLOOR + Math.min(height, 24.0F) / 2.0;
        double feet = Math.max(FLOOR, middle - 0.6);
        float pitch = (float) Math.toDegrees(Math.atan2(feet + 1.62 - middle, d));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(level, 0.5, feet, 0.5, 0.0F, pitch);
        }
    }

    /** Removes everything but the player and lays the stage again. */
    private static void clear(ServerLevel level, MinecraftServer server) {
        List<Entity> gone = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (!(e instanceof ServerPlayer)) gone.add(e);
        });
        gone.forEach(Entity::discard);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(-3, FLOOR - 1, -1, 3, FLOOR + 4, 7)) {
            BlockState want = pos.getY() < FLOOR ? floor : air;
            if (level.getBlockState(pos) != want) level.setBlock(pos.immutable(), want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private void start(Minecraft mc, MinecraftServer server) {
        index = 0;
        if (!counting) {
            counting = true;
            NeoForge.EVENT_BUS.addListener((Consumer<RenderFrameEvent.Post>) e -> frames++);
        }
        server.executeBlocking(() -> {
            ServerLevel level = server.overworld();
            var rules = org.kylebeep.legacyconnector.core.OldRules.of(level);
            rules.getRule(GameRules.SPAWN_MOBS).set(false, server);
            rules.getRule(GameRules.ADVANCE_TIME).set(false, server);
            rules.getRule(GameRules.ADVANCE_WEATHER).set(false, server);
            rules.getRule(GameRules.SEND_COMMAND_FEEDBACK).set(false, server);
            server.setDifficulty(Difficulty.NORMAL, true);
            level.setDayTime(18000); // no sunburn: an invisible mob on fire would pass
            level.setWeatherParameters(1_000_000, 0, false, false);
            for (BlockPos pos : BlockPos.betweenClosed(-32, FLOOR - 1, -8, 32, FLOOR - 1, 64))
                level.setBlock(pos.immutable(), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.getInventory().clearContent();
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
            }
        });
        oldHideGui = mc.options.hideGui;
        mc.options.hideGui = true;
        mc.options.entityShadows().set(false);
        mc.options.bobView().set(false);
        mc.options.cloudStatus().set(CloudStatus.OFF);
        mc.options.particles().set(ParticleStatus.MINIMAL);
        appender = new AbstractAppender("legacyconnector-survey", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (event.getLevel().isMoreSpecificThan(Level.ERROR) && !event.getLoggerName().endsWith("/Survey") && errors.size() < 5) {
                    String thrown = event.getThrown() == null ? "" : " " + event.getThrown();
                    errors.add(event.getMessage().getFormattedMessage() + thrown);
                }
            }
        };
        appender.start();
        ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(appender);
    }

    private String finish(Minecraft mc) {
        TranslatedRenderGuard.suppressed = null;
        MissingTextures.stop();
        if (blocks) searchModels();
        ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).removeAppender(appender);
        appender.stop();
        mc.options.hideGui = oldHideGui;
        String kind = blocks ? "blocks" : "entities";
        writeSheet(new File(out, "survey-" + kind + ".png"));
        String summary = "SURVEY " + kind + ": " + tested + " tested of " + ids.size() + ", " + findings.size() + " findings"
                + (blocks ? ", " + notDrawnByRenderer + " renderers adding nothing" : "") + (blocks ? ", " + models.size() + " models searched" : "") + findings.text();
        LOG.info("[survey] {}", summary);
        return (findings.isEmpty() ? "" : "error: ") + summary;
    }

    private void next() {
        waitedLonger = false;
        index++;
        phase = 0;
        ticks = 0;
        framesAt = frames;
    }

    private void advance() {
        phase++;
        ticks = 0;
        framesAt = frames;
    }

    /** The picture's pixels; with {@code thumb}, also the middle of the picture scaled down. */
    private static int[] pixels(Minecraft mc, BufferedImage[] thumb) {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight();
            int[] all = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) all[y * w + x] = image.getPixelABGR(x, y);
            if (thumb != null) {
                thumb[0] = new BufferedImage(THUMB_W, THUMB_H, BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < THUMB_H; y++) {
                    for (int x = 0; x < THUMB_W; x++) {
                        int p = all[(h / 8 + y * (h * 3 / 4) / THUMB_H) * w + w / 5 + x * (w * 3 / 5) / THUMB_W];
                        thumb[0].setRGB(x, y, (p & 255) << 16 | p & 0xFF00 | p >> 16 & 255); // the image is ABGR
                    }
                }
            }
            return all;
        }
    }

    private static int changed(int[] a, int[] b) {
        return changed(a, b, 40);
    }

    /** The pixels whose colour differs by more than {@code least} (summed over the channels). */
    private static int changed(int[] a, int[] b, int least) {
        if (a.length != b.length) return a.length;
        int n = 0;
        for (int i = 0; i < a.length; i++) {
            int p = a[i], q = b[i];
            if (p != q && Math.abs((p & 255) - (q & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p >> 16 & 255) - (q >> 16 & 255)) > least) n++;
        }
        return n;
    }

    private static BufferedImage label(BufferedImage thumb, Identifier id, String status) {
        try {
            Graphics2D g = thumb.createGraphics();
            if (!status.equals("OK")) {
                g.setColor(Color.RED);
                for (int i = 0; i < 3; i++) g.drawRect(i, i, THUMB_W - 1 - 2 * i, THUMB_H - 1 - 2 * i);
            }
            g.setColor(Color.BLACK);
            g.fillRect(0, THUMB_H - 13, THUMB_W, 13);
            g.setColor(status.equals("OK") ? Color.WHITE : Color.RED);
            g.drawString((status.equals("OK") ? "" : status + " ") + id, 2, THUMB_H - 3);
            g.dispose();
        } catch (Throwable t) { // no fonts on this machine: the log names every type in the sheet's order
            LOG.warn("[survey] no label on the contact sheet: {}", t.toString());
        }
        return thumb;
    }

    private void writeSheet(File file) {
        if (thumbs.isEmpty()) return;
        int rows = (thumbs.size() + COLUMNS - 1) / COLUMNS;
        BufferedImage sheet = new BufferedImage(COLUMNS * (THUMB_W + 2), rows * (THUMB_H + 2), BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < thumbs.size(); i++)
            sheet.getRaster().setRect(i % COLUMNS * (THUMB_W + 2), i / COLUMNS * (THUMB_H + 2), thumbs.get(i).getRaster());
        try {
            ImageIO.write(sheet, "png", file);
        } catch (Exception e) {
            LOG.error("[survey] the contact sheet could not be written", e);
        }
    }
}
