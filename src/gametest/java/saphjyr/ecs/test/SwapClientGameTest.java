package saphjyr.ecs.test;

import static saphjyr.ecs.test.SwapTestSupport.assertCount;
import static saphjyr.ecs.test.SwapTestSupport.assertWornElytra;
import static saphjyr.ecs.test.SwapTestSupport.assertWornEmpty;
import static saphjyr.ecs.test.SwapTestSupport.assertWornItem;
import static saphjyr.ecs.test.SwapTestSupport.give;
import static saphjyr.ecs.test.SwapTestSupport.isElytra;
import static saphjyr.ecs.test.SwapTestSupport.openInventory;
import static saphjyr.ecs.test.SwapTestSupport.pressSwapKey;
import static saphjyr.ecs.test.SwapTestSupport.reset;
import static saphjyr.ecs.test.SwapTestSupport.settle;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public class SwapClientGameTest implements FabricClientGameTest {

    private static final String ELYTRA = "minecraft:elytra";
    private static final String CHESTPLATE = "minecraft:diamond_chestplate";

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            singleplayer.getClientLevel().waitForChunksRender();

            TestServerContext server = singleplayer.getServer();

            emptyChestEquipsElytra(context, server);
            emptyChestWithoutElytraDoesNothing(context, server);
            wornElytraSwapsToChestplate(context, server);
            wornChestplateSwapsToElytra(context, server);
            wornChestplateWithoutElytraDoesNothing(context, server);
            elytraInOffhandIsEquipped(context, server);
            elytraInHotbarIsEquipped(context, server);
            mainInventoryIsPreferredOverHotbar(context, server);
            deadPlayerDoesNotSwap(context, server);
            swapWorksInInventoryScreen(context, server);
            otherScreensDoNotSwap(context, server);
            repeatedPressOnlySwapsOnce(context, server);
        }

        swapSurvivesServerLatency(context);
    }

    private void emptyChestEquipsElytra(ClientGameTestContext context, TestServerContext server) {
        String test = "emptyChestEquipsElytra";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);

        pressSwapKey(context);

        assertWornElytra(context, test);
        assertCount(context, test, "elytras", SwapTestSupport::isElytra, 1);
    }

    private void emptyChestWithoutElytraDoesNothing(ClientGameTestContext context, TestServerContext server) {
        String test = "emptyChestWithoutElytraDoesNothing";
        reset(context, server);
        give(context, server, "inventory.0", "minecraft:stone");

        pressSwapKey(context);

        assertWornEmpty(context, test);
    }

    private void wornElytraSwapsToChestplate(ClientGameTestContext context, TestServerContext server) {
        String test = "wornElytraSwapsToChestplate";
        reset(context, server);
        give(context, server, "armor.chest", ELYTRA);
        give(context, server, "inventory.0", CHESTPLATE);

        pressSwapKey(context);

        assertWornItem(context, test, CHESTPLATE);
        assertCount(context, test, "elytras", SwapTestSupport::isElytra, 1);
    }

    private void wornChestplateSwapsToElytra(ClientGameTestContext context, TestServerContext server) {
        String test = "wornChestplateSwapsToElytra";
        reset(context, server);
        give(context, server, "armor.chest", CHESTPLATE);
        give(context, server, "inventory.0", ELYTRA);

        pressSwapKey(context);

        assertWornElytra(context, test);
        assertCount(context, test, "chestplates", stack -> stack.getItem().toString().equals(CHESTPLATE), 1);
    }

    private void wornChestplateWithoutElytraDoesNothing(ClientGameTestContext context, TestServerContext server) {
        String test = "wornChestplateWithoutElytraDoesNothing";
        reset(context, server);
        give(context, server, "armor.chest", CHESTPLATE);

        pressSwapKey(context);

        assertWornItem(context, test, CHESTPLATE);
    }

    private void elytraInOffhandIsEquipped(ClientGameTestContext context, TestServerContext server) {
        String test = "elytraInOffhandIsEquipped";
        reset(context, server);
        give(context, server, "weapon.offhand", ELYTRA);

        pressSwapKey(context);

        assertWornElytra(context, test);
        assertCount(context, test, "elytras", SwapTestSupport::isElytra, 1);
    }

    private void elytraInHotbarIsEquipped(ClientGameTestContext context, TestServerContext server) {
        String test = "elytraInHotbarIsEquipped";
        reset(context, server);
        give(context, server, "hotbar.0", ELYTRA);

        pressSwapKey(context);

        assertWornElytra(context, test);
        assertCount(context, test, "elytras", SwapTestSupport::isElytra, 1);
    }

    private void mainInventoryIsPreferredOverHotbar(ClientGameTestContext context, TestServerContext server) {
        String test = "mainInventoryIsPreferredOverHotbar";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);
        give(context, server, "hotbar.0", ELYTRA);

        pressSwapKey(context);

        assertWornElytra(context, test);

        boolean hotbarKept = context.computeOnClient(client -> isElytra(client.player.getInventory().getItem(0)));
        if (!hotbarKept) {
            throw new AssertionError(test + ": expected the hotbar elytra to be left untouched");
        }
    }

    private void deadPlayerDoesNotSwap(ClientGameTestContext context, TestServerContext server) {
        String test = "deadPlayerDoesNotSwap";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);

        server.runCommand("kill @a");
        context.waitFor(client -> client.player != null && client.player.isDeadOrDying());

        pressSwapKey(context);

        assertWornEmpty(context, test);

        server.runCommand("gamemode survival @a");
        context.runOnClient(client -> client.player.respawn());
        settle(context);
    }

    private void swapWorksInInventoryScreen(ClientGameTestContext context, TestServerContext server) {
        String test = "swapWorksInInventoryScreen";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);
        openInventory(context);

        pressSwapKey(context);

        assertWornElytra(context, test);

        SwapTestSupport.closeScreen(context);
    }

    private void otherScreensDoNotSwap(ClientGameTestContext context, TestServerContext server) {
        String test = "otherScreensDoNotSwap";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);

        context.setScreen(() -> new PauseScreen(true));
        context.waitForScreen(PauseScreen.class);
        settle(context);

        pressSwapKey(context);

        assertWornEmpty(context, test);

        SwapTestSupport.closeScreen(context);
    }

    private void repeatedPressOnlySwapsOnce(ClientGameTestContext context, TestServerContext server) {
        String test = "repeatedPressOnlySwapsOnce";
        reset(context, server);
        give(context, server, "inventory.0", ELYTRA);
        give(context, server, "inventory.1", CHESTPLATE);
        openInventory(context);

        context.runOnClient(client -> {
            saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding.setPressedBypass(true);
            saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding.setPressedBypass(true);
        });
        settle(context);

        assertWornElytra(context, test);

        context.runOnClient(client -> saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding.setPressedBypass(false));
        SwapTestSupport.closeScreen(context);
    }

    private void swapSurvivesServerLatency(ClientGameTestContext context) {
        String test = "swapSurvivesServerLatency";

        try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
            try (TestServerConnection connection = server.connect()) {
                connection.getClientLevel().waitForChunksRender();

                reset(context, server);
                give(context, server, "inventory.0", ELYTRA);
                give(context, server, "inventory.1", CHESTPLATE);

                for (int i = 0; i < 4; i++) {
                    context.getInput().pressKey(saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding);
                    context.waitTick();
                }
                settle(context);

                ItemStack worn = context.computeOnClient(client -> client.player.getItemBySlot(EquipmentSlot.CHEST).copy());
                if (worn.isEmpty()) {
                    throw new AssertionError(test + ": chest slot ended up empty after rapid swapping");
                }

                assertCount(context, test, "elytras", SwapTestSupport::isElytra, 1);
                assertCount(context, test, "chestplates", stack -> stack.getItem().toString().equals(CHESTPLATE), 1);
            }
        }
    }
}
