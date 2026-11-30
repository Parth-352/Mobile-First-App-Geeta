#!/usr/bin/env python3
"""
Gita Bodh — Bulk Shloka Audio Generator (Google Cloud Text-to-Speech $300 Free Trial)

Generates compressed MP3 files for all Bhagavad Gita shlokas in the exact folder
structure and filenames expected by the Gita Bodh Android app:

    gita_audio_library/
      manifest.json
      ch01/
        ch1_v1_sanskrit.mp3
        ch1_v1_meaning.mp3
        ch1_v1_story.mp3
      ch02/
        ch2_v47_sanskrit.mp3
        ch2_v47_meaning.mp3
        ch2_v47_story.mp3
      ...

Features:
- Zero third-party Python dependencies (uses Python 3 standard library only).
- Works on Windows, macOS, Linux, Google Cloud Shell, and Google Colab.
- Supports --dry-run to calculate exact character count and estimated USD cost
  against your Google Cloud $300 Free Trial BEFORE making any API calls.
- Automatic resume: skips already-generated non-empty MP3 files cleanly.
- Automatic retry with exponential backoff on HTTP 429 / 5xx transient errors.
- Optional --zip flag creates a ready-to-upload gita_audio_library.zip archive.

Usage:
  export GOOGLE_CLOUD_TTS_API_KEY="YOUR_GOOGLE_CLOUD_API_KEY"
  python3 gita_bulk_audio_generator.py --input gita_shlokas_catalog.json --dry-run
  python3 gita_bulk_audio_generator.py --input gita_shlokas_catalog.json --output gita_audio_library --zip
"""

import argparse
import base64
import datetime
import json
import os
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

TTS_ENDPOINT = "https://texttospeech.googleapis.com/v1/text:synthesize"

# Google Cloud TTS standard pricing (USD per 1,000,000 characters) for dry-run estimation
PRICE_PER_MILLION_CHARS = {
    "Standard": 4.00,
    "Wavenet": 16.00,
    "Neural2": 16.00,
    "Chirp3-HD": 30.00,
    "Studio": 160.00,
}

STAGE_SPECS = [
    ("sanskrit", "sanskritScript"),
    ("meaning", "meaningScript"),
    ("story", "storyScript"),
]


def estimate_price_per_million(voice_name: str) -> float:
    for key, price in PRICE_PER_MILLION_CHARS.items():
        if key.lower() in voice_name.lower():
            return price
    return 16.00


def detect_language_code(voice_name: str, fallback: str) -> str:
    parts = voice_name.split("-")
    if len(parts) >= 2:
        return f"{parts[0]}-{parts[1]}"
    return fallback


def canonical_relative_path(chapter: int, verse: int, stage_slug: str) -> Path:
    return Path(f"ch{chapter:02d}") / f"ch{chapter}_v{verse}_{stage_slug}.mp3"


def synthesize_mp3(
    text: str,
    voice_name: str,
    language_code: str,
    speaking_rate: float,
    pitch: float,
    api_key: Optional[str],
    bearer_token: Optional[str],
    max_retries: int = 5,
) -> bytes:
    """Calls Google Cloud Text-to-Speech v1 REST API and returns MP3 bytes."""
    clean_text = text.strip()
    if len(clean_text.encode("utf-8")) > 4800:
        # Google Cloud TTS single-request limit is 5000 UTF-8 bytes
        while len(clean_text.encode("utf-8")) > 4750:
            clean_text = clean_text[:-50]

    payload = {
        "input": {"text": clean_text},
        "voice": {
            "languageCode": language_code,
            "name": voice_name,
        },
        "audioConfig": {
            "audioEncoding": "MP3",
            "speakingRate": speaking_rate,
            "pitch": pitch,
            "sampleRateHertz": 24000,
            "effectsProfileId": ["headphone-class-device"],
        },
    }

    url = TTS_ENDPOINT
    headers = {"Content-Type": "application/json; charset=utf-8"}
    if bearer_token:
        headers["Authorization"] = f"Bearer {bearer_token}"
    elif api_key:
        url = f"{TTS_ENDPOINT}?key={api_key}"
    else:
        raise RuntimeError(
            "Missing credentials. Set GOOGLE_CLOUD_TTS_API_KEY env var or pass --api-key / --bearer-token."
        )

    body = json.dumps(payload).encode("utf-8")

    for attempt in range(1, max_retries + 1):
        req = urllib.request.Request(url, data=body, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(req, timeout=45) as resp:
                data = json.loads(resp.read().decode("utf-8"))
                audio_b64 = data.get("audioContent")
                if not audio_b64:
                    raise RuntimeError("API returned empty audioContent.")
                return base64.b64decode(audio_b64)
        except urllib.error.HTTPError as err:
            err_body = ""
            try:
                err_body = err.read().decode("utf-8", errors="replace")
            except Exception:
                pass
            if err.code in (429, 500, 502, 503, 504) and attempt < max_retries:
                wait_sec = min(2 ** attempt, 30)
                print(
                    f"  [HTTP {err.code}] Temporary limit/server error; retrying in {wait_sec}s "
                    f"(attempt {attempt}/{max_retries})..."
                )
                time.sleep(wait_sec)
                continue
            raise RuntimeError(f"Google Cloud TTS HTTP {err.code}: {err_body[:400]}") from err
        except Exception as exc:
            if attempt < max_retries:
                wait_sec = min(2 ** attempt, 20)
                print(f"  [Network] {exc}; retrying in {wait_sec}s (attempt {attempt}/{max_retries})...")
                time.sleep(wait_sec)
                continue
            raise

    raise RuntimeError("Exceeded max retry attempts.")


def load_catalog(input_path: Path) -> List[Dict[str, Any]]:
    raw = json.loads(input_path.read_text(encoding="utf-8"))
    if isinstance(raw, dict) and isinstance(raw.get("shlokas"), list):
        return raw["shlokas"]
    if isinstance(raw, list):
        return raw
    raise ValueError("Input JSON must be either an object with a 'shlokas' array or a JSON array of shlokas.")


def extract_stage_text(item: Dict[str, Any], stage_slug: str, script_field: str) -> str:
    direct = item.get(script_field)
    if isinstance(direct, str) and direct.strip():
        return direct.strip()

    chapter = int(item.get("chapter", 0))
    verse = int(item.get("verse", 0))

    if stage_slug == "sanskrit":
        sanskrit = str(item.get("sanskritDevanagari", "")).strip()
        return f"अध्याय {chapter}, श्लोक {verse}. {sanskrit}".strip()

    if stage_slug == "meaning":
        meaning = str(item.get("marathiMeaning", "")).strip()
        teachings = item.get("keyTeachings") or []
        parts = [f"मराठी अर्थ. {meaning}"] if meaning else []
        if teachings:
            parts.append("मुख्य शिकवणी. " + " ".join(str(t).strip() for t in teachings if str(t).strip()))
        return " ".join(parts).strip()

    if stage_slug == "story":
        story = item.get("seekhStory") or {}
        parts = []
        title = str(story.get("title", "")).strip()
        setup = str(story.get("setup", "")).strip()
        turning = str(story.get("turningPoint", "")).strip()
        moral = str(story.get("moralLesson", "")).strip()
        if title:
            parts.append(f"बोधकथा. {title}.")
        if setup:
            parts.append(setup)
        if turning:
            parts.append(turning)
        if moral:
            parts.append(f"शिकवण. {moral}")
        examples = item.get("realLifeExamples") or []
        for ex in examples[:2]:
            if isinstance(ex, dict):
                line = " ".join(
                    str(ex.get(k, "")).strip()
                    for k in ("domainLabel", "title", "gitaApplication", "outcome")
                    if str(ex.get(k, "")).strip()
                )
                if line:
                    parts.append(line)
        return " ".join(parts).strip()

    return ""


def parse_chapter_filter(raw: Optional[str]) -> Optional[Set[int]]:
    if not raw:
        return None
    result: Set[int] = set()
    for token in raw.split(","):
        token = token.strip()
        if not token:
            continue
        if "-" in token:
            a, b = token.split("-", 1)
            for ch in range(int(a), int(b) + 1):
                result.add(ch)
        else:
            result.add(int(token))
    return result


def create_zip_archive(output_dir: Path, zip_path: Path) -> Tuple[int, int]:
    file_count = 0
    total_bytes = 0
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for file_path in sorted(output_dir.rglob("*")):
            if file_path.is_file():
                rel = file_path.relative_to(output_dir)
                zf.write(file_path, arcname=str(rel).replace("\\", "/"))
                file_count += 1
                total_bytes += file_path.stat().st_size
    return file_count, total_bytes


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Bulk-generate properly named MP3 audio files for Gita Bodh using Google Cloud TTS ($300 Free Trial)."
    )
    parser.add_argument(
        "--input",
        required=True,
        help="Path to gita_shlokas_catalog.json exported from Gita Bodh app.",
    )
    parser.add_argument(
        "--output",
        default="gita_audio_library",
        help="Output directory for chXX/chX_vY_{stage}.mp3 files (default: gita_audio_library).",
    )
    parser.add_argument(
        "--chapters",
        default=None,
        help="Optional chapter filter, e.g. '1,2' or '1-6'. Default: all chapters in catalog.",
    )
    parser.add_argument(
        "--stages",
        default="sanskrit,meaning,story",
        help="Comma-separated stages to generate (sanskrit,meaning,story).",
    )
    parser.add_argument(
        "--sanskrit-voice",
        default="mr-IN-Wavenet-A",
        help="Google Cloud TTS voice for Sanskrit recitation (default: mr-IN-Wavenet-A).",
    )
    parser.add_argument(
        "--marathi-voice",
        default="mr-IN-Wavenet-A",
        help="Google Cloud TTS voice for Marathi meaning & Seekh story (default: mr-IN-Wavenet-A).",
    )
    parser.add_argument(
        "--sanskrit-rate",
        type=float,
        default=0.84,
        help="Speaking rate for Sanskrit verses (default: 0.84 — calm devotional pace).",
    )
    parser.add_argument(
        "--marathi-rate",
        type=float,
        default=0.92,
        help="Speaking rate for Marathi meaning & story (default: 0.92 — warm storytelling pace).",
    )
    parser.add_argument(
        "--pitch",
        type=float,
        default=0.0,
        help="Voice pitch adjustment in semitones (-20.0 to 20.0, default: 0.0).",
    )
    parser.add_argument(
        "--delay",
        type=float,
        default=0.25,
        help="Pause in seconds between API calls to stay comfortably inside QPS quotas (default: 0.25).",
    )
    parser.add_argument(
        "--api-key",
        default=os.environ.get("GOOGLE_CLOUD_TTS_API_KEY", "").strip() or None,
        help="Google Cloud API key (or set GOOGLE_CLOUD_TTS_API_KEY env var).",
    )
    parser.add_argument(
        "--bearer-token",
        default=os.environ.get("GOOGLE_CLOUD_ACCESS_TOKEN", "").strip() or None,
        help="Optional OAuth Bearer token from `gcloud auth print-access-token`.",
    )
    parser.add_argument(
        "--overwrite",
        action="store_true",
        help="Regenerate files even if they already exist on disk.",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Calculate exact clip count, character count, and USD cost estimate without calling the API.",
    )
    parser.add_argument(
        "--zip",
        action="store_true",
        help="Package the finished audio library into <output>.zip after generation.",
    )

    args = parser.parse_args()
    input_path = Path(args.input)
    if not input_path.exists():
        print(f"ERROR: Input catalog not found: {input_path}", file=sys.stderr)
        return 1

    shlokas = load_catalog(input_path)
    chapter_filter = parse_chapter_filter(args.chapters)
    enabled_stages = {s.strip().lower() for s in args.stages.split(",") if s.strip()}

    output_dir = Path(args.output)
    tasks: List[Dict[str, Any]] = []
    skipped_existing = 0

    for item in shlokas:
        chapter = int(item.get("chapter", 0))
        verse = int(item.get("verse", 0))
        if chapter <= 0 or verse <= 0:
            continue
        if chapter_filter is not None and chapter not in chapter_filter:
            continue

        for stage_slug, script_field in STAGE_SPECS:
            if stage_slug not in enabled_stages:
                continue
            text = extract_stage_text(item, stage_slug, script_field)
            if not text:
                continue
            rel_path = canonical_relative_path(chapter, verse, stage_slug)
            full_path = output_dir / rel_path
            if full_path.exists() and full_path.stat().st_size > 256 and not args.overwrite:
                skipped_existing += 1
                continue
            voice_name = args.sanskrit_voice if stage_slug == "sanskrit" else args.marathi_voice
            speaking_rate = args.sanskrit_rate if stage_slug == "sanskrit" else args.marathi_rate
            tasks.append(
                {
                    "chapter": chapter,
                    "verse": verse,
                    "stage": stage_slug,
                    "text": text,
                    "chars": len(text),
                    "voice": voice_name,
                    "lang": detect_language_code(voice_name, "mr-IN"),
                    "rate": speaking_rate,
                    "rel_path": rel_path,
                    "full_path": full_path,
                }
            )

    total_chars = sum(t["chars"] for t in tasks)
    est_cost_usd = sum(
        (t["chars"] / 1_000_000.0) * estimate_price_per_million(t["voice"]) for t in tasks
    )

    print("=== Gita Bodh Bulk Audio Generator ===")
    print(f"Catalog shlokas found : {len(shlokas)}")
    print(f"Already generated     : {skipped_existing} clips (skipped)")
    print(f"Pending clips         : {len(tasks)} MP3 files")
    print(f"Pending characters    : {total_chars:,}")
    print(f"Estimated Google Cloud: ${est_cost_usd:.2f} USD (out of $300.00 Free Trial)")
    print(f"Output directory      : {output_dir.resolve()}")

    if args.dry_run:
        print("\n[DRY RUN] No API calls were made. Remove --dry-run to start generating MP3s.")
        return 0

    if not tasks:
        print("\nAll requested audio clips are already generated!")
    else:
        output_dir.mkdir(parents=True, exist_ok=True)
        generated_count = 0
        failed_items: List[str] = []

        for idx, task in enumerate(tasks, start=1):
            rel_posix = str(task["rel_path"]).replace("\\", "/")
            print(f"[{idx}/{len(tasks)}] Generating {rel_posix} ({task['chars']} chars, {task['voice']})...")
            try:
                mp3_bytes = synthesize_mp3(
                    text=task["text"],
                    voice_name=task["voice"],
                    language_code=task["lang"],
                    speaking_rate=task["rate"],
                    pitch=args.pitch,
                    api_key=args.api_key,
                    bearer_token=args.bearer_token,
                )
                task["full_path"].parent.mkdir(parents=True, exist_ok=True)
                tmp_path = task["full_path"].with_suffix(".mp3.tmp")
                tmp_path.write_bytes(mp3_bytes)
                tmp_path.replace(task["full_path"])
                generated_count += 1
                size_kb = len(mp3_bytes) / 1024.0
                print(f"  -> Saved ({size_kb:.1f} KB)")
            except Exception as exc:
                print(f"  -> FAILED: {exc}", file=sys.stderr)
                failed_items.append(f"{rel_posix}: {exc}")

            if args.delay > 0 and idx < len(tasks):
                time.sleep(args.delay)

        print(f"\nCompleted: {generated_count} generated, {len(failed_items)} failed.")
        if failed_items:
            print("Failed clips (re-run the same command to retry only failed clips):")
            for line in failed_items[:15]:
                print(f"  - {line}")

    # Build manifest.json covering every MP3 currently inside output_dir
    output_dir.mkdir(parents=True, exist_ok=True)
    clips_index: List[Dict[str, Any]] = []
    total_disk_bytes = 0
    for mp3_file in sorted(output_dir.rglob("*.mp3")):
        rel = str(mp3_file.relative_to(output_dir)).replace("\\", "/")
        size = mp3_file.stat().st_size
        total_disk_bytes += size
        clips_index.append({"path": rel, "bytes": size})

    manifest = {
        "app": "Gita Bodh",
        "format": "mp3",
        "generatedAtUtc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "sanskritVoice": args.sanskrit_voice,
        "marathiVoice": args.marathi_voice,
        "clipCount": len(clips_index),
        "totalBytes": total_disk_bytes,
        "clips": clips_index,
    }
    manifest_path = output_dir / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Wrote manifest: {manifest_path} ({len(clips_index)} MP3 clips, {total_disk_bytes / (1024 * 1024):.2f} MB)")

    if args.zip:
        zip_path = output_dir.with_suffix(".zip")
        zcount, zbytes = create_zip_archive(output_dir, zip_path)
        print(f"Created ZIP archive: {zip_path.resolve()} ({zcount} files, {zbytes / (1024 * 1024):.2f} MB)")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
