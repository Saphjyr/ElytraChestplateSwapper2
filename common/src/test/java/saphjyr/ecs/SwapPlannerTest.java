package saphjyr.ecs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.player.Inventory;

/**
 * Covers the slot-picking half of the swap, which is shared by every loader.
 *
 * These mirror the client game tests that only ever asserted which item ended up
 * worn. The screen, input and networking cases stay in the Fabric client game
 * tests because they need a real client, and recognising an item as an elytra or
 * a chestplate is covered there too since it needs a real item registry.
 */
class SwapPlannerTest {

    private static final int MAIN_SLOT = 9;
    private static final int LATER_MAIN_SLOT = 20;
    private static final int HOTBAR_SLOT = 0;
    private static final int OFFHAND_SLOT = Inventory.SLOT_OFFHAND;

    private final Map<Integer, ChestItem> inventory = new HashMap<>();

    private void put(int slot, ChestItem item) {
        inventory.put(slot, item);
    }

    private int plan(ChestItem worn) {
        return plan(worn, false);
    }

    private int plan(ChestItem worn, boolean dead) {
        return SwapPlanner.plan(slot -> inventory.getOrDefault(slot, ChestItem.NONE), worn, dead);
    }

    @Test
    void emptyChestEquipsElytra() {
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(MAIN_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void emptyChestWithoutElytraDoesNothing() {
        put(MAIN_SLOT, ChestItem.OTHER);
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.NONE));
    }

    @Test
    void wornElytraSwapsToChestplate() {
        put(MAIN_SLOT, ChestItem.CHESTPLATE);
        assertEquals(MAIN_SLOT, plan(ChestItem.ELYTRA));
    }

    @Test
    void wornChestplateSwapsToElytra() {
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(MAIN_SLOT, plan(ChestItem.CHESTPLATE));
    }

    @Test
    void wornChestplateWithoutElytraDoesNothing() {
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.CHESTPLATE));
    }

    @Test
    void wornElytraWithoutChestplateDoesNothing() {
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.ELYTRA));
    }

    @Test
    void unrecognisedWornItemIsLeftAlone() {
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.OTHER));
    }

    @Test
    void elytraInOffhandIsEquipped() {
        put(OFFHAND_SLOT, ChestItem.ELYTRA);
        assertEquals(OFFHAND_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void elytraInHotbarIsEquipped() {
        put(HOTBAR_SLOT, ChestItem.ELYTRA);
        assertEquals(HOTBAR_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void mainInventoryIsPreferredOverHotbar() {
        put(HOTBAR_SLOT, ChestItem.ELYTRA);
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(MAIN_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void mainInventoryIsPreferredOverOffhand() {
        put(OFFHAND_SLOT, ChestItem.ELYTRA);
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(MAIN_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void offhandIsPreferredOverHotbar() {
        put(HOTBAR_SLOT, ChestItem.ELYTRA);
        put(OFFHAND_SLOT, ChestItem.ELYTRA);
        assertEquals(OFFHAND_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void theTopLeftMostElytraWins() {
        put(LATER_MAIN_SLOT, ChestItem.ELYTRA);
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(MAIN_SLOT, plan(ChestItem.NONE));
    }

    @Test
    void deadPlayerDoesNotSwap() {
        put(MAIN_SLOT, ChestItem.ELYTRA);
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.NONE, true));
    }

    @Test
    void chestplateIsNotPickedWhenAnElytraIsWantedAndAbsent() {
        put(MAIN_SLOT, ChestItem.CHESTPLATE);
        assertEquals(SwapPlanner.NO_SWAP, plan(ChestItem.NONE));
    }

    @Test
    void searchOrderVisitsEverySlotExactlyOnce() {
        int[] order = SwapPlanner.searchOrder();

        assertEquals(Inventory.INVENTORY_SIZE + 1, order.length);
        assertEquals(order.length, Arrays.stream(order).distinct().count());
        assertTrue(Arrays.stream(order).anyMatch(slot -> slot == OFFHAND_SLOT));
    }

    @Test
    void searchOrderPutsMainInventoryFirstThenOffhandThenHotbar() {
        int[] order = SwapPlanner.searchOrder();
        int mainCount = Inventory.INVENTORY_SIZE - Inventory.getSelectionSize();

        assertEquals(Inventory.getSelectionSize(), order[0]);
        assertEquals(OFFHAND_SLOT, order[mainCount]);
        assertEquals(0, order[mainCount + 1]);
    }
}
