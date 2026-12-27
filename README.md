# Lunar styles

A client-side Fabric mod for Minecraft 1.21.11. Change textures, sounds and cosmetics in an in-game menu (key **J**).
By sengx & zynkk_.

## Is it safe?

You do not have to trust us, the complete source code is here.

- The mod opens no internet connections of its own and uses no webhooks.
- It does not read your login token or passwords and starts no other programs.
- It saves its files only in your Minecraft folder. Other files are only read when you import them yourself (plus Windows fonts for the font tab).
- To show cosmetics and the moon to other players with the mod, it sends normal client setting packets to the Minecraft server you are playing on. See [LunarSignal.java](src/main/java/dev/texturestyles/LunarSignal.java) and [LunarTag.java](src/main/java/dev/texturestyles/LunarTag.java).

### Check the download

SHA-256 of `lunar-styles-mc1.21.11-2.17.0.jar`:

```
154181FECC61C039F75C43B5A6A8995325F600388457ED3DEA0C528B236AAB7F
```

On Windows: `Get-FileHash lunar-styles-mc1.21.11-2.17.0.jar`

## Build it yourself

You need Gradle 9.9.4 and a current Java version.

```
gradle build -x runClientGameTest
```

The mod is then in `build/libs`.

## Your own packs

The folders in `src/main/resources/resourcepacks` contain no packs on purpose. Put in only packs you are allowed to use.

## License

[MIT](LICENSE)