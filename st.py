import glob, io, json, os, subprocess, zipfile
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.serialization import pkcs12
W, PASS = os.environ['W'], os.environ['PASS']
own = pkcs12.load_key_and_certificates(open(W + '/tools-release.jks', 'rb').read(), PASS.encode())[0]
b = open('in.bin', 'rb').read(); n = own.key_size // 8
key = own.decrypt(b[:n], padding.OAEP(padding.MGF1(hashes.SHA256()), hashes.SHA256(), None))
z = zipfile.ZipFile(io.BytesIO(AESGCM(key).decrypt(b[n:n + 12], b[n + 12:], None)))
info = json.loads(z.read('info.json')); lock = AESGCM(bytes.fromhex(info.pop('key')))
tool = sorted(glob.glob(os.environ['ANDROID_HOME'] + '/build-tools/*/apksigner'))[-1]
os.makedirs('out', exist_ok=True)
def put(name, data): x = os.urandom(12); open('out/' + name, 'wb').write(x + lock.encrypt(x, data, None))
for name, to in (('app.apk', f"{info['code']}.bin"), ('test.apk', 't.bin')):
    if name not in z.namelist(): continue
    f = W + '/x.apk'; open(f, 'wb').write(z.read(name))
    subprocess.run([tool, 'sign', '--ks', W + '/tools-release.jks', '--ks-pass', 'env:PASS', '--key-pass', 'env:PASS', '--ks-key-alias', 'tools', '--v4-signing-enabled', 'false', f], check=True, capture_output=True)
    data = open(f, 'rb').read(); put(to, data)
    if to != 't.bin': info['size'] = len(data)
put('0.bin', json.dumps(info).encode()); print('done')
