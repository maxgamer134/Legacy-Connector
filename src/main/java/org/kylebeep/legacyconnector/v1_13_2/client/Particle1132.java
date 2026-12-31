package org.kylebeep.legacyconnector.v1_13_2.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Particles1144;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * 1.13.2's {@code Particle}, the parent of a mod's own particle classes (loader: {@code Particle1132Pass}). It was a whole particle: it drew its sprite, or
 * a cell of one sheet of particles, and said with a number which of the engine's lists it belongs to. 1.14 moved the drawing to classes below it and
 * made the list an abstract render type, so a mod's class had none and the game crashed at the particle. The members 1.14 dropped have their 1.13 ids.
 * Read from the 1.12.2 client's particle and particle engine (1.13.2 has the same members) and from 1.14.4's.
 */
public abstract class Particle1132 extends TextureSheetParticle {
    private static final int SHEET_ROW = 16;

    /** {@code particleTextureIndexX/Y}: the cell of the sheet a particle without a sprite of its own draws. */
    public int field_94054_b;
    public int field_94055_c;
    /** {@code particleTextureJitterX/Y}. */
    public float field_70548_b;
    public float field_70549_c;
    /** {@code particleScale}, ten times 1.14's size, which has its name now: a mod's class means this one. */
    public float quadSize;

    private VertexConsumer consumer;
    private Camera camera;
    private int shownCell = -1;

    /** The mods' classes hand on the level their own constructors take, 1.13's {@code World}. */
    protected Particle1132(Level level, double x, double y, double z) {
        super((ClientLevel) level, x, y, z);
        old();
    }

    public Particle1132(Level level, double x, double y, double z, double xd, double yd, double zd) {
        super((ClientLevel) level, x, y, z, xd, yd, zd);
        old();
    }

    private void old() {
        quadSize = super.quadSize * 10.0F;
        field_70548_b = random.nextFloat() * 3.0F;
        field_70549_c = random.nextFloat() * 3.0F;
    }

    /** {@code getFXLayer}: 0 the sheet of particles, 1 the block atlas, 3 the particle draws by itself. */
    public int func_70537_b() {
        return 0;
    }

    /** {@code shouldDisableDepth}: drawn without writing depth. */
    public boolean func_187111_c() {
        return false;
    }

    /** {@code setParticleTexture}. */
    public void func_187117_a(TextureAtlasSprite texture) {
        shownCell = -1;
        setSprite(texture);
    }

    /** {@code setParticleTextureIndex}. */
    public void func_70536_a(int index) {
        field_94054_b = index % SHEET_ROW;
        field_94055_c = index / SHEET_ROW;
    }

    /** {@code nextTextureIndexX}. */
    public void func_94053_h() {
        field_94054_b++;
    }

    /** {@code getRedColorF}. */
    public float func_70534_d() {
        return rCol;
    }

    /** {@code getGreenColorF}. */
    public float func_70542_f() {
        return gCol;
    }

    /** {@code getBlueColorF}. */
    public float func_70535_g() {
        return bCol;
    }

    @Override
    public Particle scale(float factor) {
        setSize(0.2F * factor, 0.2F * factor);
        quadSize *= factor;
        return this;
    }

    @Override
    public float getQuadSize(float partialTicks) {
        return 0.1F * quadSize;
    }

    /** The old engine drew every particle; what a mod's own {@code renderParticle} draws may be larger than its sprite. */
    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        return AABB.INFINITE;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return renderType(func_70537_b(), func_187111_c());
    }

    static ParticleRenderType renderType(int layer, boolean noDepth) {
        return switch (layer) {
            case 1 -> noDepth ? BLOCKS_NO_DEPTH : ParticleRenderType.TERRAIN_SHEET;
            case 3 -> ParticleRenderType.CUSTOM;
            default -> noDepth ? SHEET_NO_DEPTH : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        };
    }

    /** The engine's call: the mod's {@code renderParticle}, with the five numbers of the camera's rotation the old engine computed. */
    @Override
    public void render(VertexConsumer to, Camera from, float partialTicks) {
        consumer = to;
        camera = from;
        float yaw = from.getYRot() * Mth.DEG_TO_RAD, pitch = from.getXRot() * Mth.DEG_TO_RAD;
        float x = Mth.cos(yaw), z = Mth.sin(yaw);
        try {
            render(Particles1144.wrap(to), from.getEntity(), partialTicks, x, Mth.cos(pitch), z, -z * Mth.sin(pitch), x * Mth.sin(pitch));
        } finally {
            consumer = null;
            camera = null;
        }
    }

    /** {@code renderParticle}: the sprite, or the cell of the sheet, turned to the camera. */
    public void render(CompatBufferBuilder builder, Entity viewer, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY,
            float rotationXZ) {
        if (consumer == null) return;   // a mod draws one outside the engine: there is no camera to turn it to
        if (sprite == null || shownCell >= 0) {
            if (func_70537_b() == 1) return;   // the block atlas without a sprite: 1.13 drew whatever was in that corner
            int cell = field_94055_c * SHEET_ROW + field_94054_b;
            if (cell != shownCell || sprite == null) {
                sprite = sheet(cellName(cell));
                shownCell = cell;
            }
            if (sprite == null) return;
        }
        super.render(Particles1144.target(builder, consumer), camera, partialTicks);
    }

    private static TextureAtlasSprite sheet(String name) {
        return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas atlas
                ? atlas.getSprite(ResourceLocation.withDefaultNamespace(name)) : null;
    }

    /**
     * The picture that was in this cell of {@code particles.png}: 1.14 cut the sheet into files; found by comparing the pictures of both versions. Pictures
     * 1.14 did not keep (or cut otherwise, such as the pieces of larger ones) are the first cell, the plain dot.
     */
    static String cellName(int cell) {
        int row = cell / SHEET_ROW, column = cell % SHEET_ROW;
        if (cell >= 225 && cell <= 250) return "sga_" + (char) ('a' + cell - 225);
        if (column < 8) {
            switch (row) {
                case 0: return "generic_" + column;
                case 8: return "effect_" + column;
                case 9: return "spell_" + column;
                case 10: return "spark_" + column;
                case 11: return "glitter_" + column;
                default: break;
            }
        }
        return switch (cell) {
            case 16, 19 -> "splash_0";
            case 20 -> "splash_1";
            case 21 -> "splash_2";
            case 22 -> "splash_3";
            case 32 -> "bubble";
            case 48 -> "flame";
            case 49 -> "lava";
            case 64 -> "note";
            case 65 -> "critical_hit";
            case 66 -> "enchanted_hit";
            case 67 -> "damage";
            case 80 -> "heart";
            case 81 -> "angry";
            case 82 -> "glint";
            case 112 -> "drip_hang";
            case 113 -> "drip_fall";
            default -> "generic_0";
        };
    }

    private static final ParticleRenderType SHEET_NO_DEPTH = noDepth(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT);
    private static final ParticleRenderType BLOCKS_NO_DEPTH = noDepth(ParticleRenderType.TERRAIN_SHEET);

    /** The game's type, without writing depth. */
    private static ParticleRenderType noDepth(ParticleRenderType type) {
        return new ParticleRenderType() {
            @Override
            public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
                BufferBuilder builder = type.begin(tesselator, textures);
                RenderSystem.depthMask(false);
                org.kylebeep.legacyconnector.client.FaintParticles.begun(); // 1.13's limit, as for those that write depth
                return builder;
            }

            @Override
            public String toString() {
                return type + "_NO_DEPTH_1132";
            }
        };
    }
}
