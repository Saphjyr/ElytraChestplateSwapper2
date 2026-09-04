package saphjyr.ecs.test;

import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class SwapTestSupport {

    public static final int SETTLE_TICKS = 10;

    public static final String PASS_MARKER = "[ECS-TEST] PASS";
    public static final String FAIL_MARKER = "[ECS-TEST] FAIL";
    public static final String SUMMARY_MARKER = "[ECS-TEST-SUMMARY]";

    private SwapTestSupport() {
    }

    public static void reset(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("item replace entity @a armor.chest with air");
        settle(context);
    }

    public static void settle(ClientGameTestContext context) {
        context.waitTicks(SETTLE_TICKS);
    }

    public static void give(ClientGameTestContext context, TestServerContext server, String slot, String item) {
        server.runCommand("item replace entity @a " + slot + " with " + item);
        settle(context);
    }

    public static void pressSwapKey(ClientGameTestContext context) {
        context.getInput().pressKey(saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding);
        settle(context);
    }

    public static void openInventory(ClientGameTestContext context) {
        context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
        context.waitForScreen(InventoryScreen.class);
        settle(context);
    }

    public static void closeScreen(ClientGameTestContext context) {
        context.runOnClient(client -> client.setScreenAndShow(null));
        settle(context);
    }

    public static ItemStack worn(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.getItemBySlot(EquipmentSlot.CHEST).copy());
    }

    public static boolean isElytra(ItemStack stack) {
        return stack.has(DataComponents.GLIDER);
    }

    public static int count(ClientGameTestContext context, Predicate<ItemStack> predicate) {
        return context.computeOnClient(client -> {
            int found = 0;

            // Slots 0 to SLOT_OFFHAND already cover the armor slots
            for (int slot = 0; slot <= Inventory.SLOT_OFFHAND; slot++) {
                if (predicate.test(client.player.getInventory().getItem(slot))) found++;
            }

            return found;
        });
    }

    public static void assertWornElytra(ClientGameTestContext context, String testName) {
        ItemStack stack = worn(context);
        if (!isElytra(stack)) {
            throw new AssertionError(testName + ": expected an elytra in the chest slot, found " + stack);
        }
    }

    public static void assertWornItem(ClientGameTestContext context, String testName, String itemId) {
        ItemStack stack = worn(context);
        if (!stack.getItem().toString().equals(itemId)) {
            throw new AssertionError(testName + ": expected " + itemId + " in the chest slot, found " + stack);
        }
    }

    public static void assertWornEmpty(ClientGameTestContext context, String testName) {
        ItemStack stack = worn(context);
        if (!stack.isEmpty()) {
            throw new AssertionError(testName + ": expected an empty chest slot, found " + stack);
        }
    }

    public static void assertCount(ClientGameTestContext context, String testName, String what, Predicate<ItemStack> predicate, int expected) {
        int actual = count(context, predicate);
        if (actual != expected) {
            throw new AssertionError(testName + ": expected " + expected + " " + what + ", found " + actual);
        }
    }
}
