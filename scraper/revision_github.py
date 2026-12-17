"""Preparar una revisión desde GitHub Actions. Nunca fusionar ni publicar en main."""
import json
import os
import re
import subprocess
from pathlib import Path

import nube
from pension65 import read


def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True, encoding="utf-8").stdout.strip()


def review():
    if os.getenv("GITHUB_ACTIONS") != "true" or os.getenv("GITHUB_REF") != "refs/heads/main":
        raise RuntimeError("Esta operación solo se ejecuta en GitHub Actions sobre main.")
    file = "scraper/catalogo/pension65.json"
    requests = json.loads(run("gh", "pr", "list", "--state", "open", "--base", "main",
                              "--limit", "100", "--json", "headRefName,isCrossRepository,url"))
    pending = next((pr for pr in requests if not pr["isCrossRepository"] and
                    re.fullmatch(r"monitor/pension65-\d+-\d+", pr["headRefName"])), None)
    if not nube.PROPOSAL.exists():
        if pending:
            raise ValueError("MIDIS volvió al texto de main. Revisa la propuesta abierta.")
        return "Sin cambios respecto al catálogo de main."
    candidate = read(nube.PROPOSAL)
    nube.public_data(candidate)
    if pending:
        run("git", "fetch", "origin", "refs/heads/" + pending["headRefName"])
        previous = json.loads(run("git", "show", "FETCH_HEAD:" + file))
        if previous["original"] != candidate["original"] or previous["version"] != candidate["version"]:
            raise ValueError("La propuesta abierta está desactualizada. Revisar antes de fusionar.")
        return "Se conservan los cambios del revisor en " + pending["url"]

    branch = "monitor/pension65-{}-{}".format(int(os.environ["GITHUB_RUN_ID"]),
                                            int(os.environ["GITHUB_RUN_ATTEMPT"]))
    run("git", "switch", "-c", branch)
    nube.CATALOG.write_bytes(nube.PROPOSAL.read_bytes())
    run("git", "add", "--", file)
    run("git", "-c", "user.name=github-actions[bot]", "-c",
        "user.email=41898282+github-actions[bot]@users.noreply.github.com", "commit",
        "-m", "Proponer actualización de Pensión 65", "--", file)
    run("git", "push", "origin", "HEAD:refs/heads/" + branch)
    return run("gh", "pr", "create", "--base", "main", "--head", branch,
               "--title", "Revisar requisitos de Pensión 65", "--body",
               "Contrasta original con la ficha del MIDIS. Ajusta requirements para conservar "
               "las instrucciones complementarias vigentes. Ejecuta python scraper/nube.py verify "
               "en esta rama antes de fusionar. La aprobación es manual.")


if __name__ == "__main__":
    message = review()
    print(message)
    with Path(os.environ["GITHUB_STEP_SUMMARY"]).open("a", encoding="utf-8") as summary:
        print(message, file=summary)
