package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 spawn egg: the static helpers mods use to name the entity an egg spawns (stored in {@code EntityTag.id}). */
public class ItemMonsterPlacer extends Item {
    public ItemMonsterPlacer() {
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.MISC);
    }

    /** The item's name with the entity's after it. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (mcc$namedEntity() != null) return super.getItemStackDisplayName(stack); // a modern egg is named as a whole
        String name = I18n.translateToLocal(getUnlocalizedName() + ".name").trim();
        ResourceLocation id = getNamedIdFrom(stack);
        String entity = id == null ? null : EntityList.getTranslationName(id);
        return entity == null ? name : name + " " + I18n.translateToLocal("entity." + entity + ".name");
    }

    /**
     * Sets the spawner it is used on, or spawns its entity beside the block: the entity the stack in the hand names, whichever egg item was asked (1.12.2
     * had one for all). A player's own click on a modern egg does not come here.
     */
    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) return EnumActionResult.SUCCESS;
        BlockPos beside = pos.offset(facing);
        if (!player.canPlayerEdit(beside, facing, stack)) return EnumActionResult.FAIL;
        var state = world.getBlockState(pos);
        if (state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.MOB_SPAWNER
                && world.getTileEntity(pos) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner spawner) {
            spawner.getSpawnerBaseLogic().setEntityId(getNamedIdFrom(stack));
            spawner.markDirty();
            world.notifyBlockUpdate(pos, state, state, 3);
            if (!player.isCreative()) stack.shrink(1);
            return EnumActionResult.SUCCESS;
        }
        Entity entity = spawnCreature(world, getNamedIdFrom(stack), beside.getX() + 0.5D, beside.getY() + getYOffset(world, beside), beside.getZ() + 0.5D);
        if (entity != null) spawned(entity, stack, world, player);
        return EnumActionResult.SUCCESS;
    }

    /** How far the ground under the place reaches into it (a fence, a slab). */
    protected double getYOffset(World world, BlockPos pos) {
        var box = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(pos).expand(0.0D, -1.0D, 0.0D);
        var hit = world.getCollisionBoxes(null, box);
        if (hit.isEmpty()) return 0.0D;
        double top = box.minY;
        for (var b : hit) top = Math.max(b.maxY, top);
        return top - pos.getY();
    }

    /** On water or lava it spawns its entity in the liquid. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) return new ActionResult<>(EnumActionResult.PASS, stack);
        var ray = rayTrace(world, player, true);
        if (ray == null || ray.typeOfHit != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.BLOCK) return new ActionResult<>(EnumActionResult.PASS, stack);
        BlockPos pos = ray.getBlockPos();
        if (!(world.getBlockState(pos).getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid)) return new ActionResult<>(EnumActionResult.PASS, stack);
        if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, ray.sideHit, stack)) return new ActionResult<>(EnumActionResult.FAIL, stack);
        Entity entity = spawnCreature(world, getNamedIdFrom(stack), pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        if (entity == null) return new ActionResult<>(EnumActionResult.PASS, stack);
        spawned(entity, stack, world, player);
        player.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.getObjectUseStats(this));
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    private static void spawned(Entity entity, ItemStack stack, World world, EntityPlayer player) {
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase && stack.hasDisplayName()) entity.setCustomNameTag(stack.getDisplayName());
        applyItemEntityDataToEntity(world, player, stack, entity);
        if (!player.isCreative()) stack.shrink(1);
    }

    /** One egg for each entity with an egg. */
    @Override
    public void getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab, legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> items) {
        if (mcc$namedEntity() != null) {
            super.getSubItems(tab, items);
            return;
        }
        if (!isInCreativeTab(tab)) return;
        for (EntityList.EntityEggInfo info : EntityList.ENTITY_EGGS.values()) {
            ItemStack egg = new ItemStack(this, 1);
            applyEntityIdToItemStack(egg, info.spawnedID);
            items.add(egg);
        }
    }

    /**
     * Creates the named entity and spawns it at a position, with a random facing and its initial-spawn setup. Null when no egg has the name, the entity
     * cannot be created or a mod refuses it: then nothing is spawned, and the caller uses no egg. What is no mob is only created, as in 1.12.2.
     */
    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity spawnCreature(legacyconnector.v1_12_2.net.minecraft.world.World world,
            ResourceLocation id, double x, double y, double z) {
        if (id == null || !legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$hasEgg(id)) return null;
        legacyconnector.v1_12_2.net.minecraft.entity.Entity entity = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.createEntityByIDFromName(id, world);
        if (entity == null) return null;
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving living) {
            float yaw = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.wrapDegrees(world.rand.nextFloat() * 360.0F);
            living.setLocationAndAngles(x, y, z, yaw, 0.0F);
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$set$rotationYawHead(living, yaw);
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$set$renderYawOffset(living, yaw);
            if (legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.mcc$specialSpawn(living, world, (float) x, (float) y, (float) z, net.minecraft.world.entity.MobSpawnType.SPAWN_EGG)) return null;
            // a mod of today says it on the mob instead, which then is not let into the world
            if (living.mcc$modern() instanceof net.minecraft.world.entity.Mob mob && mob.isSpawnCancelled()) return null;
            living.onInitialSpawn(world.getDifficultyForLocation(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z)), null);
            world.spawnEntity(living);
            living.playLivingSound();
        }
        return entity;
    }

    /**
     * Merges the stack's {@code EntityTag} into the entity (the data a spawn egg or a mob-carrying item names), keeping its UUID. Entities that
     * refuse item data ({@code ignoreItemEntityData}, such as players) only take it from operators.
     */
    public static void applyItemEntityDataToEntity(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        var server = world.getMinecraftServer();
        if (server == null || target == null) return;
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey("EntityTag", 10)) return;
        if (!world.isRemote && target.ignoreItemEntityData()
                && (player == null || !server.getPlayerList().canSendCommands(player.getGameProfile()))) {
            return;
        }
        NBTTagCompound data = target.writeToNBT(new NBTTagCompound());
        java.util.UUID id = target.getUniqueID();
        data.merge(tag.getCompoundTag("EntityTag"));
        target.setUniqueId(id);
        target.readFromNBT(data);
    }

    /** Names the entity the egg spawns. */
    /** 1.9 and 1.10's form, with the old name ("Pig"). */
    public static void applyEntityIdToItemStack(ItemStack stack, String entityName) {
        ResourceLocation id = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.keyOfName(entityName);
        if (id != null) applyEntityIdToItemStack(stack, id);
    }

    /** 1.9 and 1.10: the old name of the entity the egg spawns, or null. */
    public static String getEntityIdFromItem(ItemStack stack) {
        ResourceLocation id = getNamedIdFrom(stack);
        return id == null ? null : org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.oldNameOf(id);
    }

    public static void applyEntityIdToItemStack(ItemStack stack, ResourceLocation entityId) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        NBTTagCompound entityTag = new NBTTagCompound(); // the data of the entity named before goes with it
        entityTag.setString("id", entityId.toString());
        tag.setTag("EntityTag", entityTag);
        stack.setTagCompound(tag);
    }

    /** The entity id the egg spawns, or null when it names none. */
    public static ResourceLocation getNamedIdFrom(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.hasKey("EntityTag", 10)) {
            NBTTagCompound entityTag = tag.getCompoundTag("EntityTag");
            if (entityTag.hasKey("id", 8)) {
                String name = entityTag.getString("id");
                ResourceLocation id = new ResourceLocation(name);
                if (!name.contains(":")) entityTag.setString("id", id.toString());
                return id;
            }
        }
        if (stack.getItem() instanceof ItemMonsterPlacer egg) {
            net.minecraft.resources.ResourceLocation id = egg.mcc$namedEntity();
            return id == null ? null : new ResourceLocation(id.toString());
        }
        return null;
    }

    /** The entity a modern vanilla egg item names (one item per entity); null for eggs that carry it in their stack. */
    public net.minecraft.resources.ResourceLocation mcc$namedEntity() {
        return null;
    }

    /** 1.8 Forge: the name of the entity the egg spawns. */
    public static String getEntityName(ItemStack stack) {
        ResourceLocation id = getNamedIdFrom(stack);
        return id == null ? null : legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getTranslationName(id);
    }

    /** 1.8: the colours the egg of the entity number in the damage was registered with, white for a number without an egg. */
    @Override
    public int getColorFromItemStack(ItemStack stack, int renderPass) {
        Object egg = ((java.util.Map<?, ?>) legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS).get(stack.getMetadata());
        if (egg == null && mcc$namedEntity() != null) egg = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS.get(getNamedIdFrom(stack)); // a modern egg says its entity itself
        return egg instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo info ? renderPass == 0 ? info.primaryColor : info.secondaryColor : 16777215;
    }
}
