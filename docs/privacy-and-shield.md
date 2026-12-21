# FELRIA privacy and Shield

## Local-first data
- Use no-backup app-internal storage for private records and Android Keystore-backed authenticated encryption. Explicit notes are the initial local-memory feature; do not log everything said or capture raw call audio.
- Disable automatic cloud backup and device-transfer backup through app configuration. Provide user-controlled deletion. No automatic cloud upload, account, or remote database required.
- The earlier prototype delegated speech-to-text to an installed recognizer that could process audio remotely. v0.3.0 disables speech input until local owner voice verification is available. For sensitive note entry use typed input. Never send private memory to a third-party AI by default.
- Optional web research uses permitted services, with clear disclosure and only necessary query data; no private conversation sync or sending contact lists, call contents, or credentials.
- Model inference should increasingly run locally. If resource-intensive nonpersonal model training is needed on external compute, it must be an opt-in process with clear data and cost limits; personal memory stays local. Uninstalling the app or losing the phone may mean losing notes and model files. Future optional encrypted local export must be user-initiated.

## Initial hardening
The starter now has cleartext-denial network settings, backup exclusions, explicit local memory consent and an encrypted memory vault. v0.4.0 declares INTERNET, ACCESS_NETWORK_STATE and RECEIVE_BOOT_COMPLETED for the opt-in public knowledge job. Its opt-in background job makes only a fixed HTTPS Wikipedia API request, with no private data, follows no redirects and caps response size. v0.6.0 adds separate explicitly confirmed foreground research: city names/coordinates selected by the user to Open-Meteo, topic text to a supported Wikipedia edition, or a query opened in the browser. No memory, voice, precise device location or upgrade key is sent. Direct requests have fixed hosts, bounded bodies and no redirects. The journal is app-private no-backup storage for public text; unlike personal notes, its public article extracts are not encrypted. Applications launched by FELRIA have their own behavior. TTS selects an advertised offline voice only; if no suitable offline voice is installed, replies are displayed as text.

## Owner verification
See [owner-only voice interaction](owner-voice-verification.md). v0.3.0 uses a system-authenticated, fail-closed entry screen, relocks on pause and blocks screen capture. Future local voice matching will gate spoken requests, with Android authentication for private app entry, sensitive actions and voice enrollment. Do not rely on voice alone as strong authentication.

## Threat monitoring: phased defensive scope
- Initial check: report whether a secure screen lock is configured and the installed security patch date. These checks do NOT establish that the device is uncompromised.
- Future: check accessible security indicators, app permission changes where the OS permits, known suspicious links supplied by the user and supported integrity signals. Distinguish evidence, suspicion and unknown status. Show concrete recommended actions and avoid false claims.
- Use system security settings and Play Protect workflows rather than bypassing Android restrictions. Only request the least necessary permissions. Do not scan other apps' private storage, intercept encrypted traffic, monitor people without consent, root the phone, or evade Android security.
- Ask before disabling or uninstalling apps, revoking permissions, changing security settings, or taking destructive actions. Explain the issue and offer a system-supported path to remediation.
- Prevent untrusted web content and AI model output from directly executing Android actions. Validate action parameters, use allowlists and require confirmation for high-impact operations. Deny sensitive access by default.
- Release builds must use controlled signing credentials, dependency review, secure update verification, security tests and rollback. Never commit private signing keys or personal memory to GitHub.
- No claim of perfect protection. Standard apps cannot predict every attack, audit the entire OS, or guarantee removal of all malware. Maintain Android updates and Google Play Protect.

References:
- https://developer.android.com/privacy-and-security/keystore
- https://developer.android.com/privacy-and-security/security-best-practices
- https://developer.android.com/identity/data/autobackup
- https://developer.android.com/training/package-visibility
- https://support.google.com/android/answer/2812853

Status: The app entry gate, upgrade authorization and optional public knowledge collection require target-device validation. The learning scheduler is disabled by default. A ten-letter key is an additional local control, not a substitute for signing or strong system authentication. Advanced threat detection is future work.

Foreground requests are canceled on app pause (an already sent request may still be processed by its provider); results are discarded if the session has locked. Android Internet panel retries retain one explicitly approved question in process memory and require a restored authenticated interface. With v0.7.0, after 30 minutes a renewed confirmation is required but retyping is not. The owner can cancel at any time, a new approved query replaces the old, and the queue is lost on process death/reboot. No disk persistence or background network listener. An app cannot silently enable modern Android radio settings. Browser visits are subject to the browser's own privacy and history behavior.

## v0.8.0 privacy boundary
See [private conversation security](private-conversation-security.md). No private chat transcript goes to cloud ASR or a hosted language model; Wispr Flow is disconnected because cloud transcription conflicts with private conversational confidentiality. Public research requires separate editable review and known-secret/identifier checks; the guard cannot detect every private detail. Network Lockdown blocks direct public research/learning and app-mediated web links, and re-enabling requires fresh Android auth plus upgrade key. Private replies are text-only for now rather than delivered to an external system TTS engine, while the app may speak fixed nonprivate alerts and public query results with an advertised offline voice. Disable app-provided clipboard copy/cut/share, request no autofill/IME learning/content-capture and hide overlays where Android supports it. These are defense-in-depth controls, not guarantees against compromised OS, keyboards, accessibility tools, physical capture or deliberate owner disclosure. Debug CI builds are not trustworthy production releases.
