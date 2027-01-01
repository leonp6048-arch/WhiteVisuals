# Third-party software in Aetheris

Aetheris is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft.
The jar contains no Minecraft files.

## Included in whitevisuals-<version>.jar (unmodified, as nested jars in META-INF/jars/)

| Component | Version | Licence | Source | Text |
|---|---|---|---|---|
| Sodium (CaffeineMC) | 0.8.14+mc1.21.11 | PolyForm Shield 1.0.0 (https://polyformproject.org/licenses/shield/1.0.0) | https://github.com/CaffeineMC/sodium | Sodium-PolyForm-Shield-1.0.0.md |
| Iris (IrisShaders) | 1.10.8+mc1.21.11 | LGPL-3.0-only | https://github.com/IrisShaders/Iris | LGPL-3.0.txt, GPL-3.0.txt |
| glsl-transformer (douira), inside Iris | 3.0.0-pre3 | AGPL-3.0 (additional permissions exist, see project) | https://github.com/IrisShaders/glsl-transformer | AGPL-3.0.txt |
| ANTLR 4 runtime, inside Iris | 4.13.1 | BSD 3-Clause | https://github.com/antlr/antlr4 | ANTLR4-BSD.txt |
| JCPP (shevek), inside Iris | 1.4.14 | Apache-2.0 | https://github.com/shevek/jcpp | Apache-2.0.txt |
| Fabric API (FabricMC) | 0.141.1+1.21.11 | Apache-2.0 | https://github.com/FabricMC/fabric-api | Apache-2.0.txt |

The version without shaders (…-noshaders.jar) contains only Fabric API from this list.

The nested jars can be replaced: Fabric Loader prefers a newer version of the same mod placed in the mods folder.

## Fonts (rendered into textures)

Inter, Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter),
SIL Open Font License 1.1 (OFL-1.1.txt).

Manrope, Copyright 2019 The Manrope Project Authors (https://github.com/googlefonts/manrope),
SIL Open Font License 1.1 (OFL-1.1.txt).

## Not included: Complementary Reimagined

Shader pack by Complementary Development (https://www.complementary.dev), Complementary License Agreement 1.8.
Aetheris does not contain or redistribute it. On first start it is downloaded unmodified from its official
Modrinth page (https://modrinth.com/shader/complementary-reimagined) and its checksum is verified.
