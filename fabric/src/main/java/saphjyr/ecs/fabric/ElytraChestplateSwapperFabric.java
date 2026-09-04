package saphjyr.ecs.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import saphjyr.ecs.ECSKeybind;

/** Fabric (and Quilt) client entrypoint. */
public class ElytraChestplateSwapperFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        KeyMappingHelper.registerKeyMapping(ECSKeybind.create());
    }
}
