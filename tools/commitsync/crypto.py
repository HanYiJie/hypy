"""AES-256-GCM helpers aligned with IME CommitCrypto.kt / GodsEye Crypto.kt.

Wire format: 12-byte IV + ciphertext||tag (16-byte tag).
Plaintext is gzip-compressed when possible; decrypt auto-detects legacy raw JSON.
"""
from __future__ import annotations

import gzip
import os

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

IV_LEN = 12


def key_from_hex(hex_key: str) -> bytes:
    hex_key = hex_key.strip()
    if len(hex_key) != 64:
        raise ValueError("FILE_KEY must be 64 hex characters")
    return bytes.fromhex(hex_key)


def encrypt(plain: bytes, key: bytes) -> bytes:
    packed = gzip.compress(plain, compresslevel=6)
    iv = os.urandom(IV_LEN)
    return iv + AESGCM(key).encrypt(iv, packed, None)


def decrypt(blob: bytes, key: bytes) -> bytes:
    if len(blob) <= IV_LEN:
        raise ValueError("cipher blob too short")
    iv, body = blob[:IV_LEN], blob[IV_LEN:]
    raw = AESGCM(key).decrypt(iv, body, None)
    if len(raw) >= 2 and raw[0] == 0x1F and raw[1] == 0x8B:
        return gzip.decompress(raw)
    return raw
