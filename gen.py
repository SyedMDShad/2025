# SYED Bangla voice test: Indic Parler-TTS (ai4bharat/indic-parler-tts, Apache 2.0)
import os, time, subprocess, numpy as np, soundfile as sf, torch
from parler_tts import ParlerTTSForConditionalGeneration
from transformers import AutoTokenizer

torch.set_num_threads(os.cpu_count() or 4)
MODEL = "ai4bharat/indic-parler-tts"
SENTENCES = [
    "একটা বাহিনী আসছে...",
    "এমন বাহিনী, যার সামনে আরবের কেউ দাঁড়াতে সাহস করেনি।",
    "সাথে আছে বিশাল হাতি।",
    "আরবরা জীবনে এমন জিনিস কখনো দেখেনি।",
    "তাদের একটাই লক্ষ্য: কাবা শরিফকে মাটির সাথে মিশিয়ে দেওয়া।",
    "মক্কার মানুষ বুঝে গেল, লড়াই করে লাভ নেই।",
    "তারা শহর ছেড়ে পাহাড়ে চলে গেল।",
]
VOICES = {
    "v1_arjun": "Arjun speaks in a deep, calm voice at a slow pace, like a serious storyteller, with a very close recording, very clear audio and no background noise.",
    "v2_tapan": "Tapan speaks in a deep, low-pitched male voice, slow and expressive, narrating a story, with a very close recording, very clear audio and no background noise.",
}
t0 = time.time()
model = ParlerTTSForConditionalGeneration.from_pretrained(MODEL).to("cpu").eval()
ptok = AutoTokenizer.from_pretrained(MODEL)
dtok = AutoTokenizer.from_pretrained(model.config.text_encoder._name_or_path)
sr = model.config.sampling_rate
report = []
def log(x):
    report.append(x); print(x, flush=True)
log(f"model load: {time.time()-t0:.0f}s, cpus: {os.cpu_count()}")
os.makedirs("out", exist_ok=True)
for name, desc in VOICES.items():
    torch.manual_seed(7)
    d = dtok(desc, return_tensors="pt")
    parts, tv = [], time.time()
    for s in SENTENCES:
        ts = time.time()
        p = ptok(s, return_tensors="pt")
        with torch.no_grad():
            a = model.generate(input_ids=d.input_ids, attention_mask=d.attention_mask,
                               prompt_input_ids=p.input_ids, prompt_attention_mask=p.attention_mask)
        a = a.cpu().numpy().squeeze().astype(np.float32)
        log(f"{name}: {len(a)/sr:.1f}s audio in {time.time()-ts:.0f}s :: {s}")
        parts.append(a)
        parts.append(np.zeros(int(sr * (0.7 if s.endswith("...") else 0.4)), np.float32))
    audio = np.concatenate(parts)
    peak = float(np.max(np.abs(audio))) or 1.0
    audio = audio / peak * 0.9
    wav = f"out/{name}.wav"
    sf.write(wav, audio, sr)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-b:a", "192k", f"out/{name}.mp3"], check=True)
    os.remove(wav)
    log(f"{name} TOTAL: {len(audio)/sr:.1f}s audio, generated in {time.time()-tv:.0f}s")
open("out/report.txt", "w").write("\n".join(report) + "\n")
