# Attunement

Place a block and it slowly turns into another one. What it becomes can depend on the dimension, what is around it, the time, the weather, what you feed it and much more. Pack makers set it up with small JSON files, or with commands in the game.

- Needed on the server and on clients. JEI and Jade are optional.
- Only Attuned Stone changes by default. Ordinary blocks are left alone until you add a rule for them.

## Download

| Minecraft | Loader | Java | State | File |
|---|---|---|---|---|
| 1.21.1 | NeoForge 21.1.200 or newer | 21 | Release | [1.0.0](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.0) |
| 1.21.1 | Fabric, with Fabric API 0.116.0 or newer | 21 | Beta | [1.0.0 beta](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.0-beta) |
| 1.20.1 | Forge 47.1.3 or newer | 17 | Beta | [1.0.0 beta](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.0-beta) |
| 1.20.1 | Fabric, with Fabric API 0.92.2 or newer | 17 | Beta | [1.0.0 beta](https://github.com/RickHinfelaar/Attunement/releases/tag/v1.0.0-beta) |

Pick the file for your Minecraft version and loader. Rules work the same in all of them, but 1.20.1 only has the blocks and items of that version. The beta versions pass the same automatic tests on a server, but what you see has had little or no testing by eye. [Tell us](https://github.com/RickHinfelaar/Attunement/issues) if something looks wrong.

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
