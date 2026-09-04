package saphjyr.ecs.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

import saphjyr.ecs.ECSKeybind;

/** NeoForge client entrypoint. */
@Mod(value = "elytra-chestplate-swapper", dist = Dist.CLIENT)
public class ElytraChestplateSwapperNeoForge {

    public ElytraChestplateSwapperNeoForge(IEventBus modBus) {
        modBus.addListener(this::registerKeyMappings);
    }

    private void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ECSKeybind.create());
    }
}
