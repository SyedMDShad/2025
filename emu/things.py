"""Pictures, films, sounds and papers for the test phone. All made here; the only face is NASA's public picture of an astronaut."""
import os, subprocess, random, math, time
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np
D = 'things'; [os.makedirs(f'{D}/{x}', exist_ok=True) for x in ('DCIM/Camera', 'DCIM/Screenshots', 'Pictures/Trip', 'Download', 'Music', 'Documents')]
random.seed(3); F = '/usr/share/fonts/truetype/noto/'
def font(n, s):
    try: return ImageFont.truetype(F + n, s)
    except Exception: return ImageFont.load_default()
def scene(i, w=2000, h=1500):
    y = np.linspace(0, 1, h)[:, None]; x = np.linspace(0, 1, w)[None, :]; a = np.array([(37 * i) % 200 + 40, (91 * i) % 180 + 50, (53 * i) % 200 + 50]); b = 255 - a
    k = (y * 0.7 + x * 0.3)[..., None]; im = Image.fromarray(np.uint8(a * (1 - k) + b * k)); d = ImageDraw.Draw(im)
    for _ in range(14): r = random.randint(40, 260); cx = random.randint(0, w); cy = random.randint(0, h); d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=tuple(random.randint(30, 230) for _ in range(3)))
    return im.filter(ImageFilter.GaussianBlur(2))
def save(im, p, day):
    e = Image.Exif(); s = f'2026:{11 - day // 28:02d}:{28 - day % 28:02d} 1{day % 9}:2{day % 6}:00'; e[306] = s; e.get_ifd(0x8769)[36867] = s; im.save(f'{D}/{p}', quality=88, exif=e); import calendar; q = calendar.timegm(time.strptime(s, '%Y:%m:%d %H:%M:%S')); os.utime(f'{D}/{p}', (q, q))
for i in range(60): save(scene(i), f'DCIM/Camera/IMG_{i:03d}.jpg', i)
for i in range(6): save(scene(100 + i, 1200, 1600), f'Pictures/Trip/trip_{i}.jpg', i * 9)
save(scene(1), 'Pictures/Trip/same_as_one.jpg', 1)
im = Image.new('RGB', (1080, 2200), 'white'); d = ImageDraw.Draw(im); d.text((60, 200), 'Meeting on Friday\nBring the blue folder\nTotal 4520 taka', font=font('NotoSans-Bold.ttf', 70), fill='black', spacing=30); im.save(f'{D}/DCIM/Screenshots/Screenshot_1.png')
im = Image.new('RGB', (1500, 1000), 'white'); d = ImageDraw.Draw(im); d.text((80, 200), 'আমাদের মাদ্রাসা\nবাজারের তালিকা', font=font('NotoSansBengali-Bold.ttf', 120), fill='black', spacing=40); save(im, 'DCIM/Camera/bangla.jpg', 3)
subprocess.run(['qrencode', '-s', '24', '-o', '/tmp/qr.png', 'https://example.com/gallery-test'], check=True); q = Image.open('/tmp/qr.png').convert('RGB'); im = Image.new('RGB', (1500, 1500), (240, 240, 235)); im.paste(q, (200, 200)); save(im, 'DCIM/Camera/code.jpg', 2)
from skimage import data
for i, box in enumerate([(0, 0, 512, 512), (60, 0, 400, 340), (100, 0, 380, 300)]): save(Image.fromarray(data.astronaut()).crop(box).resize((1200, int(1200 * (box[3] - box[1]) / (box[2] - box[0])))), f'DCIM/Camera/face_{i}.jpg', 4 + i)
pages = []
for n in range(3): im = Image.new('RGB', (1240, 1754), 'white'); ImageDraw.Draw(im).text((120, 160), f'Paper page {n + 1}\nInvoice 100{n}\nThank you', font=font('NotoSans-Regular.ttf', 60), fill='black'); pages.append(im)
pages[0].save(f'{D}/Download/paper.pdf', save_all=True, append_images=pages[1:])
open(f'{D}/Download/list.txt', 'w').write('rice 5 kg\nমুরগি 2 কেজি\n')
ff = ['ffmpeg', '-y', '-loglevel', 'error']
for i in range(2): subprocess.run(ff + ['-f', 'lavfi', '-i', f'testsrc2=size=1280x720:rate=30:duration={6 + i * 3}', '-f', 'lavfi', '-i', f'sine=frequency=44{i}:duration={6 + i * 3}', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-c:a', 'aac', f'{D}/DCIM/Camera/VID_{i}.mp4'], check=True)
subprocess.run(ff + ['-f', 'lavfi', '-i', 'sine=frequency=300:duration=12', '-f', 'lavfi', '-i', 'anoisesrc=amplitude=0.08:duration=12', '-filter_complex', 'amix=inputs=2', '-c:a', 'aac', f'{D}/Music/voice.m4a'], check=True)
subprocess.run(ff + ['-f', 'lavfi', '-i', 'sine=frequency=500:duration=20', '-metadata', 'title=Test song', '-metadata', 'artist=Nobody', f'{D}/Music/song.mp3'], check=True)
print(subprocess.run(['find', D, '-type', 'f'], capture_output=True, text=True).stdout.count('\n'), 'files')

# a film of twelve minutes: a clock in the picture, two languages (the second one Dolby), words inside, and a file of words beside it
import subprocess as _s
os.makedirs('things/Movies/Cinema', exist_ok=True); os.makedirs('things/Music/Albums', exist_ok=True)
def _t(k): return f'{k // 3600:02d}:{k % 3600 // 60:02d}:{k % 60:02d}'
open('/tmp/in.srt', 'w').write('\n'.join(f'{i + 1}\n{_t(i * 4)},000 --> {_t(i * 4 + 3)},500\nInside line {i + 1}\n' for i in range(180)))
open('things/Movies/Cinema/The.Matrix.1999.1080p.BluRay.srt', 'w').write('\n'.join(f'{i + 1}\n{_t(i * 4)},000 --> {_t(i * 4 + 3)},500\nপাশের লেখা {i + 1}\n<i>Beside line {i + 1}</i>\n' for i in range(180)))
_s.run([*ff, '-f', 'lavfi', '-i', 'testsrc2=s=1280x544:r=12:d=720', '-f', 'lavfi', '-i', 'sine=440:d=720:r=48000', '-f', 'lavfi', '-i', 'sine=880:d=720:r=48000', '-i', '/tmp/in.srt', '-map', '0', '-map', '1', '-map', '2', '-map', '3', '-c:v', 'libx264', '-preset', 'ultrafast', '-crf', '34', '-g', '24', '-pix_fmt', 'yuv420p', '-c:a:0', 'aac', '-c:a:1', 'ac3', '-c:s', 'srt', '-metadata:s:a:0', 'language=eng', '-metadata:s:a:1', 'language=ben', '-metadata:s:s:0', 'language=eng', 'things/Movies/Cinema/The.Matrix.1999.1080p.BluRay.mkv'], check=True)
_s.run([*ff, '-f', 'lavfi', '-i', 'testsrc=s=360x640:r=15:d=400', '-f', 'lavfi', '-i', 'sine=300:d=400', '-c:v', 'libx264', '-preset', 'ultrafast', '-crf', '36', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-shortest', 'things/Movies/Cinema/Upright 2.mp4'], check=True)
for i, (n, a, al, d) in enumerate([('Morning light', 'Karim', 'First album', 60), ('Evening rain', 'Karim', 'First album', 50), ('Friday talk', 'Dr Rahman', 'Talks', 1300)]):
    _s.run([*ff, '-f', 'lavfi', '-i', f"aevalsrc='0.4*sin(2*PI*({220 + 110 * i})*t)*(0.3+0.7*abs(sin(t/7)))+0.2*sin(2*PI*2500*t)*abs(sin(2*t))':d={d}:s=44100", '-c:a', 'libmp3lame', '-b:a', '64k', '-metadata', f'title={n}', '-metadata', f'artist={a}', '-metadata', f'album={al}', f'things/Music/Albums/{n}.mp3'], check=True)
open('things/Music/Albums/Morning light.lrc', 'w').write('\n'.join(f'[00:{k:02d}.00]Line of the song {k // 5 + 1}' for k in range(0, 60, 5)))
