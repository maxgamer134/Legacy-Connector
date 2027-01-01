package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.NoteBlockEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo;

/** The 1.7.10 note block, for a mod's block built on it: tuned by hand, played by a hit or a redstone pulse; the game's own is the modern block. */
public class BlockNote extends BlockContainer {
    public BlockNote(VanillaInfo info) {
        super(info);
    }

    public BlockNote() {
        super(Material.wood);
        setCreativeTab(CreativeTabs.tabRedstone);
    }

    private static TileEntityNote note(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof TileEntityNote note ? note : null;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        TileEntityNote note = note(world, x, y, z);
        if (note == null || TileEntityNote.mcc$get$previousRedstoneState(note) == powered) return;
        if (powered) note.triggerNote(world, x, y, z);
        TileEntityNote.mcc$set$previousRedstoneState(note, powered);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (world.isRemote) return true;
        TileEntityNote note = note(world, x, y, z);
        if (note != null) {
            int old = TileEntityNote.mcc$get$note(note);
            note.changePitch();
            if (old == TileEntityNote.mcc$get$note(note)) return false; // a mod kept the note
            note.triggerNote(world, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockClicked(World world, int x, int y, int z, EntityPlayer player) {
        if (mcc$vanilla != null) {
            super.onBlockClicked(world, x, y, z, player);
            return;
        }
        if (world.isRemote) return;
        TileEntityNote note = note(world, x, y, z);
        if (note != null) note.triggerNote(world, x, y, z);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$vanilla != null ? own : new TileEntityNote();
    }

    /** Sounds the note: {@code id} is the instrument, {@code param} the pitch (0 to 24). */
    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        // the world's own event reaches the modern block; a mod that calls this names the instrument and the note, which the modern one takes from its state
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.awaitsSuper(this, "onBlockEventReceived")) return super.onBlockEventReceived(world, x, y, z, id, param);
        var play = new NoteBlockEvent.Play(world, x, y, z, world.getBlockMetadata(x, y, z), param, id);
        if (MinecraftForge.EVENT_BUS.post(play)) return false;
        int note = play.getVanillaNoteId();
        String sound = switch (play.instrument.ordinal()) {
            case 1 -> "bd";
            case 2 -> "snare";
            case 3 -> "hat";
            case 4 -> "bassattack";
            default -> "harp";
        };
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "note." + sound, 3.0F, (float) Math.pow(2.0D, (note - 12) / 12.0D));
        world.spawnParticle("note", x + 0.5D, y + 1.2D, z + 0.5D, note / 24.0D, 0.0D, 0.0D);
        return true;
    }
}
