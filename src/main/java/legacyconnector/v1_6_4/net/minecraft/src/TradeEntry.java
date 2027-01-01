package legacyconnector.v1_6_4.net.minecraft.src;

/**
 * A trade a ModLoader mod gives villagers ({@code ModLoader.addTrade}, 1.3.2 to 1.6.4): the villager buys the item for an emerald, or sells it. Without
 * {@code min} and {@code max} the amount is the one the game has for the item, else one.
 */
public class TradeEntry {
    public final int id;
    public float chance;
    public boolean buying;
    public int min = 0;
    public int max = 0;

    public TradeEntry(int id, float chance, boolean buying, int min, int max) {
        this.id = id;
        this.chance = chance;
        this.buying = buying;
        this.min = min;
        this.max = max;
    }

    public TradeEntry(int id, float chance, boolean buying) {
        this(id, chance, buying, 0, 0);
    }
}
