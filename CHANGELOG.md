# Changelog

## 1.0.3

- Formation planes of Applied Energistics 2 and ExtendedAE now start Attunement, like other block placers. So do the placer of Oritech, the builder of RFTools and the drones of PneumaticCraft.
- `"fake_players": false` now also keeps those machines out.
- Scaffolding placed by clicking the side of another one now knows what it stands on.

## 1.0.2

- Minecraft 26.3, 26.2 and 1.21.11, for NeoForge and Fabric.
- NeoForge 26.1.2: a chunk with charging blocks could be dark when you came back to it, and up to a minute of progress could get lost.

## 1.0.1

- Minecraft 26.1.2, for NeoForge and Fabric.
- Works with building tools that announce a block before they place it, such as Construction Sticks.
- Rules for lily pads and frogspawn start when a player places one.
- Fabric: a block that changes because of the one you place, such as a lamp next to a redstone torch, no longer counts as placed by you.
- Fabric: JEI shows fluids as a full slot.
- 1.20.1: the light on blocks in the 3D scene of JEI comes from the right side.

## 1.0.0

First release, for Minecraft 1.21.1 on NeoForge. The versions for Fabric 1.21.1, Forge 1.20.1 and Fabric 1.20.1 are in beta.

- Placed blocks charge and turn into other blocks, by JSON rules in `config/attunement` or a data pack.
- Conditions, feeding, boosters, stages, limits, actions, and what happens when a block is broken halfway.
- Attuned Stone, with an outcome for every dimension and five vanilla boosters.
- Rules can be made, changed, copied, switched off, undone and shared with commands.
- Presets for server load and for effects, and a pace for the built-in rules.
- JEI pages with a 3D scene, and Jade support.
- A wiki for pack developers, with recipes, a starter kit, a JSON Schema for editors and a text file for AI assistants.
- Limits on uses count for the whole server, over all dimensions.
