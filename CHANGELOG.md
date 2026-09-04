# Changelog

## Version 1

Used for version 1.21.4 and prior.  
Check [https://github.com/Saphjyr/ElytraChestplateSwapper](https://github.com/Saphjyr/ElytraChestplateSwapper)

## Version 2

Used for version 1.21.5 and later.  

### 2.1.0

- Added NeoForge and Forge support, alongside Fabric and Quilt
- Split the project into a shared `common` module and one module per loader, so
  the mod's logic exists once and is compiled for every loader
- Added a JUnit suite covering the swap logic on every loader, and jar
  validation for each loader's manifest, entrypoint and mixin config

### 2.0.0

- Setup a clean repository (without the template mod git history)
- Updated to the new Fabric project structure
