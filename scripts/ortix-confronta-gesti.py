#!/usr/bin/env python3
"""Confronta due misure dei gesti (TSV di GestiSwipeTest): prima scelta, corretti e peggiorati.

Uso: ortix-confronta-gesti.py prima.tsv dopo.tsv [--parole]
"""
import collections
import sys


def leggi(percorso):
    righe = {}
    with open(percorso, encoding="utf-8") as f:
        for riga in f:
            gruppo, parola, variante, posto, lista = riga.rstrip("\n").split("\t")
            righe[(gruppo, parola, variante)] = (int(posto), lista)
    return righe


def main():
    a, b = leggi(sys.argv[1]), leggi(sys.argv[2])
    if a.keys() != b.keys():
        sys.exit("le due misure non hanno gli stessi gesti")
    conti = collections.defaultdict(lambda: [0, 0, 0, 0, 0])  # gesti, prima, dopo, corretti, peggiorati
    for chiave in a:
        x, y = a[chiave][0] == 0, b[chiave][0] == 0
        for gruppo in (chiave[0], "TOTALE"):
            c = conti[gruppo]
            c[0] += 1
            c[1] += x
            c[2] += y
            c[3] += y and not x
            c[4] += x and not y
    print("| gruppo | gesti | prima scelta 0.1.1 | finale | corretti | peggiorati |")
    print("|---|---|---|---|---|---|")
    for gruppo, (n, p, d, su, giu) in sorted(conti.items()):
        print(f"| {gruppo} | {n} | {p} ({100 * p / n:.1f}%) | {d} ({100 * d / n:.1f}%) | {su} | {giu} |")
    if "--parole" in sys.argv:
        for chiave in sorted(a):
            x, y = a[chiave][0] == 0, b[chiave][0] == 0
            if x != y:
                print("CORRETTO" if y else "PEGGIORATO", *chiave, f"[{a[chiave][1]}] -> [{b[chiave][1]}]")


if __name__ == "__main__":
    main()
