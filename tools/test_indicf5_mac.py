#!/usr/bin/env python3
"""
Gita Bodh — Local Apple Silicon (M1 Pro) Voice Cloning Trial using AI4Bharat IndicF5

Starts with 4 HARDCODED iconic Bhagavad Gita shlokas (Sanskrit + Marathi Meaning +
Full Bodhkatha / Seekh Story) so you can immediately test how your cloned voice sounds
without exporting any JSON file first.

When you like the sound and want to scale to all 700 shlokas later, simply pass:
    --input gita_shlokas_catalog.json

Outputs properly named files matching Gita Bodh:
    trial_audio_output/
      ch02/
        ch2_v47_sanskrit.wav  (and .mp3 if ffmpeg is installed)
        ch2_v47_meaning.wav
        ch2_v47_story.wav
      ch02/ch2_v14_*.wav
      ch04/ch4_v7_*.wav
      ch18/ch18_v66_*.wav

Quick Mac Setup (M1 Pro 16GB):
    brew install ffmpeg
    python3.10 -m venv indicf5_env && source indicf5_env/bin/activate
    pip install torch torchvision torchaudio soundfile numpy
    pip install git+https://github.com/ai4bharat/IndicF5.git

Record a clean 8-12 second clip of YOUR voice reading DEFAULT_REF_TEXT below
(you can use Mac Voice Memos and drop the .m4a file directly — this script auto-converts it!).

Run:
    python test_indicf5_mac.py --ref-audio my_voice.m4a
"""

import argparse
import gc
import json
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path
from typing import Any, Dict, List, Optional

# ---------------------------------------------------------------------------
# 1. DEFAULT REFERENCE SCRIPT FOR RECORDING YOUR 10-SECOND VOICE SAMPLE
# Read these 2 calm Marathi sentences into Mac Voice Memos and save as my_voice.m4a
# ---------------------------------------------------------------------------
DEFAULT_REF_TEXT = (
    "नमस्कार, गीता बोधमध्ये आपले स्वागत आहे. "
    "दररोज एक श्लोक आणि त्याची सुंदर बोधकथा ऐकल्याने मनाला असीम शांतता आणि योग्य दिशा मिळते."
)

# ---------------------------------------------------------------------------
# 2. HARDCODED 4 TRIAL SHLOKAS (Exact Sanskrit + Marathi Meaning + Bodhkatha)
# Later, pass --input gita_shlokas_catalog.json to switch to your full catalog!
# ---------------------------------------------------------------------------
TRIAL_SHLOKAS: List[Dict[str, Any]] = [
    {
        "id": "ch2_v47",
        "chapter": 2,
        "verse": 47,
        "sanskritScript": (
            "अध्याय दोन, श्लोक सत्तेचाळीस. "
            "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन। "
            "मा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि।"
        ),
        "meaningScript": (
            "मराठी अर्थ. तुझा अधिकार केवळ प्रामाणिकपणे आपले कर्म करण्यावर आहे; "
            "त्याच्या फळावर तुझा अधिकार कधीच नसतो. "
            "म्हणून फळाच्या लालसेने कर्म करू नकोस, तसेच फळ मिळेल की नाही या भीतीने कर्म करणेही थांबवू नकोस. "
            "मुख्य शिकवण. प्रयत्नांची गुणवत्ता आपल्या हातात असते, पण निकाल अनेक बाह्य घटकांवर अवलंबून असतो."
        ),
        "storyScript": (
            "बोधकथा. शेतकरी आणि पावसाची प्रतीक्षा. "
            "एका गावात रामराव नावाचे कष्टाळू शेतकरी होते. "
            "दरवर्षी ते शेताची मशागत, उत्तम बियाणे आणि वेळेवर खतपाणी अतिशय प्रेमाने करत असत. "
            "एक वर्षी दुष्काळाची चर्चा सुरू झाल्याने इतर शेतकऱ्यांनी पेरणीच केली नाही. "
            "रामरावांनी विचार केला, पाऊस पाडणे निसर्गाच्या हातात आहे, पण जमीन तयार ठेवणे आणि बीज पेरणे हे माझे कर्तव्य आहे. "
            "त्यांनी निष्ठेने पेरणी केली. काही आठवड्यांनी अचानक चांगला पाऊस पडला आणि फक्त रामरावांच्या शेतातच हिरवेगार पीक डोलू लागले. "
            "शिकवण. निकालाची काळजी करून प्रयत्न सोडले तर संधी निसटते; पण शांत मनाने आपले कर्म करत राहिले तर यशाची दारे आपोआप उघडतात."
        ),
    },
    {
        "id": "ch2_v14",
        "chapter": 2,
        "verse": 14,
        "sanskritScript": (
            "अध्याय दोन, श्लोक चौदा. "
            "मात्रास्पर्शास्तु कौन्तेय शीतोष्णसुखदुःखदाः। "
            "आगमापायिनोऽनित्यास्तांस्तितिक्षस्व भारत।"
        ),
        "meaningScript": (
            "मराठी अर्थ. हे कौंतेया, इंद्रिये आणि बाह्य परिस्थिती यांच्या संयोगातून निर्माण होणारे थंडी, उष्णता आणि सुखदुःख हे कायमचे नसतात. "
            "ते ऋतूंप्रमाणे येतात आणि निघून जातात. म्हणून हे अर्जुना, त्यांना स्थिर मनाने सहन करायला शिक."
        ),
        "storyScript": (
            "बोधकथा. वडाचे झाड आणि बदलते ऋतू. "
            "एका टेकडीवर एक मोठे वडाचे झाड होते. उन्हाळ्यात कडक ऊन, पावसाळ्यात जोरदार वारे आणि हिवाळ्यात गोठवणारी थंडी त्याच्या अंगावरून जात असे. "
            "त्याच्या शेजारच्या एका छोट्या रोपाने विचारले, तू इतके त्रास सहन करूनही शांत कसा राहतोस? "
            "वडाच्या झाडाने हसून सांगितले, मी प्रत्येक ऋतूला फक्त एक पाहुणा मानतो. उन्हाळा आला की मला माहीत असते की लवकरच पाऊस येईल, आणि वादळ आले की मुळे आणखी घट्ट रोवून धरतो. "
            "शिकवण. जीवनातील कठीण काळ हे बदलत्या ऋतूंप्रमाणे तात्पुरते असतात. धीर आणि समत्व ठेवले तर प्रत्येक संकट आपल्याला अधिक मजबूत बनवून जाते."
        ),
    },
    {
        "id": "ch4_v7",
        "chapter": 4,
        "verse": 7,
        "sanskritScript": (
            "अध्याय चार, श्लोक सात. "
            "यदा यदा हि धर्मस्य ग्लानिर्भवति भारत। "
            "अभ्युत्थानमधर्मस्य तदात्मानं सृजाम्यहम्।"
        ),
        "meaningScript": (
            "मराठी अर्थ. हे भारता, जेव्हा जेव्हा सत्य, न्याय आणि माणुसकीचा ऱ्हास होतो आणि अधर्म वाढतो, "
            "तेव्हा तेव्हा मी स्वतः सद्गुणांच्या रक्षणासाठी प्रकट होतो. "
            "अंधार कितीही गडद असला तरी सत्याचा प्रकाश पुन्हा उगवतोच."
        ),
        "storyScript": (
            "बोधकथा. वादळातील छोटा दिवा. "
            "एका गावात रात्रीच्या अंधारात जोरदार वादळ आले. "
            "सर्व मोठे दिवे विझले, पण एका छोट्या झोपडीतील पणती एका मुलीने हाताची आडोशी धरून जपली. "
            "त्या एका पणतीच्या प्रकाशातून संपूर्ण गावाने पुन्हा दिवे पेटवले आणि अंधार दूर झाला. "
            "शिकवण. वाईट परिस्थितीतही एका व्यक्तीचा प्रामाणिकपणा आणि धैर्य संपूर्ण समाजाला नवी दिशा देऊ शकते."
        ),
    },
    {
        "id": "ch18_v66",
        "chapter": 18,
        "verse": 66,
        "sanskritScript": (
            "अध्याय अठरा, श्लोक सहासष्ट. "
            "सर्वधर्मान्परित्यज्य मामेकं शरणं व्रज। "
            "अहं त्वां सर्वपापेभ्यो मोक्षयिष्यामि मा शुचः।"
        ),
        "meaningScript": (
            "मराठी अर्थ. सर्व संभ्रम आणि अती चिंतेचे ओझे सोडून संपूर्ण श्रद्धेने माझ्या शरण ये. "
            "मी तुला सर्व पापांपासून आणि बंधनांपासून मुक्त करीन, तू मुळीच शोक किंवा भीती बाळगू नकोस."
        ),
        "storyScript": (
            "बोधकथा. रेल्वेतील प्रवाशाचे ओझे. "
            "एका रेल्वेच्या डब्यात एक प्रवासी डोक्यावर मोठे गाठोडे घेऊन उभा होता. "
            "शेजारच्या वृद्ध प्रवाशाने विचारले, बाबा, गाठोडे खाली का ठेवत नाहीस? "
            "प्रवासी म्हणाला, गाडीवर उगाच ओझे नको म्हणून मी डोक्यावर धरले आहे. "
            "वृद्ध हसून म्हणाले, अरे वेड्या, गाडी तुला आणि तुझ्या गाठोड्याला दोघांनाही वाहून नेतेच आहे; तू उगाच स्वतःला थकवतोस. "
            "शिकवण. आपले कर्तव्य प्रामाणिकपणे केल्यानंतर भविष्याचे अवाजवी ओझे श्रद्धेने खाली ठेवले की मनाला असीम शांतता आणि निर्भयता मिळते."
        ),
    },
]

STAGE_SPECS = [
    ("sanskrit", "sanskritScript"),
    ("meaning", "meaningScript"),
    ("story", "storyScript"),
]


def prepare_reference_wav(raw_ref_path: Path, work_dir: Path) -> Path:
    """
    Normalizes .wav / .flac / .mp3 / .m4a recordings into clean 24kHz mono 16-bit WAV
    so IndicF5 gets the cleanest possible voice clone (even from stereo 48kHz WAV/FLAC).
    """
    ext = raw_ref_path.suffix.lower()
    if not shutil.which("ffmpeg"):
        if ext in (".wav", ".flac"):
            return raw_ref_path
        raise RuntimeError(
            f"Reference audio is '{ext}', which requires ffmpeg to convert to WAV. "
            "Run: brew install ffmpeg"
        )

    work_dir.mkdir(parents=True, exist_ok=True)
    clean_wav = work_dir / f"{raw_ref_path.stem}_24k_mono.wav"
    cmd = [
        "ffmpeg",
        "-y",
        "-i",
        str(raw_ref_path),
        "-ac",
        "1",
        "-ar",
        "24000",
        "-c:a",
        "pcm_s16le",
        str(clean_wav),
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return clean_wav


def split_into_clean_chunks(text: str, max_chars: int = 210) -> List[str]:
    """
    Splits long Marathi Bodhkatha stories at sentence boundaries (. । ? !) into
    compact ~150-210 char chunks so IndicF5 stays crystal-clear with zero drift.
    """
    normalized = re.sub(r"\s+", " ", text.replace("॥", "।")).strip()
    if len(normalized) <= max_chars:
        return [normalized]

    raw_sentences = re.split(r"(?<=[.।?!])\s+", normalized)
    chunks: List[str] = []
    current = ""

    for sentence in raw_sentences:
        sentence = sentence.strip()
        if not sentence:
            continue
        if not current:
            current = sentence
        elif len(current) + 1 + len(sentence) <= max_chars:
            current = f"{current} {sentence}"
        else:
            chunks.append(current)
            current = sentence

    if current:
        chunks.append(current)
    return chunks


def wav_to_mp3(wav_path: Path, mp3_path: Path, bitrate: str = "64k") -> bool:
    if not shutil.which("ffmpeg"):
        return False
    cmd = [
        "ffmpeg",
        "-y",
        "-i",
        str(wav_path),
        "-codec:a",
        "libmp3lame",
        "-b:a",
        bitrate,
        "-ar",
        "24000",
        str(mp3_path),
    ]
    res = subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return res.returncode == 0


def load_shlokas(input_json: Optional[str]) -> List[Dict[str, Any]]:
    if not input_json:
        return TRIAL_SHLOKAS
    raw = json.loads(Path(input_json).read_text(encoding="utf-8"))
    if isinstance(raw, dict) and isinstance(raw.get("shlokas"), list):
        return raw["shlokas"]
    if isinstance(raw, list):
        return raw
    raise ValueError("JSON file must contain a 'shlokas' list or be a JSON array.")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Local Mac (M1 Pro) AI4Bharat IndicF5 trial script with 4 hardcoded Gita Bodh shlokas & stories."
    )
    parser.add_argument(
        "--ref-audio",
        required=True,
        help="Path to your 8-12 second clean voice recording (.wav, .m4a Voice Memo, or .mp3).",
    )
    parser.add_argument(
        "--ref-text",
        default=DEFAULT_REF_TEXT,
        help="Exact word-for-word transcript spoken in --ref-audio (defaults to the 2-sentence Marathi prompt).",
    )
    parser.add_argument(
        "--input",
        default=None,
        help="Optional gita_shlokas_catalog.json path. Leave empty to run the 4 hardcoded trial shlokas!",
    )
    parser.add_argument(
        "--output",
        default="trial_audio_output",
        help="Output folder for generated audio files (default: trial_audio_output).",
    )
    parser.add_argument(
        "--stages",
        default="sanskrit,meaning,story",
        help="Comma-separated stages to generate (default: sanskrit,meaning,story).",
    )
    parser.add_argument(
        "--limit",
        type=int,
        default=4,
        help="Max number of shlokas to test (default: 4; pass 0 for all when using --input JSON).",
    )
    parser.add_argument(
        "--device",
        choices=["auto", "mps", "cpu"],
        default="auto",
        help="Compute device: auto uses M1 Pro MPS GPU if available (default: auto).",
    )
    parser.add_argument(
        "--no-mp3",
        action="store_true",
        help="Keep WAV only and skip MP3 conversion.",
    )
    parser.add_argument(
        "--mp3-only",
        action="store_true",
        help="Encode 64k MP3 and delete the intermediate WAV right away (saves ~85%% SSD space!).",
    )
    parser.add_argument(
        "--auto-batch",
        type=int,
        default=25,
        help="Recycle Python every N clips in bulk runs to keep Mac 16GB RAM flat (~4-5 GB). 0 disables (default: 25).",
    )
    parser.add_argument(
        "--max-clips",
        type=int,
        default=0,
        help="Stop after generating N clips in this process (0 = unlimited).",
    )
    parser.add_argument(
        "--overwrite",
        action="store_true",
        help="Regenerate files even if they already exist.",
    )
    parser.add_argument(
        "--_worker",
        action="store_true",
        help=argparse.SUPPRESS,
    )

    args = parser.parse_args()

    ref_audio_raw = Path(args.ref_audio).expanduser().resolve()
    if not ref_audio_raw.exists():
        print(f"ERROR: Reference audio file not found: {ref_audio_raw}", file=sys.stderr)
        print("\nTip: Record a 10-second Mac Voice Memo reading this exact text:")
        print(f"  \"{DEFAULT_REF_TEXT}\"")
        return 1

    if args.mp3_only and not shutil.which("ffmpeg"):
        print("ERROR: --mp3-only requires ffmpeg. Run: brew install ffmpeg", file=sys.stderr)
        return 1

    output_dir = Path(args.output).resolve()
    output_dir.mkdir(parents=True, exist_ok=True)

    shlokas = load_shlokas(args.input)
    if args.limit > 0:
        shlokas = shlokas[: args.limit]
    enabled_stages = {s.strip().lower() for s in args.stages.split(",") if s.strip()}

    def _clip_already_done(ch: int, vs: int, slug: str) -> bool:
        if args.overwrite:
            return False
        ch_dir = output_dir / f"ch{ch:02d}"
        target = (
            ch_dir / f"ch{ch}_v{vs}_{slug}.mp3"
            if args.mp3_only
            else ch_dir / f"ch{ch}_v{vs}_{slug}.wav"
        )
        return target.exists() and target.stat().st_size > 1024

    pending_clips = 0
    for shloka in shlokas:
        ch = int(shloka["chapter"])
        vs = int(shloka["verse"])
        for slug, field_name in STAGE_SPECS:
            if slug not in enabled_stages:
                continue
            if not str(shloka.get(field_name, "")).strip():
                continue
            if not _clip_already_done(ch, vs, slug):
                pending_clips += 1

    if pending_clips == 0:
        print(f"All requested clips already exist inside: {output_dir}")
        return 0

    # Auto-batch supervisor: spawns fresh child processes of N clips each so macOS 100%
    # reclaims Metal/MPS Unified Memory between batches (zero RAM creep on 16GB Macs!).
    if not args._worker and args.auto_batch > 0 and pending_clips > args.auto_batch:
        batch_num = 0
        total_batches = (pending_clips + args.auto_batch - 1) // args.auto_batch
        print(
            f"=== Gita Bodh Low-RAM Batch Mode: {pending_clips} clip(s) remaining "
            f"(~{total_batches} batch(es) of {args.auto_batch}) ==="
        )
        while True:
            batch_num += 1
            print(f"\n--- Starting clean memory batch #{batch_num} (max {args.auto_batch} clips) ---")
            child_cmd = [
                sys.executable,
                str(Path(__file__).resolve()),
                "--ref-audio",
                str(ref_audio_raw),
                "--ref-text",
                args.ref_text,
                "--output",
                str(output_dir),
                "--stages",
                args.stages,
                "--limit",
                str(args.limit),
                "--device",
                args.device,
                "--auto-batch",
                "0",
                "--max-clips",
                str(args.auto_batch),
                "--_worker",
            ]
            if args.input:
                child_cmd.extend(["--input", str(Path(args.input).expanduser().resolve())])
            if args.no_mp3:
                child_cmd.append("--no-mp3")
            if args.mp3_only:
                child_cmd.append("--mp3-only")
            if args.overwrite and batch_num == 1:
                child_cmd.append("--overwrite")

            rc = subprocess.run(child_cmd).returncode
            if rc == 0:
                print(f"\nAll batches complete! Audio library ready inside: {output_dir}")
                return 0
            if rc != 2:
                print(f"\nStopped early with exit code {rc}. Re-run the exact same command to resume.")
                return rc
            time.sleep(1.5)

    # Enable MPS fallback for any PyTorch op not yet natively implemented on Metal,
    # and disable torch.compile (IndicF5 wraps Vocos in torch.compile, which fails on macOS/MPS)
    os.environ.setdefault("PYTORCH_ENABLE_MPS_FALLBACK", "1")
    os.environ.setdefault("TORCH_COMPILE_DISABLE", "1")

    try:
        import numpy as np
        import soundfile as sf
        import torch
        import torchaudio
        from transformers import AutoModel
    except ImportError as exc:
        print(f"ERROR: Missing Python dependency ({exc}).", file=sys.stderr)
        print("Run inside your virtualenv:")
        print("  pip install torch torchvision torchaudio soundfile numpy")
        print("  pip install git+https://github.com/ai4bharat/IndicF5.git")
        print('  pip install "transformers==4.49.0" "datasets==3.6.0"')
        return 1

    # torchaudio >=2.9 defaults torchaudio.load() to torchcodec, which may not be installed;
    # provide a clean soundfile-backed loader returning exact (channels, samples) float32 tensor.
    def _soundfile_torchaudio_load(uri: Any, *load_args: Any, **load_kwargs: Any) -> Any:
        data, sr = sf.read(str(uri), dtype="float32", always_2d=True)
        return torch.from_numpy(data.T.copy()), int(sr)

    torchaudio.load = _soundfile_torchaudio_load

    # Protect Vocos/torchaudio MelSpectrogram against transformers >=4.50 / 5.x meta-device init
    try:
        import f5_tts.infer.utils_infer as _f5_utils

        _orig_load_vocoder = _f5_utils.load_vocoder

        def _cpu_safe_load_vocoder(*v_args: Any, **v_kwargs: Any) -> Any:
            with torch.device("cpu"):
                return _orig_load_vocoder(*v_args, **v_kwargs)

        _f5_utils.load_vocoder = _cpu_safe_load_vocoder
    except Exception:
        pass

    if args.device == "auto":
        device = "mps" if torch.backends.mps.is_available() else "cpu"
    else:
        device = args.device

    ref_wav = prepare_reference_wav(ref_audio_raw, output_dir / "_ref_cache")

    print("=== Gita Bodh — AI4Bharat IndicF5 Local Mac Trial ===")
    print(f"Compute device  : {device}")
    print(f"Pending clips   : {pending_clips}")
    print(f"Reference voice : {ref_wav}")
    print(f"Reference text  : {args.ref_text}")
    print(f"Output folder   : {output_dir}")
    print("\nLoading ai4bharat/IndicF5 (cached locally after first run)...")

    t0 = time.time()
    try:
        model = AutoModel.from_pretrained(
            "ai4bharat/IndicF5",
            trust_remote_code=True,
            low_cpu_mem_usage=False,
        )
    except TypeError:
        model = AutoModel.from_pretrained("ai4bharat/IndicF5", trust_remote_code=True)
    model.eval()
    try:
        model = model.to(device)
    except Exception as e:
        print(f"Notice: Could not move full model to {device} ({e}); falling back to CPU.")
        device = "cpu"
        model = model.to("cpu")
    print(f"Model ready in {time.time() - t0:.1f}s!\n")

    sample_rate = 24000
    pause_samples = np.zeros(int(sample_rate * 0.35), dtype=np.float32)

    generated = 0
    hit_batch_cap = False
    for shloka in shlokas:
        if hit_batch_cap:
            break
        ch = int(shloka["chapter"])
        vs = int(shloka["verse"])
        ch_dir = output_dir / f"ch{ch:02d}"
        ch_dir.mkdir(parents=True, exist_ok=True)

        for slug, field_name in STAGE_SPECS:
            if slug not in enabled_stages:
                continue
            text = str(shloka.get(field_name, "")).strip()
            if not text:
                continue

            wav_path = ch_dir / f"ch{ch}_v{vs}_{slug}.wav"
            mp3_path = ch_dir / f"ch{ch}_v{vs}_{slug}.mp3"
            if _clip_already_done(ch, vs, slug):
                print(f"[SKIP] ch{ch:02d}/ch{ch}_v{vs}_{slug} already exists.")
                continue

            if args.max_clips > 0 and generated >= args.max_clips:
                hit_batch_cap = True
                break

            chunks = split_into_clean_chunks(text)
            print(f"[GEN] ch{ch:02d}/ch{ch}_v{vs}_{slug} ({len(text)} chars, {len(chunks)} chunk(s))...")
            clip_start = time.time()

            rendered_parts = []
            with torch.inference_mode():
                for idx, chunk in enumerate(chunks, start=1):
                    print(f"  -> chunk {idx}/{len(chunks)}: {chunk[:55]}...")
                    audio = model(
                        chunk,
                        ref_audio_path=str(ref_wav),
                        ref_text=args.ref_text,
                    )
                    arr = np.asarray(audio)
                    if arr.dtype == np.int16:
                        arr = arr.astype(np.float32) / 32768.0
                    else:
                        arr = arr.astype(np.float32)
                    if arr.ndim > 1:
                        arr = arr.mean(axis=-1)
                    rendered_parts.append(arr)
                    if idx < len(chunks):
                        rendered_parts.append(pause_samples)
                    del audio
                    if device == "mps" and hasattr(torch, "mps"):
                        torch.mps.empty_cache()

            full_audio = np.concatenate(rendered_parts)
            # Gentle peak normalization (-1 dB headroom) so volume is consistent across clips
            peak = float(np.max(np.abs(full_audio))) if full_audio.size else 0.0
            if peak > 1e-4:
                full_audio = full_audio * (0.89 / peak)

            sf.write(str(wav_path), full_audio, samplerate=sample_rate)
            duration_sec = full_audio.size / float(sample_rate)
            elapsed_sec = time.time() - clip_start

            del rendered_parts
            del full_audio
            gc.collect()
            if device == "mps" and hasattr(torch, "mps"):
                torch.mps.empty_cache()

            saved_label = wav_path.name
            mp3_note = ""
            if not args.no_mp3 and wav_to_mp3(wav_path, mp3_path):
                mp3_kb = mp3_path.stat().st_size / 1024.0
                if args.mp3_only:
                    wav_path.unlink(missing_ok=True)
                    saved_label = mp3_path.name
                    mp3_note = f" ({mp3_kb:.0f} KB, WAV cleaned)"
                else:
                    mp3_note = f" + MP3 ({mp3_kb:.0f} KB)"

            print(
                f"  -> Saved {saved_label} ({duration_sec:.1f}s audio in {elapsed_sec:.1f}s){mp3_note}"
            )
            generated += 1

    if hit_batch_cap:
        print(f"\nBatch cap reached ({generated} clip(s)). Recycling process to free Mac RAM...")
        return 2

    print(f"\nDone! Generated {generated} audio clip(s) inside: {output_dir}")
    if not args._worker:
        print("Listen right away on Mac with:")
        ext = "mp3" if args.mp3_only else "wav"
        print(f"  afplay {output_dir}/ch02/ch2_v47_sanskrit.{ext}")
        print(f"  afplay {output_dir}/ch02/ch2_v47_story.{ext}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
