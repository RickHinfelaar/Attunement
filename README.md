# Attunement

Place a block and it slowly turns into another one. What it becomes can depend on the dimension, what is around it, the time, the weather, what you feed it and much more. Pack makers set it up with small JSON files, or with commands in the game.

- Needed on the server and on clients. JEI and Jade are optional.
- Only Attuned Stone changes by default. Ordinary blocks are left alone until you add a rule for them.

## Download

| Minecraft | Loader | Java | File |
|---|---|---|---|
| 1.21.1 | NeoForge 21.1.200 or newer | 21 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 1.21.1 | Fabric, with Fabric API 0.116.0 or newer | 21 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.3 | NeoForge 26.3.0.119 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.3 | Fabric 0.19.3 or newer, with Fabric API 0.170.0 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.2 | NeoForge 26.2.0.95 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.2 | Fabric 0.18.4 or newer, with Fabric API 0.161.2 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.1.2 | NeoForge 26.1.2.130 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 26.1.2 | Fabric 0.18.4 or newer, with Fabric API 0.155.5 or newer | 25 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 1.21.11 | NeoForge 21.11.48 or newer | 21 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 1.21.11 | Fabric 0.17.3 or newer, with Fabric API 0.141.7 or newer | 21 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 1.20.1 | Forge 47.1.3 or newer | 17 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |
| 1.20.1 | Fabric, with Fabric API 0.92.2 or newer | 17 | [1.0.2](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.2) |

Pick the file for your Minecraft version and loader. Rules work the same in all of them, but 1.20.1 only has the blocks and items of that version. [Tell us](https://github.com/RickHinfelaar/Attunement/issues) if something looks wrong.

## Quickstart

1. Put the jar in the `mods` folder and start the game once. It makes the folder `config/attunement`.
2. Create `config/attunement/stone.json`:

   ```json
   {
     "input": "minecraft:cobblestone",
     "output": "minecraft:stone"
   }
   ```

3. Type `/reload` in the game. Operators see how many rules loaded, and a link to any mistakes.
4. Place a new block of cobblestone. After ten seconds it is stone.

The same with a command, without a file:

```
/attunement add my_rule minecraft:cobblestone minecraft:stone 10s
```

Nothing happens? Look at the block and type `/attunement inspect`.

## Documentation

The [wiki](https://attunement.rickscreations.nl/) has every setting, rules to copy, a starter kit for modpacks and help when something does not work.

## Building

```
./gradlew build
```

Every version has its jar in its own folder, such as `neoforge-1.21.1/build/libs`. To build only one: `./gradlew :fabric-1.21.1:build`.

`core` holds the rules and has no Minecraft code in it. `neoforge-1.21.1` connects it to the game. The other folders use that same code while they build. Their `names.gradle` lists what is different.

## License

[MIT](LICENSE). Use it in any modpack.
