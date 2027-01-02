"""Ejecuta el SQL real de MIGRATION_4_5 sobre un usuario con relaciones, sin datos reales."""
import re
import sqlite3
from pathlib import Path

root = Path(__file__).resolve().parents[2]
source = root / 'app/src/main/java/pe/kuskago/app/data/db/KuskaDatabase.kt'
text = source.read_text(encoding='utf-8')
block = text.split('val MIGRATION_4_5', 1)[1].split('@Volatile', 1)[0]
statements = re.findall(r'db\.execSQL\("([^"\n]+)"\)', block)
assert len(statements) == 3, 'La migracion no contiene las tres columnas previstas'

with sqlite3.connect(':memory:') as db:
    db.execute('PRAGMA foreign_keys=ON')
    db.execute('CREATE TABLE usuario(dni TEXT PRIMARY KEY,nombre TEXT NOT NULL,celular TEXT NOT NULL,pass_hash TEXT NOT NULL,correo TEXT NOT NULL,distrito TEXT NOT NULL)')
    for table in ['familiar', 'tramite', 'documento', 'preferencias']:
        db.execute(f'CREATE TABLE {table}(id INTEGER PRIMARY KEY,dni TEXT REFERENCES usuario(dni) ON DELETE CASCADE,contenido TEXT)')
    db.execute('INSERT INTO usuario VALUES (?,?,?,?,?,?)', ('00000001', 'Prueba local', '', 'hash-de-prueba', '', ''))
    for table in ['familiar', 'tramite', 'documento', 'preferencias']:
        db.execute(f'INSERT INTO {table} VALUES (1,?,?)', ('00000001', 'dato conservado'))
    for statement in statements:
        db.execute(statement)
    user = db.execute('SELECT dni,pass_hash,auth_uid,auth_issuer,auth_email FROM usuario').fetchone()
    assert user == ('00000001', 'hash-de-prueba', '', '', '')
    for table in ['familiar', 'tramite', 'documento', 'preferencias']:
        assert db.execute(f'SELECT contenido FROM {table}').fetchall() == [('dato conservado',)]
    assert db.execute('PRAGMA foreign_key_check').fetchall() == []
    assert [r[1] for r in db.execute('PRAGMA table_info(usuario)')][-3:] == ['auth_uid', 'auth_issuer', 'auth_email']
print('MIGRATION_4_5: cuenta y cuatro relaciones conservadas; claves foraneas validas.')
