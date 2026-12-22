from __future__ import annotations

import hashlib
import math
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import wave
import zipfile

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / "tools" / "raw_sounds"
PACK = ROOT / "resourcepack" / "PraxiOS-BetterPlanes-Pack"
OUTPUT = PACK / "assets" / "praxios_planes" / "sounds"
ARCHIVE = ROOT / "PraxiOS-BetterPlanes-ResourcePack-26.3.zip"
SAMPLE_RATE = 44100
DURATIONS = {"engine_start": 1.25, "engine_loop": 0.75, "engine_stop": 1.10, "engine_sputter": 0.85}
PEAK = 10 ** (-2.5 / 20)
LOCAL_TOOLS = ROOT.parent / ".tools" / "plane-audio"
if LOCAL_TOOLS.is_dir():
    sys.path.insert(0, str(LOCAL_TOOLS))


def ffmpeg_path() -> str:
    bundled = os.environ.get("IMAGEIO_FFMPEG_EXE")
    if bundled:
        return bundled
    executable = shutil.which("ffmpeg")
    if executable:
        return executable
    import imageio_ffmpeg
    return imageio_ffmpeg.get_ffmpeg_exe()


def run(executable: str, arguments: list[str], *, input_bytes: bytes | None = None) -> subprocess.CompletedProcess:
    return subprocess.run([executable, *arguments], input=input_bytes, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE, check=True)


def decode(executable: str, source: Path) -> np.ndarray:
    result = run(executable, ["-v", "error", "-i", str(source), "-f", "f32le", "-acodec", "pcm_f32le",
                              "-ac", "1", "-ar", str(SAMPLE_RATE), "pipe:1"])
    return np.frombuffer(result.stdout, dtype="<f4").astype(np.float64)


def lowpass(values: np.ndarray, cutoff_hz: float) -> np.ndarray:
    alpha = 1 - math.exp(-2 * math.pi * cutoff_hz / SAMPLE_RATE)
    result = np.empty_like(values)
    previous = 0.0
    for index, value in enumerate(values):
        previous += alpha * (value - previous)
        result[index] = previous
    return result


def motor(duration: float, frequencies: np.ndarray, seed: int, blade_rate: float = 48.0) -> np.ndarray:
    rng = np.random.default_rng(seed)
    phase = np.cumsum(frequencies) / SAMPLE_RATE
    fraction = phase % 1.0
    compression = np.sin(np.pi * fraction) ** 16
    half_phase = np.cumsum(frequencies * .5) / SAMPLE_RATE
    half_order = np.sin(np.pi * (half_phase % 1.0)) ** 22
    resonance_phase = np.cumsum(frequencies * 8.0) / SAMPLE_RATE
    resonance = np.sin(2 * np.pi * resonance_phase) + .42 * np.sin(2 * np.pi * resonance_phase * 1.94)
    combustion = np.tanh(2.1 * compression + 1.1 * half_order + .65 * resonance * compression)
    blade_phase = np.cumsum(np.full(len(frequencies), blade_rate)) / SAMPLE_RATE
    blade_modulation = .22 + .78 * np.abs(np.sin(np.pi * blade_phase))
    airflow = lowpass(rng.standard_normal(len(frequencies)), 1800) * blade_modulation
    return combustion * .78 + airflow * .30


def synthesize(name: str) -> np.ndarray:
    duration = DURATIONS[name]
    count = round(duration * SAMPLE_RATE)
    time = np.arange(count) / SAMPLE_RATE
    if name == "engine_start":
        frequency = np.piecewise(time, [time < .55, (time >= .55) & (time < .85), time >= .85],
                                 [lambda x: 9 + 6 * x / .55, 32.0, 24.0])
        envelope = np.minimum(time / .025, 1) * np.minimum((duration - time) / .16, 1)
        envelope *= .72 + .55 * np.exp(-((time - .64) / .17) ** 2)
        values = motor(duration, frequency, 741001) * envelope
    elif name == "engine_loop":
        values = motor(duration, np.full(count, 24.0), 741002)
    elif name == "engine_stop":
        frequency = 4 + 18 * np.exp(-time * 2.7)
        envelope = np.exp(-time * 2.8) * np.minimum((duration - time) / .16, 1)
        values = motor(duration, frequency, 741003) * envelope
    else:
        values = np.zeros(count)
        for index, center in enumerate((.12, .32, .57, .70)):
            local = time - center
            envelope = np.exp(-((local / .040) ** 2)) * (local >= -.045) * (local <= .09)
            frequency = np.full(count, 18.0 if index % 2 == 0 else 13.0)
            values += motor(duration, frequency, 741010 + index) * envelope * (.82 if index < 2 else .58)
    return values


def fade_loop(values: np.ndarray) -> np.ndarray:
    result = values.copy()
    fade_in = round(.075 * SAMPLE_RATE)
    fade_out = round(.110 * SAMPLE_RATE)
    result[:fade_in] *= .5 - .5 * np.cos(np.linspace(0, np.pi, fade_in))
    result[-fade_out:] *= .5 + .5 * np.cos(np.linspace(0, np.pi, fade_out))
    return result


def fit_duration(values: np.ndarray, duration: float) -> np.ndarray:
    expected = round(duration * SAMPLE_RATE)
    if len(values) > expected:
        start = (len(values) - expected) // 2
        values = values[start:start + expected]
    if len(values) < expected:
        values = np.pad(values, (0, expected - len(values)))
    return values[:expected]


def normalize(values: np.ndarray) -> np.ndarray:
    peak = float(np.max(np.abs(values))) if len(values) else 0.0
    if peak > 0:
        values = values * (PEAK / peak)
    return np.clip(values, -1, 1)


def write_pcm16(path: Path, values: np.ndarray) -> None:
    pcm = (values * 32767).astype("<i2")
    with wave.open(str(path), "wb") as output:
        output.setnchannels(1)
        output.setsampwidth(2)
        output.setframerate(SAMPLE_RATE)
        output.writeframes(pcm.tobytes())


def main() -> None:
    executable = ffmpeg_path()
    RAW.mkdir(parents=True, exist_ok=True)
    OUTPUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="betterplanes-audio-") as temporary:
        for name, duration in DURATIONS.items():
            source = next((candidate for extension in (".wav", ".mp3", ".ogg")
                           if (candidate := RAW / (name + extension)).is_file()), None)
            values = decode(executable, source) if source else synthesize(name)
            values = fit_duration(values, duration)
            if name == "engine_loop":
                values = fade_loop(values)
            values = normalize(values)
            pcm = Path(temporary) / (name + ".wav")
            write_pcm16(pcm, values)
            output = OUTPUT / (name + ".ogg")
            run(executable, ["-v", "error", "-y", "-i", str(pcm), "-ac", "1", "-ar", str(SAMPLE_RATE),
                             "-c:a", "libvorbis", "-q:a", "5", str(output)])
            data = output.read_bytes()
            assert data[:4] == b"OggS", output
            assert len(data) > 2048, output
            decoded = decode(executable, output)
            assert abs(len(decoded) / SAMPLE_RATE - duration) < .03, (output, len(decoded) / SAMPLE_RATE)
            print(f"{name}: {duration:.2f}s, mono {SAMPLE_RATE} Hz, {len(data)} bytes, OggS OK, {source or 'synthetic'}")
    pack_resource()
    for algorithm in ("sha1", "sha256"):
        print(f"{algorithm.upper()} {getattr(hashlib, algorithm)(ARCHIVE.read_bytes()).hexdigest()} {ARCHIVE.name}")


def pack_resource() -> None:
    with zipfile.ZipFile(ARCHIVE, "w", zipfile.ZIP_DEFLATED) as archive:
        for file in sorted(path for path in PACK.rglob("*") if path.is_file()):
            info = zipfile.ZipInfo(file.relative_to(PACK).as_posix(), (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            archive.writestr(info, file.read_bytes())
    with zipfile.ZipFile(ARCHIVE) as archive:
        assert archive.testzip() is None


if __name__ == "__main__":
    main()
