package saphjyr.ecs.mixin.client;

import saphjyr.ecs.ECSKeybind;
import saphjyr.ecs.SwapKeyBinding;

import com.mojang.blaze3d.platform.InputConstants;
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

        // matches() covers both the unbound key and the wrong key
        if (!keyBinding.matches(keyEvent)) {
            return;
        }

        switch (action) {
            case InputConstants.PRESS -> keyBinding.setPressedBypass(true);
            case InputConstants.RELEASE -> keyBinding.setPressedBypass(false);
            default -> { }
        }
	}
}
