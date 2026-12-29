@echo off
title JonaLink PC Host - Launcher
cd /d "%~dp0"

echo [1/2] Verificando dependencias (vgamepad + imageio-ffmpeg)...
python -c "import vgamepad, imageio_ffmpeg" 2>nul
if errorlevel 1 (
    echo Instalando vgamepad e imageio-ffmpeg...
    pip install vgamepad imageio-ffmpeg
)

echo [2/2] Iniciando JonaLink PC Host...
python jonalink_host.py
pause
