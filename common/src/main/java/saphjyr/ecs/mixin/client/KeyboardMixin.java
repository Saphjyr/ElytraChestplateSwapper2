package saphjyr.ecs.mixin.client;

import saphjyr.ecs.ECSKeybind;
import saphjyr.ecs.SwapKeyBinding;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;

@Mixin(KeyboardHandler.class)
public class KeyboardMixin {

    @Inject(method = "keyPress", at = @At(value = "HEAD"))
	private void onKey(long window, int action, KeyEvent keyEvent, CallbackInfo callbackInfo) {
        SwapKeyBinding keyBinding = ECSKeybind.get();

        // Key presses can arrive before the loader has run client setup
        if (keyBinding == null) return;

        int boundKey = keyBinding.getKey().getValue();

        if (boundKey == GLFW.GLFW_KEY_UNKNOWN || boundKey != keyEvent.key()) {
            return;
        }

        switch (action) {
            case GLFW.GLFW_PRESS -> keyBinding.setPressedBypass(true);
            case GLFW.GLFW_RELEASE -> keyBinding.setPressedBypass(false);
            default -> { }
        }
	}
}
