<p align="center">
  <img src="docs/jonaflow-banner.jpg" alt="JonaFlow - SNES & NES Android TV Edition" width="100%" />
</p>

<h1 align="center">JonaFlow · SNES &amp; NES Android TV Edition</h1>

<p align="center">
  <strong>Emulador retro ultra ligero, 100% offline y optimizado para Android TV / AOSP de bajos recursos</strong><br/>
  Estética <em>One Piece Dark Neon</em> · Soporte nativo para <strong>DualShock 4</strong> y D-Pad · Envío de juegos por Wi-Fi · Auto-actualización OTA
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-6.0%2B%20(API%2023)-00E5FF?style=for-the-badge&logo=android&logoColor=070B14" alt="Android 6.0+" />
  <img src="https://img.shields.io/badge/ABI-armeabi--v7a-FFB300?style=for-the-badge" alt="armeabi-v7a" />
  <img src="https://img.shields.io/badge/Offline-100%25-FF2A55?style=for-the-badge" alt="100% Offline" />
  <img src="https://img.shields.io/badge/OTA-GitHub%20Releases-00E5FF?style=for-the-badge&logo=github&logoColor=070B14" alt="OTA Updates" />
</p>

---

## ¿Qué es JonaFlow?

**JonaFlow** es una app nativa en Kotlin + C/C++ (NDK) pensada para correr fluida incluso en televisores Android TV modestos (CPU ARM 32-bit, 96 MB de heap, 720p). Sin anuncios, sin servicios pesados en segundo plano y lista para jugar desde el primer segundo.

### Módulos incluidos
1. **Emulador SNES & NES:** Núcleos nativos **Snes9x 2010** (SNES) y **QuickNES** (NES) con **Save/Load State**, catálogo unificado con portadas optimizadas y remapeo de botones.
2. **Send Files to TV:** Servidor Wi-Fi bajo demanda (puerto `8080`) con código **QR** para pasar más ROMs y portadas desde tu teléfono o PC sin usar cables USB.
3. **Info del TV:** Monitor de hardware estilo AIDA64 (RAM, Heap VM, almacenamiento, CPU/ABI y pantalla) con botón de limpieza de caché.

---

## Juegos incluidos listos para jugar

La app ya trae **11 clásicos** preconfigurados con sus portadas:

| Super Nintendo (SNES) | Nintendo (NES) |
| :---: | :---: |
| <img src="assets/imgs/Super%20Mario%20World%20(Europe).sfc.webp" width="120" /><br/>**Super Mario World** | <img src="assets/imgs/Super%20Mario%20Bros.%203%20(USA).nes.webp" width="120" /><br/>**Super Mario Bros. 3** |
| <img src="assets/imgs/Street%20Fighter%20II%20Turbo%20-%20Hyper%20Fighting%20(USA).sfc.webp" width="120" /><br/>**Street Fighter II Turbo** | <img src="assets/imgs/Mike%20Tyson's%20Punch-Out!!%20(USA).nes.webp" width="120" /><br/>**Mike Tyson's Punch-Out!!** |
| <img src="assets/imgs/Ultimate%20Mortal%20Kombat%203%20(USA).sfc.webp" width="120" /><br/>**Ultimate Mortal Kombat 3** | <img src="assets/imgs/Adventure%20Island%20Classic%20(E)%20[!].nes.webp" width="120" /><br/>**Adventure Island Classic** |
| <img src="assets/imgs/Super%20Bomberman%20(USA).sfc.webp" width="120" /><br/>**Super Bomberman** | <img src="assets/imgs/Tetris%20(USA).nes.webp" width="120" /><br/>**Tetris** |
| <img src="assets/imgs/Super%20Punch-Out!!%20(Europe).sfc.webp" width="120" /><br/>**Super Punch-Out!!** | <img src="assets/imgs/Track%20%26%20Field%20(USA).nes.webp" width="120" /><br/>**Track & Field** |
| <img src="assets/imgs/Doom%20(USA).sfc.webp" width="120" /><br/>**Doom** | — |

---

## Instalación en tu TV o Android

1. Descarga el APK más reciente desde la sección de [**Releases**](https://github.com/MorterGalban/FlowJG/releases/latest) (`JonaFlow.apk`).
2. Pásalo a tu TV (por USB, *Send Files to TV* o navegador) e instálalo.
3. Si Android te pide permiso la primera vez, activa **"Instalar aplicaciones desconocidas"**.
4. ¡Listo! Conecta tu mando **DualShock 4** por Bluetooth o USB (o usa el control remoto del TV) y abre **JonaFlow**.

---

## Manual de uso

### 1. Controles predeterminados (DualShock 4)

| Botón DualShock 4 | Acción en SNES / NES |
| :--- | :--- |
| **Cruceta / Stick Izquierdo** | Arriba / Abajo / Izquierda / Derecha |
| **Cruz (`✕`)** | Botón **B** |
| **Círculo (`◯`)** | Botón **A** |
| **Cuadrado (`□`)** | Botón **Y** |
| **Triángulo (`△`)** | Botón **X** |
| **L1 / R1** | **L / R** |
| **Options** | **Start** |
| **Share** | **Select** |
| **Botón PS** / **Back** / **Start + Select** | **Menú rápido de Pausa** |

> **¿Usas otro mando o prefieres otra configuración?**
> Entra a **Emulador SNES & NES → Ajustes / Controles**, selecciona cualquier botón de la lista y presiona la tecla física de tu mando para reasignarlo. Siempre puedes volver al perfil original con **"Restablecer a DualShock 4"**.

---

### 2. Guardar y cargar partida (Save / Load State)
Mientras estés jugando, presiona **Botón PS**, **Back** o **Start + Select** para abrir el menú rápido:
- **Continuar:** vuelve al juego al instante.
- **Save State (Guardar):** guarda el punto exacto de tu partida en la memoria interna del TV.
- **Load State (Cargar):** retoma tu última partida guardada.
- **Reiniciar consola:** reinicia el cartucho.
- **Salir al catálogo:** cierra el juego y libera por completo la RAM y el núcleo nativo.

---

### 3. Agregar más juegos por Wi-Fi (Send Files to TV)
1. Asegúrate de que tu TV y tu teléfono/PC estén en el **mismo Wi-Fi**.
2. En el menú principal de JonaFlow, abre **Send Files to TV**.
3. Escanea el **código QR** con tu teléfono o entra desde el navegador a la dirección que aparece en pantalla (ej. `http://192.168.1.X:8080`).
4. Selecciona tus archivos y pulsa **Enviar al TV**. JonaFlow los ordena automáticamente:
   - **ROMs** (`.smc`, `.sfc`, `.fig`, `.nes`, `.zip`) → `Download/JonaFlow/ROMs/`
   - **Portadas** (`.webp`, `.jpg`, `.jpeg`, `.png`) → `Download/JonaFlow/imgs/` *(usa el mismo nombre base que la ROM para que se emparejen)*
   - **Otros archivos** (ej. `.apk`) → `Download/JonaFlow/`
5. Al salir de la pantalla, el servidor Wi-Fi se apaga automáticamente para no gastar batería ni RAM.

---

### 4. Actualizaciones automáticas (OTA)
Cuando haya una versión nueva publicada en GitHub, **JonaFlow** la detectará al abrir el menú principal y te mostrará el aviso **"Actualización disponible"**. Solo pulsa **"Actualizar ahora"** y la app descargará e instalará la nueva versión sin perder tus partidas ni controles.

---

## Ficha técnica
- **Lenguaje:** Kotlin + C/C++ (JNI / NDK `26.3`)
- **Núcleos:** `Snes9x 2010` (SNES) y `QuickNES` (NES) compilados para `armeabi-v7a`
- **Interfaz:** XML + View nativo (sin Jetpack Compose, sin Glide/Coil, caché `LruCache` en `RGB_565`)
- **Compatibilidad:** Android 6.0+ (`minSdk 23`, `targetSdk 34`), optimizado para 1280×720 horizontal
