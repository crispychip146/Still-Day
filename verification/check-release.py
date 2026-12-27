"""Verify the bundled model without downloading it again. Run with the signed APK path."""
import hashlib
from pathlib import Path
import struct
import sys
import zipfile

apk = Path(sys.argv[1])
root = Path(__file__).resolve().parents[1]
with zipfile.ZipFile(apk) as z:
    info = z.getinfo("assets/model.gguf")
    if info.compress_type != zipfile.ZIP_STORED:
        raise ValueError("The GGUF must be uncompressed")
    digest = hashlib.sha256()
    with z.open(info) as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(chunk)
    if digest.hexdigest() != "3d10b6ab8fc91a919534b9558e266255aca0bbc7f6d015963599aa9e74e05b1d":
        raise ValueError("Unexpected model")
    with apk.open("rb") as f:
        f.seek(info.header_offset + 26)
        start = info.header_offset + 30 + sum(struct.unpack("<HH", f.read(4)))
    if start % 32:
        raise ValueError("The model needs 32-byte alignment for mapped loading")
    for arch in ("arm64-v8a", "x86_64"):
        so = root / "app/src/main/jniLibs" / arch / "libstill.so"
        if z.read(f"lib/{arch}/libstill.so") != so.read_bytes():
            raise ValueError(f"Native runtime mismatch for {arch}")
    print("GGUF checksum, model alignment, and native runtime checks passed.")
