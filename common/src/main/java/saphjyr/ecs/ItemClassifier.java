package saphjyr.ecs;

import java.util.Locale;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Reduces a stack to the only distinction {@link SwapPlanner} cares about.
 *
 * This is the one piece of the swap that has to look at real items, so it is
 * kept as small as possible; the end-to-end coverage for it lives in the Fabric
 * client game tests.
 */
public final class ItemClassifier {

    private ItemClassifier() {
    }

    public static ChestItem classify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ChestItem.NONE;
        if (isElytra(stack)) return ChestItem.ELYTRA;
        if (isChestplate(stack)) return ChestItem.CHESTPLATE;
        return ChestItem.OTHER;
    }

    public static boolean isElytra(ItemStack stack) {
        return stack.has(DataComponents.GLIDER);
    }

    public static boolean isChestplate(ItemStack stack) {
        if (!stack.has(DataComponents.EQUIPPABLE)) {
            return false;
        }

        if (stack.getItem() == Items.ELYTRA) {
            return false; // Elytra is not a chestplate
        }

        var equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot() != EquipmentSlot.CHEST) {
            return false; // Check if the item is in the chest slot
        }

        // Locale.ROOT: a Turkish locale lowercases "I" to a dotless i, which
        // would stop this matching
        if (!stack.getItem().toString().toLowerCase(Locale.ROOT).contains("chestplate")) {
            return false; // Not a chestplate by name
        }

        return true;
    }
}
