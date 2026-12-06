# Discover: the games you can port, and your files for them

The **Discover** tab (the fourth tab of the phone app, `feature/discover/`) lists every game the porter
knows — the rows of [PORT_CHECKLIST.md](PORT_CHECKLIST.md), the same list the Builds page's
"supported games" cover shows — and ties the player's own game files to them: the dumps on the
phone, in the player's own Premiumize cloud and on the player's own server. It is Marquee's library
search and file linking (`Garrietta/ONE-Launcher`, branch `marquee-redesign`) carried over to nx2Arm's
catalog and look.

## What the page shows

- **The list** (left): every game, with its status dot (green playable, yellow work in progress or
  boots, orange experimental, grey profile only), its title ID, and a chip for every source that has
  a file for it. Search by name or title ID; filter by *All*, *Ported* (has an `android.tsv`), *Has
  files*, *Ready to port* (ported and a base game dump is somewhere).
- **The game** (right): its status and the checklist's facts, its files (base game, update, DLC; where
  each is; matched by title ID or by name), and the three things a port needs — the base game's dump
  on the phone, `prod.keys`, and the port on the Builds tab.
- **The actions**: *Download* fetches a file from a server or the cloud; *Unpack* takes the dumps out
  of a `.zip`; *Port* hands a dump on the phone to the Builds page as its target (the same door the
  library's build button uses). The gamepad works too: up/down walk the list, confirm takes the first
  action.

## Sources

Opened with **Sources** on the page. Everything is the player's own; nothing is prefilled.

| Source | What is read | Kept where |
|---|---|---|
| Your server | A standard HTTP directory listing (Apache `mod_autoindex`, nginx `autoindex`, Python's `http.server`) and its subfolders (3 levels, 60 pages at most), or a JSON file list. Optional HTTP Basic auth. | The URL and user in the app's prefs; the password encrypted with a key of the phone's keystore |
| Premiumize | The files already in the player's own cloud (`/item/listall`), and one file's link (`/item/details`) right before its download. No transfers, no cache search, no hoster links. | The API key, encrypted the same way |
| This phone | The downloads folder (always), and any folder the player adds (4 levels down). | The folder list in the app's prefs |

The JSON file list is the shape Marquee reads (and its `json-adapter.py` writes):

```json
[
  {"name": "Celeste [01002B30028F6000][v0].nsp", "url": "files/Celeste.nsp", "size": 1234567},
  {"name": "Something", "url": "magnet:?xt=urn:btih:…", "kind": "magnet"}
]
```

`name` and `url` are needed (a relative `url` resolves against the list's own address); `size` and
`kind` are optional, other fields are ignored. A **magnet entry is skipped** and only counted: the
porter needs the dump on the phone, and the app is not a torrent client. A JSON object (a catalog
feed) or a web page that is not a directory listing is refused, with the reason shown on the source.

Plain `http://` is allowed (the manifest's `usesCleartextTraffic`): a home server usually serves it.

## Matching (`domain/discover/`)

1. A file has to be a dump: `.nsp`, `.nsz`, `.xci`, `.xcz` — from its name or its URL — or a `.zip`.
2. **By title ID** when the name carries one: the update's ID (`…800`) and a DLC's (`…+0x1000+n`)
   lead back to the base game by clearing the low 13 bits. An ID that is not in the list matches
   nothing.
3. **By name** otherwise: the title's words on both sides (tags in brackets and parentheses, the
   extension, accents and dump noise dropped; numbers and roman numerals kept, so *Bayonetta 2* is not
   *Bayonetta 3*). The shared words must explain 90% of the smaller title, two words must be shared
   (or all of the game's), the two titles must be at least half the same words, and only the
   best-scoring games keep the file. A region tag on the file picks the regional release
   (*Unicorn Overlord (Asia)*) when it can.
4. The same file in several places is shown once: the phone's copy, then the cloud's, then the
   server's.

A by-name match is labelled as one; the porter's own read of the dump (the Builds page) is what says
which game it is.

## Downloads

A file goes to `Download/nx2arm/<Game name> [<title ID>]/` when the app has the all-files access (the
app's own external folder otherwise): one folder per game, so the base game, its update and its DLC
sit side by side where the porter looks for them. The bytes land in a `.part` file that is put in
place only when whole; a transfer that is cut off resumes where it stopped (a `Range` request, three
times). A downloaded `.zip` is unpacked into the same folder and removed. A foreground service
(`DownloadService`) keeps the process alive while anything is downloading, with the progress in its
notification.

## Building this fork

This fork is its own app, so it installs beside the official nx2arm: the id is `com.nx.arm.marquee`
and the home screen calls it **nx2marquee**. Every build is signed with the fork's key,
`android/signing/nx2marquee.p12` (a PKCS#12 keystore, alias `nx2marquee`, its key encrypted with a
random password), so each build installs over the one before it. The password is not in the
repository: it is the repository secret `NX2A_KEYSTORE_PASSWORD`, and a build without it stops rather
than ship an APK signed with a throwaway key.

A push of the `nx2marquee` branch (or *Run workflow* on the *Android app* workflow) builds the APK;
it is the run's artifact `nx2arm-android-apk`. The fork's app keeps the upstream's version name, so it
takes its game profiles package from the upstream release of that version.

## What is verified, and what is not

- Unit tests cover the catalog, the title IDs, the matching, the listings and the file names
  (`android/app/src/test/java/com/nx/android/domain/discover/`); every one of the checklist's 217
  games matches a file named after it, and only regional twins share a file.
- The directory-listing parser was run against a real Python `http.server` page.
- The data layer, the service and the view model were type-checked against the platform's
  `android.jar`; the Compose screens only against stand-ins of the Compose API. A Gradle build
  (the *Android app* workflow, or `build_apk.sh`) is the real compile check.
- Nothing has run on a device yet.
