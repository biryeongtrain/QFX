# Polymer

The distribution includes the unmodified [Polymer 0.18.8+26.3 bundle](https://modrinth.com/mod/polymer/version/frFCXC9H) by Patbox and contributors. The source is available at the [corresponding tagged release](https://github.com/Patbox/polymer/tree/0.18.8%2B26.3). See the [GNU LGPL v3](licenses/lgpl-3.0.txt) and [GNU GPL v3](licenses/gpl-3.0.txt). The SHA-256 of the original bundle is `45ee778591e626209af236f9582d7b46074c1b4c8c7c47192895312e72f5e7fc`.

The QFX pack contains rendered glyphs from Cinzel, Nanum Myeongjo and Noto Sans KR with their OFL notices. The original score uses CC0 samples from [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE/tree/440300901dfe9275fd84e0b7763af1f8443ae62e).

## Chroma 26.3

QFX includes portions of [Chroma 26.3](https://github.com/JagerMeistars/Chroma/releases/tag/26.3) by JagerMeistars under the [MIT license](licenses/chroma-MIT.txt). The upstream release ZIP had SHA-256 `25ad4e2a13feb9e8ba4c2c044f15aed25c7c5feb4b9d439016f6fda8ac1ddbf6`. `tools/chroma/bits.glsl` and `flicker.glsl` are the original includes. The tile culling and lighting code adapts `tile_masks.fsh` and `shade.fsh` to QFX's packed camera, combat clock and surface passes. The original world voxel history, core overrides and optional Sodium adapter are excluded.
