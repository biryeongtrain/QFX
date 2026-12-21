# Polymer

The server provides [Polymer 0.18.8+26.3](https://github.com/Patbox/polymer/tree/0.18.8%2B26.3) by Patbox and contributors. QFX uses AutoHost and the resource pack API as compile-only dependencies. The engine JAR and authoring tools do not redistribute Polymer. See the [GNU LGPL v3](licenses/lgpl-3.0.txt) and [GNU GPL v3](licenses/gpl-3.0.txt).

## Chroma 26.3

QFX includes portions of [Chroma 26.3](https://github.com/JagerMeistars/Chroma/releases/tag/26.3) by JagerMeistars under the [MIT license](licenses/chroma-MIT.txt). The upstream release ZIP had SHA-256 `25ad4e2a13feb9e8ba4c2c044f15aed25c7c5feb4b9d439016f6fda8ac1ddbf6`. `tools/chroma/bits.glsl` and `flicker.glsl` are the original includes. The tile culling and lighting code adapts `tile_masks.fsh` and `shade.fsh` to QFX's packed camera, scene clock and surface passes. The original world voxel history, core overrides and optional Sodium adapter are excluded.
