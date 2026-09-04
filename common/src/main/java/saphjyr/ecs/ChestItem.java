package saphjyr.ecs;

/** What a stack means to this mod, ignoring everything else about the item. */
public enum ChestItem {
    /** An empty slot. */
    NONE,
    ELYTRA,
    CHESTPLATE,
    /** An item this mod does not swap, such as a random block or a mod's own armour. */
    OTHER
}
