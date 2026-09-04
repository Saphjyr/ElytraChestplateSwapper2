package saphjyr.ecs;

import java.util.function.IntFunction;

import net.minecraft.world.entity.player.Inventory;

/**
 * Decides which inventory slot should be swapped into the chest slot.
 *
 * This works purely in terms of {@link ChestItem}, so it needs no client, no
 * loader and no item registry: it can be unit tested directly, and the same
 * decision runs on every loader. Recognising items is {@link ItemClassifier}'s
 * job, and talking to the game is {@link InventoryUtils}'.
 */
public final class SwapPlanner {

    /** Returned when nothing should be swapped. */
    public static final int NO_SWAP = -1;

    private static final int HOTBAR_SIZE = Inventory.getSelectionSize(); // 9
    private static final int MAIN_SIZE = Inventory.INVENTORY_SIZE; // 36

    private SwapPlanner() {
    }

    /**
     * Slots in the order they are searched, so the chosen item is the most
     * top-left one: main inventory (9-35), then the off hand (40), then the
     * hotbar (0-8).
     */
    public static int[] searchOrder() {
        int[] range = new int[MAIN_SIZE + 1];

        // Main inventory
        for (int i = 0; i < MAIN_SIZE - HOTBAR_SIZE; i++) {
            range[i] = i + HOTBAR_SIZE;
        }

        // Off hand
        range[MAIN_SIZE - HOTBAR_SIZE] = Inventory.SLOT_OFFHAND; // 40

        // Hotbar
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            range[i + MAIN_SIZE - HOTBAR_SIZE + 1] = i;
        }

        return range;
    }

    /**
     * @param inventory what each inventory slot index holds
     * @param worn      what is currently in the chest slot
     * @param dead      whether the player is dead or dying
     * @return the inventory slot to swap into the chest slot, or {@link #NO_SWAP}
     */
    public static int plan(IntFunction<ChestItem> inventory, ChestItem worn, boolean dead) {
        if (dead) return NO_SWAP;

        int elytraSlot = NO_SWAP;
        int chestplateSlot = NO_SWAP;

        for (int slot : searchOrder()) {
            ChestItem item = inventory.apply(slot);

            if (item == ChestItem.ELYTRA && elytraSlot < 0) {
                elytraSlot = slot;
            } else if (item == ChestItem.CHESTPLATE && chestplateSlot < 0) {
                chestplateSlot = slot;
            }
        }

        // An empty chest slot, or a worn chestplate, means we reach for the elytra;
        // a worn elytra means we reach for the chestplate
        return switch (worn) {
            case NONE, CHESTPLATE -> elytraSlot;
            case ELYTRA -> chestplateSlot;
            // Something we do not recognise is worn, leave it alone
            case OTHER -> NO_SWAP;
        };
    }
}
