<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="">

# SMS

A messaging app for Android. No account, no tracking, no ads.

## What it does

- Your conversations: people first, banks, deliveries and codes folded
  apart, the people still waiting for an answer on top.
- The last code received always at hand, copied in one tap.
- Long press a conversation to read and answer it without opening it;
  swipe a message to answer it.
- Photos, videos and group messages (MMS).
- Encrypted chat with other SMS users, found by their phone number:
  read receipts, reactions, photos and files in full quality, voice
  messages, named groups, polls, edit or delete a message for everyone, pinned and
  vanishing messages, and encrypted voice and video calls shown by Dialer; SMS for
  everyone else.
- Send photos, a photo taken now, any file or a contact card; hold the
  microphone for a voice message. Photos leave without their location,
  camera or dates.
- Reply from the notification or from a floating bubble; pin, archive,
  search; links opened without their trackers.
- Links that are not recognized are pointed out before they open, checked
  on the phone (and against a public list of dangerous sites, which can
  be turned off).
- A few seconds to take a message back; send a message later; swipe a
  conversation left to have it back later.
- Effects on a message or across the screen (balloons, confetti,
  fireworks and more), some brought by the words themselves; emoji sent
  alone shown big and moving; bold, italic, underline and strikethrough;
  any emoji as a reaction.
- A background for each conversation: soft lights in a choice of
  colours, the sky of the hour, or the colours of a photo.
- Parcel numbers and appointments found in messages, copied or added to
  the calendar in one tap; a vibration of their own for chosen people.
- In a conversation: search, everything you sent each other (photos,
  files, links, dates, parcels, codes), silence it for a while, a
  reminder to reply, and the encryption's keys to compare.
- Short answers offered for the last message.
- Senders you don't know kept apart, sorted as Transactions and
  Promotions; codes still notify.
- Voice messages written out under them by the Language app, on the phone
  (Android 13 or newer, Language installed).
- Light and dark themes in your wallpaper's colours, pure black, three
  text sizes.
- Screen security: no screenshot, no screen recording, a blank picture
  in recent apps. With Android's Advanced Protection on, Screen security,
  the link check and pictures from strangers held at their safest.

## Install

Android 12 or newer. Install and update it with
[Store](https://github.com/213YaZ786/Store), or download the APK from
[Releases](https://github.com/213YaZ786/SMS/releases); then set SMS as
your messaging app when it asks.

## Check the file

Each release gives the file's SHA-512 and SHA-256 and the SHA-256 of the certificate that signed it.

- The file: `sha512sum SMS-<version>.apk` must give the release's line.
- The certificate: `apksigner verify --print-certs SMS-<version>.apk` must give `f006b86dadc9be1c68deab3f53500dc04f7cb03a69d5bbd79daa0cad8160431b`.
- Where it was built: `gh attestation verify SMS-<version>.apk -R 213YaZ786/SMS`.

## Permissions

- SMS and MMS: your messages, as the messaging app.
- Contacts and phone state: names and photos, your SIMs and numbers.
- Notifications, full screen: new messages and incoming encrypted calls.
- Microphone, camera and location, asked when first used: voice
  messages, photos taken now, calls, sharing your place.
- Own calls and foreground services: encrypted calls, shown by Dialer.
- Start at boot: messages set for later are sent after a restart.
- Hide overlays: other apps' windows kept off the keys and the invite
  code.
- Contacts' private people and shared cards, Language's translation: our
  apps, checked as ours.
- Internet, install packages: the encrypted chat and SMS's own updater,
  off once Store is on the phone.
- Store's door: SMS tells [Store](https://github.com/213YaZ786/Store)
  when it opens and when you leave it, so an update never lands while you
  use it.
- Advanced Protection: whether Android's Advanced Protection is on.

## Privacy

Your messages stay on your phone, with no cloud backup. The connections:
the encrypted chat through chatmail relays (the fastest one, with one
backup), which carry only end-to-end encrypted messages; a link's preview,
only when you tap for it, from public addresses only; the public list of
dangerous sites (URLhaus), once a day when you open SMS; the check for a
new version on GitHub, made by Store when it is installed. The chat, the
list and the check can each be turned off in Settings.

## Thanks

AGPL-3.0 (MIT up to 0.14.14). Bubbles and media in the conversation
port Element X's (AGPL-3.0) and Signal's (AGPL-3.0); the trash ports
Fossify Messages' recycle bin (GPL-3.0); starred messages port Zulip's,
Apache License 2.0; the spam filter ports SpamBlocker's classifier and
order of tests (MIT), AOSP ExtServices' code detection (Apache License 2.0) and
the keyword filters of QUIK and Fossify Messages (GPL-3.0); the unknown senders' filter and the old codes follow
ClearSMS's (Apache License 2.0). Icons from Google's Material Icons, Apache License 2.0. Picture
messages use code from AOSP Messaging, Apache License 2.0 (their layout and names, the subject, the
numbers kept out of a group); a film too big for the carrier is turned into a smaller one with
Media3 Transformer (Apache License 2.0), its size worked out as Signal's (AGPL-3.0); an iPhone's shared place is read after AirMessage's (Apache License 2.0);
reactions sent as an iPhone writes them follow QUIK's (GPL-3.0) and Kotozute's (AGPL-3.0). The keys and
the invite code hide from screenshots and other apps' overlays after Signal's (AGPL-3.0) and Rethink's (Apache License 2.0);
link previews connect only to public addresses, after Stash's (GPL-3.0) and Metrolist's (GPL-3.0); the fuzz test of the
MMS parser (PduFuzzTest, PduVectors) is vibb-launcher's (GPL-3.0). The encrypted
chat runs chatmail core (github.com/chatmail/core), Mozilla Public
License 2.0, downloaded unchanged at build time. Calls use WebRTC's
Android library by webrtc-sdk, MIT License; the wait for a call's network candidates ports
Delta Chat Android's (GPL-3.0). Calls can also run in the system WebView on the call page of
[calls-webapp](https://github.com/deltachat/calls-webapp) (GPL-3.0) and its host bridge from
deltachat-desktop (GPL-3.0), the WebView set up after Element X (AGPL-3.0), its picture drawn into a private
display after Flutter's platform views (BSD-3-Clause). Doodles background: Material Symbols by Google, Apache 2.0. Big emoji and screen effects move with Google's Noto Animated Emoji, CC BY 4.0,
played by Lottie (Airbnb), Apache License 2.0. Links are checked before they open, after
[URLCheck](https://github.com/TrianguloY/URLCheck) (CC BY 4.0); the tracking rules are
[ClearURLs](https://github.com/ClearURLs/Rules) (LGPL-3.0), the site names come from the
[Public Suffix List](https://publicsuffix.org) (MPL-2.0). The video player ports
[DoubleTapPlayerView](https://github.com/vkay94/DoubleTapPlayerView) (MIT, the player's double tap) and
[mpv-android](https://github.com/mpv-android/mpv-android) (MIT, the player's brightness and volume drags).
Exporting and importing messages, and the file's format, port
[SMS Import / Export](https://github.com/tmo1/sms-ie) by Thomas More (GPL-3.0-or-later).
