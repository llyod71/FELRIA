"""Render fixed public dialogue with Kokoro v1.0, never private text."""
import argparse, pathlib, subprocess, struct, wave
import sherpa_onnx
p=argparse.ArgumentParser()
p.add_argument("model",type=pathlib.Path)
p.add_argument("output",type=pathlib.Path)
a=p.parse_args(); a.output.mkdir(parents=True,exist_ok=True)
m=a.model
cfg=sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
    kokoro=sherpa_onnx.OfflineTtsKokoroModelConfig(
        model=str(m/"model.onnx"), voices=str(m/"voices.bin"),tokens=str(m/"tokens.txt"),
        data_dir=str(m/"espeak-ng-data"),
        lexicon=str(m/"lexicon-us-en.txt")+","+str(m/"lexicon-zh.txt")),
    num_threads=2, debug=False))
assert cfg.validate()
tts=sherpa_onnx.OfflineTts(cfg)
phrases={
"sample":"Hey, Master! I'm Felria. It's lovely to hear from you.",
"hello":"Hi! I am Felria, your personal assistant. How can I help today?",
"thanks":"You're welcome! That was kind of you.",
"joke":"Why did the phone need glasses? It lost its contacts!",
"happy":"I'm glad to hear that! What made your day good?",
"sad":"I'm sorry you're feeling that way. Would you like to tell me what's on your mind?",
"unknown":"I don't understand that command yet. Try a greeting, weather, a Wikipedia lookup, or opening YouTube.",
"volume_up":"Volume increased.",
"volume_down":"Volume decreased.",
"youtube":"Opening YouTube.",
"muted":"Media muted.",
}
for name,text in phrases.items():
    # Bella is a documented feminine preset; no assertion of a real speaker's age.
    if hasattr(sherpa_onnx,"GenerationConfig"):
        gen=sherpa_onnx.GenerationConfig();gen.sid=2;gen.speed=1.02
        audio=tts.generate(text,gen)
    else:
        audio=tts.generate(text,sid=2,speed=1.02)
    samples=audio.samples; assert len(samples)>1000 and audio.sample_rate>0,name
    pcm=struct.pack("<"+"h"*len(samples),*(max(-32768,min(32767,int(v*32767))) for v in samples))
    wav=a.output/("felria_voice_"+name+".wav")
    with wave.open(str(wav),"wb") as f:
        f.setnchannels(1);f.setsampwidth(2);f.setframerate(audio.sample_rate);f.writeframes(pcm)
    subprocess.run(["ffmpeg","-nostdin","-v","error","-y","-i",str(wav),"-c:a","libvorbis","-q:a","6",str(wav.with_suffix(".ogg"))],check=True)
    wav.unlink()
    print("Rendered",name,flush=True)
