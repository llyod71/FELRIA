# FELRIA owner-only voice interaction

Status: v0.3.0 adds an Android authentication gate; v0.5.0 adds deliberate, owner-approved encrypted voice practice. Speaker matching, trustworthy enrollment, voice-first operation and automatic voice command authorization remain design requirements. Voice commands are disabled until they can be verified.

## Principle
FELRIA must not treat a shared wake word or a speech-to-text transcript as proof of identity. Owner-only voice interaction is a gate for spoken requests and personal responses, not an independently reliable identity authenticator. Unknown speakers, uncertain matches, absent enrollment, and verification errors must fail closed. No permissions or sensitive information are released on a failed check.

## Enrollment and private profile
- The owner deliberately starts enrollment after Android device authentication (strong supported biometrics or device credential).
- Obtain several consented recordings under representative conditions: normal voice, quieter speech and different microphone or headset conditions. Evaluate quality and reject unusable samples.
- Compute a local speaker template using an independently obtained or properly licensed speaker-verification component. Encrypt the template with Android Keystore-backed protection, in app-private no-backup storage. Do not retain raw audio by default or upload the template.
- Template changes, re-enrollment, and deletion require Android owner authentication. Never expand the owner's profile based on unknown speakers or unattended background audio. Explicit owner-verified corrections may be reviewed and used for adaptation.
- The user's preferred form of address is editable locally and not hardcoded in this public repository.

## App entry and authentication fallback
- Every cold launch, whether from the launcher or another app, starts on a nonprivate locked screen. Any app transition that pauses the private activity relocks, stops speech and dismisses private dialogs. No remembered unlocked state is persisted.
- Current implementation: Android BiometricPrompt accepts BIOMETRIC_STRONG or DEVICE_CREDENTIAL, with a secure screen lock required. Canceled, unavailable or failed authentication leaves access locked. No app-stored credential, custom camera face image, or voice recording.
- Future: after owner enrollment, either manual opening or an invocation to open FELRIA will request local speaker verification. Unknown or uncertain speakers receive only a generic denial ("I cannot open FELRIA. Voice not recognized."). No action or personal content is granted. If the owner cannot speak, allow system authentication as a deliberate recovery option. Even if speaker matching succeeds, protect the private interface with Android authentication; voice alone must not unlock private data.
- The system controls which strong biometrics are available. Native face unlock on some phones is not a strong app biometric and cannot be guaranteed as an app authentication fallback. Use an eligible strong biometric (such as fingerprint) or native PIN/pattern/password when necessary. Device credentials and eligible enrolled biometrics authenticate a device-authorized user, not a specific owner; never share credentials or enroll another person's biometrics if owner-only access is required.
- Voice checks for ordinary commands and an independently protected session for sensitive functions must be enforced centrally as future entry points (assistant service, notification actions, widgets and deep links) are added. Do not accept commands directly from external intents or speech transcripts.

## Runtime flow
1. A local wake-word listener activates a limited command capture window.
2. Verify the speaker on-device, independently of transcription. Reject uncertain scores, insufficient speech, replay/spoofing signals and ambiguous multiple-speaker audio.
3. If no match, respond only with a generic denial, for example "Voice not recognized. Command declined." Do not disclose the owner's identity, notifications, memory or other personal information.
4. If matched, interpret the command and apply existing safe action allowlists, OS permissions, lock-screen restrictions and confirmations. Provide only authorized output. A short authenticated session must expire, and commands require the speaker check again when appropriate; never carry authorization over to an unknown speaker.
5. Sensitive functions (memory access or export, changing permissions, account or financial actions, publishing, security changes, re-enrollment and destructive operations) require independent Android strong biometric or device-credential authentication and specific user confirmation as appropriate. Never treat voice alone as strong authentication.
6. When riding, keep requests brief; defer tasks that require visual interaction or strong authentication until stationary. Never play distracting video.

## Lock-screen invocation and unlock requests
- Support the owner's "unlock my phone" command only after local speaker verification and through a supported lock-screen assistant invocation. Availability and background hotword operation must be tested on the target Android device.
- Recognizing the owner's voice does not itself unlock a secured device. Request dismissal through Android's official KeyguardManager API from an eligible visible activity; Android determines whether the lock can be dismissed or its system credential prompt is required. The user must complete required fingerprint/device-credential authentication through Android.
- When the owner has configured Samsung's native face unlock, wake the screen where the OS permits and let the system perform its own face recognition. If the system accepts it and no other credentials are required, unlock may complete without a touch. FELRIA cannot force a face scan, replace Samsung biometrics, or guarantee hands-free unlock. Retain fingerprint/PIN fallback. Native face unlock also operates independently of FELRIA when the user wakes the phone through other means.
- Do not record, store, replay or enter the user's PIN, automate the lock-screen UI, request root, disable the lock, alter trusted-device security settings, or try to bypass Android security. No private data or privileged commands before the OS confirms unlock. Decline requests from unknown speakers; cancel requests when authentication fails.
- On-device voice verification and the system credential prompt should not require internet when local components are installed. If verification is unavailable, deny the request.
- Reference: https://developer.android.com/reference/android/app/KeyguardManager#requestDismissKeyguard(android.app.Activity,android.app.KeyguardManager.KeyguardDismissCallback)

## Testing and deployment
Voice characteristics change and a bad microphone, noise, illness, whispering or Bluetooth audio can cause mismatches. We cannot promise all voice variations will match. Test false-accept and false-reject behavior with independently obtained and authorized data; include legitimate variations and playback/synthetic voice resistance. Keep thresholds validated and prefer rejection to unauthorized actions. Do not claim voice matching makes the assistant unhackable; recorded or synthetic voices may impersonate the owner. Strong Android authentication remains required for sensitive actions. Include a clear opt-out and protected reset path.

No voice templates or training audio may enter the public repository. No user-specific personal identifiers in source or logs. References:
- https://developer.android.com/identity/sign-in/biometric-auth
- https://pages.nist.gov/800-63-4/sp800-63b/authenticators/

## v0.3.0 manual acceptance checks (not yet device tested)
1. On cold launch or launch through another assistant, verify no private interface or data appears before the OS prompt succeeds.
2. Cancel or fail authentication; check that only the lock screen is shown and no command runs.
3. Successfully authenticate by eligible fingerprint or device credential; test a typed command and an explicit memory note.
4. Open private memory, go Home or lock the phone, and return; validate the private dialog is gone and a new verification is required.
5. Check that screenshots and overview previews do not expose private content; rotate/recreate the activity and verify it is locked.
6. With no secure screen lock, confirm app entry is refused. Test offline mode and verify voice commands are unavailable rather than accepted without owner verification.
7. Test updates with the same signing certificate and stable package ID before trusting the app with important data.

References for gate: https://developer.android.com/reference/android/hardware/biometrics/BiometricPrompt.Builder and https://developer.android.com/identity/sign-in/biometric-auth

## v0.5.0 voice practice acceptance tests (device testing pending)
- Navigate to Owner voice practice after Android and version activation; require fresh platform identity verification. Deny mic permission and verify no capture. Grant permission and reopen practice; recording must never begin automatically.
- Explicitly record a short prompt spoken by the owner, then save only after confirmation. The practice vault is separate from private notes and stores a manually supplied label and encrypted PCM audio, not a vendor-generated transcript. Limit 24 samples, six seconds each. The count is not a voice-identity confidence score.
- Cancel during recording, leave app, rotate or lock screen; microphone capture stops, discarded in-memory samples are wiped and no sample is saved without explicit confirmation. Inspect app-private storage for absence of plaintext raw audio; test deleting all samples and the vault key.
- Test silence rejection, microphone failure and interruptions. Do not infer speaker identity from these recordings yet. Validate future independent models using a representative authorized validation set and replay/spoof resistance.

## v0.9.0 transcription preview
Owner-authenticated offline speech testing is separate from owner verification. A Vosk native recognizer can transcribe a deliberately captured sample while offline, without automatically storing or executing the result. A transcription that contains FELRIA's name is not proof of owner identity. Actual speaker embedding enrollment, calibration against authorized negatives and replay/spoof testing remain required before voice commands or background wake-word acceptance. See [offline speech](offline-speech.md).
