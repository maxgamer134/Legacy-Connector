package legacyconnector.v1_7_10.baubles.api;

import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;

/**
 * Baubles slot kinds (1.0 and Baubles Expanded). With Curios they map to the "ring", "necklace", "belt", "curio", "head",
 * "body" and "charm" slots; {@link #UNIVERSAL} fits any of them. The first three keep their ordinals.
 */
public enum BaubleType {
    RING("ring"),
    AMULET("amulet"),
    BELT("belt"),
    TRINKET("trinket"),
    HEAD("head"),
    BODY("body"),
    CHARM("charm"),
    UNIVERSAL("universal");

    private final String typeName;

    BaubleType(String typeName) {
        this.typeName = typeName;
    }

    /** Inventory slots of the Baubles view this type may be worn in. */
    public int[] getValidSlots() {
        return java.util.stream.IntStream.range(0, BaubleExpandedSlots.slotsCurrentlyUsed()).filter(this::hasSlot).toArray();
    }

    /** Baubles Expanded's string name of the slot type ("amulet", "ring", ...). */
    public String getTypeName() {
        return typeName;
    }

    /** True when an item of this type may sit in {@code slot} of the Baubles view. */
    public boolean hasSlot(int slot) {
        if (slot < 0 || slot >= BaubleExpandedSlots.slotsCurrentlyUsed()) return false;
        return this == UNIVERSAL || typeName.equals(BaubleExpandedSlots.getSlotType(slot));
    }
}
