package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * 1.12.2 arrow (plain or tipped with potion effects). {@code new EntityTippedArrow(world, shooter)} is a modern arrow; its effects are the
 * modern arrow's. A mod's subclass keeps its own effects and applies them on hit.
 */
public class EntityTippedArrow extends EntityArrow {
    private final Set<PotionEffect> customPotionEffects = new HashSet<>();
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> COLOR = legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager
            .createKey(EntityTippedArrow.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT);

    public EntityTippedArrow(World world) {
        super(world);
    }

    public EntityTippedArrow(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    public EntityTippedArrow(World world, EntityLivingBase shooter) {
        super(world, shooter);
    }

    protected EntityTippedArrow(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private net.minecraft.world.entity.projectile.arrow.Arrow mcc$modernArrow() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.arrow.Arrow a ? a : null;
    }

    /** Takes the effects (and colour) of a tipped arrow item; a plain arrow item clears them. */
    public void setPotionEffect(ItemStack stack) {
        var modern = Stacks1122.toModern(stack);
        var contents = modern.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        var a = mcc$modernArrow();
        if (a != null) {
            // its item, as the game's own tipped arrow has: the potion works for an eighth of its time, and the arrow picked up is tipped again
            boolean tipped = contents != null && modern.is(net.minecraft.world.item.Items.TIPPED_ARROW);
            if (!tipped && !modern.is(net.minecraft.world.item.Items.ARROW)) return;
            var item = tipped ? modern.copyWithCount(1) : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW);
            if (net.minecraft.world.item.ItemStack.matches(item, a.getPickupItemStackOrigin())) return;
            mcc$reload(saved -> saved.put("item", org.kylebeep.legacyconnector.core.OldStacks.save(item, a.registryAccess())));
            return;
        }
        if (modern.is(net.minecraft.world.item.Items.TIPPED_ARROW)) {
            mcc$take(mcc$contents(modern));
        } else if (modern.is(net.minecraft.world.item.Items.ARROW)) {
            potion = legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY;
            customPotionEffects.clear();
            getDataManager().set(COLOR, -1);
        }
    }

    public void addEffect(PotionEffect effect) {
        if (effect == null) return;
        var a = mcc$modernArrow();
        var modern = effect.mcc$toModern();
        if (a != null) {
            if (modern != null) a.addEffect(modern);
            return;
        }
        customPotionEffects.add(effect);
        getDataManager().set(COLOR, legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionColorFromEffectList(legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.mergeEffects(potion, customPotionEffects)));
    }

    public int getColor() {
        var a = mcc$modernArrow();
        return a != null ? a.getColor() : getDataManager().get(COLOR);
    }

    /** The colour a tipped arrow item shows (its custom colour, else its effects' mix). */
    public static int getCustomColor(ItemStack stack) {
        var contents = Stacks1122.toModern(stack).get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        return contents == null ? -1 : contents.getColor();
    }

    @Override
    protected void arrowHit(EntityLivingBase living) {
        super.arrowHit(living);
        if (potion != null) for (PotionEffect e : potion.getEffects()) {
            living.addPotionEffect(new PotionEffect(e.getPotion(), Math.max(e.getDuration() / 8, 1), e.getAmplifier(), e.getIsAmbient(), e.doesShowParticles()));
        }
        for (PotionEffect e : customPotionEffects) living.addPotionEffect(new PotionEffect(e));
    }

    @Override
    protected ItemStack getArrowStack() {
        var a = mcc$modernArrow();
        if (a != null) return Stacks1122.fromModern(a.getPickupItemStackOrigin());
        if (customPotionEffects.isEmpty() && potion == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY) return new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ARROW);
        return Stacks1122.fromModern(mcc$tipped());
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$modernArrow() != null && mcc$ownTag(tag)) return;
        if (mcc$modernArrow() != null) {
            customPotionEffects.clear();
            mcc$take(mcc$contents(mcc$modernArrow().getPickupItemStackOrigin()));
        }
        var id = potion == null || potion == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY ? null : legacyconnector.v1_12_2.net.minecraft.potion.PotionType.REGISTRY.getNameForObject(potion);
        if (id != null) tag.setString("Potion", id.toString());
        if (fixedColor) tag.setInteger("Color", getColor());
        if (!customPotionEffects.isEmpty()) {
            var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
            for (PotionEffect e : customPotionEffects) list.appendTag(e.writeCustomPotionEffectToNBT(new NBTTagCompound()));
            tag.setTag("CustomPotionEffects", list);
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$modernArrow() != null && mcc$ownTag(tag)) return;
        if (mcc$modernArrow() != null) customPotionEffects.clear();
        if (tag.hasKey("Potion", 8)) potion = legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionTypeFromNBT(tag);
        customPotionEffects.addAll(legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getFullEffectsFromTag(tag));
        if (tag.hasKey("Color", 99)) setFixedColor(tag.getInteger("Color"));
        else refreshColor();
        if (mcc$modernArrow() == null) return;
        boolean plain = customPotionEffects.isEmpty() && (potion == null || potion == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY);
        var item = plain ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW) : mcc$tipped();
        mcc$reload(saved -> saved.put("item", org.kylebeep.legacyconnector.core.OldStacks.save(item, mcc$entity.registryAccess())));
    }

    private legacyconnector.v1_12_2.net.minecraft.potion.PotionType potion = legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY;
    private boolean fixedColor;

    private void refreshColor() {
        fixedColor = false;
        getDataManager().set(COLOR, legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionColorFromEffectList(legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.mergeEffects(potion, customPotionEffects)));
    }

    private void setFixedColor(int color) {
        fixedColor = true;
        getDataManager().set(COLOR, color);
    }

    /** What the arrow in the game or an arrow item carries. */
    private static net.minecraft.world.item.alchemy.PotionContents mcc$contents(net.minecraft.world.item.ItemStack stack) {
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, net.minecraft.world.item.alchemy.PotionContents.EMPTY);
    }

    private void mcc$take(net.minecraft.world.item.alchemy.PotionContents contents) {
        potion = legacyconnector.v1_12_2.net.minecraft.potion.PotionType.mcc$of(contents.potion().orElse(null));
        for (var e : contents.customEffects()) {
            var legacy = PotionEffect.mcc$fromModern(e);
            if (legacy != null) customPotionEffects.add(legacy);
        }
        if (contents.customColor().isPresent()) setFixedColor(contents.customColor().get());
        else refreshColor();
    }

    private net.minecraft.world.item.ItemStack mcc$tipped() {
        var modern = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TIPPED_ARROW);
        java.util.List<net.minecraft.world.effect.MobEffectInstance> effects = new java.util.ArrayList<>();
        for (PotionEffect e : customPotionEffects) {
            var m = e.mcc$toModern();
            if (m != null) effects.add(m);
        }
        modern.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(
                potion == null || potion == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY ? java.util.Optional.empty() : java.util.Optional.ofNullable(potion.mcc$modern()),
                fixedColor ? java.util.Optional.of(getDataManager().get(COLOR)) : java.util.Optional.empty(), effects));
        return modern;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataManager().register(COLOR, -1);
    }

    /** A tipped arrow leaves a trail of its colour and loses its effects after half a minute in the ground. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$modernArrow() == null) mcc$trail();
    }

    protected final void mcc$trail() {
        World world = mcc$get$world(this);
        if (world == null) return;
        if (world.isRemote) {
            if (!inGround) mcc$particles(2);
            else if (timeInGround % 5 == 0) mcc$particles(1);
        } else if (inGround && timeInGround != 0 && !customPotionEffects.isEmpty() && timeInGround >= 600) {
            world.setEntityState(this, (byte) 0);
            potion = legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY;
            customPotionEffects.clear();
            getDataManager().set(COLOR, -1);
        }
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == 0 && mcc$modernArrow() == null) {
            if (getColor() != -1) mcc$particles(20);
        } else {
            super.handleStatusUpdate(id);
        }
    }

    private void mcc$particles(int count) {
        int color = getColor();
        if (color == -1) return;
        double red = (color >> 16 & 255) / 255.0D;
        double green = (color >> 8 & 255) / 255.0D;
        double blue = (color & 255) / 255.0D;
        World world = mcc$get$world(this);
        float width = mcc$get$width(this);
        float height = mcc$get$height(this);
        for (int i = 0; i < count; ++i) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_MOB, mcc$x() + (rand.nextDouble() - 0.5D) * width,
                    mcc$y() + rand.nextDouble() * height, mcc$z() + (rand.nextDouble() - 0.5D) * width, red, green, blue);
        }
    }
}
