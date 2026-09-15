# Changelog

## Version 1

Used for version 1.21.4 and prior.  
Check [https://github.com/Saphjyr/ElytraChestplateSwapper](https://github.com/Saphjyr/ElytraChestplateSwapper)

## Version 2

Used for version 1.21.5 and later.  

### 2.1.0

- Updated to Minecraft 26.3, which replaced GLFW with SDL: key codes changed
  value, so the default keybind and the key press handling now read Minecraft's
  own `InputConstants` instead of GLFW's constants
- NeoForge builds against 26.3.0.0-beta, the only NeoForge release for this
  Minecraft version, so the NeoForge jar is published as a beta
- Forge is on hold: it has published no build for Minecraft 26.3
- Added NeoForge and Forge support, alongside Fabric and Quilt
- Split the project into a shared `common` module and one module per loader, so
  the mod's logic exists once and is compiled for every loader
- Added a JUnit suite covering the swap logic on every loader, and jar
  validation for each loader's manifest, entrypoint and mixin config

### 2.0.0

- Setup a clean repository (without the template mod git history)
- Updated to the new Fabric project structure
