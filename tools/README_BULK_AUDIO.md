# Gita Bodh — Bulk Audio Library Guide (Google Cloud $300 Free Trial + Free Hosting)

This workflow lets you bulk-generate properly named **MP3** files for all Bhagavad Gita shlokas (Sanskrit, Marathi Meaning, and Seekh Story) **once** using your **Google Cloud $300 Free Trial**, and then host them for free (e.g., on **Cloudflare R2**) so Gita Bodh streams them like music files at **₹0 AI voice cost per user**.

---

## Folder & Filename Structure
Every file follows the exact canonical naming read by Gita Bodh:

```text
gita_audio_library/
├── manifest.json
├── ch01/
│   ├── ch1_v1_sanskrit.mp3
│   ├── ch1_v1_meaning.mp3
│   └── ch1_v1_story.mp3
├── ch02/
│   ├── ch2_v47_sanskrit.mp3
│   ├── ch2_v47_meaning.mp3
│   └── ch2_v47_story.mp3
...
```

---

## Step 1: Export Shloka Text Catalog from Gita Bodh
1. Open **Gita Bodh** -> tap **Sound / Settings** (top bar) -> **ऑडिओ लायब्ररी व बल्क स्टुडिओ** (Audio Library & Bulk Studio).
2. Tap **श्लोक JSON डाउनलोड करा** to save `gita_shlokas_catalog.json` to your Downloads / Google Drive.

*(You can also expand this JSON with all 700 shlokas using the exact same fields: `chapter`, `verse`, `sanskritScript`, `meaningScript`, `storyScript`.)*

---

## Step 2: Enable Google Cloud Text-to-Speech ($300 Free Trial)
1. Go to [Google Cloud Console](https://console.cloud.google.com/) and activate your **$300 Free Trial**.
2. Search for **Cloud Text-to-Speech API** and click **Enable**.
3. Create an API key under **APIs & Services -> Credentials -> Create Credentials -> API Key** (restrict it to *Cloud Text-to-Speech API* only).
   - **Never put this key inside your Android APK.** Keep it strictly on your computer or Google Colab session, and delete the key after your bulk generation finishes.

---

## Step 3: Estimate Cost & Bulk Generate MP3s
Open a terminal on your PC (or upload `gita_bulk_audio_generator.py` + `gita_shlokas_catalog.json` to **Google Colab**):

```bash
# 1. Dry run first — shows exact character count & USD estimate out of $300 (costs $0)
python3 gita_bulk_audio_generator.py \
  --input gita_shlokas_catalog.json \
  --dry-run

# 2. Set your Google Cloud API key in your terminal session
export GOOGLE_CLOUD_TTS_API_KEY="YOUR_TEMP_API_KEY"

# 3. Test with Chapter 2 first (~$0.50 of free credit)
python3 gita_bulk_audio_generator.py \
  --input gita_shlokas_catalog.json \
  --output gita_audio_library \
  --chapters 2 \
  --zip

# 4. Generate ALL chapters in your catalog & zip them cleanly (auto-resumes if interrupted!)
python3 gita_bulk_audio_generator.py \
  --input gita_shlokas_catalog.json \
  --output gita_audio_library \
  --zip
```

**Recommended Marathi Voices (Google Cloud TTS):**
- `mr-IN-Wavenet-A` — Soft, warm Marathi female voice (`$16 / 1M chars` -> all 700 shlokas ≈ **$18–$28 out of your $300 trial**)
- `mr-IN-Wavenet-D` — Alternate serene Marathi female voice
- `mr-IN-Chirp3-HD-Aoede` — Ultra-expressive HD voice (`$30 / 1M chars` -> all 700 shlokas ≈ **$35–$55 out of your $300 trial**)

---

## Step 4: Upload for Free & Connect to Gita Bodh
1. Upload the `gita_audio_library` folder to **Cloudflare R2** (10 GB free storage + **unlimited free downloads**) and enable public bucket access (`https://pub-xxxx.r2.dev`).
2. In **Gita Bodh** -> **Settings -> ऑडिओ लायब्ररी व बल्क स्टुडिओ**:
   - Paste your public base URL (e.g., `https://pub-xxxx.r2.dev/gita_audio_library`) and tap **सेव्ह करा**.
   - Turn ON **मोफत व्हॉइस मोड (Zero Cloud AI Cost)**.
3. Done! Every Play tap now streams & caches your pre-generated MP3 files like a music app with **₹0 AI cost**.
