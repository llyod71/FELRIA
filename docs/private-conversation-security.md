# FELRIA v0.8.0 — private conversation security

## Boundaries and honest limitations
Private command text and future private dialogue are session-only unless the owner explicitly saves an encrypted note. No auto transcript history, analytics, remote chat, cloud ASR upload or remote personal model training. Practice audio remains in a separate encrypted local vault and is only recorded with foreground consent. No API key, audio, notes or private transcript in public GitHub source or logs. Backup and device-transfer exclusions remain in place. There is no promise of unhackability, protection against a compromised/rooted Android OS, insecure system keyboard, accessibility malware, physical camera, deliberate owner copying/retyping or an untrusted modified APK. Android FLAG_SECURE is a standard capture mitigation, not absolute DRM. Device biometrics authenticate an authorized device user, not a specific individual.

Wispr Flow is not connected and cannot process private conversations under the privacy requirement, because its transcription is cloud-based. Do not connect hosted AI or speech providers to private mode, even temporarily. Future independent ASR, TTS and conversational models must run locally and be independently evaluated. System TTS may be a separate vendor app even when its voice is advertised offline; only fixed nonprivate alerts and explicitly public results are sent by this release. Private response text stays visible locally. This is a temporary capability tradeoff until embedded offline speech synthesis is ready.

## Public research boundary
The owner may still ask for public weather, sports/web or Wikipedia information. The app shows an editable standalone public query and identifies the destination before sending any request; it never appends memories, chat history, raw owner audio, credentials, contact lists or private profile. Common credentials, emails, long numeric identifiers and explicit private-data phrases are blocked by a local guard before connection. This guard is intentionally limited: semantic personal information, someone's name or arbitrary secrets can still pass. The owner must not approve personal text as a public search. Search providers see the approved query, normal network metadata and potentially browser history. Direct provider hosts are bounded and fixed, and returned data cannot execute commands.

Network Lockdown is an additional owner-controlled switch: when enabled, cancel pending and active foreground lookup work, block public direct fetch and web links, and disable automatic knowledge collection. Check lock again at the network boundary. If a request was already sent, cancellation cannot recall it. Re-enable public research only after fresh platform authentication plus upgrade key; optional learning must be enabled again separately. Lockdown is app-enforced and not a firewall: other installed apps and Android have their own networking. Do not claim it blocks all phone traffic or arbitrary modified future code.

## Manual leakage reduction
- Android Keystore-backed local encrypted vaults, app auth, separate upgrade verifier, no automatic backups. No private history display in recent apps or normal screenshots due to secure windows.
- Hide third-party app overlays on Android 12+ and reject obscured touches on protected controls. Request no autofill/content capture and no IME personalized-learning. Restrict app copy/cut/share text actions and long-click menus; no chat export/share function. These hints and flags do not guarantee behavior of every keyboard, content capture service or privileged OS component. A user may still physically capture or repeat conversations.
- Development APKs are debuggable; never treat them as production-secure. Before storing sensitive information, create an owner-controlled release signing identity outside the public repository, use a non-debuggable signed build, verify dependency/supply chain and update continuity, and test security controls on the actual device. Do not store PINs or secrets in FELRIA's note memory.

## Acceptance checks (not yet device tested)
1. Enter and save an explicit harmless note, exit/reopen, check no storage of incidental command history, auth gate and screenshot behavior. Verify existing encrypted data still opens after a valid same-signed upgrade.
2. Attempt public search with email, long numeric identifier, password/API-key assignment or private conversation phrase. Confirm rejection before connection. Edit a safe public query and confirm provider receives only reviewed text; inspect outgoing traffic in a test environment.
3. Enable lockdown with an approved waiting query and active learning; verify queue canceled and no future app provider traffic while locked, including after rotation/relaunch. Re-enable only after identity + key; background learning stays off. Test cancellation of in-flight operations; already-sent request cannot be un-sent.
4. Inspect private reply calls: no user-personal text to TTS or external cloud services. Nonprivate alert/forecast text only with installed advertised-offline voice. Test no speech where not supported.
5. Check clipboard action rejection, no autofill/keyboard learning requests, overlay rejection, secure dialogs, app relock, deletion of explicitly recorded sample vault and no cloud backup. Test a supported Android version and recognize OS-level limitations.
6. Verify release signing before storing real private data, and do not claim the debug APK has passed an independent security audit.

References:
- https://developer.android.com/privacy-and-security/keystore
- https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_SECURE
- https://developer.android.com/privacy-and-security/risks/tapjacking
- https://developer.android.com/reference/android/view/inputmethod/EditorInfo#IME_FLAG_NO_PERSONALIZED_LEARNING
- https://developer.android.com/reference/android/view/View#setImportantForContentCapture(int)
- https://wisprflow.ai/data-controls

## v0.9.0 offline speech test
Uses a pinned-version Vosk Android runtime and optional explicit download of official public model artifacts from alphacephei.com. Model downloads disclose normal network metadata, not voice, personal data, keys or conversation history; Network Lockdown prevents downloads but not local inference. Model installation uses fixed URLs, no redirects, caps, safe extraction and private no-backup storage. Upstream signed hash verification, dependency review, production signing and device security testing remain necessary. Recognition receives only deliberate foreground PCM and displays a private transient transcript. No cloud ASR, no saving or command execution. The debug APK remains unsuitable for sensitive private speech.
