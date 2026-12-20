# 🎬 Sturdy Fishstick Extensions

## Nuvio 18+ · Mobile and PC

The hosted Nuvio addon remains available at
`https://sturdyfishstick.onrender.com/manifest.json`.
It supplies the SturdyFishstick catalog and its own video IDs. The optional
plugin manifests below resolve those IDs when the Nuvio client passes them
to plugins. They cannot match unrelated TMDB movie IDs to individual videos.

### Mobile Streams

```text
https://raw.githubusercontent.com/techmind09/sturdyfishstick/main/nuvio/clients/mobile/streams/manifest.json
```

### Mobile Providers

```text
https://raw.githubusercontent.com/techmind09/sturdyfishstick/main/nuvio/clients/mobile/providers/manifest.json
```

### PC Streams

```text
https://raw.githubusercontent.com/techmind09/sturdyfishstick/main/nuvio/clients/pc/streams/manifest.json
```

### PC Providers

```text
https://raw.githubusercontent.com/techmind09/sturdyfishstick/main/nuvio/clients/pc/providers/manifest.json
```

Add the appropriate URL under Settings → Media → Plugins. Enable Streams
for fewer requests, or Providers for individual source selection. The hosted
addon is added under Addons. The two plugin modes share the same resolver.
The server shares concurrent searches and caches successful results for
45 seconds. A cold host or an upstream site may still delay or fail.

A collection of custom CloudStream plugins for multilingual streaming.

## ✨ Features

- 🌐 Multiple streaming providers
- 🗣️ Hindi and English content support
- 🎥 Movie and series providers
- ⚡ Easy CloudStream integration
- 🛠️ Built with Kotlin and Gradle

## 📲 Installation

1. Open CloudStream.
2. Go to **Settings → Extensions**.
3. Select **Add Repository**.
4. Paste the repository URL below.
5. Install your preferred plugins.

### 🔗 Repository URL

```text
https://raw.githubusercontent.com/techmind09/sturdyfishstick/builds/repo.json
```

## 🌐 Nuvio manifest

Live Nuvio manifest URL:

```text
https://sturdyfishstick.onrender.com/manifest.json
```

Render may take a few seconds to wake after inactivity.

## 🛠️ Build from Source

```bash
git clone https://github.com/techmind09/sturdyfishstick.git
cd sturdyfishstick
./gradlew build
```

## 👨‍💻 Developer

**Techmind09**

## 💬 Community

[Telegram](https://t.me/nuviodhamaka)

## ⚠️ Disclaimer

This repository contains third-party plugins, including adult-content providers. Use responsibly and follow applicable laws.

## ⭐ Support

If you find this project useful, consider giving it a star on GitHub!
