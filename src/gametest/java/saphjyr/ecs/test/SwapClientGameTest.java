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

import java.util.ArrayList;
import java.util.List;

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

    @FunctionalInterface
    private interface TestCase {
        void run(ClientGameTestContext context, TestServerContext server);
    }

    private final List<String> results = new ArrayList<>();
    private int failed;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            singleplayer.getClientLevel().waitForChunksRender();

            TestServerContext server = singleplayer.getServer();

            run(context, server, "emptyChestEquipsElytra", this::emptyChestEquipsElytra);
            run(context, server, "emptyChestWithoutElytraDoesNothing", this::emptyChestWithoutElytraDoesNothing);
            run(context, server, "wornElytraSwapsToChestplate", this::wornElytraSwapsToChestplate);
            run(context, server, "wornChestplateSwapsToElytra", this::wornChestplateSwapsToElytra);
            run(context, server, "wornChestplateWithoutElytraDoesNothing", this::wornChestplateWithoutElytraDoesNothing);
            run(context, server, "elytraInOffhandIsEquipped", this::elytraInOffhandIsEquipped);
            run(context, server, "elytraInHotbarIsEquipped", this::elytraInHotbarIsEquipped);
            run(context, server, "mainInventoryIsPreferredOverHotbar", this::mainInventoryIsPreferredOverHotbar);
            run(context, server, "deadPlayerDoesNotSwap", this::deadPlayerDoesNotSwap);
            run(context, server, "swapWorksInInventoryScreen", this::swapWorksInInventoryScreen);
            run(context, server, "otherScreensDoNotSwap", this::otherScreensDoNotSwap);
            run(context, server, "repeatedPressOnlySwapsOnce", this::repeatedPressOnlySwapsOnce);
        }

        run(context, null, "swapSurvivesServerLatency", (ctx, unused) -> swapSurvivesServerLatency(ctx));

        report();
    }

    private void run(ClientGameTestContext context, TestServerContext server, String name, TestCase test) {
        try {
            test.run(context, server);
            results.add(SwapTestSupport.PASS_MARKER + " " + name);
        } catch (Throwable t) {
            failed++;
            results.add(SwapTestSupport.FAIL_MARKER + " " + name + ": " + t);
            recover(context);
        }
    }

    // A failed case can leave a screen open or the keybind held, which would
    // cascade into every case after it
    private void recover(ClientGameTestContext context) {
        try {
            context.runOnClient(client -> {
                saphjyr.ecs.ElytraChestplateSwapperClient.keyBinding.setPressedBypass(false);
                client.setScreenAndShow(null);
            });
            SwapTestSupport.settle(context);
        } catch (Throwable ignored) {
            // Nothing better to do, the summary already records the failure
        }
    }

    private void report() {
        System.out.println(SwapTestSupport.SUMMARY_MARKER + " begin");
        results.forEach(System.out::println);
        System.out.println(SwapTestSupport.SUMMARY_MARKER + " "
                + (results.size() - failed) + " passed, " + failed + " failed, " + results.size() + " total");
        System.out.println(SwapTestSupport.SUMMARY_MARKER + " end");

        if (failed > 0) {
            throw new AssertionError(failed + " client game test(s) failed");
        }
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
