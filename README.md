# Attunement

Place a block and it slowly turns into another one. What it becomes can depend on the dimension, what is around it, the time, the weather, what you feed it and much more. Pack makers set it up with small JSON files, or with commands in the game.

- Minecraft 1.21.1, NeoForge 21.1.200 or newer, Java 21. Needed on the server and on clients.
- No other mods are required. JEI and Jade are optional.
- Only Attuned Stone changes by default. Ordinary blocks are left alone until you add a rule for them.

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

The jar is then in `neoforge-1.21.1/build/libs`. `core` holds the rules and has no Minecraft code in it. `neoforge-1.21.1` connects it to the game.

## License

[MIT](LICENSE). Use it in any modpack.
