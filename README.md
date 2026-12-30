<p align="center">
  <img src="docs/jonaflow-banner.jpg" alt="JonaFlow - SNES · NES · GBA Android TV Edition" width="100%" />
</p>

<h1 align="center">JonaFlow · SNES · NES · GBA Android TV Edition</h1>

<p align="center">
  <strong>Emulador retro ultra ligero, 100% offline y optimizado para Android TV / AOSP de bajos recursos</strong><br/>
  Estética <em>One Piece Dark Neon</em> · Núcleos nativos C/C++ (<code>armeabi-v7a</code>) · Soporte <strong>DualShock 4</strong> y D-Pad · Auto-actualización OTA
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android%20TV-API%2031%20(min%2023)-00E5FF?style=for-the-badge&logo=android&logoColor=070B14" alt="Android TV API 31" />
  <img src="https://img.shields.io/badge/ABI-armeabi--v7a-FFB300?style=for-the-badge" alt="armeabi-v7a" />
  <img src="https://img.shields.io/badge/Consolas-SNES%20%C2%B7%20NES%20%C2%B7%20GBA-00FFA3?style=for-the-badge" alt="SNES NES GBA" />
  <img src="https://img.shields.io/badge/Version-v1.5.0-FF2A55?style=for-the-badge" alt="v1.5.0" />
</p>

---

## Arquitectura y Módulos

<p align="center">
  <img src="docs/ui-preview.svg" alt="Vista previa de la interfaz One Piece Dark Neon" width="90%" />
</p>

| Módulo | Ícono | Descripción |
| :--- | :---: | :--- |
| **Super Nintendo (SNES)** | <img src="docs/icons/snes.svg" width="40" /> | Núcleo **Snes9x 2010** con NEON y `RGB_565`, Save/Load State y soporte `.sfc`, `.smc`, `.fig` y `.zip`. |
| **Nintendo (NES)** | <img src="docs/icons/nes.svg" width="40" /> | Núcleo **QuickNES** ultra rápido para `.nes` y `.zip` sin sobrecarga de RAM. |
| **Game Boy Advance (GBA)** | <img src="docs/icons/gba.svg" width="40" /> | Núcleo **gpSP** con **ARMv7 Dynarec** optimizado para Cortex-A53 y soporte `.gba` / `.zip`. |
| **Send Files to TV** | <img src="docs/icons/send-files.svg" width="40" /> | Servidor Wi-Fi bajo demanda en puerto `8080` con **QR** para subir ROMs y portadas sin cables. |
| **Info del TV** | <img src="docs/icons/tv-info.svg" width="40" /> | Monitor estilo AIDA64 (RAM, Heap 96 MB, CPU/ABI, almacenamiento) con limpieza de caché. |

---

## Catálogo incluido (21 clásicos listos para jugar)

| Super Nintendo (SNES) | Nintendo (NES) | Game Boy Advance (GBA) |
| :---: | :---: | :---: |
| <img src="assets/imgs/Super%20Mario%20World%20(Europe).sfc.webp" width="110" /><br/>**Super Mario World** | <img src="assets/imgs/Super%20Mario%20Bros.%203%20(USA).nes.webp" width="110" /><br/>**Super Mario Bros. 3** | <img src="assets/imgs/Pokemon%20-%20Edicion%20Esmeralda%20(Spain).gba.webp" width="110" /><br/>**Pokémon Edición Esmeralda** |
| <img src="assets/imgs/Street%20Fighter%20II%20Turbo%20-%20Hyper%20Fighting%20(USA).sfc.webp" width="110" /><br/>**Street Fighter II Turbo** | <img src="assets/imgs/Contra%20(U)%20[!]%20(Spanish%20translation%20by%20Wave).webp" width="110" /><br/>**Contra** | <img src="assets/imgs/Golden%20Sun%20(Spain).gba.webp" width="110" /><br/>**Golden Sun** |
| <img src="assets/imgs/Ultimate%20Mortal%20Kombat%203%20(USA).sfc.webp" width="110" /><br/>**Ultimate Mortal Kombat 3** | <img src="assets/imgs/Ninja%20Gaiden%20(ES)%20[!].webp" width="110" /><br/>**Ninja Gaiden** | <img src="assets/imgs/Castlevania%20-%20Aria%20of%20Sorrow%20(Spanish)[Wastor].gba.webp" width="110" /><br/>**Castlevania: Aria of Sorrow** |
| <img src="assets/imgs/Super%20Bomberman%20(USA).sfc.webp" width="110" /><br/>**Super Bomberman** | <img src="assets/imgs/Mike%20Tyson's%20Punch-Out!!%20(USA).nes.webp" width="110" /><br/>**Mike Tyson's Punch-Out!!** | <img src="assets/imgs/1548%20-%20DragonBall%20Z%20-%20Supersonic%20Warriors%20(U)(Rising%20Sun).gba.webp" width="110" /><br/>**DragonBall Z: Supersonic Warriors** |
| <img src="assets/imgs/Super%20Punch-Out!!%20(Europe).sfc.webp" width="110" /><br/>**Super Punch-Out!!** | <img src="assets/imgs/Adventure%20Island%20Classic%20(E)%20[!].nes.webp" width="110" /><br/>**Adventure Island Classic** | <img src="assets/imgs/Beyblade%20G-Revolution%20(Europe)%20(En,De,Es,It).gba.webp" width="110" /><br/>**Beyblade G-Revolution** |
| <img src="assets/imgs/Aladdin%20(Spain).webp" width="110" /><br/>**Aladdin** | <img src="assets/imgs/Excitebike%20(JU)%20[!]%20(traducido%20al%20castellano%20por%20Wave).webp" width="110" /><br/>**Excitebike** | — |
| <img src="assets/imgs/Top%20Gear%20(USA)%20(Spanish%20translation%20by%20Wave).webp" width="110" /><br/>**Top Gear** | <img src="assets/imgs/Tetris%20(USA).nes.webp" width="110" /><br/>**Tetris** | — |
| <img src="assets/imgs/Doom%20(USA).sfc.webp" width="110" /><br/>**Doom** | <img src="assets/imgs/Track%20%26%20Field%20(USA).nes.webp" width="110" /><br/>**Track &amp; Field** | — |

---

## Controles predeterminados (DualShock 4)

| Botón DualShock 4 | SNES / NES | GBA |
| :--- | :--- | :--- |
| **Cruceta / Stick Izquierdo** | D-Pad | D-Pad |
| **Círculo (`◯`)** | **A** | **A** |
| **Equis (`✕`)** | **B** | **B** |
| **Cuadrado (`□`) / Triángulo (`△`)** | **Y / X** | — |
| **L1 / R1** | **L / R** | **L / R** |
| **Options / Share** | **Start / Select** | **Start / Select** |
| **Botón PS / Back / Start + Select** | **Menú rápido de Pausa** | **Menú rápido de Pausa** |

> Desde **Emulador → Ajustes / Controles** (`△` en el catálogo) puedes remapear cualquier botón de forma manual o pulsar **"Restablecer a DualShock 4"**.

---

## Actualización automática (OTA) sin Google Play

1. Al iniciar el menú principal, **JonaFlow** consulta `version.json` en GitHub Releases (`tags/latest`).
2. Si existe un `versionCode` superior, ofrece descargar el nuevo APK firmado con el mismo certificado (`jonaflow-release.jks`).
3. En placas `userdebug` con root intenta instalación silenciosa (`pm install -r`), y en cualquier Android TV estándar abre el instalador mediante `FileProvider` sin perder tus partidas ni configuraciones.

---

## Instalación y Envío de ROMs por Wi-Fi

1. Descarga `JonaFlow.apk` desde [**Releases**](https://github.com/MorterGalban/FlowJG/releases/latest) e instálalo en tu TV.
2. Para añadir más juegos, abre **Send Files to TV**, escanea el QR desde tu móvil o PC y sube:
   - **ROMs** (`.gba`, `.sfc`, `.smc`, `.fig`, `.nes`, `.zip`) → `Download/JonaFlow/ROMs/`
   - **Portadas** (`.webp`, `.jpg`, `.png` con el mismo nombre base) → `Download/JonaFlow/imgs/`

---

## Aviso Legal

**JonaFlow** es una interfaz y emulador de código abierto con fines educativos y de preservación. No promueve la piratería ni distribuye software comercial con copyright sin autorización; las ROMs utilizadas en dispositivos finales deben ser copias de seguridad legítimas propiedad del usuario.
