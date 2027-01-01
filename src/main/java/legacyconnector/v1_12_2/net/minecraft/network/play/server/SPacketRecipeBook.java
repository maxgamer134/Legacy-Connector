package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/**
 * Recipe book contents for the client. The modern client rebuilds its recipe book from the data pack's recipes and the advancement-like
 * unlock state the server sends itself, so this one only carries what a mod put in it.
 */
public class SPacketRecipeBook implements Packet<INetHandlerPlayClient> {
    private State state;
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipes = java.util.Collections.emptyList();
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> displayedRecipes = java.util.Collections.emptyList();
    private boolean guiOpen;
    private boolean filteringCraftable;

    public SPacketRecipeBook() {
    }

    public SPacketRecipeBook(State stateIn, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipesIn,
            java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> displayedRecipesIn, boolean guiOpenIn, boolean filteringCraftableIn) {
        this.state = stateIn;
        this.recipes = recipesIn;
        this.displayedRecipes = displayedRecipesIn;
        this.guiOpen = guiOpenIn;
        this.filteringCraftable = filteringCraftableIn;
    }

    public java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> getRecipes() {
        return recipes;
    }

    public java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> getDisplayedRecipes() {
        return displayedRecipes;
    }

    public State getState() {
        return state;
    }

    public boolean isGuiOpen() {
        return guiOpen;
    }

    public boolean isFilteringCraftable() {
        return filteringCraftable;
    }

    public enum State {
        INIT, ADD, REMOVE
    }

    private static java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> readRecipes(PacketBuffer buf) {
        int count = buf.readVarInt();
        java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> read = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) read.add(legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.getRecipeById(buf.readVarInt()));
        return read;
    }

    private static void writeRecipes(PacketBuffer buf, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipes) {
        buf.writeVarInt(recipes.size());
        for (var recipe : recipes) buf.writeVarInt(legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.getIDForRecipe(recipe));
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        state = buf.readEnumValue(State.class);
        guiOpen = buf.readBoolean();
        filteringCraftable = buf.readBoolean();
        recipes = readRecipes(buf);
        if (state == State.INIT) displayedRecipes = readRecipes(buf);
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeEnumValue(state);
        buf.writeBoolean(guiOpen);
        buf.writeBoolean(filteringCraftable);
        writeRecipes(buf, recipes);
        if (state == State.INIT) writeRecipes(buf, displayedRecipes);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleRecipeBook(this);
    }
}
