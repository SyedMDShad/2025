#!/usr/bin/env python3
"""Reel Studio: join your own clips/photos into a 9:16 video with timed captions and an optional voice track.

  python reel.py script.txt clip1.mp4 photo.jpg ... [--voice voice.mp3] [--seconds 60] [--out reel.mp4]
Needs FFmpeg (with libass) on PATH. Captions are timed by word count, not by listening to the audio.
"""
import argparse, shutil, subprocess, sys, tempfile
from pathlib import Path

W, H, FPS = 1080, 1920, 30
IMAGES = {".jpg", ".jpeg", ".png", ".webp"}


def run(cmd, **kw):
    r = subprocess.run(cmd, capture_output=True, text=True, **kw)
    if r.returncode:
        sys.exit(f"FFmpeg failed:\n{r.stderr[-1500:]}")
    return r.stdout


def duration(path):
    return float(run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)]).strip())


def captions(text, total, words_per_line=5):
    words = text.split()
    if not words:
        sys.exit("The script file is empty.")
    chunks = [words[i:i + words_per_line] for i in range(0, len(words), words_per_line)]
    stamp = lambda s: "%02d:%02d:%02d,%03d" % (s // 3600, s % 3600 // 60, s % 60, round(s * 1000) % 1000)
    out, done = [], 0
    for i, c in enumerate(chunks, 1):
        start, done = total * done / len(words), done + len(c)
        out.append(f"{i}\n{stamp(start)} --> {stamp(total * done / len(words))}\n{' '.join(c)}\n")
    return "\n".join(out)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("script")
    ap.add_argument("media", nargs="+")
    ap.add_argument("--voice")
    ap.add_argument("--seconds", type=float, default=60)
    ap.add_argument("--out", default="reel.mp4")
    a = ap.parse_args()
    if not (shutil.which("ffmpeg") and shutil.which("ffprobe")):
        sys.exit("FFmpeg is not installed.")
    total = duration(a.voice) if a.voice else a.seconds
    each = total / len(a.media)
    out = Path(a.out).resolve()
    voice = str(Path(a.voice).resolve()) if a.voice else None
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        fit = f"scale={W}:{H}:force_original_aspect_ratio=increase,crop={W}:{H},fps={FPS},setsar=1"
        for i, m in enumerate(a.media):
            src = Path(m).resolve()
            loop = ["-loop", "1"] if src.suffix.lower() in IMAGES else ["-stream_loop", "-1"]
            run(["ffmpeg", "-y", *loop, "-i", str(src), "-t", f"{each:.3f}", "-an", "-vf", fit,
                 "-c:v", "libx264", "-pix_fmt", "yuv420p", str(tmp / f"p{i}.mp4")])
        (tmp / "list.txt").write_text("".join(f"file 'p{i}.mp4'\n" for i in range(len(a.media))))
        (tmp / "cap.srt").write_text(captions(Path(a.script).read_text(encoding="utf-8"), total), encoding="utf-8")
        cmd = ["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", "list.txt"]
        if voice:
            cmd += ["-i", voice, "-map", "0:v", "-map", "1:a", "-c:a", "aac"]
        cmd += ["-vf", "subtitles=cap.srt:force_style='Fontsize=14,Bold=1,Outline=2,Alignment=2,MarginV=60'",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-t", f"{total:.3f}", str(out)]
        run(cmd, cwd=tmp)  # relative subtitle path avoids FFmpeg's Windows path escaping
        shutil.copy(tmp / "cap.srt", out.with_suffix(".srt"))
    print(f"Done: {out}  ({total:.1f}s)  captions: {out.with_suffix('.srt')}")


if __name__ == "__main__":
    main()
