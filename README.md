# Ore Tracker (NeoForge 1.21.1, Client-Only)

Client-only Minecraft NeoForge 1.21.1 mod that glows vanilla and modded ores, plus any specific vanilla or modded blocks, merging grouped blocks into one unified glowing vein.

## Features
- **Client-only**: Safe to use on vanilla or modded servers without installing the mod on the server (`dist = Dist.CLIENT`).
- **Separate Unbound Keybinds** (**Options -> Controls -> Key Binds -> Ore Tracker**):
  - `Toggle Ore Highlight (Vanilla & Modded)` (Unbound) - glows all vanilla + modded ores (`#c:ores` + `*_ore` / `ancient_debris` fallback).
  - `Toggle Selected Block Highlight` (Unbound) - glows your chosen vanilla & modded blocks independently.
  - `Open Block Picker` (Unbound) - opens the searchable block selector UI.
- **Merged Vein Glow**: Adjacent blocks of the same type merge into one unified glowing vein (interior faces and coplanar grid lines are culled).
- **Automatic Sprite-Matched Colors**:
  - Ores (vanilla and modded) automatically sample the color of their matching material sprite (ingot, gem, coal, dust, raw ore — e.g. Coal Ore glows black from the Coal sprite, modded ores match their ingot/gem sprite, with ore-accent texture fallback if no separate material item exists).
  - Regular vanilla and modded blocks automatically sample their own block/item texture (with block/item tint support) and refresh on resource pack reload.
- **Search by Block or Mod Name**: In the Block Picker (via keybind, Mods -> Ore Tracker -> Config, or `/oretracker gui`), search by specific block name/ID, type a mod name or mod ID (or `@modname`) to list all blocks from that mod, or click **Looked-At** to toggle the block under your crosshair.
- **Client Command**: `/oretracker ores | blocks | add <block> | remove <block> | clear | list | radius <8-64> | gui`

## Build
```powershell
.\gradlew.bat test build
```
Output JAR: `build/libs/oretracker-1.0.2.jar`
