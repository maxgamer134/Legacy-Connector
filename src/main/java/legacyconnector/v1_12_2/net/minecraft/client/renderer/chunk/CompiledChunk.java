package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

/**
 * 1.12.2 CompiledChunk: the result of compiling a chunk section (which layers have geometry, the translucent vertex state). Two kinds exist here: a fresh
 * one, filled by the legacy calls a compile makes (the coremod hook places of 1.21's section compile hand one to legacy code), and a view of a compiled
 * 1.21 section ({@link #mcc$view}), whose layer answers come from the section and whose legacy-only state (layers marked by legacy code, the vertex state)
 * is kept here. A compile's fresh one becomes the view of the section it produced ({@link RenderChunk#getCompiledChunk}), so legacy state set while
 * compiling is still there when the section is resorted.
 */
public class CompiledChunk {
    /** 1.12's "not compiled yet" result: it takes no layers. */
    public static final CompiledChunk DUMMY = new CompiledChunk() {
        @Override
        protected void setLayerUsed(BlockRenderLayer layer) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setLayerStarted(BlockRenderLayer layer) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isVisible(EnumFacing facing, EnumFacing facing2) {
            return false;
        }

        @Override
        public List<TileEntity> getTileEntities() {
            return List.of();
        }

        @Override
        public void addTileEntity(TileEntity tileEntity) {
            throw new UnsupportedOperationException();
        }
    };

    private final boolean[] mcc$layersUsed = new boolean[BlockRenderLayer.values().length];
    private final boolean[] mcc$layersStarted = new boolean[BlockRenderLayer.values().length];
    private volatile boolean mcc$empty = true;
    private final List<TileEntity> mcc$tileEntities = new ArrayList<>();
    private volatile BufferBuilder.State mcc$state;
    /** The compiled 1.21 section this is a view of, or null. */
    private volatile SectionRenderDispatcher.CompiledSection mcc$modern;
    /** Which faces see each other, as legacy code that compiled the chunk itself found; a view's section knows it itself. */
    private volatile SetVisibility mcc$visibility;

    public CompiledChunk() {
    }

    /** A view of a compiled 1.21 section. */
    public static CompiledChunk mcc$view(SectionRenderDispatcher.CompiledSection modern) {
        return new CompiledChunk().mcc$attach(modern);
    }

    /** Makes this the view of a compiled 1.21 section (keeps what legacy code set). */
    public CompiledChunk mcc$attach(SectionRenderDispatcher.CompiledSection modern) {
        mcc$modern = modern;
        return this;
    }

    /** The 1.21 chunk render type drawn as this legacy layer, or null. */
    public static RenderType mcc$type(BlockRenderLayer layer) {
        if (layer == null) return null;
        return switch (layer) {
            case SOLID -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
            case CUTOUT_MIPPED -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped();
            case CUTOUT -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
            case TRANSLUCENT -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
        };
    }

    /**
     * The legacy layer of a 1.21 chunk render type, or null for a type 1.12 had no layer for (tripwire, modded types: mapping them onto a legacy layer
     * would hand legacy code the same layer twice in one compile).
     */
    public static BlockRenderLayer mcc$layer(RenderType type) {
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()) return BlockRenderLayer.SOLID;
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped()) return BlockRenderLayer.CUTOUT_MIPPED;
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()) return BlockRenderLayer.CUTOUT;
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent()) return BlockRenderLayer.TRANSLUCENT;
        return null;
    }

    private boolean mcc$modernHas(BlockRenderLayer layer) {
        SectionRenderDispatcher.CompiledSection m = mcc$modern;
        RenderType type = mcc$type(layer);
        return m != null && type != null && !m.isEmpty(type);
    }

    public boolean isEmpty() {
        SectionRenderDispatcher.CompiledSection m = mcc$modern;
        return mcc$empty && (m == null || m.hasNoRenderableLayers());
    }

    protected void setLayerUsed(BlockRenderLayer layer) {
        mcc$empty = false;
        mcc$layersUsed[layer.ordinal()] = true;
    }

    /** {@link #setLayerUsed} for the layer's own code (1.12 kept it protected). */
    public void mcc$setLayerUsed(BlockRenderLayer layer) {
        setLayerUsed(layer);
    }

    public boolean isLayerEmpty(BlockRenderLayer layer) {
        return !mcc$layersUsed[layer.ordinal()] && !mcc$modernHas(layer);
    }

    public void setLayerStarted(BlockRenderLayer layer) {
        mcc$layersStarted[layer.ordinal()] = true;
    }

    public boolean isLayerStarted(BlockRenderLayer layer) {
        return mcc$layersStarted[layer.ordinal()] || mcc$modernHas(layer);
    }

    public List<TileEntity> getTileEntities() {
        return mcc$tileEntities;
    }

    public void addTileEntity(TileEntity tileEntity) {
        mcc$tileEntities.add(tileEntity);
    }

    /** What legacy code found out about the chunk's sides ({@link VisGraph}); without it the 1.21 section's own answer counts. */
    public void setVisibility(SetVisibility visibility) {
        mcc$visibility = visibility;
    }

    public boolean isVisible(EnumFacing facing, EnumFacing facing2) {
        SetVisibility own = mcc$visibility;
        if (own != null && facing != null && facing2 != null) return own.isVisible(facing, facing2);
        SectionRenderDispatcher.CompiledSection m = mcc$modern;
        if (facing == null || facing2 == null) return false;
        if (m == null) return false; // nothing found out yet: no side sees another
        return m.facesCanSeeEachother(net.minecraft.core.Direction.from3DDataValue(facing.getIndex()),
                net.minecraft.core.Direction.from3DDataValue(facing2.getIndex()));
    }

    public BufferBuilder.State getState() {
        return mcc$state;
    }

    public void setState(BufferBuilder.State stateIn) {
        mcc$state = stateIn;
    }
}
