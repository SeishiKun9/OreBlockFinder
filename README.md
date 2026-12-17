# Ore Tracker (NeoForge 1.21.1, Client-Only)

Client-only Minecraft NeoForge 1.21.1 mod that glows the outer edges of vanilla and modded ores or any selected vanilla/modded blocks, merging grouped blocks into one unified vein outline.

## Features
- **Client-only**: Safe to use on vanilla or modded servers without installing the mod on the server (`dist = Dist.CLIENT`).
- **3 Unbound Keybinds** (**Options -> Controls -> Key Binds -> Ore Tracker**):
  - **Key 1 (`Toggle Highlight`)** (Unbound) - activates/deactivates edge highlighting for the current mode.
  - **Key 2 (`Switch Mode (Ore / Block Tracking)`)** (Unbound) - switches between **Ore Tracking** (vanilla + modded ores) and **Block Tracking** (your selected vanilla/modded blocks).
  - **Key 3 (`Block Search (Block Tracking Only)`)** (Unbound) - opens the searchable Block Search screen (active only while in Block Tracking mode).
- **Edge-Only Merged Vein Glow**: Only the outer block edges glow (no solid face fill) for both ores and blocks; adjacent blocks in a vein merge into one clean outer outline with zero interior grid lines.
- **Automatic Sprite-Matched Colors + Right-Click Override**:
  - Ores (vanilla and modded) automatically sample the color of their matching material sprite (ingot, gem, coal, dust, raw ore — e.g. Coal Ore glows black from the Coal sprite, modded ores match their ingot/gem sprite).
  - Vanilla and modded blocks sample their own block/item texture (with tint support) and refresh on resource pack reload.
  - **Right-click** any row in Block Search (or use `/oretracker color <block> <hex|auto>`) to override a block's glow color.
- **Block Search & Ore Filter UI**:
  - Real 16x16 item sprites (including Water/Lava/modded fluid bucket sprites for `LiquidBlock`s) plus a left glow-color preview bar.
  - Search by specific block name/ID, mod name/ID, or `@modname`; toggle **Show: All / Selected**; switch to the **Tab: Ores** Ore Blacklist to hide noisy common ores from Ore Mode; click **Looked-At** to toggle the block under your crosshair.
  - Switch between **Saved Block Presets** (`Default`, `Loot`, `Nether`, plus custom presets via `/oretracker preset save|use|delete|list <name>`).
- **Compact Mode HUD & Optional Vein Tracers**:
  - Top-left Mode HUD shows active mode, glow status, and live distance to the nearest ore/block (toggleable via UI or `/oretracker hud`).
  - Optional vein tracer lines point to the 24 nearest connected vein centers (toggleable via UI or `/oretracker tracers`).
- **Client Command**: `/oretracker toggle | mode | gui | hud | tracers | add <block> | remove <block> | clear | list | radius <8-64> | color <block> <hex|auto> | ignore <block> | unignore <block> | ignorelist | ignoreclear | preset <list|use|save|delete> [name]`

## Build
```powershell
.\gradlew.bat test build
```
Output JAR: `build/libs/oretracker-1.1.1.jar`
