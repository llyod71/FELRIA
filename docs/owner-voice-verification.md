# AEVIS owner-only voice interaction

Status: design requirement. The current prototype does not yet verify speaker identity.

## Principle
AEVIS must not treat a shared wake word or a speech-to-text transcript as proof of identity. Owner-only voice interaction is a gate for spoken requests and personal responses, not an independently reliable identity authenticator. Unknown speakers, uncertain matches, absent enrollment, and verification errors must fail closed. No permissions or sensitive information are released on a failed check.

## Enrollment and private profile
- The owner deliberately starts enrollment after Android device authentication (strong supported biometrics or device credential).
- Obtain several consented recordings under representative conditions: normal voice, quieter speech and different microphone or headset conditions. Evaluate quality and reject unusable samples.
- Compute a local speaker template using an independently obtained or properly licensed speaker-verification component. Encrypt the template with Android Keystore-backed protection, in app-private no-backup storage. Do not retain raw audio by default or upload the template.
- Template changes, re-enrollment, and deletion require Android owner authentication. Never expand the owner's profile based on unknown speakers or unattended background audio. Explicit owner-verified corrections may be reviewed and used for adaptation.
- The user's preferred form of address is editable locally and not hardcoded in this public repository.

## Runtime flow
1. A local wake-word listener activates a limited command capture window.
2. Verify the speaker on-device, independently of transcription. Reject uncertain scores, insufficient speech, replay/spoofing signals and ambiguous multiple-speaker audio.
3. If no match, respond only with a generic denial, for example "Voice not recognized. Command declined." Do not disclose the owner's identity, notifications, memory or other personal information.
4. If matched, interpret the command and apply existing safe action allowlists, OS permissions, lock-screen restrictions and confirmations. Provide only authorized output. A short authenticated session must expire, and commands require the speaker check again when appropriate; never carry authorization over to an unknown speaker.
5. Sensitive functions (memory access or export, changing permissions, account or financial actions, publishing, security changes, re-enrollment and destructive operations) require independent Android strong biometric or device-credential authentication and specific user confirmation as appropriate. Never treat voice alone as strong authentication.
6. When riding, keep requests brief; defer tasks that require visual interaction or strong authentication until stationary. Never play distracting video.

## Testing and deployment
Voice characteristics change and a bad microphone, noise, illness, whispering or Bluetooth audio can cause mismatches. We cannot promise all voice variations will match. Test false-accept and false-reject behavior with independently obtained and authorized data; include legitimate variations and playback/synthetic voice resistance. Keep thresholds validated and prefer rejection to unauthorized actions. Do not claim voice matching makes the assistant unhackable; recorded or synthetic voices may impersonate the owner. Strong Android authentication remains required for sensitive actions. Include a clear opt-out and protected reset path.

No voice templates or training audio may enter the public repository. No user-specific personal identifiers in source or logs. References:
- https://developer.android.com/identity/sign-in/biometric-auth
- https://pages.nist.gov/800-63-4/sp800-63b/authenticators/
