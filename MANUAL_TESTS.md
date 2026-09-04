# Manual tests

`./scripts/test_ecs.sh` covers what can be automated. This file covers what
cannot, so a release is only signed off once every case below has been walked
through.

## What is already automated

| Stage | What it covers | Loaders |
|---|---|---|
| JUnit (`common/`) | Which slot the swap picks: search order, hotbar/off-hand/main-inventory preference, worn-item handling, the dead-player guard | all three, since the code is shared |
| Jar validation | Manifest parses, mod id, expanded version, entrypoint class shipped, mixin config and its targets shipped | all three |
| Load smoke (`smoke_client.sh`) | The loader's real client starts, finds the mod, loads its entrypoint, registers the keybind and mounts its resource and data packs cleanly | NeoForge, Forge |
| Fabric client game tests | The full swap end to end in a real client: screens, key input, packet round-trip | Fabric only |

## Why NeoForge and Forge need manual testing

Fabric is the only loader with a client gametest API. NeoForge and Forge both
have server-side GameTest, but this mod is client-only — there is no player,
keybind, screen or `Minecraft` instance on a dedicated server, so a server
GameTest cannot exercise any of it.

The shared logic is identical on all three loaders and is covered by JUnit. What
genuinely differs per loader is the thin layer around it:

- how the keybind gets registered (`RegisterKeyMappingsEvent` vs Fabric's `KeyMappingHelper`)
- whether vanilla still calls `KeyMapping.setDown`, which `SwapKeyBinding` overrides
- whether `KeyboardMixin` applies, since each loader patches key handling differently

The first of those is now automated: `scripts/smoke_client.sh` launches each
loader's client and waits for the mod to log that it registered its keybind. So
section 1 below is a re-check rather than the primary test. The remaining two
still need a person, because they only show up when keys are actually pressed.

## Mod ids differ per loader

Fabric and Quilt use `elytra-chestplate-swapper`; Forge and NeoForge use
`elytra_chestplate_swapper`, because they reject hyphens. If a loader reports
"Invalid modId found" the two have drifted apart, and the jar validation in
`scripts/test_ecs.sh` should have caught it.

## Setup

Launch a development client for the loader under test:

```bash
./gradlew :fabric:runClient
./gradlew :neoforge:runClient
./gradlew :forge:runClient
```

Or build the jars and drop them into a real instance:

```bash
./scripts/build_mod.sh
# build/libs/elytra-chestplate-swapper-<loader>-<version>.jar
```

Put yourself in survival, and keep an elytra and a diamond chestplate handy.

Run every case on **each of NeoForge and Forge**. On Fabric they are already
automated, so only re-run them there if you changed something Fabric-specific.

---

## 1. The keybind is registered

1. Open Options → Controls → Key Binds.
2. Find the **Swap** category.

- [ ] The category exists and contains one binding, bound to `` ` `` by default.
- [ ] The binding's name is translated, not a raw `key.ecs.swap` string.

Covers each loader's key-mapping registration, which is the single
loader-specific line in each module.

## 2. Swapping with no screen open

Start with an empty chest slot and an elytra in the main inventory.

- [ ] Press `` ` ``: the elytra is equipped.
- [ ] Press `` ` `` again with a chestplate in the inventory: the chestplate is worn and the elytra returns to the inventory.
- [ ] Press `` ` `` again: the elytra is worn again.
- [ ] Nothing is duplicated or lost — the inventory still holds exactly one elytra and one chestplate across the whole sequence.

Covers `KeyMapping.setDown` still being called by vanilla on this loader.

## 3. Swapping with the inventory open

- [ ] Open the inventory, press `` ` ``: the swap happens with the screen open.
- [ ] Open the creative inventory, go to the survival-inventory tab, press `` ` ``: the swap happens.
- [ ] In any other creative tab, press `` ` ``: nothing happens.

Covers `KeyboardMixin` applying on this loader; this is the path most likely to
differ, since the mixin bypasses normal keybind handling.

## 4. Other screens are left alone

- [ ] Open the pause menu, press `` ` ``: nothing is swapped.
- [ ] Open a chest, press `` ` ``: nothing is swapped.
- [ ] Open the chat box and type `` ` ``: the character is typed, and nothing is swapped.

The chat case matters: the mixin sees the raw key event, so a regression here
would swap armour while the player is typing.

## 5. Held and repeated presses

- [ ] Hold `` ` `` down for several seconds: the swap happens exactly once, not repeatedly.
- [ ] Release and press again: it swaps again.

Covers the `pressedBypass` edge detection in `SwapKeyBinding`.

## 6. Rebinding

- [ ] Rebind the swap key to something else, e.g. `V`. Pressing `V` swaps.
- [ ] The old `` ` `` key no longer swaps.
- [ ] Unbind the key entirely: nothing swaps, and no error appears in the log.

`KeyboardMixin` compares against the currently bound key, so an unbound key
(`GLFW_KEY_UNKNOWN`) must not match every key press.

## 7. Edge cases

- [ ] With nothing swappable in the inventory, pressing the key does nothing and logs nothing.
- [ ] Wearing something that is neither an elytra nor a chestplate, pressing the key leaves it alone.
- [ ] While dead, on the respawn screen, pressing the key does nothing.
- [ ] On a multiplayer server, the swap works and survives rapid repeated presses without item loss.

## 8. Startup and world loading

- [ ] The client starts with no mod-related errors in the log.
- [ ] No "Missing metadata in pack" or "Missing data pack" warning naming this mod.
- [ ] **Create a new world and play for a minute.** A pack that fails to mount
      only surfaces here: the integrated server crashes on the first block
      update with "Can not retrieve LootModifierManager until resources have
      loaded once", long after the mod itself loaded fine.
- [ ] The mod appears in the loader's mod list with its name, icon and version.
- [ ] Pressing the key on the title screen, before joining a world, does not crash.

The last one matters because `ECSKeybind.get()` can be read before a world
exists; `KeyboardMixin` null-checks it for this reason.

---

## Recording a run

| Loader | Version tested | Date | Result |
|---|---|---|---|
| NeoForge | | | |
| Forge | | | |
| Quilt (Fabric jar) | | | |

Quilt is worth a spot check when the Fabric entrypoint changes: it runs the
Fabric jar through Quilt Loader's Fabric compatibility, which is close to but
not identical to Fabric Loader.
