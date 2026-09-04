package saphjyr.ecs;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * Owns the mod's key mapping. Each loader module creates it once during its own
 * client setup and registers it through that loader's API; everything else
 * reads it from here.
 */
public final class ECSKeybind {

    public static final String TRANSLATION_KEY = "key.ecs.swap";
    public static final int DEFAULT_KEY = GLFW.GLFW_KEY_GRAVE_ACCENT;

    private static SwapKeyBinding instance;

    private ECSKeybind() {
    }

    /** Creates the key mapping, for the loader module to hand to its registry. */
    public static SwapKeyBinding create() {
        if (instance == null) {
            KeyMapping.Category category = KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath("ecs", "swap"));
            instance = new SwapKeyBinding(TRANSLATION_KEY, DEFAULT_KEY, category);
        }
        return instance;
    }

    /** The registered key mapping, or null before client setup has run. */
    public static SwapKeyBinding get() {
        return instance;
    }
}
