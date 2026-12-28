# Eclipse Styles

A client-side Fabric mod for Minecraft. Change textures, sounds and cosmetics in an in-game menu (key **J**).
By sengx & zynkk_. Formerly called Lunar styles.

## Which file do I need?

| Minecraft | File | Source code |
|---|---|---|
| 1.21.11 | `eclipse-styles-mc1.21.11-2.19.0.jar` | [main](https://github.com/sengx111/eclipse-styles/tree/main) |
| 26.1.2 | `eclipse-styles-mc26.1.2-2.19.0.jar` | [mc-26.1.2](https://github.com/sengx111/eclipse-styles/tree/mc-26.1.2) |
| 26.2 | `eclipse-styles-mc26.2-2.19.0.jar` | [mc-26.2](https://github.com/sengx111/eclipse-styles/tree/mc-26.2) |
| 26.3 | `eclipse-styles-mc26.3-2.19.0.jar` | [mc-26.3](https://github.com/sengx111/eclipse-styles/tree/mc-26.3) |

You also need Fabric Loader 0.17.0 or newer and the Fabric API for your version of Minecraft. All files are on the [release page](https://github.com/sengx111/eclipse-styles/releases/latest). This branch is the source code for Minecraft 1.21.11.

## Is it safe?

You do not have to trust us, the complete source code is here.

- The mod opens no internet connections of its own and uses no webhooks.
- It does not read your login token or passwords.
- It downloads and installs nothing. The only other program it opens is your file manager, when you click a button that opens a folder.
- It saves its files only in your Minecraft folder. Other files are only read when you import them yourself (plus Windows fonts for the font tab).
- To show cosmetics and the moon to other players with the mod, it sends normal client setting packets to the Minecraft server you are playing on. See [EclipseSignal.java](src/main/java/dev/texturestyles/EclipseSignal.java) and [EclipseTag.java](src/main/java/dev/texturestyles/EclipseTag.java).

### Check the download

The SHA-256 of every file is on the [release page](https://github.com/sengx111/eclipse-styles/releases/latest).

On Windows: `Get-FileHash eclipse-styles-mc1.21.11-2.19.0.jar`

## Build it yourself

You need Gradle 9.9.4 and Java 25 or newer.

```
gradle build -x runClientGameTest
```

The mod is then in `build/libs`.

## Your own packs

The folders in `src/main/resources/resourcepacks` contain no packs on purpose. Put in only packs you are allowed to use.

## License

[MIT](LICENSE)
