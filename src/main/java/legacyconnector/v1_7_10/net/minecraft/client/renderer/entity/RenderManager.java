package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;

public class RenderManager {
    public static RenderManager instance = new RenderManager();
    public static double renderPosX;
    public static double renderPosY;
    public static double renderPosZ;
    public TextureManager renderEngine = TextureManager.INSTANCE;
    public FontRenderer fontRenderer = FontRenderer.INSTANCE;
    public World worldObj;
    public float playerViewY;
    public float playerViewX;
    public double viewerPosX;
    public double viewerPosY;
    public double viewerPosZ;

    public legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase livingPlayer;
    public legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings options;
    public legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer itemRenderer = new legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer();
    /** Legacy entity class -> renderer (RenderingRegistry.registerEntityRenderingHandler). */
    public final java.util.Map<Class<?>, Render> entityRenderMap = new RenderMap();

    /**
     * The renderer map. Mods read 1.7.10's vanilla renderers straight out of it (ChromatiCraft swaps the slime's model): a vanilla entity class absent from it
     * answers a legacy renderer built on first read, and one that goes through the map, or takes something out, finds them all. Lookups for drawing
     * ({@link #mcc$drawing}) only see what mods registered, so vanilla entities keep their modern rendering until a mod puts a renderer of its own in the
     * place of one ({@link #mcc$replacement}), in whichever way it changes the map.
     */
    private static final class RenderMap extends java.util.concurrent.ConcurrentHashMap<Class<?>, Render> {
        private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
        /** The layer's own renderers of the vanilla classes, as far as they were asked for. */
        private final java.util.Map<Class<?>, Render> vanilla = new java.util.concurrent.ConcurrentHashMap<>();
        /** Every vanilla class is in the map itself: one missing from now on was taken out. */
        private volatile boolean filled;
        private boolean filling;

        /** What a mod put there; the layer's own renderer of a vanilla class counts as none. */
        Render registered(Class<?> cls) {
            Render r = super.get(cls);
            return r == null || r == vanilla.get(cls) ? null : r;
        }

        /** Whether 1.7.10's class walk ended at this class, with the game's renderer. */
        boolean ofGame(Class<?> cls) {
            return VANILLA.containsKey(cls) && (!filled || super.get(cls) != null);
        }

        /** The renderer 1.7.10's constructor put into the map for a class, or null. */
        private Render made(Class<?> cls) {
            // 1.7.10's map held RenderPlayer for EntityPlayer; OpenBlocks swaps it for its own renderer at init
            if (cls == PLAYER) return vanilla.computeIfAbsent(cls, c -> RenderManager.instance.mcc$playerRenderer());
            java.util.function.Supplier<Render> factory = VANILLA.get(cls);
            return factory == null ? null : vanilla.computeIfAbsent(cls, c -> {
                Render made = factory.get();
                made.setRenderManager(RenderManager.instance);
                return made;
            });
        }

        /** Every renderer 1.7.10's constructor put into the map, before a mod goes through it; what a mod put there already stays. */
        private synchronized void fill() {
            if (filled || filling) return;
            filling = true;
            for (Class<?> cls : VANILLA.keySet()) fill(cls);
            fill(PLAYER);
            filled = true;
        }

        private void fill(Class<?> cls) {
            try {
                super.putIfAbsent(cls, made(cls));
            } catch (RuntimeException | LinkageError e) {
                com.mojang.logging.LogUtils.getLogger().warn("No 1.7.10 renderer for {}", cls.getName(), e);
            }
        }

        /** The renderers mods registered, for the layer's own rounds. */
        java.util.Collection<Render> own() {
            java.util.List<Render> out = new java.util.ArrayList<>();
            super.forEach((cls, render) -> {
                if (render != vanilla.get(cls)) out.add(render);
            });
            return out;
        }

        /** The renderer of a class changed: for one of the game's own, its entities are drawn by the map's from now on. */
        private static void stored(Class<?> cls) {
            if (VANILLA.containsKey(cls) && net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) org.kylebeep.legacyconnector.v1_7_10.client.VanillaOverrides1710.registered(cls);
        }

        @Override
        public Render get(Object key) {
            Render r = super.get(key);
            return r != null || filled || !(key instanceof Class<?> cls) ? r : made(cls);
        }

        @Override
        public Render put(Class<?> cls, Render renderer) {
            if (renderer == null) return remove(cls); // a HashMap took it, and the class walk went past it
            Render before = get(cls);
            super.put(cls, renderer);
            if (before != renderer) stored(cls);
            return before;
        }

        @Override
        public Render remove(Object key) {
            fill();
            Render before = super.remove(key);
            if (before != null) stored((Class<?>) key);
            return before;
        }

        @Override public boolean remove(Object key, Object value) {
            boolean there = value != null && value.equals(get(key));
            if (there) remove(key);
            return there;
        }

        @Override public Render putIfAbsent(Class<?> cls, Render renderer) {
            Render before = get(cls);
            if (before == null) put(cls, renderer);
            return before;
        }

        @Override public void putAll(java.util.Map<? extends Class<?>, ? extends Render> all) { all.forEach(this::put); }
        @Override public Render replace(Class<?> cls, Render renderer) { return get(cls) == null ? null : put(cls, renderer); }

        @Override public boolean replace(Class<?> cls, Render before, Render renderer) {
            boolean there = before != null && before.equals(get(cls));
            if (there) put(cls, renderer);
            return there;
        }

        @Override public void replaceAll(java.util.function.BiFunction<? super Class<?>, ? super Render, ? extends Render> by) {
            fill();
            super.forEach((cls, renderer) -> put(cls, by.apply(cls, renderer)));
        }

        @Override public Render compute(Class<?> cls, java.util.function.BiFunction<? super Class<?>, ? super Render, ? extends Render> by) {
            Render renderer = by.apply(cls, get(cls));
            put(cls, renderer);
            return renderer;
        }

        @Override public Render computeIfPresent(Class<?> cls, java.util.function.BiFunction<? super Class<?>, ? super Render, ? extends Render> by) {
            return get(cls) == null ? null : compute(cls, by);
        }

        @Override public Render computeIfAbsent(Class<?> cls, java.util.function.Function<? super Class<?>, ? extends Render> by) {
            Render before = get(cls);
            return before != null ? before : compute(cls, (c, none) -> by.apply(c));
        }

        @Override public Render merge(Class<?> cls, Render renderer, java.util.function.BiFunction<? super Render, ? super Render, ? extends Render> by) {
            return compute(cls, (c, before) -> before == null ? renderer : by.apply(before, renderer));
        }

        @Override public void clear() {
            fill();
            for (Class<?> cls : java.util.List.copyOf(super.keySet())) remove(cls);
        }

        // an entry's setValue goes through put, and what an iterator takes out is missing from the filled map
        @Override public java.util.Set<java.util.Map.Entry<Class<?>, Render>> entrySet() { fill(); return super.entrySet(); }
        @Override public KeySetView<Class<?>, Render> keySet() { fill(); return super.keySet(); }
        @Override public java.util.Collection<Render> values() { fill(); return super.values(); }
        @Override public void forEach(java.util.function.BiConsumer<? super Class<?>, ? super Render> with) { fill(); super.forEach(with); }
        @Override public boolean containsKey(Object key) { return get(key) != null; }
        @Override public boolean containsValue(Object value) { fill(); return super.containsValue(value); }
        @Override public int size() { fill(); return super.size(); }
        @Override public boolean isEmpty() { fill(); return super.isEmpty(); }
    }

    private static final java.util.Map<Class<?>, java.util.function.Supplier<Render>> VANILLA = java.util.Map.ofEntries(
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class, RenderItem::getInstance),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime.class,
                    () -> new RenderSlime(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSlime(16), new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSlime(0), 0.25F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig.class,
                    () -> new RenderPig(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelPig(), new legacyconnector.v1_7_10.net.minecraft.client.model.ModelPig(0.5F), 0.7F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep.class,
                    () -> new RenderSheep(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSheep2(), new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSheep1(), 0.7F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow.class,
                    () -> new RenderCow(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelCow(), 0.7F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf.class,
                    () -> new RenderWolf(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelWolf(), new legacyconnector.v1_7_10.net.minecraft.client.model.ModelWolf(), 0.5F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken.class,
                    () -> new RenderChicken(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelChicken(), 0.3F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse.class,
                    () -> new RenderHorse(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelHorse(), 0.75F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot.class,
                    () -> new RenderOcelot(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelOcelot(), 0.4F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySilverfish.class, RenderSilverfish::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider.class, RenderSpider::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper.class, RenderCreeper::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager.class, RenderVillager::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class, RenderZombie::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat.class, RenderBat::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither.class, RenderWither::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat.class, RenderBoat::new),
            // a mod item drawing an ender crystal reads the renderer from here (the crystal item of a magic mod)
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal.class, () -> {
                return new legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderEnderCrystal();
            }),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart.class, RenderMinecart::new),
            // the rest of 1.7.10's table, so no vanilla class reads back null
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCaveSpider.class, RenderCaveSpider::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityPigZombie.class, RenderZombie::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton.class, RenderSkeleton::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman.class, RenderEnderman::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze.class, RenderBlaze::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast.class, RenderGhast::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch.class, RenderWitch::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem.class, RenderIronGolem::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman.class, RenderSnowMan::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMagmaCube.class, RenderMagmaCube::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGiantZombie.class,
                    () -> new RenderGiantZombie(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelZombie(), 0.5F, 6.0F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.class, RenderDragon::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid.class,
                    () -> new RenderSquid(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSquid(), 0.7F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityMooshroom.class,
                    () -> new RenderMooshroom(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelCow(), 0.7F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb.class, RenderXPOrb::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting.class, RenderPainting::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame.class, legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderItemFrame::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.EntityLeashKnot.class, RenderLeashKnot::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed.class, RenderTNTPrimed::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock.class, RenderFallingBlock::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt.class, RenderLightningBolt::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook.class, RenderFish::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow.class, RenderArrow::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull.class, legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderWitherSkull::new),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball.class, () -> new RenderFireball(2.0F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball.class, () -> new RenderFireball(0.5F)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySnowball.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.snowball)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityEgg.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.egg)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 16384)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderPearl.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.ender_pearl)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderEye.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.ender_eye)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityExpBottle.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.experience_bottle)),
            java.util.Map.entry(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFireworkRocket.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.fireworks)));

    /** The block atlas asks every renderer for its icons, after the blocks' and before the items'. */
    public void updateIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        for (Render render : ((RenderMap) entityRenderMap).own()) {
            try {
                render.updateIcons(register);
            } catch (RuntimeException | LinkageError e) {
                com.mojang.logging.LogUtils.getLogger().warn("updateIcons failed for {}", render, e);
            }
        }
    }

    public FontRenderer getFontRenderer() {
        return fontRenderer;
    }

    /** The entity under the crosshair when the view was cached. */
    public legacyconnector.v1_7_10.net.minecraft.entity.Entity field_147941_i;

    /**
     * Caches the view for the frame: world, viewer, its interpolated look (turned around in the front third-person view)
     * and position. The layer refreshes these from the modern camera itself before legacy renderers run.
     */
    public void cacheActiveRenderInfo(World world, TextureManager textures, FontRenderer font, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity pointed, legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings settings, float partialTicks) {
        this.worldObj = world;
        this.renderEngine = textures;
        this.options = settings;
        this.livingPlayer = viewer;
        this.field_147941_i = pointed;
        this.fontRenderer = font;
        var m = viewer == null ? null : viewer.mcc$entity;
        if (m == null) return;
        this.playerViewY = net.minecraft.util.Mth.lerp(partialTicks, m.yRotO, m.getYRot());
        this.playerViewX = net.minecraft.util.Mth.lerp(partialTicks, m.xRotO, m.getXRot());
        if (net.minecraft.client.Minecraft.getInstance().options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT) this.playerViewY += 180.0F;
        this.viewerPosX = net.minecraft.util.Mth.lerp(partialTicks, m.xOld, m.getX());
        this.viewerPosY = net.minecraft.util.Mth.lerp(partialTicks, m.yOld, m.getY());
        this.viewerPosZ = net.minecraft.util.Mth.lerp(partialTicks, m.zOld, m.getZ());
    }

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> instance.mcc$forgetWorld());
    }

    /** The world was left: until the next frame in a world nothing of it is held. */
    private void mcc$forgetWorld() {
        worldObj = null;
        livingPlayer = null;
        field_147941_i = null;
    }

    /** The renderer a mod registered for exactly this class, or null. */
    public Render registeredRenderer(Class<?> cls) {
        return ((RenderMap) entityRenderMap).registered(cls);
    }

    /**
     * The renderer a mod put in the place of the game's own for entities of this class (1.7.10's class walk: the closest superclass in the map, where each
     * vanilla class stands with its own). Null when the walk ends at the game's, or at a stock renderer, which shows what the game's shows.
     */
    public Render mcc$replacement(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            Render r = registeredRenderer(c);
            if (r != null) return r.mcc$stock() ? null : r;
            if (((RenderMap) entityRenderMap).ofGame(c)) return null;
        }
        return null;
    }

    /** What 1.7.10 mapped the class to, for mods that take its model or texture; for a mob of the game that is not how the layer draws it ({@link #mcc$drawing}). */
    public Render getEntityClassRenderObject(Class<?> cls) {
        Render r = mcc$classRenderer(cls);
        return r == RenderModernEntity.INSTANCE ? mcc$orLiving(cls, r) : r;
    }

    private Render mcc$orLiving(Class<?> cls, Render otherwise) {
        Class<?> vanilla = mcc$vanillaClass(cls);
        return vanilla != null && entityRenderMap.get(vanilla) instanceof RendererLivingEntity living ? living : otherwise;
    }

    /** The renderer of a legacy entity class (the closest registered superclass). */
    private Render mcc$classRenderer(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            Render r = ((RenderMap) entityRenderMap).registered(c);
            if (r != null) {
                if (c != cls) entityRenderMap.put(cls, r);
                return r;
            }
            if (((RenderMap) entityRenderMap).ofGame(c)) break; // it had a renderer of its own in the map, whatever a mod registered for a class above it
        }
        // 1.7.10 mapped EntityPlayer to RenderPlayer: mods fetch it to draw the first-person arm (Thaumcraft's Thaumometer)
        if (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class.isAssignableFrom(cls)) return mcc$playerRenderer();
        // vanilla's own: dropped items (pedestals and altars draw their item as an EntityItem), then anything with a modern entity
        if (legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class.isAssignableFrom(cls)) return RenderItem.getInstance();
        if (legacyconnector.v1_7_10.net.minecraft.entity.Entity.class.isAssignableFrom(cls)) return RenderModernEntity.INSTANCE;
        return null;
    }

    private RenderPlayer mcc$playerRenderer;

    /** The one player renderer (also what RenderPlayerEvent carries). */
    public synchronized RenderPlayer mcc$playerRenderer() {
        if (mcc$playerRenderer == null) mcc$playerRenderer = new RenderPlayer();
        return mcc$playerRenderer;
    }

    public Render getEntityRenderObject(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        Render r = mcc$drawing(entity);
        return r == RenderModernEntity.INSTANCE ? mcc$orLiving(entity.getClass(), r) : r;
    }

    /** The renderer an entity is drawn with: the modern one for an entity of the game no mod registered a renderer for. */
    public Render mcc$drawing(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (entity == null) return null;
        Render r = mcc$classRenderer(entity.getClass());
        // a painting with no modern one behind it (made without a world only to draw it): the port of 1.7.10's renderer draws it
        if (r == RenderModernEntity.INSTANCE && entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting && RenderPainting.mcc$drawsItself(entity)) {
            return entityRenderMap.get(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting.class);
        }
        // a hosted legacy projectile without a renderer of its own (a mod's subclass, or the vanilla class a client builds for an
        // unregistered one) draws with its vanilla superclass's 1.7.10 renderer, as 1.7.10's class walk found it; views of modern
        // entities keep their modern renderer
        if (r == RenderModernEntity.INSTANCE && entity.mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) {
            if (mcc$spawnedAsItself(entity.getClass())) return mcc$box();
            Render projectile = mcc$projectileRenderer(entity.getClass());
            if (projectile != null) return projectile;
            // a class the mod never registered was not sent to clients at all in 1.7.10: nothing of it is drawn, only its particles
            if (mcc$plainThrowable(entity.getClass()) && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.isFallback(entity.mcc$entity.getType())) return mcc$box();
            // so does a mod's mob that extends a vanilla one: the class walk found the vanilla renderer, which draws the skin the mob names
            Class<?> vanilla = mcc$vanillaClass(entity.getClass());
            Render own = vanilla == null ? null : entityRenderMap.get(vanilla);
            if (own != null) return own;
        }
        return r;
    }

    /** The closest superclass (or the class itself) 1.7.10 mapped a renderer of its own for; null for the player and classes it had none for. */
    public static Class<?> mcc$vanillaClass(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) if (VANILLA.containsKey(c)) return c;
        return null;
    }

    private RenderEntity mcc$box;

    private synchronized RenderEntity mcc$box() {
        if (mcc$box == null) {
            mcc$box = new RenderEntity();
            mcc$box.setRenderManager(this);
        }
        return mcc$box;
    }

    /**
     * Whether a class is a mod's fireball directly on {@code EntityFireball} that came to clients as itself: one of {@code registerModEntity}, whose spawn
     * FML sent. With no renderer 1.7.10 reached {@code Entity}'s, the white box, as for a throwable. Any other (one known to {@code EntityList} only, or one
     * that asked for the game's own spawn packets) came as spawn object 63, the large fireball, and looks like that.
     */
    private static boolean mcc$spawnedAsItself(Class<?> cls) {
        Class<?> c = cls;
        while (c != null && !c.getName().startsWith("legacyconnector.")) c = c.getSuperclass();
        if (c != legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball.class) return false;
        var registered = legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.instance().lookupModSpawn(cls, false);
        return registered != null && !registered.usesVanillaSpawning();
    }

    /**
     * Whether a class is a mod's projectile directly on {@code EntityThrowable}: with no renderer registered 1.7.10 reached
     * {@code Entity}'s, the white box (a mod's thrown letter is meant to look like that).
     */
    private static boolean mcc$plainThrowable(Class<?> cls) {
        Class<?> c = cls;
        while (c != null && !c.getName().startsWith("legacyconnector.")) c = c.getSuperclass();
        return c == legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable.class;
    }

    /** 1.7.10's renderers of the vanilla projectiles and block-like entities, by class (created on first use): what a hosted entity without a renderer of its own is drawn with. */
    private static final java.util.Map<Class<?>, java.util.function.Supplier<Render>> PROJECTILES = new java.util.HashMap<>(java.util.Map.of(
            legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed.class, RenderTNTPrimed::new,
            legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal.class, legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderEnderCrystal::new,
            legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock.class, RenderFallingBlock::new,
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball.class, () -> new RenderFireball(2.0F),
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball.class, () -> new RenderFireball(0.5F),
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow.class, RenderArrow::new,
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySnowball.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.snowball),
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityEgg.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.egg),
            legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion.class,
                    () -> new RenderSnowball(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 16384)));
    static {
        // 1.7.10 sent any other fireball the server tracked to clients as the large one (spawn object 63), and a skull as a skull (66)
        PROJECTILES.put(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball.class, () -> new RenderFireball(2.0F));
        PROJECTILES.put(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull.class,
                legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderWitherSkull::new);
    }
    private static final java.util.Map<Class<?>, java.util.Optional<Render>> PROJECTILE_BY_CLASS = new java.util.concurrent.ConcurrentHashMap<>();

    static Render mcc$projectileRenderer(Class<?> cls) {
        return PROJECTILE_BY_CLASS.computeIfAbsent(cls, k -> {
            for (Class<?> c = k; c != null && c != Object.class; c = c.getSuperclass()) {
                java.util.function.Supplier<Render> factory = PROJECTILES.get(c);
                if (factory != null) {
                    Render r = factory.get();
                    r.setRenderManager(instance);
                    return java.util.Optional.of(r);
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }

    public boolean renderEntityWithPosYaw(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        Render r = mcc$drawing(entity);
        if (r == null) return false;
        r.doRender(entity, x, y, z, yaw, partialTicks);
        Render.mcc$shadowAndFire(r, entity, x, y, z, yaw, partialTicks);
        return true;
    }

    /**
     * Draws the entity where it is, relative to the camera as 1.7.10 did (interpolated position minus {@code renderPos}). Mods draw the
     * parts of a multipart entity this way (Twilight Forest's Naga body segments), which are no world entities of their own.
     */
    public boolean renderEntitySimple(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, float partialTicks) {
        return renderEntityStatic(entity, partialTicks, false);
    }

    /** The same: in the light of its place, and without moving when it has not ticked yet. */
    public boolean renderEntityStatic(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, float partialTicks, boolean hideDebugBox) {
        if (entity == null) return false;
        if (legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$ticksExisted(entity) == 0) {
            legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$lastTickPosX(entity, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(entity));
            legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$lastTickPosY(entity, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity));
            legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$lastTickPosZ(entity, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(entity));
        }
        int light = entity.isBurning() ? 15728880 : entity.getBrightnessForRender(partialTicks);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        double x = lerp(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosX(entity), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(entity), partialTicks) - renderPosX;
        double y = lerp(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(entity), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity), partialTicks) - renderPosY;
        double z = lerp(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosZ(entity), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(entity), partialTicks) - renderPosZ;
        float yaw = (float) lerp(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevRotationYaw(entity), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(entity), partialTicks);
        return renderEntityWithPosYaw(entity, x, y, z, yaw, partialTicks);
    }

    /** Draws the entity at a position ({@code hideDebugBox}: the hitbox overlay is not drawn by the layer anyway). */
    public boolean doRenderEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double x, double y, double z, float yaw, float partialTicks, boolean hideDebugBox) {
        return renderEntityWithPosYaw(entity, x, y, z, yaw, partialTicks);
    }

    private static double lerp(double from, double to, float t) {
        return from + (to - from) * t;
    }

    // Members125 batch 2

    /** 1.2.5's form (no pointed entity: it came with 1.3's debug view). */
    public void cacheActiveRenderInfo(World world, TextureManager textures, FontRenderer font, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer,
            legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings settings, float partialTicks) {
        cacheActiveRenderInfo(world, textures, font, viewer, null, settings, partialTicks);
    }

    /** The square of the distance to the viewer. */
    public double getDistanceToCamera(double x, double y, double z) {
        double dx = x - viewerPosX, dy = y - viewerPosY, dz = z - viewerPosZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** The world whose entities are drawn from now on. */
    public void set(World world) {
        this.worldObj = world;
    }
}
