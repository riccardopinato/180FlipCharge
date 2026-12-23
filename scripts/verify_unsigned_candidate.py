#!/usr/bin/env python3
import hashlib, io, json, os, re, struct, sys, zipfile
from pathlib import Path, PurePosixPath

APK = 'Rotate180-release-UNSIGNED.apk'
AAB = 'Rotate180-release-UNSIGNED.aab'
NS = b'http://schemas.android.com/apk/res/android'
REPO = 'riccardopinato/180FlipCharge'


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def properties(text):
    out = {}
    for line in text.splitlines():
        key, sep, value = line.partition('=')
        require(sep and key not in out, 'Invalid provenance')
        out[key] = value
    return out


# AAPT2 Resources.proto XmlNode/XmlElement/XmlAttribute wire fields, official
# android.googlesource.com/platform/frameworks/base/+/master/tools/aapt2/Resources.proto.
def varint(data, pos):
    value = 0
    for shift in range(0, 70, 7):
        require(pos < len(data), 'Truncated bundle manifest')
        octet = data[pos]
        pos += 1
        value |= (octet & 127) << shift
        if octet < 128:
            return value, pos
    raise ValueError('Invalid bundle varint')


def fields(data):
    pos = 0
    while pos < len(data):
        tag, pos = varint(data, pos)
        num, wire = tag >> 3, tag & 7
        require(num > 0, 'Invalid bundle field')
        if wire == 0:
            value, pos = varint(data, pos)
        else:
            if wire == 2:
                count, pos = varint(data, pos)
            elif wire in (1, 5):
                count = 8 if wire == 1 else 4
            else:
                raise ValueError('Unsupported bundle wire field')
            require(pos + count <= len(data), 'Truncated bundle field')
            value = data[pos:pos + count]
            pos += count
        yield num, value


def one(data, field, optional=False):
    matches = [v for k, v in fields(data) if k == field]
    require(len(matches) == 1 or (optional and not matches), 'Ambiguous bundle field')
    return matches[0] if matches else None


def compiled_identity(data):
    item = list(fields(data))
    require(len(item) == 1, 'Ambiguous compiled identity')
    typ, value = item[0]
    if typ in (2, 3):
        return one(value, 1)
    if typ == 7:
        primitive = list(fields(value))
        require(len(primitive) == 1, 'Ambiguous identity primitive')
        kind, number = primitive[0]
        if kind in (6, 7):
            require(isinstance(number, int) and 0 <= number <= 2100000000, 'Invalid identity integer')
            return str(number).encode()
        if kind == 8:
            require(number in (0, 1), 'Invalid identity boolean')
            return b'true' if number else b'false'
    raise ValueError('Unknown compiled manifest identity')


def attrs(element):
    out = {}
    identity_keys = {b'package', b'versionCode', b'versionName', b'minSdkVersion', b'targetSdkVersion', b'debuggable', b'testOnly'}
    for key, value in fields(element):
        if key == 4:
            identity = (one(value, 1, True), one(value, 2))
            require(identity not in out, 'Duplicate bundle manifest attribute')
            raw = one(value, 3, True)
            if identity[1] in identity_keys and identity[0] in (None, NS):
                compiled = one(value, 6, True)
                if compiled is not None:
                    normalized = compiled_identity(compiled)
                    require(raw is None or raw == normalized, 'Raw and compiled manifest identity disagree')
                    raw = normalized
            out[identity] = raw
    return out


def verify_aab(data, code, name):
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        require(archive.namelist().count('base/manifest/AndroidManifest.xml') == 1, 'Missing or duplicate bundle manifest')
        manifest = archive.read('base/manifest/AndroidManifest.xml')
    require(len(manifest) <= 1024 * 1024, 'Unexpected bundle manifest size')
    root = one(manifest, 1)
    require(one(root, 3) == b'manifest', 'Invalid bundle root')
    a = attrs(root)
    require(a.get((None, b'package')) == b'com.flipcharge.app' and a.get((NS, b'versionCode')) == code.encode() and a.get((NS, b'versionName')) == name.encode(), 'Bundle identity mismatch')
    sdk = []
    applications = []
    for key, value in fields(root):
        if key == 5:
            child = one(value, 1, True)
            if child is not None and one(child, 3) == b'uses-sdk':
                sdk.append(attrs(child))
            if child is not None and one(child, 3) == b'application':
                applications.append(attrs(child))
    require(len(sdk) == 1 and sdk[0].get((NS, b'minSdkVersion')) == b'26' and sdk[0].get((NS, b'targetSdkVersion')) == b'36', 'Bundle SDK mismatch')
    require(len(applications) == 1 and all(applications[0].get((NS, k), b'false') == b'false' for k in (b'debuggable', b'testOnly')), 'Debuggable, test-only or malformed bundle application')


def verify_elf_alignment(data):
    require(len(data) >= 64 and data[:4] == b'\x7fELF', 'Invalid native ELF')
    require(data[4] in (1, 2) and data[5] in (1, 2), 'Invalid ELF class/endian')
    order = '<' if data[5] == 1 else '>'
    wide = data[4] == 2
    phoff = struct.unpack_from(order + ('Q' if wide else 'I'), data, 32 if wide else 28)[0]
    entsize, count = struct.unpack_from(order + 'HH', data, 54 if wide else 42)
    require(entsize >= (56 if wide else 32) and 0 < count < 65535 and phoff + entsize * count <= len(data), 'Invalid ELF program table')
    loads = 0
    for i in range(count):
        p = phoff + i * entsize
        if struct.unpack_from(order + 'I', data, p)[0] != 1:
            continue
        loads += 1
        if wide:
            offset, addr = struct.unpack_from(order + 'QQ', data, p + 8)
            align = struct.unpack_from(order + 'Q', data, p + 48)[0]
        else:
            offset, addr = struct.unpack_from(order + 'II', data, p + 4)
            align = struct.unpack_from(order + 'I', data, p + 28)[0]
        require(align >= 16384 and align & (align - 1) == 0 and offset % 16384 == addr % 16384,
                'Native LOAD segment lacks 16 KiB alignment')
    require(loads > 0, 'Native ELF missing LOAD segments')


def verify_unsigned(data, apk=False):
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        names=archive.namelist()
        require(len(names)==len(set(names)) and archive.testzip() is None, 'Invalid unsigned binary')
        require(not any(re.fullmatch(r'META-INF/(?:[^/]+\.(?:SF|RSA|DSA|EC)|SIG-[^/]+)', n, re.I) for n in names), 'Unexpected existing signer')
        for n in names:
            if n.lower().endswith('.so'):
                verify_elf_alignment(archive.read(n))
        cd=archive.start_dir
    if apk:
        require(cd >= 16 and data[cd - 16:cd] != b'APK Sig Block 42', 'Unexpected APK signing block')


def verify(stage):
    sha = os.environ['GITHUB_SHA']
    code = os.environ['EXPECTED_VERSION_CODE']
    name = os.environ['EXPECTED_VERSION_NAME']
    previous = os.environ['PREVIOUS_MAX_VERSION_CODE']
    runid = int(os.environ['UNSIGNED_RUN_ID'])
    artifactid = int(os.environ['UNSIGNED_ARTIFACT_ID'])
    require(re.fullmatch(r'[0-9a-f]{40}', sha) and sha == os.environ['EXPECTED_SOURCE_SHA'] and all(re.fullmatch(r'[1-9][0-9]{0,9}', v) for v in (previous, code)) and 13 <= int(previous) < int(code) <= 2100000000, 'Unapproved source/version')
    run = json.loads((stage / 'run.json').read_text())
    art = json.loads((stage / 'artifact.json').read_text())
    require(run.get('id') == runid and run.get('head_sha') == sha and run.get('head_branch') == 'main' and run.get('event') == 'push' and run.get('path') == '.github/workflows/dev-checks.yml' and run.get('status') == 'completed' and run.get('conclusion') == 'success' and run.get('repository', {}).get('full_name') == REPO and run.get('head_repository', {}).get('full_name') == REPO, 'Unsigned workflow is not exact green main')
    ref = art.get('workflow_run', {})
    require(art.get('id') == artifactid and art.get('name') == f'Rotate180-phase3-unsigned-{sha}' and art.get('expired') is False and ref.get('id') == runid and ref.get('head_sha') == sha and ref.get('head_branch') == 'main' and ref.get('repository_id') == 1433057948 and ref.get('head_repository_id') == 1433057948, 'Unsigned artifact provenance mismatch')
    archive_path = stage / 'archive.zip'
    require(0 < archive_path.stat().st_size <= 32 * 1024 * 1024, 'Unexpected unsigned archive size')
    outer = archive_path.read_bytes()
    require(art.get('size_in_bytes') == len(outer) and art.get('digest') == 'sha256:' + digest(outer), 'Unsigned archive digest mismatch')
    with zipfile.ZipFile(io.BytesIO(outer)) as z:
        names = {APK, AAB, 'APK_PERMISSIONS.txt', 'GRADLE_RELEASE_RUNTIME.txt', 'MANIFEST_MERGER_RELEASE.txt', 'PROVENANCE.txt', 'SHA256SUMS.txt'}
        require(set(z.namelist()) == names and len(z.namelist()) == len(names), 'Unexpected unsigned archive members')
        require(sum(i.file_size for i in z.infolist()) <= 32 * 1024 * 1024 and z.testzip() is None, 'Invalid unsigned archive CRC')
        prov = properties(z.read('PROVENANCE.txt').decode())
        expected = dict(source_sha=sha, workflow_sha=sha, run_id=str(runid), run_attempt=str(run['run_attempt']), variant='release-unsigned-QA', signing='UNSIGNED')
        require(all(prov.get(k) == v for k, v in expected.items()), 'Unsigned receipt mismatch')
        require(all(re.fullmatch(r'[0-9a-f]{64}', prov.get(k,'')) for k in ('build_contract_sha256','toolchain_fingerprint')), 'Unsigned build/toolchain identity missing')
        checksums = {}
        for line in z.read('SHA256SUMS.txt').decode().splitlines():
            m = re.fullmatch(r'([0-9a-f]{64})  (.+)', line)
            require(m is not None, 'Invalid SHA receipt')
            filename = PurePosixPath(m.group(2)).name
            require(filename in (APK, AAB) and filename not in checksums, 'Invalid SHA receipt member')
            checksums[filename] = m.group(1)
        require(set(checksums) == {APK, AAB}, 'Incomplete SHA receipt')
        apk, aab = z.read(APK), z.read(AAB)
    require(digest(apk) == checksums[APK] and digest(aab) == checksums[AAB], 'Unsigned binary SHA mismatch')
    verify_unsigned(apk, True)
    verify_unsigned(aab)
    verify_aab(aab, code, name)
    for filename, data in ((APK, apk), (AAB, aab)):
        with (stage / filename).open('xb') as f:
            f.write(data)
    with (stage / 'UNSIGNED_BUILD_IDENTITY.txt').open('x') as out:
        out.write(f'unsigned_run_id={runid}\nunsigned_artifact_id={artifactid}\nunsigned_archive_sha256={digest(outer)}\nunsigned_apk_sha256={digest(apk)}\nunsigned_aab_sha256={digest(aab)}\nunsigned_build_contract_sha256={prov["build_contract_sha256"]}\nunsigned_toolchain_fingerprint={prov["toolchain_fingerprint"]}\n')
    print('Exact unsigned archive, binary hashes and AAB identity verified')


if __name__ == '__main__':
    try:
        verify(Path(sys.argv[1]))
    except (ValueError, KeyError, IndexError, TypeError, OSError, zipfile.BadZipFile) as exc:
        # Never output external API bodies or paths in errors.
        raise SystemExit('Unsigned candidate verification failed: ' + type(exc).__name__)
