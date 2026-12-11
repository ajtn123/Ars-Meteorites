<h1 align="center">Ars Meteorites</h1>
<h1 align="center">
    <a href="https://www.curseforge.com/minecraft/mc-mods/arsmeteorites"><img src="https://img.shields.io/badge/Available%20for-MC%201.20.1%20-informational?style=for-the-badge" alt="Supported Versions"></a>
    <a href="https://www.curseforge.com/minecraft/mc-mods/arsmeteorites"><img src="https://img.shields.io/badge/Available%20for-MC%201.21.1%20-informational?style=for-the-badge" alt="Supported Versions"></a>
    <br>    
    <a href="https://github.com/wanggugu197/arsmeteorites/blob/main/LICENSE"><img src="https://img.shields.io/badge/LICENSE-LGPL--v3.0-orange?style=for-the-badge" alt="License"></a>
    <a href="https://www.curseforge.com/minecraft/mc-mods/ars-meteorites"><img src="https://cf.way2muchnoise.eu/1278083.svg?badge_style=for_the_badge" alt="CurseForge"></a>
</h1>

## Introduction

- Ars Meteorites is a meteorite mod. When you are tired of the blood magic meteorite ritual, you can check out this meteorite add-on mod based on Ars Nouveau.
- You can add different catalysts to summon different meteorites.
- Each meteorite will consume a large amount of Source and generate a large amount of resources.
- Some meteorites that are compatible with the original version have been added. And some meteorites that are linked with other modules.
- I will also try to link with more modules to enrich the game experience.
- If you want to add meteorites from certain modules, you can also propose it.

## Minecraft 26.1.2 port

Build this branch with Java 25 and Gradle Wrapper. Set `-Pars_nouveau_jar=/path/to/ars_nouveau.jar` to a built Ars Nouveau 26.1.2 JAR. In a GTOCEuM checkout the build also discovers the sibling Ars Nouveau GTO Edition build. The binary and matching source JARs are written to `build/libs`.

Meteorite datapacks still use `data/<namespace>/meteorite_recipes/*.json`. Built-in palettes, datapack palettes, and programmatic registrations share the server registry. The server sends its active recipes to JEI on join and datapack reload. The 26.1.2 build includes the JEI integration.

Both ritual modes draw Source through Ars Nouveau. Each shell waits until its Source cost is paid. A brazier stores the selected recipe, center, and progress so a chunk reload can resume the ritual. The Dark Rift protects its brazier while clearing the summoning space.

[Third-party notices](THIRD-PARTY-NOTICES.md)
