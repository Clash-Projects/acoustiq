"""Builds a small tagged music library with cover art for the screenshot run. Usage: sample_library.py OUT_DIR"""
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ALBUMS = [
    # artist, album, year, genre, cover colours, codec, sample rate, titles
    ("Mara Vale", "Slow Weather", 2023, "Ambient", ("0x12324a", "0xe9a15b"), "flac24", 96000,
     ["Low Cloud", "Harbour Lights", "First Frost", "Slow Weather"]),
    ("The Quiet Engines", "Night Freight", 2019, "Rock", ("0x8c1c13", "0x1b1b3a"), "flac", 44100,
     ["Signal Box", "Night Freight", "Long Way Down the Line", "Platform Nine"]),
    ("Ines Okafor", "Paper Suns", 2024, "Soul", ("0xf2b705", "0xd9376e"), "flac", 48000,
     ["Paper Suns", "Gold Leaf", "Stay a While"]),
    ("Halden", "Glass Coast", 2021, "Electronic", ("0x0b3954", "0x5bc8af"), "flac24", 192000,
     ["Glass Coast", "Tidal", "Undertow", "Breakwater"]),
    ("Rowan Pike Trio", "Late Set", 2016, "Jazz", ("0x2d1e2f", "0xc97b63"), "flac", 44100,
     ["Late Set", "Blue Kettle", "Room Tone"]),
    ("Sol Marchetti", "Cinema Verde", 2020, "Soundtrack", ("0x1f4d36", "0xf4e8c1"), "mp3", 44100,
     ["Main Titles", "The Orchard", "Cinema Verde"]),
    ("Juno Arden", "Soft Machines", 2025, "Pop", ("0x6a4c93", "0xff9fb2"), "mp3", 44100,
     ["Soft Machines", "Static Heart", "Tomorrow Again"]),
]
LYRICS = "\n".join(
    f"[{i * 5 // 60:02d}:{i * 5 % 60:02d}.00]{line}"
    for i, line in enumerate([
        "Lights come on along the harbour wall",
        "Every window holds a different year",
        "Say the word and I will let it fall",
        "Say it slow enough for me to hear",
        "Tide goes out and leaves the sand undone",
        "Boats lie down and wait for it to turn",
        "Hold the line until the morning comes",
        "Hold the light until it starts to burn",
    ] * 4)
)


def run(*args):
    subprocess.run(["ffmpeg", "-v", "error", "-y", *map(str, args)], check=True)


def build(job):
    out, index, album = job
    artist, title, year, genre, (c0, c1), codec, rate, names = album
    folder = out / artist / title
    folder.mkdir(parents=True, exist_ok=True)
    cover = folder / "cover.jpg"
    run("-f", "lavfi", "-i",
        f"gradients=s=900x900:c0={c0}:c1={c1}:x0=80:y0=60:x1=820:y1=860:type={['linear', 'radial', 'spiral'][index % 3]}:nb_colors=2",
        "-frames:v", 1, cover)
    for number, name in enumerate(names, 1):
        seconds = 150 + (index * 37 + number * 23) % 140
        ext = "mp3" if codec == "mp3" else "flac"
        source = (f"anoisesrc=color=pink:amplitude=0.25:sample_rate={rate}:duration={seconds}:seed={index * 10 + number},"
                  f"tremolo=f={0.4 + number * 0.3}:d=0.7,pan=stereo|c0=c0|c1=c0")
        args = ["-f", "lavfi", "-i", source, "-i", cover, "-map", "0:a", "-map", "1:v",
                "-disposition:v", "attached_pic",
                "-metadata", f"title={name}", "-metadata", f"artist={artist}", "-metadata", f"album_artist={artist}",
                "-metadata", f"album={title}", "-metadata", f"date={year}", "-metadata", f"genre={genre}",
                "-metadata", f"track={number}"]
        if ext == "mp3":
            args += ["-c:a", "libmp3lame", "-b:a", "320k", "-id3v2_version", 3]
        else:
            args += ["-metadata", f"LYRICS={LYRICS}", "-c:a", "flac",
                     "-sample_fmt", "s32" if codec == "flac24" else "s16"]
            if codec == "flac24":
                args += ["-bits_per_raw_sample", 24]
        run(*args, folder / f"{number:02d} {name}.{ext}")
    cover.unlink()


if __name__ == "__main__":
    root = Path(sys.argv[1])
    with ThreadPoolExecutor() as pool:
        list(pool.map(build, [(root, i, a) for i, a in enumerate(ALBUMS)]))
    print(sum(1 for f in root.rglob("*") if f.is_file()), "tracks")
