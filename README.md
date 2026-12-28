# Audium

A free, self-hosted Android player for your own NAS:

- **Music** from Navidrome (albums, playlists, search, shuffle).
- **Audiobooks and podcasts** from Audiobookshelf, with progress synced back to the server.
- **Pauses the moment the car or headphones disconnect.** It never carries on through the phone speaker.
- **Keeps playing through dead zones.** The next songs in your queue (5 by default, adjustable) are saved to the phone ahead of time.
- **Save books and episodes to the phone** for fully offline listening.

Works over Tailscale: put your Tailscale address (for example `http://my-nas:13378`) in Settings.

## Installing and updates

Download `Audium.apk` from the newest release on this repository's **Releases** page and open it on your phone.
After that, Audium checks for new releases itself and offers to install them (Settings, Updates).

Each change saved to `main` is built by GitHub. Releases are only published once the signing key
is saved in the repository's Actions secrets as `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.
