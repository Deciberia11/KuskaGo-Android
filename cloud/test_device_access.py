import tempfile,sys,io,json,time,base64,uuid
from pathlib import Path
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives import hashes,serialization
import device_access as auth
import pilot
def signed(key, body, offset=0):
    stamp=str(int(time.time())+offset)
    nonce=str(uuid.uuid4())
    sig=key.sign(f"KuskaIA-v1\nPOST\n/api/chat\n{stamp}\n{nonce}\n".encode()+body,ec.ECDSA(hashes.SHA256()))
    der=key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
    return dict(HTTP_X_KUSKA_TIME=stamp,HTTP_X_KUSKA_NONCE=nonce,HTTP_X_KUSKA_KEY=base64.b64encode(der).decode(),HTTP_X_KUSKA_SIGNATURE=base64.b64encode(sig).decode())
def call(headers,body):
    statuses=[]
    pilot.application(dict(headers,PATH_INFO='/api/chat',REQUEST_METHOD='POST',CONTENT_LENGTH=str(len(body)),**{'wsgi.input':io.BytesIO(body)}),lambda s,h:statuses.append(s))
    return int(statuses[0][:3])
if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as tmp:
        auth.DB=Path(tmp)/'test.db'
        pilot.explain=lambda *a:'ok'
        key=ec.generate_private_key(ec.SECP256R1())
        body=json.dumps({'messages':[{'role':'user','content':'prueba'}]}).encode()
        h=signed(key,body)
        assert call({},body)==401
        assert call(dict(HTTP_AUTHORIZATION='Bearer retired'),body)==401
        assert call(h,body+b' ')==401
        assert call(signed(key,body,-800),body)==401
        assert call(h,body)==200
        assert call(h,body)==401
        import sqlite3
        db=sqlite3.connect(auth.DB)
        with db:
            db.execute('UPDATE devices SET blocked=1')
            db.executemany('INSERT INTO devices(id,created) VALUES (?,0)',[(str(i),) for i in range(105)])
        assert call(signed(key,body),body)==403
        key=ec.generate_private_key(ec.SECP256R1())
        for _ in range(6):assert call(signed(key,body),body)==200
        assert call(signed(key,body),body)==429
        for _ in range(14):
            assert auth.authorize(signed(ec.generate_private_key(ec.SECP256R1()),body),body) is None
        assert auth.authorize(signed(ec.generate_private_key(ec.SECP256R1()),body),body).startswith('429')
        with db:
            db.execute('UPDATE devices SET created=0')
        assert call(signed(ec.generate_private_key(ec.SECP256R1()),body),body)==200
        db.close()
        print("KUSKA_FIRMAS_Y_REGISTRO_OK")
