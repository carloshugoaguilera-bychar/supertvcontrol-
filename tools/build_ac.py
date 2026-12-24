#!/usr/bin/env python3
"""
Convierte la carpeta ACs de Flipper-IRDB en JSON por marca para aires acondicionados.

Uso:
    python3 -I tools/build_ac.py <carpeta_ACs> brands/ac

Cada archivo .ir es un control: sus botones se guardan con su nombre ya traducido
(Encender, Apagar, Frío 23°, Temp +...). El numero de codigo es el orden dentro de la marca.
"""
import json
import os
import re
import sys
from collections import OrderedDict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_brands import jdump, parse_ir, slugify, to_signal  # noqa: E402

FIXED = {
    "power": "Encender", "poweron": "Encender", "on": "Encender",
    "off": "Apagar", "poweroff": "Apagar",
    "onoff": "Encender/Apagar", "powertoggle": "Encender/Apagar",
    "temp+": "Temp +", "tempup": "Temp +", "temp-": "Temp −", "tempdown": "Temp −", "tempdn": "Temp −",
    "mode": "Modo", "fan": "Ventilador", "fanspeed": "Ventilador", "speed": "Ventilador",
    "swing": "Swing", "timer": "Timer", "sleep": "Sleep", "eco": "Eco", "turbo": "Turbo",
    "quiet": "Silencio", "auto": "Auto", "dh": "Deshumidificar", "dry": "Seco", "cool": "Frío",
    "heat": "Calor", "led": "Luz", "light": "Luz", "up": "Subir", "down": "Bajar",
    "high": "Alto", "low": "Bajo", "coolhi": "Frío alto", "coollo": "Frío bajo",
    "heathi": "Calor alto", "heatlo": "Calor bajo",
    "modecool": "Modo frío", "modedry": "Modo seco", "modefan": "Modo ventilador",
    "modeauto": "Modo auto", "modeheat": "Modo calor", "fanonly": "Solo ventilador",
    "fanauto": "Ventilador auto", "fanlow": "Ventilador bajo", "fanhigh": "Ventilador alto",
    "fanmed": "Ventilador medio",
}
TEMPS = {"cool": "Frío", "heat": "Calor", "dry": "Seco", "auto": "Auto"}


def label_of(raw):
    key = re.sub(r"[^a-z0-9+\-]", "", raw.strip().lower())
    if key in FIXED:
        return FIXED[key]
    plain = key.replace("+", "").replace("-", "")
    if plain in FIXED:
        return FIXED[plain]
    m = re.match(r"^(cool|heat|dry|auto)(\d{2})$", plain)
    if m:
        return "%s %s°" % (TEMPS[m.group(1)], m.group(2))
    return raw.strip().replace("_", " ")[:24] or "Botón"


def read_control(path):
    buttons = OrderedDict()
    for block in parse_ir(path):
        sig = to_signal(block)
        if sig is None:
            continue
        label = label_of(block.get("name", ""))
        name, i = label, 2
        while name in buttons and jdump(buttons[name]) != jdump(sig):
            name, i = "%s %d" % (label, i), i + 1
        buttons[name] = sig
    return buttons


def test_keys(buttons):
    """Botones que sirven para buscar el codigo (los que hacen pitar al aire)."""
    keys = [k for k in ("Encender", "Encender/Apagar", "Apagar") if k in buttons]
    if keys:
        return keys
    cold = [k for k in buttons if k.startswith("Frío")]
    return cold[:1] or list(buttons)[:1]


def write(out, slug, name, controls):
    data = {"brand": name, "profiles": [
        {"n": i + 1, "m": c["model"], "b": c["buttons"]} for i, c in enumerate(controls)]}
    with open(os.path.join(out, slug + ".json"), "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, separators=(",", ":"))


def main():
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(1)
    src, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    index, every, seen_all = [], [], set()
    for brand in sorted(os.listdir(src), key=str.lower):
        bdir = os.path.join(src, brand)
        if not os.path.isdir(bdir):
            continue
        controls, seen = [], set()
        for root, _dirs, files in os.walk(bdir):
            for fn in sorted(files):
                if not fn.lower().endswith(".ir"):
                    continue
                buttons = read_control(os.path.join(root, fn))
                firma = jdump(buttons)
                if not buttons or firma in seen:
                    continue
                seen.add(firma)
                model = os.path.splitext(fn)[0].replace("_", " ")
                controls.append({"model": model, "buttons": buttons})
                if firma not in seen_all:
                    seen_all.add(firma)
                    every.append({"model": brand.replace("_", " ") + " · " + model, "buttons": buttons})
        if controls:
            name, slug = brand.replace("_", " "), slugify(brand)
            write(out, slug, name, controls)
            index.append({"n": name, "s": slug, "c": len(controls)})

    # "Todas las marcas": primero los controles cuya senal de prueba comparten mas controles
    shared = {}
    for c in every:
        for k in test_keys(c["buttons"]):
            sig = jdump(c["buttons"][k])
            shared[sig] = shared.get(sig, 0) + 1
    every.sort(key=lambda c: -max(shared[jdump(c["buttons"][k])] for k in test_keys(c["buttons"])))
    write(out, "todas", "Todas las marcas", every)
    index.insert(0, {"n": "Todas las marcas", "s": "todas", "c": len(every)})
    with open(os.path.join(out, "index.json"), "w", encoding="utf-8") as fh:
        json.dump(index, fh, ensure_ascii=False, separators=(",", ":"))
    signals = {jdump(c["buttons"][k]) for c in every for k in test_keys(c["buttons"])}
    print("Marcas: %d | Controles: %d | Senales de prueba: %d" % (len(index) - 1, len(every), len(signals)))


if __name__ == "__main__":
    main()
