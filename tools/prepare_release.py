"""Prepare reviewed source and public release assets, without signing or uploading.
Usage: python tools/prepare_release.py SIGNED_APK --sdk ANDROID_SDK
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PATTERNS = [rb'sk-[A-Za-z0-9_-]{20,}', rb'gh[pousr]_[A-Za-z0-9]{25,}',
            rb'github_pat_[A-Za-z0-9_]{25,}', rb'AKIA[0-9A-Z]{16}',
            rb'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----']

def scan(data, label):
    for pattern in PATTERNS:
        if re.search(pattern, data):
            raise ValueError('Possible credential in ' + label + '; publication blocked (value redacted)')

def main():
    p = argparse.ArgumentParser()
    p.add_argument('apk', type=Path)
    p.add_argument('--sdk', type=Path, required=True)
    p.add_argument('--output', type=Path, help='New directory under the project output folder')
    args = p.parse_args()
    versions = [x for x in (args.sdk/'build-tools').iterdir() if (x/'aapt.exe').exists()]
    tools = sorted(versions, key=lambda x: tuple(int(s) for s in x.name.split('.')))[-1]
    # subprocess receives an argument array, never interpolated shell code.
    subprocess.run([str(tools/'apksigner.bat'), 'verify', str(args.apk.resolve())], check=True, stdout=subprocess.DEVNULL)
    badging = subprocess.check_output([str(tools/'aapt.exe'), 'dump', 'badging', str(args.apk.resolve())], text=True, encoding='utf-8')
    package = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    sdk = re.search(r"sdkVersion:'(\d+)'", badging)
    if not package or not sdk or package[1] != 'com.example.bmi' or 'application-debuggable' in badging:
        raise ValueError('Expected non-debuggable Daywell release APK')
    version, code = package[3], int(package[2])
    if not re.fullmatch(r'[0-9]+(?:\.[0-9]+)*', version):
        raise ValueError('Invalid version')
    with zipfile.ZipFile(args.apk) as apk:
        for item in apk.infolist():
            scan(apk.read(item), 'APK/' + item.filename)
    output = args.output.resolve() if args.output else ROOT/'output'/('publish-' + version)
    if not output.resolve().is_relative_to((ROOT/'output').resolve()):
        raise ValueError('Output must stay under the project output folder')
    if output.exists():
        raise ValueError('Output exists; inspect it rather than overwrite: ' + str(output))
    source = output/'source'
    source.mkdir(parents=True)
    files = ['build.gradle', 'settings.gradle', 'gradle.properties', 'gradlew', 'gradlew.bat',
             'gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.properties',
             'app/build.gradle', '.gitignore', 'README.md', 'tools/prepare_release.py']
    for tree in ['app/src/main', 'app/src/debug', 'app/src/verification', 'app/src/androidTest']:
        files += [str(f.relative_to(ROOT)).replace('\\', '/') for f in (ROOT/tree).rglob('*') if f.is_file()]
    for name in files:
        file = ROOT/name
        if file.suffix.lower() in {'.jks', '.keystore', '.pem', '.key', '.db', '.sqlite', '.apk'}:
            raise ValueError('Disallowed source file: ' + name)
        data = file.read_bytes(); scan(data, name)
        dest = source/name; dest.parent.mkdir(parents=True, exist_ok=True); dest.write_bytes(data)
    instructions = (ROOT/'PUBLIC_AGENT.md').read_bytes(); scan(instructions, 'AGENTS.md'); (source/'AGENTS.md').write_bytes(instructions)
    # Keep the exporter reproducible in the clean source tree.
    (source/'PUBLIC_AGENT.md').write_bytes(instructions)
    asset = 'Daywell-' + version + '.apk'
    shutil.copyfile(args.apk, output/asset)
    data = (output/asset).read_bytes()
    manifest = dict(packageName=package[1], versionCode=code, versionName=version, minSdk=int(sdk[1]),
                    apkUrl='https://github.com/jran3614-cpu/Daywell/releases/download/v'+version+'/'+asset,
                    sha256=hashlib.sha256(data).hexdigest(), size=len(data), notes='')
    (output/'update.json').write_text(json.dumps(manifest, indent=2)+'\n', encoding='utf-8')
    with zipfile.ZipFile(output/('Daywell-'+version+'-source.zip'), 'w', zipfile.ZIP_DEFLATED) as archive:
        for file in sorted(source.rglob('*')):
            if file.is_file(): archive.write(file, str(file.relative_to(source)))
    (output/'audit.json').write_text(json.dumps({'fileCount':len(files)+2,'apkSha256':manifest['sha256'],
        'credentialPatternScan':'passed','sourceAllowlist':'passed','debuggable':False},indent=2)+'\n',encoding='utf-8')
    print('Prepared:',output)
    print('Source files:',len(files)+2,'; signed non-debuggable APK; credential pattern scan passed')

if __name__ == '__main__':
    main()
