package saphjyr.ecs.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

import saphjyr.ecs.ECSKeybind;

/**
 * Forge client entrypoint.
 *
 * Forge 26.2 uses EventBus 7, where each event carries its own bus rather than
 * listeners being added to a per-mod bus. Forge's @Mod has no dist attribute, so
 * the client-only registration is guarded explicitly.
 */
@Mod("elytra_chestplate_swapper")
public class ElytraChestplateSwapperForge {

    public ElytraChestplateSwapperForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;

        RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(ECSKeybind.create()));
    }
}
