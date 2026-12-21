# FELRIA — Friendly Electronic Learning, Reasoning and Intelligence Assistant

A personal native Android voice assistant, with an independently developed reasoning model as a future goal.

## Target
- Samsung Galaxy A23 5G, Android 14
- No root; use standard Android permissions.
- Online reasoning/voice recognition when enabled; basic commands should be available without a cloud reasoning service.
- Keep personal data and any credentials out of this public repository.

## Milestone 1 — Android starter
The `android/` module contains a foreground voice/text command prototype with Android speech recognition and speech synthesis. It can open YouTube, open Settings, open Bluetooth settings, adjust media volume, and prepare phone number dialing in the system Phone app. It does not yet listen for a wake word, answer calls, or use Wispr Flow. Speech recognition and speech synthesis capabilities depend on the installed engine. No cloud AI or API keys are included.

Build with JDK 17, Gradle 8.9, and Android SDK Platform 35:
```sh
cd android
gradle :app:assembleDebug
```
APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

## Continual learning and independence
The long-term architecture includes editable personal memory, independent model development, authorized data, controlled scheduled learning, reproducible evaluation, and version rollback. See [the continual-learning design](docs/continual-learning.md). This is a roadmap, not yet implemented.

## Local privacy and Shield
A local-only private memory vault supports explicitly approved notes (not automatic conversation logging). The vault uses Android Keystore AES-GCM and app-private no-backup storage. The app disables backups and disallows cleartext traffic. The first security check reports screen-lock status and the installed security patch date; it does not detect malware. Voice recognition may be performed online by the installed speech service, so FELRIA warns before launching it. Spoken responses use an advertised offline voice if installed. See [the privacy and Shield design](docs/privacy-and-shield.md).

## Owner-only voice interaction
The [owner voice verification design](docs/owner-voice-verification.md) requires local enrolled-speaker matching, fail-closed unknown-voice handling, and separate strong Android authentication for sensitive actions. Voice verification is planned, not yet implemented.

## Next milestones
1. Test the starter on the target phone.
2. Implement optional local command routing and wake-word detection in a user-selected Android assistant service.
3. Integrate Wispr Flow via a secured backend or short-lived access tokens; never embed private API keys.
4. Add user-approved notification/media integration and a reliable hands-free call-control system through Android Telecom.
5. Train and evaluate our own small language model separately using the existing Colab notebook.

The original `Untitled0.ipynb` is retained.
