# FELRIA — independent private speech; optional bridge suspended

## Rights and separation
The official Wispr Flow Voice Interface API offers transcription with formatting. Its Terms of Service prohibit using its AI features or outputs to develop, train or improve another AI/ML model; do not extract, distill, reverse engineer, imitate through automated teacher/student labeling, or use its outputs as targets, examples, evaluation or model-selection signals. Use only as conventional user-consented transcription if separately authorized by applicable terms. No copying provider source, speech model or voice assets. A month's use is not evidence of independent capability.

## One-month transition design (suspended for private use as of v0.8.0)
The owner requires that Wispr Flow and other services never receive private dialogue. No cloud bridge is enabled, and it must not be used for any private conversation. The design below is retained only for a possible future separately authorized nonprivate demonstration, never as a private fallback. Local ASR and local owner identity are the primary implementation path.
- When the owner explicitly enables the eventual connector with the upgrade key and grants informed audio-processing consent, a secured backend issues a device-specific lease with a server-recorded start and hard expiry 30 days later. Do not start the lease at app installation. No permanent provider key in the APK, repository, prompts, speech recordings or logs.
- The backend controls token generation and all requests. Use short-lived scoped client authorization when supported; cap token validity at the lease deadline. Refuse new/running sessions after expiry, regardless of device clock or connectivity; terminate active sessions, clear local access data and disable the connector, revoke dedicated provider credentials through supported controls. If revocation is not available programmatically, notify the owner to revoke the key in the provider's dashboard. A backend key may be deleted only if dedicated to this integration; do not revoke credentials shared with other authorized apps. Revoking access does not guarantee deletion of data previously processed by a vendor; use its data controls separately.
- Owner can disconnect earlier, with no silent renewals and no cloud fallback after expiry. The app must show connected/expiry status and preserve typed-command access. The backend, provider account, consented integration and real token lifecycle are not implemented in this release.
- User speech given to a cloud provider is processed off-device; never send private memory, contacts, credentials, call audio or other people's private speech by default. Provider transcription is for the current user request, not model training.

## Independent on-device path
1. Collect optional owner-created readings and user-authored text labels in the dedicated local encrypted practice vault (implemented in v0.5.0). At most 24 bounded clips; no background recording, no automatic enrollment or training. Separate studies require explicit opt-in and suitable data rights. Before any future training/export, provide owner controls and do not upload the practice vault automatically.
2. Benchmark a small properly licensed offline ASR runtime and model (e.g., MIT-licensed Whisper code and weights, appropriate Android runtime, checked artifact hash), for English and other languages requested by the owner. Check target memory, latency, battery and network independence on Galaxy A23 5G. Evaluate independent data only.
3. Develop a separate validated local speaker verifier. Use multi-condition owner recordings, authorized negative evaluation samples and resistance to replay/synthetic speech. Unknown or uncertain voices cannot execute commands. Use Android authentication for sensitive actions and enrollment.
4. Add voice activity detection, pauses and endpointing, explicit interruption handling, punctuation and intent interpretation. Speech recognition, speaker matching, language reasoning and expressive TTS are distinct capabilities.
5. Run acceptance tests using independent test material: recognition and command success, silence and pause timing, noise, accent, offline behavior, memory/latency/battery and false accepts/rejects. Approve new model versions with the protected upgrade key. Never claim the system predicts unspoken thoughts or reliably reads emotions.
6. At day 30 disconnect the temporary integration, even if the local engine isn't ready. If independent voice validation fails, keep typed commands; don't automatically renew the provider connection or grant unverified voice access.

## References
- https://wisprflow.ai/terms-of-service
- https://api-docs.wisprflow.ai/introduction
- https://wisprflow.ai/data-controls
- https://github.com/openai/whisper (MIT-licensed code and weights; candidate, not bundled)
- https://developer.android.com/reference/android/media/AudioRecord

The first 30-day period is a development and evaluation target, not mandatory training from Wispr or a guarantee of accuracy, independence or human-like understanding.

## v0.9.0 local recognition implementation
The Vosk Android runtime (Apache-2.0) is now integrated for deliberate foreground test transcription with approved official small English/Hindi models. This is not vendor-output training or proprietary model distillation. See [offline speech](offline-speech.md); no voice authorization or hotword yet, and no Bengali model bundled. The owner must validate results on the phone before enabling further functionality.
