# Gita Bodh — AI4Bharat IndicF5 Local Trial Guide (Mac M1 Pro 16GB)

Test zero-shot voice cloning with **4 hardcoded Gita Bodh shlokas** (Sanskrit + Marathi Meaning + full Bodhkatha / Seekh stories) right on your **M1 Pro Mac** — zero cloud fees, zero JSON export needed yet!

---

## Step 1: Record a Clean 10-Second Sample of Your Voice
1. Open the built-in **Voice Memos** app on your Mac (in a quiet room).
2. Read these exact 2 calm Marathi sentences naturally:
   > **नमस्कार, गीता बोधमध्ये आपले स्वागत आहे. दररोज एक श्लोक आणि त्याची सुंदर बोधकथा ऐकल्याने मनाला असीम शांतता आणि योग्य दिशा मिळते.**
3. Drag that recording out of Voice Memos into `~/Desktop/IndicF5Test/` and rename it to **`my_voice.m4a`**.

---

## Step 2: One-Time Setup on Mac M1 Pro (~6 GB Temporary Disk Space)
Copy `tools/test_indicf5_mac.py` into `~/Desktop/IndicF5Test/`, then run in **Terminal**:

```bash
cd ~/Desktop/IndicF5Test

# Install ffmpeg (for M4A -> WAV and WAV -> MP3 conversion)
brew install ffmpeg

# Create an isolated Python 3.10 virtual environment (easy to delete later!)
python3.10 -m venv indicf5_env
source indicf5_env/bin/activate

# Install PyTorch (Apple Silicon MPS) + IndicF5 (pin transformers 4.49.0 to avoid v5 meta-device errors)
pip install --upgrade pip
pip install torch torchvision torchaudio soundfile numpy
pip install git+https://github.com/ai4bharat/IndicF5.git
pip install "transformers==4.49.0" "datasets==3.6.0"
```

*(If `python3.10` isn't installed, install it with `brew install python@3.10` or use Conda: `conda create -n indicf5 python=3.10 -y && conda activate indicf5`.)*

---

## Step 3: Run the 4-Shloka + Bodhkatha Voice Clone Trial
Start with just **1 shloka** (`--limit 1`, Chapter 2 Verse 47 + Farmer Bodhkatha) to hear the quality fast:

```bash
python test_indicf5_mac.py --ref-audio my_voice.m4a --limit 1
```

Listen right away:
```bash
afplay trial_audio_output/ch02/ch2_v47_sanskrit.wav
afplay trial_audio_output/ch02/ch2_v47_meaning.wav
afplay trial_audio_output/ch02/ch2_v47_story.wav
```

Love how it sounds? Run all **4 hardcoded shlokas** (Ch 2.47, Ch 2.14, Ch 4.7, Ch 18.66):
```bash
python test_indicf5_mac.py --ref-audio my_voice.m4a --limit 4
```

---

## Step 4: Scale to All Shlokas Safely on 16GB RAM (Zero RAM Creep!)
When you're ready to run your full `gita_shlokas_catalog.json` (exported from **Gita Bodh → Settings → Audio Library & Bulk Studio → Download Shloka Catalog JSON**) without filling your 16GB RAM or SSD:
```bash
caffeinate -i python test_indicf5_mac.py \
  --ref-audio my_voice.wav \
  --input gita_shlokas_catalog.json \
  --output gita_audio_library \
  --mp3-only \
  --auto-batch 25 \
  --limit 0
```
- **`--auto-batch 25`** automatically restarts Python every 25 clips so macOS reclaims 100% of Metal/MPS memory (RAM stays flat at ~4–5 GB all night).
- **`--mp3-only`** converts each clip to crisp 64k MP3 and deletes the huge `.wav` right away (~85% less SSD space; ~500 MB total for all 700 shlokas).
- **`caffeinate -i`** keeps your Mac awake while generating; press `Ctrl+C` anytime and re-run the same command later to resume where it stopped.

## Reclaiming Your 512GB SSD Space Afterwards
Once you're done generating your MP3s, delete the virtual environment and Hugging Face model cache to immediately free ~6 GB back:
```bash
rm -rf ~/Desktop/IndicF5Test/indicf5_env ~/.cache/huggingface/hub/models--ai4bharat--IndicF5
```
