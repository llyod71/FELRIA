# 0.19.1 — offline neural voice compatibility
The reported Android Logcat shows an ART native abort on the worker thread:
`NoSuchMethodError` for a Kotlin synthetic callback's `invoke([F)Ljava/lang/Integer;`,
through `OfflineTts.generateWithCallbackImpl` and `NeuralVoiceEngine.submit`.
The native callback method lookup fails before Kotlin exception handling can
recover. Replace the JNI callback entry point with the same pinned Sherpa-ONNX
1.12.34 runtime's callback-free `OfflineTts.generate` method. This preserves
the original model, speaker ID, speed, full-buffer PCM playback and measured
audio energy without requiring Kotlin callback ABI compatibility.

Keep inference on the single worker. Existing epoch checks before and after
generation, sample wiping, disposal of stale clips on the main thread, lock
and timeout invalidation, and private speech boundaries are unchanged.
Cancellation is logical rather than immediate native interruption: a bounded
in-progress generation may finish but cannot play after invalidation.
No new dependency, permission or model download. App ID/signing stay unchanged.

## Acceptance checks on Android 14
- Install as an update over 0.19.0 with the same signature and model installed.
- Generate a novel English sentence (not a bundled clip) via Speak new text.
- Test another sentence and confirm actual audio-reactive movement.
- Stop during generation; verify no late playback. Lock or background while
  generating; verify no late playback and that reopening requires authentication.
- Verify no crash for usual greetings, typed commands, reviewed mic input and
  public reference queries. Confirm private text is never forwarded to a network
  or system fallback. Inspect Logcat for any new fatal native failures.
The patch addresses the demonstrated callback failure, not every possible
native-runtime fault. A successful build alone cannot certify device stability.
