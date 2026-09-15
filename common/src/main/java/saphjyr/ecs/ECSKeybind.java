package saphjyr.ecs;

import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * Owns the mod's key mapping. Each loader module creates it once during its own
 * client setup and registers it through that loader's API; everything else
 * reads it from here.
 */
public final class ECSKeybind {

    public static final String TRANSLATION_KEY = "key.ecs.swap";
    // 26.3 swapped GLFW for SDL, so key codes are Minecraft's own values now
    // rather than GLFW's. InputConstants is where they live.
    public static final int DEFAULT_KEY = InputConstants.KEY_GRAVE;

    /**
     * Logged once the keybind exists. scripts/smoke_client.sh watches for this
     * when it launches each loader's client: seeing it proves the loader found
     * the mod, read its manifest, loaded the entrypoint and ran client setup.
     */
    public static final String READY_MARKER = "[ECS-READY] swap keybind registered";

    private static final Logger LOGGER = LoggerFactory.getLogger("elytra-chestplate-swapper");

    private static SwapKeyBinding instance;

    private ECSKeybind() {
    }

    /** Creates the key mapping, for the loader module to hand to its registry. */
    public static SwapKeyBinding create() {
        if (instance == null) {
            KeyMapping.Category category = KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath("ecs", "swap"));
            instance = new SwapKeyBinding(TRANSLATION_KEY, DEFAULT_KEY, category);
            LOGGER.info(READY_MARKER);
        }
        return instance;
    }

    /** The registered key mapping, or null before client setup has run. */
    public static SwapKeyBinding get() {
        return instance;
    }
}
