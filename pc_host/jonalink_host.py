import os
import queue
import shutil
import socket
import struct
import subprocess
import sys
import threading
import tkinter as tk
from tkinter import ttk

try:
    import vgamepad as vg
except ImportError:
    vg = None

try:
    import imageio_ffmpeg
except ImportError:
    imageio_ffmpeg = None

DISCOVERY_PORT = 47999
VIDEO_PORT = 48000
INPUT_PORT = 48001
AUDIO_PORT = 48002


def find_ffmpeg() -> str | None:
    exe = shutil.which("ffmpeg")
    if exe:
        return exe
    if imageio_ffmpeg is not None:
        try:
            return imageio_ffmpeg.get_ffmpeg_exe()
        except Exception:
            pass
    return None


def get_local_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


class JonaLinkServer:
    def __init__(self, log_cb, status_cb):
        self.log = log_cb
        self.set_status = status_cb
        self.running = False
        self.client_ip: str | None = None
        self.bitrate_mbps = 8
        self.controller_mode = "DS4"  # "DS4" or "X360"
        self.encoder_mode = "auto"    # "auto", "nvenc", "x264"

        self._threads: list[threading.Thread] = []
        self._video_sock: socket.socket | None = None
        self._client_conn: socket.socket | None = None
        self._ffmpeg_proc: subprocess.Popen | None = None
        self._gamepad = None

    def start(self, bitrate_mbps: int, controller_mode: str):
        if self.running:
            return
        self.bitrate_mbps = bitrate_mbps
        self.controller_mode = controller_mode
        self.running = True

        self._init_virtual_gamepad()

        t_disc = threading.Thread(target=self._discovery_loop, daemon=True)
        t_inp = threading.Thread(target=self._input_loop, daemon=True)
        t_vid = threading.Thread(target=self._video_accept_loop, daemon=True)
        self._threads = [t_disc, t_inp, t_vid]
        for t in self._threads:
            t.start()

        self.set_status(f"Activo en {get_local_ip()} · Esperando TV...")
        self.log(f"Host iniciado. IP local: {get_local_ip()} | Bitrate: {bitrate_mbps} Mbps | Mando: {controller_mode}")

    def stop(self):
        self.running = False
        self.client_ip = None
        if self._ffmpeg_proc:
            try:
                self._ffmpeg_proc.kill()
            except Exception:
                pass
            self._ffmpeg_proc = None
        for s in (self._client_conn, self._video_sock):
            if s:
                try:
                    s.close()
                except Exception:
                    pass
        self._client_conn = None
        self._video_sock = None
        self._gamepad = None
        self.set_status("Detenido")
        self.log("Host detenido.")

    def _init_virtual_gamepad(self):
        if vg is None:
            self.log("AVISO: 'vgamepad' no instalado. Ejecuta start_host.bat para instalarlo.")
            return
        try:
            if self.controller_mode == "DS4":
                self._gamepad = vg.VDS4Gamepad()
                self.log("Mando virtual DualShock 4 (ViGEmBus) listo.")
            else:
                self._gamepad = vg.VX360Gamepad()
                self.log("Mando virtual Xbox 360 (ViGEmBus) listo.")
        except Exception as e:
            self.log(f"Error creando mando virtual (¿ViGEmBus instalado?): {e}")
            self._gamepad = None

    def _discovery_loop(self):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.bind(("0.0.0.0", DISCOVERY_PORT))
        sock.settimeout(1.0)
        hostname = socket.gethostname()
        reply = f"JONALINK_HOST|{hostname}|{VIDEO_PORT}|{INPUT_PORT}|{AUDIO_PORT}".encode("utf-8")

        while self.running:
            try:
                data, addr = sock.recvfrom(256)
                if data.startswith(b"JONALINK_DISCOVER"):
                    sock.sendto(reply, addr)
            except socket.timeout:
                continue
            except Exception:
                if not self.running:
                    break
        sock.close()

    def _input_loop(self):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.bind(("0.0.0.0", INPUT_PORT))
        sock.settimeout(1.0)

        while self.running:
            try:
                data, _ = sock.recvfrom(64)
                if len(data) == 16:
                    magic, buttons, lx, ly, rx, ry, lt, rt = struct.unpack(">IHhhhhBB", data)
                    if magic == 0x4A4C494E:
                        self._apply_gamepad(buttons, lx, ly, rx, ry, lt, rt)
            except socket.timeout:
                continue
            except Exception:
                if not self.running:
                    break
        sock.close()

    def _apply_gamepad(self, btn: int, lx: int, ly: int, rx: int, ry: int, lt: int, rt: int):
        gp = self._gamepad
        if gp is None or vg is None:
            return

        if isinstance(gp, vg.VDS4Gamepad):
            ds4_map = [
                (0, vg.DS4_BUTTONS.DS4_BUTTON_CROSS),
                (1, vg.DS4_BUTTONS.DS4_BUTTON_CIRCLE),
                (2, vg.DS4_BUTTONS.DS4_BUTTON_SQUARE),
                (3, vg.DS4_BUTTONS.DS4_BUTTON_TRIANGLE),
                (4, vg.DS4_BUTTONS.DS4_BUTTON_SHOULDER_LEFT),
                (5, vg.DS4_BUTTONS.DS4_BUTTON_SHOULDER_RIGHT),
                (6, vg.DS4_BUTTONS.DS4_BUTTON_SHARE),
                (7, vg.DS4_BUTTONS.DS4_BUTTON_OPTIONS),
                (8, vg.DS4_BUTTONS.DS4_BUTTON_THUMB_LEFT),
                (9, vg.DS4_BUTTONS.DS4_BUTTON_THUMB_RIGHT),
            ]
            for bit, code in ds4_map:
                if btn & (1 << bit):
                    gp.press_button(button=code)
                else:
                    gp.release_button(button=code)

            if btn & (1 << 10):
                gp.press_special_button(vg.DS4_SPECIAL_BUTTONS.DS4_SPECIAL_BUTTON_PS)
            else:
                gp.release_special_button(vg.DS4_SPECIAL_BUTTONS.DS4_SPECIAL_BUTTON_PS)

            up = bool(btn & (1 << 11))
            down = bool(btn & (1 << 12))
            left = bool(btn & (1 << 13))
            right = bool(btn & (1 << 14))
            dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_NONE
            if up and right:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_NORTHEAST
            elif up and left:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_NORTHWEST
            elif down and right:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_SOUTHEAST
            elif down and left:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_SOUTHWEST
            elif up:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_NORTH
            elif down:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_SOUTH
            elif left:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_WEST
            elif right:
                dpad = vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_EAST
            gp.directional_pad(direction=dpad)

            gp.left_joystick(x_value=int((lx / 32767.0) * 127 + 128), y_value=int((ly / 32767.0) * 127 + 128))
            gp.right_joystick(x_value=int((rx / 32767.0) * 127 + 128), y_value=int((ry / 32767.0) * 127 + 128))
            gp.left_trigger(value=lt)
            gp.right_trigger(value=rt)
            gp.update()
        else:
            x_map = [
                (0, vg.XUSB_BUTTON.XUSB_GAMEPAD_A),
                (1, vg.XUSB_BUTTON.XUSB_GAMEPAD_B),
                (2, vg.XUSB_BUTTON.XUSB_GAMEPAD_X),
                (3, vg.XUSB_BUTTON.XUSB_GAMEPAD_Y),
                (4, vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER),
                (5, vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER),
                (6, vg.XUSB_BUTTON.XUSB_GAMEPAD_BACK),
                (7, vg.XUSB_BUTTON.XUSB_GAMEPAD_START),
                (8, vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_THUMB),
                (9, vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_THUMB),
                (10, vg.XUSB_BUTTON.XUSB_GAMEPAD_GUIDE),
                (11, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_UP),
                (12, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_DOWN),
                (13, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_LEFT),
                (14, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_RIGHT),
            ]
            for bit, code in x_map:
                if btn & (1 << bit):
                    gp.press_button(button=code)
                else:
                    gp.release_button(button=code)
            gp.left_joystick(x_value=lx, y_value=-ly)
            gp.right_joystick(x_value=rx, y_value=-ry)
            gp.left_trigger(value=lt)
            gp.right_trigger(value=rt)
            gp.update()

    def _video_accept_loop(self):
        srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        srv.bind(("0.0.0.0", VIDEO_PORT))
        srv.listen(1)
        srv.settimeout(1.0)
        self._video_sock = srv

        while self.running:
            try:
                conn, addr = srv.accept()
            except socket.timeout:
                continue
            except Exception:
                break

            conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            self._client_conn = conn
            self.client_ip = addr[0]
            self.set_status(f"Transmitiendo 720p60 a {addr[0]}")
            self.log(f"TV conectado desde {addr[0]}")
            self._stream_video_to_client(conn)
            self.log("TV desconectado.")
            self.client_ip = None
            if self.running:
                self.set_status(f"Activo en {get_local_ip()} · Esperando TV...")

    def _stream_video_to_client(self, conn: socket.socket):
        ffmpeg_exe = find_ffmpeg()
        if not ffmpeg_exe:
            self.log("ERROR: ffmpeg no encontrado. Ejecuta start_host.bat.")
            return

        br = f"{self.bitrate_mbps}M"
        # Prefer NVIDIA NVENC ultra-low-latency; fallback to libx264 zerolatency
        nvenc_cmd = [
            ffmpeg_exe, "-loglevel", "error",
            "-f", "gdigrab", "-framerate", "60", "-draw_mouse", "0", "-i", "desktop",
            "-vf", "scale=1280:720:flags=fast_bilinear,format=yuv420p",
            "-c:v", "h264_nvenc", "-preset", "p1", "-tune", "ull", "-zerolatency", "1",
            "-profile:v", "baseline", "-rc", "cbr", "-b:v", br, "-maxrate", br, "-bufsize", "500k",
            "-g", "60", "-bf", "0", "-f", "h264", "pipe:1"
        ]
        x264_cmd = [
            ffmpeg_exe, "-loglevel", "error",
            "-f", "gdigrab", "-framerate", "60", "-draw_mouse", "0", "-i", "desktop",
            "-vf", "scale=1280:720:flags=fast_bilinear,format=yuv420p",
            "-c:v", "libx264", "-preset", "ultrafast", "-tune", "zerolatency",
            "-profile:v", "baseline", "-b:v", br, "-maxrate", br, "-bufsize", "500k",
            "-g", "60", "-bf", "0", "-f", "h264", "pipe:1"
        ]

        for label, cmd in [("NVENC (GTX GPU)", nvenc_cmd), ("x264 CPU", x264_cmd)]:
            if not self.running:
                return
            self.log(f"Iniciando captura 720p60 con {label}...")
            proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, bufsize=0)
            self._ffmpeg_proc = proc
            sent_any = self._pump_annexb_nals(proc, conn)
            proc.kill()
            self._ffmpeg_proc = None
            if sent_any or not self.running:
                break
            err = proc.stderr.read().decode("utf-8", errors="ignore").strip()
            self.log(f"{label} no disponible ({err[:120]}), probando fallback...")

    def _pump_annexb_nals(self, proc: subprocess.Popen, conn: socket.socket) -> bool:
        buf = bytearray()
        sent_any = False
        stdout = proc.stdout
        if stdout is None:
            return False

        start_code = b"\x00\x00\x00\x01"
        while self.running:
            chunk = stdout.read(32768)
            if not chunk:
                break
            buf.extend(chunk)

            # Split complete Annex-B NAL units so MediaCodec receives clean frames immediately
            while True:
                idx1 = buf.find(start_code)
                if idx1 < 0:
                    break
                idx2 = buf.find(start_code, idx1 + 4)
                if idx2 < 0:
                    break
                nal = bytes(buf[idx1:idx2])
                del buf[:idx2]
                if nal:
                    try:
                        conn.sendall(struct.pack(">I", len(nal)) + nal)
                        sent_any = True
                    except Exception:
                        return sent_any
        return sent_any


class HostApp(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("JonaLink PC Host · Ultra-Low Latency")
        self.geometry("560x420")
        self.configure(bg="#050811")
        self.resizable(False, False)

        self.server = JonaLinkServer(self.append_log, self.update_status)

        header = tk.Label(
            self, text="JONALINK PC HOST", bg="#050811", fg="#00E5FF",
            font=("Segoe UI", 18, "bold")
        )
        header.pack(pady=(16, 2))

        sub = tk.Label(
            self, text="Streaming PC → TV · DualShock 4 / Xbox Virtual (ViGEmBus)",
            bg="#050811", fg="#FFB300", font=("Segoe UI", 10, "bold")
        )
        sub.pack(pady=(0, 12))

        cfg = tk.Frame(self, bg="#0D1526", highlightbackground="#1C2C47", highlightthickness=1)
        cfg.pack(fill="x", padx=20, pady=4)

        tk.Label(cfg, text="Bitrate (Mbps):", bg="#0D1526", fg="#F0F6FC", font=("Segoe UI", 10)).grid(row=0, column=0, padx=12, pady=10, sticky="w")
        self.bitrate_var = tk.IntVar(value=8)
        ttk.Combobox(cfg, textvariable=self.bitrate_var, values=[6, 8, 12, 16], width=6, state="readonly").grid(row=0, column=1, padx=6, pady=10)

        tk.Label(cfg, text="Mando virtual:", bg="#0D1526", fg="#F0F6FC", font=("Segoe UI", 10)).grid(row=0, column=2, padx=12, pady=10, sticky="w")
        self.pad_var = tk.StringVar(value="DS4")
        ttk.Combobox(cfg, textvariable=self.pad_var, values=["DS4", "X360"], width=8, state="readonly").grid(row=0, column=3, padx=6, pady=10)

        self.status_lbl = tk.Label(self, text="Estado: Detenido", bg="#050811", fg="#00FFA3", font=("Segoe UI", 10, "bold"))
        self.status_lbl.pack(pady=8)

        btn_frame = tk.Frame(self, bg="#050811")
        btn_frame.pack(pady=4)

        self.btn_start = tk.Button(
            btn_frame, text="Iniciar Host", command=self.on_start,
            bg="#00E5FF", fg="#050811", font=("Segoe UI", 11, "bold"), width=16, relief="flat"
        )
        self.btn_start.pack(side="left", padx=8)

        self.btn_stop = tk.Button(
            btn_frame, text="Detener", command=self.on_stop,
            bg="#FF2A55", fg="#F0F6FC", font=("Segoe UI", 11, "bold"), width=12, relief="flat", state="disabled"
        )
        self.btn_stop.pack(side="left", padx=8)

        self.log_box = tk.Text(self, height=10, bg="#0D1526", fg="#8FA3BF", font=("Consolas", 9), relief="flat", padx=8, pady=8)
        self.log_box.pack(fill="both", expand=True, padx=20, pady=(10, 16))
        self.append_log(f"IP de este PC: {get_local_ip()}")

        self.protocol("WM_DELETE_WINDOW", self.on_close)

    def on_start(self):
        self.btn_start.config(state="disabled")
        self.btn_stop.config(state="normal")
        self.server.start(self.bitrate_var.get(), self.pad_var.get())

    def on_stop(self):
        self.server.stop()
        self.btn_start.config(state="normal")
        self.btn_stop.config(state="disabled")

    def on_close(self):
        self.server.stop()
        self.destroy()

    def update_status(self, text: str):
        self.after(0, lambda: self.status_lbl.config(text=f"Estado: {text}"))

    def append_log(self, msg: str):
        self.after(0, lambda: (self.log_box.insert("end", msg + "\n"), self.log_box.see("end")))


if __name__ == "__main__":
    HostApp().mainloop()
