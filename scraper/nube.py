"""Comparación en GitHub Actions y exportación estática en Cloudflare Pages."""
import argparse
import json
import os
from datetime import datetime, timezone
from pathlib import Path

import pension65 as monitor

CATALOG = monitor.ROOT / "catalogo" / "pension65.json"
PROPOSAL = monitor.STATE / "proposal.json"
OUTPUT = monitor.ROOT / "sitio"
FIELDS = ("id", "version", "source", "requirements")


def public_data(doc):
    base = monitor.read(monitor.BASE)
    if doc["id"] != "pension65" or doc["source"] != base["source"]:
        raise ValueError("Ficha incompatible con Android")
    if type(doc["version"]) is not int or doc["version"] < base["version"]:
        raise ValueError("Versión incompatible")
    if doc["version"] == base["version"] and doc["requirements"] != base["requirements"]:
        raise ValueError("Los requisitos cambiaron sin incrementar la versión")
    monitor.validate(doc["requirements"])
    monitor.validate(doc["original"])
    result = {key: doc[key] for key in FIELDS}
    if len(json.dumps(result, ensure_ascii=False).encode()) > 64000:
        raise ValueError("Respuesta demasiado grande para Android")
    return result


def propose():
    current = monitor.read(CATALOG)
    public_data(current)
    items = monitor.fetch()
    monitor.validate(items)
    if items == current["original"]:
        PROPOSAL.unlink(missing_ok=True)
        print("MIDIS sin cambios.")
        return False
    # La propuesta nunca sustituye al catálogo que lee build().
    candidate = dict(current, version=current["version"] + 1, original=items,
                     requirements=items, captured=datetime.now(timezone.utc).isoformat())
    public_data(candidate)
    monitor.save(PROPOSAL, candidate)
    print("Cambio detectado. Comprobar la propuesta antes de fusionarla.")
    return True


def build():
    if os.getenv("CF_PAGES") and os.getenv("CF_PAGES_BRANCH") != "main":
        raise ValueError("Solo se publica la rama main")
    data = public_data(monitor.read(CATALOG))
    if OUTPUT.is_symlink() or (OUTPUT.exists() and any(
        entry.name != "pension65.json" or not entry.is_file() or entry.is_symlink()
        for entry in OUTPUT.iterdir()
    )):
        raise ValueError("El directorio de salida contiene archivos inesperados")
    monitor.save(OUTPUT / "pension65.json", data)
    print("JSON listo para Pages. Versión", data["version"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["propose", "build", "verify"])
    action = parser.parse_args().action
    if action == "build":
        build()
    elif action == "propose":
        propose()
    else:
        current = monitor.read(CATALOG)
        public_data(current)
        if current["original"] != monitor.fetch():
            parser.exit(1, "El MIDIS difiere de la captura de esta rama.\n")
        print("La captura coincide con la ficha en línea.")
