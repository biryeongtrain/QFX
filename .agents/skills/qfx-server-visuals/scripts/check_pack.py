#!/usr/bin/env python3
"""Read-only QFX checks for a Fabric JAR and the optional final Polymer pack."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import sys
import zipfile

VERTEX = "assets/minecraft/shaders/core/item.vsh"
FRAGMENT = "assets/minecraft/shaders/core/item.fsh"
HEADER = "assets/minecraft/shaders/include/displayhud.glsl"
ATLAS = "assets/minecraft/atlases/items.json"
PRIVATE = {"qfx-faces.json", "qfx-rigs.json", "qfx-shadow.json"}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(path, method):
    h = hashlib.new(method)
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def metadata(archive):
    return json.loads(archive.read("fabric.mod.json"))


def require_light_api(engine):
    required = {"qfx/Chroma.class", "qfx/Tracks$Light.class", "qfx/Tracks$Shape.class"}
    require(required.issubset(engine.namelist()), "Chroma unavailable in this engine (requires QFX 0.16+)")


def load_mod(path, custom, chroma):
    with zipfile.ZipFile(path) as mod:
        info = metadata(mod)
        name = info["id"]
        require(name == "qfx-engine", "expected the server-side QFX Engine JAR")
        require(info["environment"] == "server", "engine must be server-side")
        require("polymer-autohost" in info["depends"], "missing AutoHost dependency")
        if chroma:
            require_light_api(mod)
        payload = custom.read_bytes() if custom else mod.read("qfx-engine.zip")
        print(name, info["version"], "jar_sha256=" + digest(path, "sha256"))
        return payload


def verify_chroma(pack):
    root = "assets/qfx/"
    required = {"licenses/chroma-MIT.txt", root + "textures/chroma_detail.png"}
    for count in (4, 16, 32):
        for folder, ext in (("items", "json"), ("models/item", "json"), ("textures/item", "png")):
            required.add(f"{root}{folder}/chroma_{count}.{ext}")
    for ext in ("vsh", "fsh"):
        required.add(f"{root}shaders/post/chroma_tiles.{ext}")
    missing = required.difference(pack.namelist())
    require(not missing, f"Chroma assets missing: {sorted(missing)}")
    chains = ["live", "cast", "shaded_high", "shaded_show"]
    for chain in chains:
        graph = json.loads(pack.read(f"{root}post_effect/{chain}.json"))
        passes = graph["passes"]
        require(len(passes) >= 2, f"Chroma pass missing in {chain}")
        shade = passes[-2]
        inputs = {entry["sampler_name"]: entry for entry in shade["inputs"]}
        require(inputs["Depth"].get("use_depth_buffer") and
                inputs["Detail"].get("location") == "qfx:chroma_detail", f"bad Chroma inputs in {chain}")
        require(graph["targets"].get("chroma_tiles") == {"width": 128, "height": 72} and
                passes[0]["fragment_shader"] == "qfx:post/chroma_tiles" and
                passes[0]["output"] == "chroma_tiles" and inputs["Tile"].get("target") == "chroma_tiles",
                f"bad Chroma tile pass in {chain}")
        namespace, _, fragment = shade["fragment_shader"].partition(":")
        require(namespace == "qfx" and fragment, f"unexpected shader in {chain}")
        shader = pack.read(f"{root}shaders/{fragment}.fsh")
        # The 0.16 baker inlines each definition. Expect a call site as well.
        require(shader.count(b"chromaShade(") >= 2 and shader.count(b"chromaFirstBit(") >= 2,
                f"Chroma shader missing in {chain}")
    print(f"Chroma source OK ({len(chains)} chains)")


def verify_optics(pack):
    root = "assets/qfx/"
    required = {f"{root}items/occlusion/{n}.json" for n in range(64)}
    required.update({root + "items/shade_grid.json", root + "items/shade_bodies.json",
                     root + "textures/effect/chroma_pose.png", "assets/minecraft/shaders/core/blit_screen.fsh"})
    missing = required.difference(pack.namelist())
    require(not missing, f"missing shadow or RenderScale assets: {sorted(missing)[:5]}")
    for bank, length in (("frame", 160), ("mask", 96), ("rays", 128)):
        model = json.loads(pack.read(f"{root}items/optical_{bank}.json"))["model"]
        require(len(model["tints"]) == length, f"unexpected optical_{bank} capacity")
    for mode in ("cast", "live"):
        graph = json.loads(pack.read(f"{root}post_effect/optical_{mode}.json"))
        fragments = [p["fragment_shader"] for p in graph["passes"]]
        require(fragments[:3] == ["qfx:post/chroma_tiles", "qfx:post/optical_tiles",
                                  "qfx:post/optical_" + mode], f"bad optical_{mode} pass order")
        for step in graph["passes"]:
            for key, ext in (("vertex_shader", "vsh"), ("fragment_shader", "fsh")):
                namespace, path = step[key].split(":", 1)
                if namespace == "qfx":
                    pack.getinfo(f"{root}shaders/{path}.{ext}")
        shader = pack.read(f"{root}shaders/post/optical_{mode}.fsh")
        require(b"#define QFX_OPTICAL" in shader, f"optics disabled in optical_{mode}")
    print("Optics, shadow pages and RenderScale assets OK")


def sources(pack):
    return {json.dumps(row, sort_keys=True) for row in json.loads(pack.read(ATLAS))["sources"]}


def section(shader, name):
    first, last = "// QFX_" + name + "_BEGIN", "// QFX_" + name + "_END"
    require(shader.count(first) == shader.count(last) == 1 and shader.index(first) < shader.index(last),
            f"bad shader markers for {name}")
    return shader.split(first, 1)[1].split(last, 1)[0]


def verify_vertex(source, merged, require_hud):
    original = source.read(VERTEX).decode()
    actual = merged.read(VERTEX).decode()
    vertex = section(original, "VERTEX")
    dispatch = section(original, "DISPATCH")
    if actual == original:
        require(not require_hud and HEADER not in merged.namelist(),
                "DisplayHud expected, but the unmodified QFX vertex shader won")
        return "QFX"
    expected = dispatch.replace("qVertex();", "if (!displayhud_is_hud(Position)) qVertex();")
    parts = ["#include <minecraft:displayhud.glsl>", "void qfxHostItem()", vertex,
             "void main()", "qfxHostItem();", "qMode=0;", expected]
    offset = 0
    for part in parts:
        index = actual.find(part, offset)
        require(index >= 0, "unrecognized item.vsh or broken DisplayHud composition")
        offset = index + len(part)
    require(actual.count("void main()") == 1 and b"displayhud_is_hud" in merged.read(HEADER),
            "bad DisplayHud shader or include")
    return "DisplayHud+QFX"


def verify_media(pack, files):
    vertex = pack.read("assets/minecraft/shaders/core/text.vsh")
    fragment = pack.read("assets/minecraft/shaders/core/text.fsh")
    require(b"qfxPages" in vertex and b"qfxReserved" in fragment, "QFX text data guard missing")
    require(b"rgbmap_decode(" in fragment and b"//%CASES%" not in fragment, "incomplete RGB/ShaderFX shader")
    root = "assets/minigamelib/"
    for font in ("dialogue", "dialogue_name", "dialogue_text", "fx", "transition"):
        providers = json.loads(pack.read(root + "font/" + font + ".json"))["providers"]
        require(isinstance(providers, list) and providers, f"empty font {font}")
    manifest = root + "sounds.json"
    sounds = json.loads(pack.read(manifest)) if manifest in files else {}
    tracks = 0
    for key, event in sounds.items():
        if not key.startswith("music/track_"):
            continue
        require(event["sounds"], f"empty event {key}")
        for sound in event["sounds"]:
            require(sound["name"] == "minigamelib:" + key and sound.get("stream") is True,
                    f"invalid streaming track {key}")
            with pack.open(root + "sounds/" + key + ".ogg") as audio:
                require(audio.read(4) == b"OggS", f"invalid OGG header {key}")
        tracks += 1
    require(tracks or not any(n.startswith(root + "sounds/music/track_") for n in files),
            "missing music manifest entries")
    print(f"Media fonts=5 streaming_tracks={tracks}")


def verify_output(source, path, require_hud, optical_shaders, require_media):
    sha = digest(path, "sha1")
    match = re.fullmatch(r"resources\+([0-9a-fA-F]{40})\.zip", path.name)
    require(not match or sha == match.group(1).lower(), "file name and served SHA-1 differ")
    with zipfile.ZipFile(path) as merged:
        files = merged.namelist()
        leaked = PRIVATE.intersection(files)
        require(not leaked, f"exposed server indexes {sorted(leaked)}")
        protected = [n for n in files if n.startswith("assets/qfx/") or n in (ATLAS, VERTEX, FRAGMENT, HEADER)]
        if require_media:
            protected.extend(n for n in files if n.startswith(("assets/minigamelib/", "assets/minecraft/shaders/core/text.")))
            verify_media(merged, files)
        require(len(set(protected)) == len(protected), "duplicate protected entries")
        mode = verify_vertex(source, merged, require_hud or require_media)
        missing = sources(source) - sources(merged)
        require(not missing, f"lost {len(missing)} atlas sources")
        overrides = {}
        if optical_shaders:
            for suffix in ("cast", "live"):
                file = f"optical_{suffix}.fsh"
                key = "assets/qfx/shaders/post/" + file
                source.getinfo(key)
                expected = (optical_shaders / file).read_bytes()
                require(b"#define QFX_OPTICAL" in expected, f"invalid optical shader {file}")
                overrides[key] = expected
                print("Host reference", file, hashlib.sha256(expected).hexdigest())
        bad = []
        for name in source.namelist():
            if name.startswith(("assets/", "licenses/")) and name not in (VERTEX, ATLAS):
                if name not in merged.NameToInfo or (overrides[name] if name in overrides else source.read(name)) != merged.read(name):
                    bad.append(name)
        require(not bad, f"missing/changed {len(bad)} files, first five {bad[:5]}")
        print("Polymer", mode, "sha1=" + sha)


def check(args):
    payload = load_mod(args.jar, args.engine_pack, args.require_chroma)
    with zipfile.ZipFile(io.BytesIO(payload)) as pack:
        names = set(pack.namelist())
        require(len(names) == len(pack.namelist()), "duplicate entries in source")
        require(pack.testzip() is None, "bad source zip CRC")
        if args.require_chroma:
            verify_chroma(pack)
        if args.require_optics:
            verify_optics(pack)
        clips = json.loads(pack.read("qfx-rigs.json"))
        shadows = json.loads(pack.read("qfx-shadow.json"))
        require(set(clips) | {"warden"} == set(shadows), "inconsistent clip and shadow keys")
        required = {VERTEX, FRAGMENT, ATLAS, "qfx-faces.json"}
        required.update(f"assets/qfx/items/rig/{key}.json" for key in clips)
        required.update(f"assets/qfx/items/{name}.json" for name in ("lens", "surface", "wave", "impact_128", "rain_512"))
        require(required <= names, f"incomplete source {sorted(required - names)[:5]}")
        require(bool(sources(pack)), "empty item atlas")
        for key in ["VERTEX", "DISPATCH"]:
            section(pack.read(VERTEX).decode(), key)
        print(f"clips={len(clips)} shadows={len(shadows)} atlas_sources={len(sources(pack))}")
        if args.polymer:
            verify_output(pack, args.polymer, args.require_displayhud, args.optical_shaders, args.require_media)
        print("OK" if args.polymer else "OK source only (no Polymer comparison)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--engine-pack", type=Path, help="ZIP used by -Dqfx.enginePack")
    parser.add_argument("--polymer", type=Path, help="actual generated/served ZIP")
    parser.add_argument("--require-media", action="store_true", help="check 0.19 DisplayHUD, fonts, RGB/FX and streamed music")
    parser.add_argument("--require-displayhud", action="store_true", help="require the known merged shader")
    parser.add_argument("--require-chroma", action="store_true", help="require QFX 0.16+ light API, assets and post effects")
    parser.add_argument("--require-optics", action="store_true", help="require standalone 0.18.3+ optical and shadow assets")
    parser.add_argument("--optical-shaders", type=Path, metavar="DIR",
                        help="compare both optical fragment shaders to independently generated host references")
    options = parser.parse_args()
    if options.optical_shaders and not (options.polymer and options.require_optics):
        parser.error("--optical-shaders needs --polymer and --require-optics")
    if options.require_media and not options.polymer:
        parser.error("--require-media needs --polymer")
    if options.require_displayhud and not options.polymer:
        parser.error("--require-displayhud needs --polymer")
    try:
        check(options)
    except (OSError, IndexError, KeyError, ValueError, TypeError, AttributeError, zipfile.BadZipFile, RuntimeError) as error:
        print(f"FAIL {error}", file=sys.stderr)
        sys.exit(1)
