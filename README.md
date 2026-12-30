# Needle

**Just pure you, your music and customizations.**

Needle is an Android player for the music files on your phone. No ads, no account, no internet permission. It takes its idea from the player skins of the 2000s: music is personal, so your player should be too.

![Three themes made in Needle: Neon Drive, Strawberry Milk and Firefly Forest](docs/screenshots/themes.webp)

*These three themes were made for this page. The songs, bands and covers are made up.*

## Download

Get the newest APK from [Releases](https://github.com/Vice20-05/needle/releases/latest) and open it on your phone. You need Android 12 or newer. Android will ask you to allow installing from your browser or file manager, and may warn you because Needle isn't from the Play Store.

## Make it yours

The theme editor is built into the app. Start from one of your images or from a built-in theme, then change:

- **Background:** your own image, moved, zoomed and blurred the way you like
- **Stickers:** cut out of any image, with the background removed if you want, then placed, resized and rotated
- **Buttons:** your own images for play, pause, previous, next and shuffle
- **Seek bar:** nine styles, from a plain line to lightning, beads or bars that dance to the music, in any colour or as a rainbow, with your own image as the dot
- **Visualizer:** street fog, a thin line, a skyline whose windows light up, bars, or your own images hopping to the beat
- **Album cover:** a CD case or a spinning record with a needle, tinted or pumping with the bass
- **Colours:** your own, or taken from the cover of each song

![The theme editor: all themes, the parts of a theme, seek bar styles, and placing a sticker](docs/screenshots/editor.webp)

## Everything else

- Songs, artists, albums, folders, favourites and playlists, with sorting and a fast scroll strip
- Search by title, artist or album, with or without accents
- Tap the artist or album in the player to open its page
- A shuffle that saves the songs you just heard for later
- Queue, repeat and a sleep timer
- Edit the title, artist and album of a song; the file is only replaced once the new copy has been checked
- Messy file names are tidied up in the app, without touching your files
- Handles libraries with well over a thousand songs

![The library: albums in two themes, an artist's page, and search](docs/screenshots/library.webp)

## Privacy

Needle doesn't ask for Android's internet permission, so it can't send anything anywhere. It reads your music, and Android asks you before it changes or deletes a file.

## Build it

You need Android 12 or newer on the phone, and the Android SDK on your computer.

```bash
./gradlew assembleDebug
```

The app is then in `app/build/outputs/apk/debug/`. It is written in Kotlin with Jetpack Compose and Media3.

## Credits

Made by **Vice**, because I was fed up with my old music player. Built with help from [Claude Code](https://claude.com/claude-code).

The fonts are under the SIL Open Font License; see [docs/licences](docs/licences).

## License

Needle is free software under the [GNU General Public License v3.0](LICENSE). You can use, change and share it; if you share a changed version, share its code too.
