"""Reference reader/writer for the .chjbackup format, used by CI to check that the
Android and iOS apps write and read the same files. Synthetic test data only.

  python3 chjbackup.py read FILE PASSWORD          -> prints the manifest and file sizes as JSON
  python3 chjbackup.py make SPEC.json FILE PASSWORD -> writes a backup from a JSON spec

Format (see composeApp/src/androidMain/.../Backup.kt):
  header  = "CHJBAK01" | int32 iterations | 16-byte salt
  key     = PBKDF2-HMAC-SHA256(UTF-8 password, salt, iterations, 32 bytes)
  chunks  = byte final | int32 length | 12-byte nonce | AES-256-GCM(ciphertext+tag)
            AAD = header | int64 chunk index | final byte
  plain   = "CHJC" | int32 1 | int32 json length | manifest JSON
            | per attachment in manifest order: int64 size | bytes | "END!"
"""
import base64
import hashlib
import json
import os
import struct
import sys

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

MAGIC = b"CHJBAK01"
CHUNK = 1024 * 1024


def decrypt(data: bytes, password: str) -> bytes:
    if data[:8] != MAGIC:
        raise SystemExit("not a backup file")
    iterations = struct.unpack(">i", data[8:12])[0]
    salt = data[12:28]
    header = data[:28]
    key = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, iterations, 32)
    aead = AESGCM(key)
    pos, index, out = 28, 0, bytearray()
    while True:
        final = data[pos]
        length = struct.unpack(">i", data[pos + 1:pos + 5])[0]
        nonce = data[pos + 5:pos + 17]
        sealed = data[pos + 17:pos + 17 + length]
        pos += 17 + length
        out += aead.decrypt(nonce, sealed, header + struct.pack(">q", index) + bytes([final]))
        index += 1
        if final == 1:
            break
    if pos != len(data):
        raise SystemExit("trailing data after the final chunk")
    return bytes(out)


def encrypt(plain: bytes, password: str, iterations: int = 310_000) -> bytes:
    salt = os.urandom(16)
    header = MAGIC + struct.pack(">i", iterations) + salt
    aead = AESGCM(hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, iterations, 32))
    pieces = [plain[i:i + CHUNK] for i in range(0, len(plain), CHUNK)] or [b""]
    out = bytearray(header)
    for index, piece in enumerate(pieces):
        final = 1 if index == len(pieces) - 1 else 0
        nonce = os.urandom(12)
        sealed = aead.encrypt(nonce, piece, header + struct.pack(">q", index) + bytes([final]))
        out += bytes([final]) + struct.pack(">i", len(sealed)) + nonce + sealed
    return bytes(out)


def parse(plain: bytes) -> dict:
    if plain[:4] != b"CHJC" or struct.unpack(">i", plain[4:8])[0] != 1:
        raise SystemExit("bad inner header")
    length = struct.unpack(">i", plain[8:12])[0]
    manifest = json.loads(plain[12:12 + length].decode("utf-8"))
    pos = 12 + length
    files = []
    for record in manifest["records"]:
        for attachment in record["attachments"]:
            size = struct.unpack(">q", plain[pos:pos + 8])[0]
            body = plain[pos + 8:pos + 8 + size]
            pos += 8 + size
            if size != attachment["size"]:
                raise SystemExit("attachment size mismatch")
            files.append({"record": record["uid"], "filename": attachment["filename"], "size": size,
                          "sha256": hashlib.sha256(body).hexdigest()})
    if plain[pos:pos + 4] != b"END!" or pos + 4 != len(plain):
        raise SystemExit("bad end marker")
    return {"manifest": manifest, "files": files}


def build(spec: dict) -> bytes:
    blobs = []
    for record in spec["records"]:
        attachments = []
        for attachment in record.pop("files", []):
            body = base64.b64decode(attachment["base64"])
            attachments.append({"filename": attachment["filename"], "size": len(body)})
            blobs.append(body)
        record["attachments"] = attachments
    manifest = {"format": 1, "exportedAt": spec.get("exportedAt", "2026-12-22T00:00:00Z"),
                "members": spec["members"], "records": spec["records"]}
    body = json.dumps(manifest, ensure_ascii=False).encode("utf-8")
    plain = b"CHJC" + struct.pack(">i", 1) + struct.pack(">i", len(body)) + body
    for blob in blobs:
        plain += struct.pack(">q", len(blob)) + blob
    return plain + b"END!"


if __name__ == "__main__":
    command = sys.argv[1]
    if command == "read":
        with open(sys.argv[2], "rb") as handle:
            print(json.dumps(parse(decrypt(handle.read(), sys.argv[3])), ensure_ascii=False, indent=1))
    elif command == "make":
        with open(sys.argv[2], encoding="utf-8") as handle:
            spec = json.load(handle)
        with open(sys.argv[3], "wb") as handle:
            handle.write(encrypt(build(spec), sys.argv[4]))
    else:
        raise SystemExit(__doc__)
