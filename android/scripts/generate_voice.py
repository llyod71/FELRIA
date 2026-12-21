"""Build-time public voice clips only. No user inputs, private text or recordings."""
import argparse
from pathlib import Path
import struct
import wave
import sherpa_onnx

PHRASES = {
    "sample": "Hello, Master. I'm Felria. It's lovely to hear from you.",
    "hello": "Hi! I am Felria, your personal assistant. How can I help today?",
    "thanks": "You're welcome! That was kind of you.",
    "joke": "Why did the phone need glasses? It lost its contacts!",
    "happy": "I'm glad to hear that! What made your day good?",
    "sad": "I'm sorry you're feeling that way. Would you like to tell me what's on your mind?",
    "unknown": "I don't understand that command yet. Try a greeting, weather, a Wikipedia lookup, or opening YouTube.",
    "volume_up": "Volume increased.",
    "volume_down": "Volume decreased.",
    "youtube": "Opening YouTube.",
    "muted": "Media muted.",
}
parser = argparse.ArgumentParser()
parser.add_argument("model", type=Path)
parser.add_argument("output", type=Path)
args = parser.parse_args()
args.output.mkdir(parents=True, exist_ok=True)
config = sherpa_onnx.OfflineTtsConfig(
    model=sherpa_onnx.OfflineTtsModelConfig(
        vits=sherpa_onnx.OfflineTtsVitsModelConfig(
            model=str(args.model / "en_US-ljspeech-medium.onnx"),
            tokens=str(args.model / "tokens.txt"),
            data_dir=str(args.model / "espeak-ng-data"),
        ),
        num_threads=2,
        debug=False,
    ),
)
assert config.validate()
tts = sherpa_onnx.OfflineTts(config)
for name, text in PHRASES.items():
    if hasattr(sherpa_onnx, "GenerationConfig"):
        generation = sherpa_onnx.GenerationConfig()
        generation.sid = 0
        generation.speed = 0.96
        audio = tts.generate(text, generation)
    else:
        audio = tts.generate(text, sid=0, speed=0.96)
    samples = audio.samples
    assert len(samples) > 1000 and audio.sample_rate > 0, name
    pcm = struct.pack("<" + "h" * len(samples), *(max(-32768, min(32767, int(v * 32767))) for v in samples))
    with wave.open(str(args.output / ("felria_voice_" + name + ".wav")), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(audio.sample_rate)
        out.writeframes(pcm)
    print("Generated public clip", name)
