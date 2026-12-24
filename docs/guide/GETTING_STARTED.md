# Get started

[Documentation](../README.md) · [Troubleshooting](TROUBLESHOOTING.md)

Vitreo runs on Android 12 and newer. Its interface is in English. No Google
account, Google Play services, root or accessibility service is required.

## Install and choose Home

1. Download the `.apk` asset from the [latest stable release](https://github.com/sPROFFEs/vitreo-launcher/releases/latest).
   The source-code ZIP is not an installable app.
2. Open the APK and allow installation for the downloading app if Android asks.
3. Choose **Vitreo** in Android's default Home-app settings. You can also use
   **Settings → Default launcher** inside Vitreo.

Keep Android's original launcher installed. Change the default Home app in
Android Settings whenever you want to switch back.

## Find your way around

| Action | Result |
| --- | --- |
| Swipe right from the first Home page | Today: widgets and suggestions, or optional news |
| Swipe left past the last Home page | App Library |
| Tap Search or pull down outside a panel gesture zone | Local app search |
| Hold an app | App actions; start moving it to arrange Home |
| Tap the gear in Today or Edit Home Screen | Settings |
| Pull down below Android's status bar on the right | Control Center, when enabled |

Use **Settings → Themes & Icons** for iOS 26, iOS 16 Classic or Cyberpunk.
[Themes & wallpapers](THEMES.md) explains character palettes, motion and icon packs.

## Optional integrations

Control Center starts enabled. Connected media, Notification Center, the custom
status bar, notification island, custom Lock Screen, depth and news are optional.
Enabling a feature does not grant its Android permissions automatically.

- [Panels](PANELS.md): controls, notification access and gesture zones.
- [Island](NOTIFICATION_ISLAND.md): alert overlay and placement.
- [Lock Screen](LOCK_SCREEN.md): preview first; Android keeps authentication.
- [News & updates](NEWS_AND_UPDATES.md): sources and installation consent.

## Keep your layout

Use **Settings → Layout & Backup → Export Layout** before a reset or device change.
Import restores the app arrangement and appearance. Photos, Android widget IDs,
recent-app suggestions and device-local activation/permissions are not transferred.
Choose the photo again and add widgets on the destination device.

Release APK updates preserve data when the app ID and signing identity match.
Debug and Preview have separate app IDs and temporary development signatures;
they do not update a release installation. See [signing](../development/SIGNING.md).

## Optional system keyboard

Open **Settings → Keyboard → Manage keyboards**, enable **Vitreo Keyboard**
in Android and return to **Choose keyboard**. Android asks for confirmation
because a keyboard can enter text across apps. You can switch back via the
globe or the system keyboard picker. No companion app is needed.

Search **Languages** for a language or layout. Select several to cycle with
the globe, or clear the selection to follow Android (English fallback).
Hold the globe for the system picker. The 100 profiles include regional and
alternate layouts. Chinese uses Zhengma codes and a candidate strip. Japanese
uses kana without kanji conversion. Korean and Vietnamese include basic
Hangul and Telex composition. Choose Home, Light, Dark or Cyber.
Adjust the number row, spacing, height, haptics, capitalization, double-space
period and hold delay. Reopen the keyboard to apply changes. Hold Space and
drag horizontally to move the cursor, hold a vowel and slide for accents,
or double-tap Shift for Caps Lock. Tap the smiley to open the emoji panel, choose
one of nine categories and scroll vertically. Hold an emoji to see available
skin tones, then tap a variant. The clock tab shows up to 48 recently used
emojis, including the variants you chose. Private fields hide the tab and skip
recording. Tap ABC to return to typing. Only glyphs
supported by your device are shown. If the smiley is hidden, set the utility
key to Emoji in Keyboard settings.
Predictive typing, swipe typing and dictation are not included.

### Keyboard size and feedback

Choose **Portrait** or **Landscape** in Size & position to adjust height
and letter size (50–150%) and add a bottom offset (0–60 dp) independently.
Vitreo limits row height on small screens to keep the editor visible. Enable
the landscape full-screen editor if desired and the target app allows it.
Set horizontal and vertical gaps separately (0–10 dp). One-handed mode
aligns the keys left or right at 70–90% of the available width.

Choose what appears on Space, whether Space leaves the symbols layer and
whether to show Emoji, a comma or neither next to it. Enable number or
symbol hints to insert them with a long press. Turning off merged hints
gives the hinted character priority over accents. Number hints hide when
the dedicated number row is enabled. Adjust the hold time (100–700 ms),
key previews, haptics, click sounds and capital labels under Keyboard.
Previews and click sounds are disabled for password and private editors.
Resetting the keyboard appearance and typing preferences keeps your languages.
