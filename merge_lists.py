#!/usr/bin/env python3
"""Fusiona listas de bloqueo en assets/blocklist.txt.

Fuentes:
  - assets/blocklist.txt actual (base StevenBlack/hosts ya fusionada)
  - extra-blocklist.txt (lista suplementaria propia, editable)
  - navblok-blocklist.txt (lista propia NavBLOK, MIT)
  - Las listas públicas grandes (OISD big, HaGeZi Pro, AdGuard DNS)
    NO se fusionan aquí: la app las descarga en el teléfono desde
    su proyecto (licencias GPL-3.0 de cada lista).
  - opcional: archivo OISD small en formato domainswild (*.dominio),
    descargado de https://small.oisd.nl/domainswild

Deduplica y poda subdominios redundantes (si el dominio padre ya está
en la lista, el hijo sobra porque el bloqueo es por sufijo).
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent


def read_plain(path):
    out = set()
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.strip().lower()
        if line and not line.startswith("#"):
            out.add(line)
    return out


def read_oisd(path):
    out = set()
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.strip().lower()
        if line.startswith("*."):
            out.add(line[2:])
    return out


def prune(domains):
    keep = set()
    for d in domains:
        parts = d.split(".")
        parents = [".".join(parts[i:]) for i in range(1, len(parts) - 1)]
        if not any(p in domains for p in parents):
            keep.add(d)
    return keep


def main():
    domains = read_plain(ROOT / "assets" / "blocklist.txt")
    domains |= read_plain(ROOT / "extra-blocklist.txt")
    # Lista propia NavBLOK (MIT, curaduría del proyecto)
    domains |= read_plain(ROOT / "navblok-blocklist.txt")
    if len(sys.argv) > 1:
        domains |= read_oisd(sys.argv[1])
    merged = prune(domains)
    out = ROOT / "assets" / "blocklist.txt"
    out.write_text("\n".join(sorted(merged)) + "\n", encoding="utf-8")
    print(f"dominios finales: {len(merged)}")


if __name__ == "__main__":
    main()
