# Polymer

The server provides [Polymer 0.18.8+26.3](https://github.com/Patbox/polymer/tree/0.18.8%2B26.3) by Patbox and contributors. QFX uses AutoHost and the resource pack API as compile-only dependencies. The engine JAR and authoring tools do not redistribute Polymer. See the [GNU LGPL v3](licenses/lgpl-3.0.txt) and [GNU GPL v3](licenses/gpl-3.0.txt).

## Chroma 26.3

QFX includes portions of [Chroma 26.3](https://github.com/JagerMeistars/Chroma/releases/tag/26.3) by JagerMeistars under the [MIT license](licenses/chroma-MIT.txt). The upstream release ZIP had SHA-256 `25ad4e2a13feb9e8ba4c2c044f15aed25c7c5feb4b9d439016f6fda8ac1ddbf6`. `tools/chroma/bits.glsl` and `flicker.glsl` are the original includes. The tile culling and lighting code adapts `tile_masks.fsh` and `shade.fsh` to QFX's packed camera, scene clock and surface passes. The original world voxel history, core overrides and optional Sodium adapter are excluded.

## minigame-lib 2.4.1+26.3

The server media implementation and shader assets originate from [biryeongtrain/minigame-shader](https://github.com/biryeongtrain/minigame-shader/tree/31e21e46bde6979b5eb2b341f7edae150bc83d35), revision `31e21e46bde6979b5eb2b341f7edae150bc83d35`. QFX changes the bootstrap, pack composition, camera clock, sound scheduling and QA fixtures. The source repository supplies an [AGPL-3.0 license file](licenses/minigame-lib-AGPL-3.0.txt) while its Fabric metadata says MIT. Both the discrepancy and the original [third-party notices](licenses/minigame-lib-NOTICES.md) are recorded here. The original font notices are under `minigamelib/fonts/`. The runtime embeds Map Canvas API 0.9.1+26.2 and Adventure Platform Fabric 7.2.0 as nested Fabric mods.
