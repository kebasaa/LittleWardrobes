# Privacy policy of Little Wardrobes

Last updated: 22 December 2026. This policy covers the Android app Little Wardrobes (`io.github.kebasaa.littlewardrobes`), from version 0.9 on.

Little Wardrobes is free software made by one developer, kebasaa. It has no server, no account and no tracking. **The developer never receives any of your data**: there is nowhere for it to go.

## What the app stores, and where

Everything you enter stays on your phone, in the app's private storage:

- the profiles of your children and of a pregnancy: name, date of birth or due date, a boy, a girl or neither, birth weight and length, and a profile picture;
- clothes, shoes and essentials, with sizes, counts and notes;
- measurements (height, weight, head circumference, foot length), clothing and shoe sizes, milestones, special events and pregnancy check-ups, with your notes;
- photos and videos that you add, kept as the original files you chose or took, without changes;
- the settings of the app, and the names of your household's paired phones with their certificates.

The app does not read your location, contacts, or any other data on the phone. It only gets the photos and videos you pick with Android's photo picker or take with the camera for it. A photo keeps whatever information the file itself contains. Android's photo picker normally removes the location from photos before the app receives them.

## Who it is shared with

- **Your household's phones.** If you pair phones by scanning a QR code, they sync directly with each other over your local Wi-Fi network. Syncing includes photos and videos and is encrypted (TLS, with keys exchanged through the QR code). It starts when you tap "Sync now", right after pairing, or once a day if you turn that on. The app connects only to private addresses on your local network, never to the internet. A phone that was invited with "viewing only" receives everything but sends nothing back except its own name.
- **Google backup, only if you turn it on.** Backup to your Google account is off by default. If you turn it on in Settings, Android's backup includes the database and the settings, but not your photos and videos. Google's privacy policy applies to that backup. A direct transfer to a new phone with Android's own tool always includes everything.
- **Exports, only where you save them.** An export is a ZIP file with your records, photos and videos, of one child or the whole family. It goes where you choose to save it or share it. The growth report is a PDF file with a child's name, date of birth and measurements, saved where you choose. Neither is encrypted, so keep them in a safe place.

Nothing else: no analytics, no advertising, no crash reports, no third-party services. The app contains no code that would send data anywhere but to your own paired phones.

## Permissions

| Permission | Why |
|---|---|
| Internet, network state, Wi-Fi state, Wi-Fi multicast | Only to find your household's phones on the local network and sync with them. The app talks to no server. |
| Camera | Only to scan the QR code of another phone when pairing, and for the photos and videos you take for the app. It is asked for when the camera is about to open. |
| Notifications (Android 13 and newer) | Only for the reminders you turn on (sizes, photos) and to tell you that a daily sync brought something to review. It is asked for when you turn one on. |
| Start after a restart, keep the phone awake, foreground service | Added by Android's WorkManager library, which runs the reminders and the daily sync at the right time, also after the phone restarts. |
| An internal permission of the app (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by Android's AndroidX library. It keeps other apps from sending the app internal messages. |

## Children

The app is made for parents, not for children. It stores information about your children because you enter it, only on your devices.

## Deleting your data

- "Remove child" deletes a child's profile, records, photos and videos from the phone. On paired phones the app asks first whether they should delete it too. Only a phone with "viewing only" follows without asking.
- Uninstalling the app deletes everything the app stored on that phone. This does not delete your exports or a Google backup you turned on. You can delete such a backup in your Google account settings.

## Changes and contact

Changes to this policy are published in this file, in the app's repository: <https://github.com/kebasaa/LittleWardrobes/blob/main/PRIVACY.md>. For questions, open an issue at <https://github.com/kebasaa/LittleWardrobes/issues>.
