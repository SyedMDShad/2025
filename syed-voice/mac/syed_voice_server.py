#!/usr/bin/env python3
"""SYED Voice laptop server.

Free text-to-speech for the SYED Voice phone app, running on the MacBook.
- English: Kokoro-82M (Apache-2.0), stock voice "am_michael" (deep male).
- Bangla:  Meta MMS-TTS Bengali (facebook/mms-tts-ben), its stock voice.
Mixed text is split by script and joined. Output is MP3.

GET  /ping   -> {"app": "syed-voice", "name": ..., "version": ...}
POST /speak  {"text": "..."} -> audio/mpeg
Only answers requests that carry the app's key header (same Wi-Fi use only).
"""
import io
import json
import os
import re
import socket
import sys
import threading
import traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np

PORT = int(os.environ.get("SYED_VOICE_PORT", "47900"))
KEY = "syed-voice-lan-8d41c7e2"
VERSION = 1
EN_VOICE = os.environ.get("SYED_VOICE_EN", "am_michael")
RATE = 24000

_lock = threading.Lock()
_kokoro = None
_mms = None


def kokoro():
    global _kokoro
    if _kokoro is None:
        from kokoro import KPipeline
        _kokoro = KPipeline(lang_code="a", repo_id="hexgrad/Kokoro-82M")
    return _kokoro


def mms():
    global _mms
    if _mms is None:
        import torch
        from transformers import AutoTokenizer, VitsModel
        tok = AutoTokenizer.from_pretrained("facebook/mms-tts-ben")
        model = VitsModel.from_pretrained("facebook/mms-tts-ben")
        model.eval()
        _mms = (tok, model, torch)
    return _mms


def say_english(text):
    pieces = []
    for _, _, audio in kokoro()(text, voice=EN_VOICE, speed=0.95):
        if audio is not None:
            pieces.append(np.asarray(audio, dtype=np.float32))
    return np.concatenate(pieces) if pieces else np.zeros(0, np.float32)


def say_bangla(text):
    tok, model, torch = mms()
    out = []
    # MMS works best on short pieces: split at the Bangla full stop and other sentence ends.
    for sent in [s.strip() for s in re.split(r"(?<=[।!?\n])", text) if s.strip()]:
        inputs = tok(sent, return_tensors="pt")
        if inputs["input_ids"].shape[-1] == 0:
            continue
        with torch.no_grad():
            wav = model(**inputs).waveform[0].cpu().numpy().astype(np.float32)
        sr = model.config.sampling_rate
        if sr != RATE:
            n = int(len(wav) * RATE / sr)
            wav = np.interp(np.linspace(0, len(wav) - 1, n), np.arange(len(wav)), wav).astype(np.float32)
        out.append(wav)
        out.append(np.zeros(int(RATE * 0.25), np.float32))
    return np.concatenate(out) if out else np.zeros(0, np.float32)


BN = re.compile(r"[\u0980-\u09FF]")


def runs(text):
    """Splits text into (is_bangla, piece) runs so each language gets its own voice."""
    parts, cur, cur_bn = [], "", None
    for word in re.split(r"(\s+)", text):
        if not word.strip():
            cur += word
            continue
        bn = bool(BN.search(word))
        if cur_bn is None or bn == cur_bn:
            cur += word
            cur_bn = bn
        else:
            parts.append((cur_bn, cur))
            cur, cur_bn = word, bn
    if cur.strip():
        parts.append((bool(cur_bn), cur))
    return parts


def speak(text):
    audio = []
    for bn, piece in runs(text):
        audio.append(say_bangla(piece) if bn else say_english(piece))
        audio.append(np.zeros(int(RATE * 0.15), np.float32))
    wav = np.concatenate(audio) if audio else np.zeros(RATE // 2, np.float32)
    return to_mp3(wav)


def to_mp3(wav):
    import lameenc
    pcm = (np.clip(wav, -1, 1) * 32767).astype("<i2").tobytes()
    enc = lameenc.Encoder()
    enc.set_bit_rate(128)
    enc.set_in_sample_rate(RATE)
    enc.set_channels(1)
    enc.set_quality(2)
    return enc.encode(pcm) + enc.flush()


class Handler(BaseHTTPRequestHandler):
    def _ok_key(self):
        if self.headers.get("X-Voice-Key") != KEY:
            self.send_error(403)
            return False
        return True

    def _json(self, obj, code=200):
        b = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        if self.path != "/ping":
            return self.send_error(404)
        if not self._ok_key():
            return
        self._json({"app": "syed-voice", "name": socket.gethostname().replace(".local", ""), "version": VERSION, "langs": ["en", "bn"]})

    def do_POST(self):
        if self.path != "/speak":
            return self.send_error(404)
        if not self._ok_key():
            return
        try:
            n = int(self.headers.get("Content-Length", "0"))
            text = json.loads(self.rfile.read(n).decode("utf-8")).get("text", "").strip()[:5000]
            if not text:
                return self._json({"error": "no text"}, 400)
            with _lock:
                mp3 = speak(text)
            self.send_response(200)
            self.send_header("Content-Type", "audio/mpeg")
            self.send_header("Content-Length", str(len(mp3)))
            self.end_headers()
            self.wfile.write(mp3)
        except Exception as e:
            traceback.print_exc()
            self._json({"error": str(e)}, 500)

    def log_message(self, fmt, *args):
        sys.stderr.write("%s %s\n" % (self.address_string(), fmt % args))


def main():
    if "--test" in sys.argv:
        for name, t in (("test-en.mp3", "Assalamu alaikum. This is the free SYED Voice."),
                        ("test-bn.mp3", "আসসালামু আলাইকুম। এটা সৈয়দ ভয়েস।")):
            with open(name, "wb") as f:
                f.write(speak(t))
            print("wrote", name)
        return
    # Load both voices once at start, so the first request is fast.
    def warm():
        with _lock:
            try:
                kokoro(); mms()
            except Exception:
                traceback.print_exc()
    threading.Thread(target=warm, daemon=True).start()
    srv = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print("SYED Voice server on port", PORT, flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
