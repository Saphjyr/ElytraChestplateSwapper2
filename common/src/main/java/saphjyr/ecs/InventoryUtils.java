package saphjyr.ecs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * Bridges {@link SwapPlanner}'s decision to the running client: reads the
 * player's inventory, then sends the container clicks that perform the swap.
 */
public final class InventoryUtils {

    private InventoryUtils() {
    }

    public static void swapChestplate(Minecraft client) {
        if (client.player == null) return;
        if (!(client.player instanceof LocalPlayer player)) return;

        int slot = SwapPlanner.plan(
                index -> ItemClassifier.classify(player.getInventory().getItem(index)),
                ItemClassifier.classify(player.getItemBySlot(EquipmentSlot.CHEST)),
                player.isDeadOrDying());

        if (slot == SwapPlanner.NO_SWAP) return;

        sendSwapPackets(slot, client);
    }

    private static int getArmorMenuSlot(Minecraft client, EquipmentSlot equipmentSlot) {
        int containerSlot = equipmentSlot.getIndex(Inventory.INVENTORY_SIZE);

        for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++) {
            if (client.player.inventoryMenu.slots.get(i).getContainerSlot() == containerSlot) {
                return i;
            }
        }
        return -1;
    }

    private static int getMenuSlot(int slot) {
        if (slot == Inventory.SLOT_OFFHAND) return InventoryMenu.SHIELD_SLOT;
        if (slot < Inventory.getSelectionSize()) return InventoryMenu.USE_ROW_SLOT_START + slot;
        return slot;
    }

    private static void sendSwapPackets(int slot, Minecraft client) {
        if (client.gameMode == null) return;

        int chestMenuSlot = getArmorMenuSlot(client, EquipmentSlot.CHEST);
        if (chestMenuSlot < 0) return;

        int sentSlot = getMenuSlot(slot);

        // Take the item to swap to
        client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, sentSlot, 0, ContainerInput.PICKUP, client.player);
        if (client.player.inventoryMenu.getCarried().isEmpty()) return;

        // Put it in the armor slot
        client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, chestMenuSlot, 0, ContainerInput.PICKUP, client.player);

        // Put back what was in the armor slot (can be air)
        client.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, sentSlot, 0, ContainerInput.PICKUP, client.player);
    }
}
