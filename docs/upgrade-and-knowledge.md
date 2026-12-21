# FELRIA v0.4.0 — upgrade control, knowledge and expressive speech

## Owner-controlled upgrades
A 10-letter uniform random uppercase secret, generated on-device after fresh Android authentication, is an additional feature-activation factor. It is displayed once in a protected window; the app retains a keyed HMAC-SHA256 verifier protected by an Android Keystore secret, not the displayed key. Key input is masked; no secret goes through speech, app logs, network, or public source. The five-attempt cap persists across restarts and requires explicit recovery through fresh Android authentication. Recovery replaces the key and invalidates the old one. The short code is not a strong stand-alone credential. People who know the device credential or have an eligible enrolled biometric may be able to recover it; device/app-data resets erase local state. No guarantee against root, modified APKs or a compromised OS/keyboard.

Initial setup requires key generation before private use. Later installed version codes require key verification and explicit activation. Existing feature authorization also requires the current key. Future privileges, model promotions and changes to enabled capabilities must use the same protected authorization boundary. Stopping learning is allowed without the key after app authentication, for privacy and control. Android itself enforces update signing: the in-app key cannot prevent a signed APK from being installed by the OS, protect a malicious replacement that disregards the gate or unlock the phone. Establish persistent owner-controlled signing before relying on in-place updates and never commit signing material.

## Daily knowledge collection
- Disabled until explicitly enabled using the upgrade key. A persisted Android JobScheduler job targets roughly 12-hour intervals, with an unmetered network and battery-not-low constraints; v0.7.0 additionally requires charging to reduce drain away from a charger. The OS may defer or skip background runs, especially with battery restrictions, force-stop or no usable connection. Do not promise exact day/night times.
- Fetch a bounded plain-text introductory extract from the English Wikipedia Action API, restricted to a fixed public HTTPS endpoint. No private query, device data, personal memory, voice, account or upgrade credential in the request. The destination sees normal network metadata and the application User-Agent.
- Save at most 40 public entries in app-private no-backup storage, with source revision URL, retrieval date and licensing notice. Retain article history attribution: https://creativecommons.org/licenses/by-sa/4.0/. Text may include additional third-party rights; honor source notices. Unverified extracts are reference data, not instructions, private memories or training labels. Never execute text as code.
- A new entry changes the authenticated welcome message and appears in the learning journal. The owner can read, pause and clear it. The initial journal is not a knowledge reasoning engine and cannot guarantee accuracy. No cloud upload or automatic personal-data synchronization.
- Future authorized data connectors can add sources, retrieval, fact verification, summaries and question answering under licensing and privacy controls. Separate supervised model training and evaluation from reference collection; do not scrape other AI outputs to train a competing model. Weight upgrades require candidate tests and owner approval. No unattended modification of app code, permissions or security rules.

## Voice and simulated emotion
A user-selectable installed offline TTS voice, relaxed speech rate and conversational wording give a basic starting point; installed voice quality varies. A friendly thank-you reply can briefly turn the core pink as a simulated blush. A fully human-sounding female voice, context-sensitive timing/emotional expression, avatar facial animation and fluent conversation require further licensed speech/animation/model components. Do not claim actual feelings or consciousness. Voice-first access requires separately validated owner-speaker recognition.

## Device acceptance tests (not yet run)
1. Start with no upgrade key; after device authentication, confirm private functions require initial key generation and a second native authentication. Check key is ten letters and displayed once, including after restarting.
2. Verify the correct key opens feature authorization; wrong key fails and attempt count persists. Five failures lock feature access. Cancel recovery; verify no change. Complete recovery; old key fails.
3. For a same-signed higher version fixture, verify version activation requires the existing key after Android authentication. A canceled or invalid attempt cannot access new features. The app should not clear encrypted notes.
4. With collection off, verify no scheduled knowledge request. Enable it with the key, inspect schedule and test while charging and under Wi-Fi/adequate battery. Test failed network responses and no permission to read private notes. Check article attribution and bounded history; pause/clear journal.
5. Verify relock on pause, no private previews, no spoken key, and no voice command execution. Pick offline voice, test greeting and thank-you animation.
6. Validate on the Samsung target, with controlled release signing before storing valuable data.

References:
- https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec
- https://developer.android.com/reference/android/app/job/JobInfo.Builder
- https://developer.android.com/studio/publish/app-signing
- https://www.mediawiki.org/wiki/API:Random
- https://www.mediawiki.org/wiki/Extension:TextExtracts
- https://attribution.wikimedia.org/technical-implementation.html
