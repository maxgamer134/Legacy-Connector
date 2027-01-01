package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

public class RenderBiped extends RenderLiving {
    protected ModelBiped modelBipedMain;
    protected float field_77070_b;
    protected ModelBiped field_82425_h;
    protected ModelBiped modelArmourChestplate;

    public RenderBiped(ModelBiped model, float shadowSize) {
        this(model, shadowSize, 1.0F);
    }

    public RenderBiped(ModelBiped model, float shadowSize, float scale) {
        super(model, shadowSize);
        this.modelBipedMain = model;
        this.field_77070_b = scale;
        func_82421_b();
    }

    /** Moves the origin down to the hand for a held tool (the offset the arm model's rotation point sits at). */
    protected void func_82422_c() {
        GL11.glTranslatef(0.0F, 0.1875F, 0.0F);
    }

    protected void func_82421_b() {
        modelArmourChestplate = new ModelBiped(1.0F);
        field_82425_h = new ModelBiped(0.5F);
    }

    private static final ResourceLocation STEVE = new ResourceLocation("textures/entity/player/wide/steve.png");

    /** Biped renderers (and mod subclasses) choose the texture per living entity. */
    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity) {
        return STEVE;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving l ? getEntityTexture(l) : STEVE;
    }

    @Override
    protected void preRenderCallback(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (field_77070_b != 1.0F) RenderContext.scale(field_77070_b, field_77070_b, field_77070_b);
    }

    /** 1.7.10's armour texture prefixes by {@code ItemArmor.renderIndex}; FML appends those of mods. */
    public static String[] bipedArmorFilenamePrefix = {"leather", "chainmail", "iron", "diamond", "gold"};
    private static final java.util.Map<String, ResourceLocation> field_110859_k = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Forge: the texture of worn armour for a slot (0 helmet .. 3 boots) and layer type (null, or "overlay" for dyed
     * leather): the item's own {@code getArmorTexture}, else vanilla's file for its render index.
     */
    public static ResourceLocation getArmorResource(Entity entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int slot, String type) {
        var item = stack == null ? null : stack.getItem();
        int index = item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor ? armor.renderIndex : 2;
        String prefix = index >= 0 && index < bipedArmorFilenamePrefix.length ? bipedArmorFilenamePrefix[index]
                : legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$armourPrefix(index);
        // for every piece of every wearer in every frame: no String.format
        String custom = item == null ? null : item.getArmorTexture(stack, entity, slot, type);
        String own = custom == null && item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor
                ? org.kylebeep.legacyconnector.v1_7_10.client.OwnArmorNames.own(armor) : null;
        String path = custom != null ? custom : own != null ? "/armor/" + own + (slot == 2 ? "_2" : "_1") + (type == null ? "" : "_b") + ".png"
                : "textures/models/armor/" + prefix + (slot == 2 ? "_layer_2" : "_layer_1") + (type == null ? "" : "_" + type) + ".png";
        return field_110859_k.computeIfAbsent(path, ResourceLocation::new);
    }

    /** 1.7.10's own armour texture, without the item's say (Forge deprecated it for {@link #getArmorResource}). */
    @Deprecated
    public static ResourceLocation func_110857_a(legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor, int slot) {
        return func_110858_a(armor, slot, null);
    }

    @Deprecated
    public static ResourceLocation func_110858_a(legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor, int slot, String type) {
        int index = armor.renderIndex < 0 || armor.renderIndex >= bipedArmorFilenamePrefix.length ? 2 : armor.renderIndex; // as getArmorResource
        String path = String.format("textures/models/armor/%s_layer_%d%s.png", bipedArmorFilenamePrefix[index], slot == 2 ? 2 : 1,
                type == null ? "" : String.format("_%s", type));
        return field_110859_k.computeIfAbsent(path, ResourceLocation::new);
    }

    /** Vanilla's armour pass order: 0 helmet, 1 chestplate, 2 leggings, 3 boots (equipment slots 4..1). */
    @Override
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass, float partialTicks) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living ? shouldRenderPass(living, pass, partialTicks)
                : mcc$armorPass(entity, pass);
    }

    /**
     * 1.7.10's {@code RenderBiped.doRender}: the models learn what the entity holds and whether it sneaks before they are posed
     * (a held item raises the arm: {@code heldItemRight}, which mods' pose code such as two-handed sabers reads), and the flags are
     * cleared afterwards. A sneaking mob is drawn 0.125 lower, as 1.7.10 did (a coremod hook may scale that:
     * {@code CoremodSites.Client.BIPED_SNEAK_OFFSET}).
     */
    @Override
    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        func_82420_a(entity, entity.getHeldItem());
        if (entity.isSneaking()) y -= org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.bipedSneakOffset(entity);
        try {
            super.doRender(entity, x, y, z, yaw, partialTicks);
        } finally {
            ModelBiped[] models = {modelBipedMain, modelArmourChestplate, field_82425_h};
            for (ModelBiped m : models) {
                if (m == null) continue;
                m.aimedBow = false;
                m.isSneak = false;
                m.heldItemRight = 0;
            }
        }
    }

    /** 1.7.10's {@code RenderBiped.func_82420_a}: the held-item and sneak flags of the main and armour models. */
    protected void func_82420_a(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        int held = stack != null ? 1 : 0;
        boolean sneak = entity.isSneaking();
        ModelBiped[] models = {modelBipedMain, modelArmourChestplate, field_82425_h};
        for (ModelBiped m : models) {
            if (m == null) continue;
            m.heldItemRight = held;
            m.isSneak = sneak;
        }
    }

    /** 1.7.10's {@code RenderBiped.shouldRenderPass}: the armour pass, which mods' renderers override and call. */
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, int pass, float partialTicks) {
        return mcc$armorPass(entity, pass);
    }

    private int mcc$armorPass(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = entity.getEquipmentInSlot(4 - pass);
        if (stack == null || !(stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor)) return -1;
        ModelBiped model = pass == 2 ? field_82425_h : modelArmourChestplate;
        if (model == null) return -1;
        bindTexture(getArmorResource(entity, stack, pass, null));
        model.bipedHead.showModel = pass == 0;
        model.bipedHeadwear.showModel = pass == 0;
        model.bipedBody.showModel = pass == 1 || pass == 2;
        model.bipedRightArm.showModel = pass == 1;
        model.bipedLeftArm.showModel = pass == 1;
        model.bipedRightLeg.showModel = pass == 2 || pass == 3;
        model.bipedLeftLeg.showModel = pass == 2 || pass == 3;
        model.heldItemRight = modelBipedMain.heldItemRight;
        model.heldItemLeft = modelBipedMain.heldItemLeft;
        model.isSneak = modelBipedMain.isSneak;
        model.aimedBow = modelBipedMain.aimedBow;
        // Forge: the item's own armour model replaces the vanilla one (robe hoods and flaps), as on players
        ModelBiped own = armor.getArmorModel(entity, stack, pass);
        if (own != null) {
            own.heldItemRight = modelBipedMain.heldItemRight;
            own.heldItemLeft = modelBipedMain.heldItemLeft;
            own.isSneak = modelBipedMain.isSneak;
            own.aimedBow = modelBipedMain.aimedBow;
            model = own;
        }
        model.onGround = modelBipedMain.onGround;
        model.isRiding = modelBipedMain.isRiding;
        model.isChild = modelBipedMain.isChild;
        setRenderPassModel(model);
        // Forge: any armour with a colour, not only leather. 16: func_82408_c and a second layer, 15: the glint (RendererLivingEntity reads both)
        int color = armor.getColor(stack);
        if (color != -1) {
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            return stack.isItemEnchanted() ? 31 : 16;
        }
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
        return stack.isItemEnchanted() ? 15 : 1;
    }

    /** 1.7.10's second layer of coloured armour: the overlay texture, uncoloured. */
    protected void func_82408_c(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, int pass, float partialTicks) {
        mcc$armorOverlay(entity, pass);
    }

    @Override
    protected void func_82408_c(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living) func_82408_c(living, pass, partialTicks);
        else mcc$armorOverlay(entity, pass);
    }

    private void mcc$armorOverlay(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = entity.getEquipmentInSlot(4 - pass);
        if (stack == null || !(stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor)) return;
        bindTexture(getArmorResource(entity, stack, pass, "overlay"));
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
    }

    @Override
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living) renderEquippedItems(living, partialTicks);
    }

    /**
     * What the biped wears on its head that is not armour (a mob head, or a block or item such as a pumpkin) and the held
     * item; mods' biped renderers override this and call it. Mob heads are drawn by the skull renderer, other head items and
     * the held item by the modern item renderer.
     */
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, float partialTicks) {
        mcc$renderHeadItem(modelBipedMain, entity);
        if (modelBipedMain != null) mcc$renderHeldItem(entity, modelBipedMain.bipedRightArm, this);
    }

    /** 1.7.10 drew a block or a mob head on the head; any other item there that is no armour stayed unseen. */
    public static boolean mcc$worn(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock || item != null && item == legacyconnector.v1_7_10.net.minecraft.init.Items.skull;
    }

    /** The head item of a biped drawn with {@code model} (also the player renderer's, {@link RenderPlayer#renderEquippedItems}). */
    static void mcc$renderHeadItem(ModelBiped modelBipedMain, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack head = entity.getEquipmentInSlot(4);
        var pose = RenderContext.pose();
        if (modelBipedMain == null || head == null || pose == null || !mcc$worn(head.getItem())) return;
        RenderContext.push();
        try {
            modelBipedMain.bipedHead.postRender(0.0625F);
            if (head.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.skull) {
                RenderContext.scale(1.0625F, -1.0625F, -1.0625F);
                com.mojang.authlib.GameProfile profile = null;
                var tag = head.getTagCompound();
                if (tag != null && tag.hasKey("SkullOwner", 10)) {
                    profile = legacyconnector.v1_7_10.net.minecraft.nbt.NBTUtil.readGameProfileFromNBT(tag.getCompoundTag("SkullOwner"));
                } else if (tag != null && tag.hasKey("SkullOwner", 8) && !tag.getString("SkullOwner").isEmpty()) {
                    String owner = tag.getString("SkullOwner");
                    profile = new com.mojang.authlib.GameProfile(net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(owner), owner);
                }
                legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer.field_147536_b
                        .func_152674_a(-0.5F, 0.0F, -0.5F, 1, 180.0F, head.getItemDamage(), profile);
            } else {
                var modern = head.mcc$modern();
                if (modern == null || modern.isEmpty() || org.kylebeep.legacyconnector.v1_7_10.client.LegacyArmorLayer.notOnHeads(modern.getItem())) return;
                var mc = net.minecraft.client.Minecraft.getInstance();
                // into the modern head layer's space: y up, the head's centre (as CustomHeadLayer places the HEAD transform)
                RenderContext.translate(0.0F, -0.25F, 0.0F);
                RenderContext.rotate(180.0F, 0.0F, 1.0F, 0.0F);
                RenderContext.scale(0.625F, -0.625F, -0.625F);
                mc.getItemRenderer().renderStatic(mcc$holder(entity), modern, net.minecraft.world.item.ItemDisplayContext.HEAD, false, pose,
                        RenderContext.buffers(), (net.minecraft.world.level.Level) (Object) mc.level, RenderContext.light(), RenderContext.overlay(), 0);
            }
        } finally {
            RenderContext.pop();
        }
    }

    /** The entity the item renderer names as the holder (a mod's IItemRenderer is told it). */
    private static net.minecraft.world.entity.LivingEntity mcc$holder(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        return entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    /**
     * The held item is drawn by the modern item renderer in the right hand ({@code rightArm}, already posed), as the modern
     * ItemInHandLayer does. Shared with {@link RenderPlayer}, which has no {@code hold}.
     */
    static void mcc$renderHeldItem(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity,
            legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer rightArm, RenderBiped hold) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack held = entity.getHeldItem();
        var pose = RenderContext.pose();
        if (rightArm == null || held == null || pose == null) return;
        var modern = held.mcc$modern();
        if (modern == null || modern.isEmpty()) return;
        if (hold == null) modern = org.kylebeep.legacyconnector.v1_7_10.client.HookStick1710.held(entity.mcc$entity, modern); // RenderPlayer's own
        var mc = net.minecraft.client.Minecraft.getInstance();
        RenderContext.push();
        try {
            if (hold != null) mcc$childsHand(hold.mainModel);
            rightArm.postRender(0.0625F);
            if (hold != null) mcc$ownHold(hold, held);
            else if (entity.mcc$entity instanceof net.minecraft.world.entity.player.Player player // RenderPlayer's own: mobs did not block
                    && org.kylebeep.legacyconnector.v1_7_10.client.SwordBlock1710.blocking(player, player.getMainArm(), modern)
                    && org.kylebeep.legacyconnector.v1_7_10.client.SwordBlock1710.turns(held)) {
                org.kylebeep.legacyconnector.v1_7_10.client.SwordBlock1710.thirdPerson(pose, 1, held.getItem().shouldRotateAroundWhenRendering());
            }
            org.kylebeep.legacyconnector.v1_8_9.bridge.HeldBlockGrip189.inArm(modern, net.minecraft.world.entity.HumanoidArm.RIGHT); // a 1.8 mod's block
            RenderContext.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
            RenderContext.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            RenderContext.translate(1.0F / 16.0F, 0.125F, -0.625F);
            mc.getItemRenderer().renderStatic(mcc$holder(entity), modern, net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false,
                    pose, RenderContext.buffers(), (net.minecraft.world.level.Level) (Object) mc.level, RenderContext.light(), RenderContext.overlay(), 0);
        } finally {
            RenderContext.pop();
        }
    }

    /** 1.7.10 held a child's item at half the size, where the small arm is. */
    static void mcc$childsHand(legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase model) {
        if (model == null || !model.isChild) return;
        GL11.glTranslatef(0.0F, 0.625F, 0.0F);
        GL11.glRotatef(-20.0F, -1.0F, 0.0F, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 0.5F);
    }

    /**
     * What a subclass's {@link #func_82422_c} (the grip of a tool or weapon, the only items 1.7.10 asked it for) adds to the game's own grip, at the
     * place in the arm where 1.7.10 called it. The game's own grip is part of the modern hand transform that follows.
     */
    static void mcc$ownHold(RenderBiped hold, legacyconnector.v1_7_10.net.minecraft.item.ItemStack held) {
        var item = held.getItem();
        if (item == null || item == legacyconnector.v1_7_10.net.minecraft.init.Items.bow || !item.isFull3D()) return;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock && legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks
                .renderItemIn3d(legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(item).getRenderType())) return;
        var type = legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED;
        var own = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(held, type); // one that draws it as a block took the block's grip
        if (own != null && own.shouldUseRenderHelper(type, held, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.BLOCK_3D)) return;
        boolean turned = item.shouldRotateAroundWhenRendering();
        GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);
        if (turned) {
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glTranslatef(0.0F, -0.125F, 0.0F);
        }
        hold.func_82422_c();
        GL11.glTranslatef(0.0F, -0.1875F, 0.0F);
        if (turned) {
            GL11.glTranslatef(0.0F, 0.125F, 0.0F);
            GL11.glRotatef(-180.0F, 0.0F, 0.0F, 1.0F);
        }
        GL11.glTranslatef(0.0625F, -0.4375F, -0.0625F);
    }
}
