"""Acceso para un piloto limitado. La firma acredita la instalaciÃ³n, no la identidad."""
import base64
import hashlib
import re
import sqlite3
import time
from pathlib import Path
from cryptography.exceptions import InvalidSignature, UnsupportedAlgorithm
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

DB = "/var/lib/kuska-access/devices.db"

def authorize(env, raw):
    now = int(time.time())
    try:
        ts = env["HTTP_X_KUSKA_TIME"]
        nonce = env["HTTP_X_KUSKA_NONCE"]
        if not re.fullmatch(r"[0-9]{10}", ts) or abs(now-int(ts)) > 300:
            return "401 Unauthorized"
        if not re.fullmatch(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}", nonce):
            return "401 Unauthorized"
        der = base64.b64decode(env["HTTP_X_KUSKA_KEY"], validate=True)
        sig = base64.b64decode(env["HTTP_X_KUSKA_SIGNATURE"], validate=True)
        if len(der) != 91 or len(sig) > 72:
            return "401 Unauthorized"
        key = serialization.load_der_public_key(der)
        if not isinstance(key, ec.EllipticCurvePublicKey) or not isinstance(key.curve, ec.SECP256R1):
            return "401 Unauthorized"
        prefix = f"KuskaIA-v1\nPOST\n/api/chat\n{ts}\n{nonce}\n".encode()
        key.verify(sig, prefix+raw, ec.ECDSA(hashes.SHA256()))
        device = hashlib.sha256(key.public_bytes(serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint)).hexdigest()
    except (InvalidSignature, UnsupportedAlgorithm, KeyError, ValueError, TypeError):
        return "401 Unauthorized"
    try:
        db = sqlite3.connect(DB, timeout=3)
        try:
            with db:
                db.execute("BEGIN IMMEDIATE")
                db.execute("CREATE TABLE IF NOT EXISTS devices(id TEXT PRIMARY KEY, created INTEGER, blocked INTEGER DEFAULT 0)")
                db.execute("CREATE TABLE IF NOT EXISTS requests(id TEXT, nonce TEXT, seen INTEGER, PRIMARY KEY(id,nonce))")
                row = db.execute("SELECT blocked FROM devices WHERE id=?", (device,)).fetchone()
                # KuskaIA auto v1
                if row is None:
                    db.execute("CREATE INDEX IF NOT EXISTS created_idx ON devices(created)")
                    if db.execute("SELECT count(*) FROM devices WHERE created > ?",(now-60,)).fetchone()[0] >= 16:
                        return "429 Too Many Requests"
                    db.execute("INSERT INTO devices(id,created) VALUES (?,?)", (device,now))
                elif row[0]:
                    return "403 Forbidden"
                db.execute("DELETE FROM requests WHERE seen < ?", (now-610,))
                if db.execute("SELECT count(*) FROM requests WHERE id=? AND seen>?", (device,now-60)).fetchone()[0] >= 6:
                    return "429 Too Many Requests"
                db.execute("INSERT INTO requests VALUES (?,?,?)", (device,nonce,now))
        finally:
            db.close()
    except sqlite3.IntegrityError:
        return "401 Unauthorized"
    except (OSError, ValueError, sqlite3.Error):
        return "503 Service Unavailable"
    return None
