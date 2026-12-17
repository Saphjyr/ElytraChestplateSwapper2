# Changelog

## Version 1

Used for version 1.21.4 and prior.  
Check [https://github.com/Saphjyr/ElytraChestplateSwapper](https://github.com/Saphjyr/ElytraChestplateSwapper)

## Version 2

Used for version 1.21.5 and later.  

### 2.1.2

- Updated to Minecraft 26.4 on Fabric, NeoForge and Forge
- NeoForge has published only beta builds for Minecraft 26.4, so the NeoForge
  jar is built against 26.4.0.34-beta and published on the beta channel

### 2.1.1

- NeoForge now has a stable Minecraft 26.3 release, so the NeoForge jar is built
  against 26.3.0.115 and published as a release instead of a beta
- Only the NeoForge jar changed: Fabric and Forge stay on 2.1.0

### 2.1.0

- Updated to Minecraft 26.3, which replaced GLFW with SDL: key codes changed
  value, so the default keybind and the key press handling now read Minecraft's
  own `InputConstants` instead of GLFW's constants
- NeoForge has published only beta builds for Minecraft 26.3, so the NeoForge
  jar is built against the latest of those (26.3.0.36-beta) and published on the
  beta channel until a stable NeoForge release appears
- Forge now has a Minecraft 26.3 build (26.3-66.0.8), so the Forge jar is built
  and published as a release alongside Fabric
- Added NeoForge and Forge support, alongside Fabric and Quilt
- Split the project into a shared `common` module and one module per loader, so
  the mod's logic exists once and is compiled for every loader
- Added a JUnit suite covering the swap logic on every loader, and jar
  validation for each loader's manifest, entrypoint and mixin config

### 2.0.0

- Setup a clean repository (without the template mod git history)
- Updated to the new Fabric project structure
