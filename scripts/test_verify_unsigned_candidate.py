import io
import unittest
import zipfile
import struct
from verify_unsigned_candidate import verify_aab, verify_unsigned, properties, fields, verify_elf_alignment

NS = b'http://schemas.android.com/apk/res/android'


def varint(number):
    out = bytearray()
    while number >= 128:
        out.append((number & 127) | 128)
        number >>= 7
    out.append(number)
    return bytes(out)


def pb(field, data):
    return varint(field << 3 | 2) + varint(len(data)) + data


def attr(ns, key, value):
    return pb(4, (pb(1, ns) if ns is not None else b'') + pb(2, key) + pb(3, value))


def manifest(package=b'com.flipcharge.app', code=b'14', name=b'0.8.4', min_sdk=b'26', target=b'36'):
    sdk = pb(3, b'uses-sdk') + attr(NS, b'minSdkVersion', min_sdk) + attr(NS, b'targetSdkVersion', target)
    root = pb(3, b'manifest') + attr(None, b'package', package) + attr(NS, b'versionCode', code) + attr(NS, b'versionName', name) + pb(5, pb(1, sdk))
    root += pb(5, pb(1, pb(3, b'application')))
    return pb(1, root)


def archive(entries):
    b = io.BytesIO()
    with zipfile.ZipFile(b, 'w') as z:
        for name, data in entries.items(): z.writestr(name, data)
    return b.getvalue()


class UnsignedCandidateTests(unittest.TestCase):
    def test_exact_manifest_and_wrong_identity(self):
        good = archive({'base/manifest/AndroidManifest.xml': manifest()})
        verify_aab(good, '14', '0.8.4')
        for bad in (manifest(package=b'other.app'), manifest(code=b'13'), manifest(name=b'0.8.3'), manifest(min_sdk=b'25'), manifest(target=b'35')):
            with self.assertRaises(ValueError):
                verify_aab(archive({'base/manifest/AndroidManifest.xml': bad}), '14', '0.8.4')

    def test_unsigned_archives_and_reject_signing_metadata(self):
        verify_unsigned(archive({'classes.dex': b'synthetic'}), True)
        verify_unsigned(archive({'base/dex/classes.dex': b'synthetic'}))
        for suffix in ('SF', 'RSA', 'DSA', 'EC'):
            with self.assertRaises(ValueError):
                verify_unsigned(archive({'classes.dex': b'synthetic', 'META-INF/KEY.' + suffix: b'synthetic'}), True)
        with self.assertRaises(ValueError):
            verify_unsigned(archive({'classes.dex': b'synthetic', 'META-INF/SIG-X': b'synthetic'}), True)

    def test_compiled_identity_disagreement_and_debuggable(self):
        def compiled_attr(ns,key,raw,field,number):
            primitive=varint(field<<3)+varint(number)
            return pb(4,pb(1,ns)+pb(2,key)+pb(3,raw)+pb(6,pb(7,primitive)))
        good=manifest()
        # Rebuild the relevant root with deliberately conflicting compiled code.
        sdk=pb(3,b'uses-sdk')+attr(NS,b'minSdkVersion',b'26')+attr(NS,b'targetSdkVersion',b'36')
        def candidate(code, debug):
            root=pb(3,b'manifest')+attr(None,b'package',b'com.flipcharge.app')+compiled_attr(NS,b'versionCode',b'14',6,code)+attr(NS,b'versionName',b'0.8.4')+pb(5,pb(1,sdk))
            root+=pb(5,pb(1,pb(3,b'application')+compiled_attr(NS,b'debuggable',b'false',8,debug)))
            return archive({'base/manifest/AndroidManifest.xml':pb(1,root)})
        verify_aab(candidate(14,0),'14','0.8.4')
        for bad in (candidate(13,0),candidate(14,1)):
            with self.assertRaises(ValueError):
                verify_aab(bad,'14','0.8.4')

    def test_native_elf_alignment(self):
        def elf(align, offset=0, addr=0):
            data=bytearray(120)
            data[:6]=b'\x7fELF\x02\x01'
            struct.pack_into('<Q', data, 32, 64)
            struct.pack_into('<HH', data, 54, 56, 1)
            struct.pack_into('<I', data, 64, 1)
            struct.pack_into('<QQ', data, 72, offset, addr)
            struct.pack_into('<Q', data, 112, align)
            return bytes(data)
        verify_elf_alignment(elf(16384))
        for bad in [elf(4096), elf(16384, 0, 4096), b'not ELF']:
            with self.assertRaises(ValueError):
                verify_elf_alignment(bad)

    def test_reject_duplicate_provenance_fields_and_truncated_proto(self):
        self.assertEqual({'source_sha': 'a'}, properties('source_sha=a\n'))
        with self.assertRaises(ValueError): properties('source_sha=a\nsource_sha=b\n')
        with self.assertRaises(ValueError): list(fields(b'\x0a\x7fabc'))

if __name__ == '__main__': unittest.main()
