# ASSETS — provenance and licence record

Scope: the two bundled asset deliverables of this project.

* `app/src/main/res/raw/{adhan,chime,beep}.ogg` — referenced from Kotlin as
  `R.raw.adhan`, `R.raw.chime`, `R.raw.beep` (see
  `app/src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt`).
* `app/src/main/assets/cities.csv` — parsed by
  `app/src/main/kotlin/com/azangoo/adhan/data/CityRepository.kt`.

Toolchain used for everything below: **ffmpeg / ffprobe 9.0.1**
(`ffmpeg version 9.0.1-full_build-www.gyan.dev`), **Python 3.12.10**, Git Bash on
Windows. Every command listed was actually run; nothing was paraphrased.

---

## 1. Bundled audio — `app/src/main/res/raw/`

### Licence verdict

| File | Origin | Licence | Verified from |
|---|---|---|---|
| `adhan.ogg` | Archive.org item `adhan.notifications`, file `Nasser_al_Qatami_Adhan.mp3` | **CC Public Domain Mark 1.0** (`licenseurl = http://creativecommons.org/publicdomain/mark/1.0/`) — no attribution obligation, no NC/ND restriction | item metadata JSON `https://archive.org/metadata/adhan.notifications` |
| `chime.ogg` | generated locally with ffmpeg 9.0.1 by this project | no third-party work involved → project-owned | — |
| `beep.ogg` | generated locally with ffmpeg 9.0.1 by this project | no third-party work involved → project-owned | — |

All three are free for commercial reuse. No CC-BY-NC, CC-BY-ND, "all rights
reserved" or "no reuse" material was used, and no URL in this file is invented —
each one was fetched with HTTP 200 during this build.

### 1.1 `adhan.ogg` — genuine Adhan recording (not a synthesised placeholder)

The synthesised fallback described in the brief was **not needed**: the
Internet Archive search API yielded recordings whose `licenseurl` field is the
Creative Commons **Public Domain Mark**, which satisfies the CC0 / PD / CC-BY
requirement.

Search that found it (run against the API, HTTP 200):

```bash
curl -sS -G "https://archive.org/advancedsearch.php" \
  --data-urlencode 'q=mediatype:(audio) AND (adhan OR muezzin) AND licenseurl:("http://creativecommons.org/publicdomain/mark/1.0/")' \
  --data-urlencode 'fl[]=identifier' --data-urlencode 'fl[]=licenseurl' --data-urlencode 'fl[]=title' \
  --data-urlencode 'rows=40' --data-urlencode 'output=json'
```

`numFound: 12`. The PD-marked candidates examined and their disposition:

| identifier | title / file | licence field | disposition |
|---|---|---|---|
| `adhan.notifications` | "Adhan Notifications" — `Nasser_al_Qatami_Adhan.mp3` 1 158 044 B / 132.4 s | `publicdomain/mark/1.0` | **selected** — studio-quality Adhan by named muezzins, explicitly packaged as prayer-time notification audio, and the only candidate inside the ≤ 2 MB download budget |
| `adhan.recordings.from.doha.qatar` | 5 files, 2.4–2.9 MB each | `publicdomain/mark/1.0` | rejected: every file > 2 MB |
| `AdanAlfajrFouadAdan` | 0.9–2.7 MB per file | `publicdomain/mark/1.0` | not needed |
| `zied_hadj_hassen1` | muezzin of Quba Mosque, 3.3 MB mp3 | `publicdomain/mark/1.0` | rejected: > 2 MB |
| `aporee_58324_66900`, `aporee_58326_6690{3,5,6}`, `aporee_58324_66913`, `aporee_51290_58535`, `aporee_23335_27099`, `aporee_27316_31468`, `aporee_33970_39071`, `aporee_65048_75137`, `aporee_70595_82325`, `aporee_62186_71573` (field recordings, radio-aporee-maps) | 4:00–8:36 muezzin field recordings | `publicdomain/mark/1.0` | rejected: 4.4–19 MB each, and they carry marina/traffic/animal ambience that is wrong for an indoor alarm |
| `aporee_*` items with `licenses/by-nc`, `by-nc-nd`, `by-nc-sa`, `by-sa`, `by-nd` | various | NC / ND / SA | **excluded up front** — NC and ND breach the brief; SA (share-alike) would put a copyleft obligation on the derived asset |

Source record:

* item page: <https://archive.org/details/adhan.notifications>
* metadata (licence evidence): <https://archive.org/metadata/adhan.notifications>
  → `"licenseurl": "http://creativecommons.org/publicdomain/mark/1.0/"`,
  `"title": "Adhan Notifications"`, `"description": "Adhan Notifications for Prayer Times."`,
  `collection: cratediggers, folksoundomy`, uploader `abd.al.rahman@hushmail.com`
* downloaded file: <https://archive.org/download/adhan.notifications/Nasser_al_Qatami_Adhan.mp3>
  → HTTP 200, **1 158 044 bytes**
* SHA-256 of the downloaded mp3: `7b315dc7ff14127608a4794e2d099055509788d4491f8c1488aa1624d2681a80`
* ffprobe of the source: `mp3`, duration **132.378500 s**, 22050 Hz, 2 channels,
  69 983 bit/s, plus one embedded `mjpeg` cover-art stream (dropped with
  `-map 0:a:0`). Duration > 20 s ⇒ audio verified.

Transcode actually run:

```bash
ffmpeg -y -i nasser.mp3 -map 0:a:0 -t 131.0 \
  -af "volume=-4dB,afade=t=in:st=0:d=0.8,afade=t=out:st=129.0:d=2.0,aresample=22050,aformat=channel_layouts=mono" \
  -c:a libvorbis -b:a 48k adhan.ogg
```

`-t 131.0` drops the last 1.4 s of trailing silence; `-4 dB` exists because the
source hits 0 dBFS and the lossy encode adds inter-sample overshoot (without it
the encoded true peak was +0.7 dBTP). The trailing 2 s fade prevents a click when
the alarm stops.

`adhan.ogg` — ffprobe / ebur128:

```
codec Vorbis, Ogg container, mono, 22050 Hz
duration  131.000000 s
size      829162 bytes (809 KiB)
bit rate  48000 bit/s nominal, 50635 bit/s container average
loudness  -17.5 LUFS integrated, LRA 6.8 LU, true peak -1.4 dBFS
sha256    a80502ee8ae3d2a3b11a93c7666a1d77afce86ec667d8af09a05d2879611c686
```

Integrity checks performed: the mp3 decode logged exactly one malformed frame
(`[mp3float] Header missing`, 1 occurrence of 1 message); the decoded 131 s of
`adhan.ogg` were then swept sample-by-sample in 1-second blocks — no block below
-45 dBFS RMS (minimum -33.1 dBFS), no abrupt > 18 dB RMS step, so the packet loss
produced no audible dropout. **Caveat, stated honestly:** the audio was analysed,
not auditioned by a human, and the recording is a performance of the Adhan whose
upload was PD-marked by the uploader; the licence claim above is exactly what the
source metadata asserts.

### 1.2 `chime.ogg` — generated locally, no third-party work involved

Gentle three-note ascending bell motif (G5 783.99 Hz → B5 987.77 Hz → D6
1174.66 Hz, 620 ms apart), each stroke a fundamental plus two quiet partials with
a `(1-exp(-160t))` attack and `exp(-k t)` decay, low-passed, with a short echo:

```bash
ffmpeg -y \
  -f lavfi -i "aevalsrc=0.30*(1-exp(-160*t))*exp(-1.5*t)*sin(2*PI*783.99*t)+0.09*(1-exp(-160*t))*exp(-2.4*t)*sin(2*PI*1567.98*t)+0.035*(1-exp(-160*t))*exp(-3.2*t)*sin(2*PI*2351.97*t):s=22050:d=3.9" \
  -f lavfi -i "aevalsrc=0.30*(1-exp(-160*t))*exp(-1.7*t)*sin(2*PI*987.77*t)+0.09*(1-exp(-160*t))*exp(-2.6*t)*sin(2*PI*1975.53*t)+0.035*(1-exp(-160*t))*exp(-3.4*t)*sin(2*PI*2963.3*t):s=22050:d=3.4" \
  -f lavfi -i "aevalsrc=0.32*(1-exp(-160*t))*exp(-1.4*t)*sin(2*PI*1174.66*t)+0.10*(1-exp(-160*t))*exp(-2.3*t)*sin(2*PI*2349.32*t)+0.04*(1-exp(-160*t))*exp(-3.1*t)*sin(2*PI*3523.98*t):s=22050:d=3.1" \
  -filter_complex "[0:a]adelay=0:all=1,apad=whole_dur=4[p0];[1:a]adelay=620:all=1,apad=whole_dur=4[p1];[2:a]adelay=1240:all=1,apad=whole_dur=4[p2];[p0][p1][p2]amix=inputs=3:duration=longest:normalize=0,aecho=0.7:0.35:38:0.3,lowpass=f=5200,highpass=f=180,volume=13.1dB,afade=t=in:st=0:d=0.01,afade=t=out:st=3.6:d=0.4,aresample=22050,aformat=channel_layouts=mono[out]" \
  -map "[out]" -t 4.0 -c:a libvorbis -b:a 56k chime.ogg
```

```
codec Vorbis, Ogg, mono, 22050 Hz
duration  4.000000 s   size 12910 bytes (13 KiB)
bit rate  56000 nominal, 25820 container average
loudness  -17.9 LUFS, LRA 3.4 LU, true peak -5.3 dBFS
sha256    ab0acaa2d96aa9d7145df74529f84dd3d86aff6df22a53041fe012ee9d2a7080
```

The three strokes were confirmed present and in ascending order by a Goertzel
scan of the decoded PCM (loudest of {784, 988, 1175} Hz per 2048-sample window:
784 → 784 → 988 → 1175 → 1175 …).

### 1.3 `beep.ogg` — generated locally, no third-party work involved

Two-tone alert (A5 880 Hz then D6 1174.66 Hz, 520 ms apart), fast attack, short
ring-out, small echo tail:

```bash
ffmpeg -y \
  -f lavfi -i "aevalsrc=0.34*(1-exp(-400*t))*exp(-6.5*t)*sin(2*PI*880*t)+0.10*(1-exp(-400*t))*exp(-9*t)*sin(2*PI*1760*t):s=22050:d=1.5" \
  -f lavfi -i "aevalsrc=0.34*(1-exp(-400*t))*exp(-5.0*t)*sin(2*PI*1174.66*t)+0.10*(1-exp(-400*t))*exp(-7.5*t)*sin(2*PI*2349.32*t):s=22050:d=1.4" \
  -filter_complex "[0:a]adelay=0:all=1,apad=whole_dur=2[q0];[1:a]adelay=520:all=1,apad=whole_dur=2[q1];[q0][q1]amix=inputs=2:duration=longest:normalize=0,highpass=f=200,lowpass=f=4200,aecho=0.6:0.3:120:0.25,volume=16.2dB,afade=t=in:st=0:d=0.005,afade=t=out:st=1.8:d=0.18,aresample=22050,aformat=channel_layouts=mono[out]" \
  -map "[out]" -t 2.0 -c:a libvorbis -b:a 56k beep.ogg
```

```
codec Vorbis, Ogg, mono, 22050 Hz
duration  2.000000 s   size 7007 bytes (7 KiB)
bit rate  56000 nominal, 28028 container average
loudness  -17.9 LUFS, true peak -7.0 dBFS
sha256    adbac67e0c6a1fa1d5e8493a603eab6abd162c2fa98cfce2daee25944c518fcc
```

### 1.4 Size budget

`829162 + 12910 + 7007 = 849079 bytes` = **829 KiB total**, i.e. ~28 % of the
3 MB budget for 1-2 GB RAM devices. All three sit within ~0.5 dB of each other in
perceived loudness (-17.5 / -17.9 / -17.9 LUFS) so a chime → Adhan sequence does
not jump in level, and none clips on playback.

That budget held until the named-reciter sets were added. `res/raw` is now 53 files and
29 629 608 B (28.25 MiB) — see §1.5 to §1.7 for what each group contributes — so the 3 MB figure
no longer describes the app; the Sibseiah collection (§1.7) alone is 24.26 MiB of it.

### 1.5 Four more muezzins — `azan_*.ogg`

Added 2026-11-18 at the user's request for a choice of reciters. Every source was
checked for a licence that allows commercial redistribution; the search log and the
rejected candidates are in `docs/SOUNDS-CONTRACT.md` §1–§2.

| file | recording | source item | licence field (verified) |
|---|---|---|---|
| `azan_qatar.ogg` | Fajr adhan, Doha, Qatar | `archive.org/details/adhan.recordings.from.doha.qatar` | `http://creativecommons.org/publicdomain/mark/1.0/` |
| `azan_fouad.ogg` | Fouad Adan | `archive.org/details/AdanAlfajrFouadAdan` | `http://creativecommons.org/publicdomain/mark/1.0/` |
| `azan_suraihi.ogg` | Abdulmajid al-Suraihi, Quba Mosque | `archive.org/details/abdulmajid-al-suraihi-hayya-ala-salah-adhan-clip` | `https://creativecommons.org/publicdomain/mark/1.0/` |
| `azan_harak.ogg` | Abdulnasser Harak, Egypt | `archive.org/details/adhan-from-egypt-abdulnasser-harak` | `https://creativecommons.org/publicdomain/mark/1.0/` |

The Public Domain Mark places no attribution or share-alike obligation on the
derived files; the credits above are courtesy, not a licence condition.

Excluded on purpose: Commons `Azan.ogg` (CC BY-SA 4.0) and `Adhan wiki.oga`
(CC BY-SA 3.0) would impose share-alike on the whole APK, and
`Call to prayer by Sabah Fakhry.mp3` carries a Public-domain tag with no
provenance line to verify it against.

Transcodes actually run (ffmpeg 9.0.1), each cut on a detected pause and then
loudness-normalised so no clip is louder than its neighbour:

```bash
# cut + trim, mono 22.05 kHz Vorbis
ffmpeg -i <source> -t <end> -af "highpass=f=70,volume=<gain>dB,afade=t=in:st=0:d=0.6,afade=t=out:st=<end-1.6>:d=1.6,aresample=22050,aformat=channel_layouts=mono" -c:a libvorbis -b:a 24k <tmp>.ogg
# then a second pass over the result
ffmpeg -i <tmp>.ogg -af "loudnorm=I=-18:TP=-2:LRA=11" -ar 22050 -ac 1 -c:a libvorbis -b:a 26k <final>.ogg
```

Cut points came from `silencedetect=noise=-35dB:d=0.5` (`-27dB` for the Qatar
recording, whose pauses are shallower), so a phrase is never chopped mid-word.

```
file              duration    size      mean volume   sha256
azan_qatar.ogg    70.0 s      205289 B  -18.9 dB      8135348ac95c5ea63a90fac6a209fb0f69835cda29bcc861cb59822f6f2b6fb1
azan_fouad.ogg    64.3 s      152217 B  -19.2 dB      16ca2dd0a9f1eaad86a41c48f13f93747c65234ac6eb7a7376835c454e6b4da4
azan_suraihi.ogg  94.0 s      298298 B  -19.4 dB      3db1a333b27c63f20c446bbe0cbc2e894b85845a2b9989fa35193fd7206ecaf9
azan_harak.ogg    66.5 s      174878 B  -18.3 dB      e32d8b896a344d653fcef4530555bc1da2bc2674bd3081a0accfb6de862201f5
```

`205289 + 152217 + 298298 + 174878 = 830682 bytes` = **811 KiB** of new audio, so
the whole audio payload goes from 829 KiB to 1.60 MiB.

The APK was measured at **5 592 411 B** before these files were added and
**6 358 999 B** after: a growth of 766 588 B (749 KiB). That is 64 KiB *less* than
the payload, so something else in the archive got smaller in the same build; the
difference is not explained and is stated here rather than smoothed over. What is
certain and checked: all seven `.ogg` entries are stored uncompressed
(`compress_type=0`) in the APK, which `AdhanPlayer`'s `openRawResourceFd` path
requires.

Playback on the device was verified by reading the length `MediaPlayer` was handed:
`setDataSource(fd, offset, 205289 / 152217 / 298298 / 174878)` matched the four
files byte for byte, and each pick was written to `sound_<PRAYER>` in the
preferences.

### 1.6 Twelve numbered adhans — `azan_01.ogg` … `azan_12.ogg`

Added 2026-11-19 at the user's request, from files he placed in the repository root.

**Licence: not free. Read this before publishing.**

- Source: <https://sibesiah.com/دانلود-مجموعه-زیباترین-اذان-های-موذن-ه/> — a commercial Iranian
  digital-signage vendor's download page.
- That site's own terms page
  (<https://sibesiah.com/قوانین-و-مقررات/>) states: «همه مطالب در دسترس … جزئی از اموال این مجموعه
  محسوب می‌شود و حق استفاده و نشر تمامی مطالب … در انحصار سیب سیاه است و هرگونه استفاده بدون کسب
  مجوز کتبی، حق پیگرد قانونی را برای این مجموعه محفوظ می‌دارد.» In English: all content is the
  vendor's property, all use and distribution rights are exclusive to them, and any use without
  written permission is subject to legal action.
- No licence, no permission and no attribution grant was obtained.
- The twelve files were proved byte-identical (SHA-256) to the downloads from that page; they are
  not re-recordings and not public-domain material.

**The risk lands on whoever publishes an APK containing them.** This repository is private and
the audio is included because the owner asked for it by name; nothing here should be read as a
claim that redistribution is allowed. Removing `app/src/main/res/raw/azan_01..12.ogg`, their
twelve `SoundSpec` constants and their twelve `sound_azan_*` strings is the complete reversal.

Processing done locally (ffmpeg 9.0.1): each source was cut at a detected pause between 80 and
104 s, faded out over 1.6 s, converted to mono 22.05 kHz Vorbis at 24–26 kbit/s, and loudness
normalised to -18 LUFS with a -2 dBTP ceiling. Totals: **2 509 690 B ≈ 2.39 MiB** for the twelve,
i.e. 186–234 KiB each. The file names carry only a number because a Roman-letter slug for each
muezzin would repeat work the string table already does; the number is what the picker shows.

| # | res name | who | source file name |
|---|---|---|---|
| 1 | `azan_01` | قاسم رضیعی | `13920230000576.mp3` |
| 2 | `azan_02` | حسن رضائیان | `13920305000907.mp3` |
| 3 | `azan_03` | حسین صبحدل | `13920305000909.mp3` |
| 4 | `azan_04` | حسین کرمی | `13920305000910.mp3` |
| 5 | `azan_05` | حسینعلی شریف | `13920305000915.mp3` |
| 6 | `azan_06` | راغب مصطفی غلوش | `13920305000921.mp3` |
| 7 | `azan_07` | سعید طوسی | `13920305000922.mp3` |
| 8 | `azan_08` | مرتضی سادات فاطمی | `13920305000927.mp3` |
| 9 | `azan_09` | کریم منصوری | `13920305000946.mp3` |
| 10 | `azan_10` | محمد آقاتی | `13920305000948.mp3` |
| 11 | `azan_11` | محمد طوخی | `13920305000950.mp3` |
| 12 | `azan_12` | محمدحسین ابوزید | `13920305000954.mp3` |

### 1.7 Thirty-four Sibseiah recitations — `azan_sib_01.ogg` … `azan_sib_34.ogg`

Added 2026-11-25 from the collection the owner supplied as `azan_sib_01.mp3` … `azan_sib_35.mp3`,
which now live in `audio-sources/sibseiah/` (gitignored, 90.51 MB, stereo 8–128 kbit/s). Re-encoded
2026-11-30 to the same house standard as §1.5–§1.6, which cut the shipped payload by 43 %.

**Licence: not free — the same terms as §1.6.** The files come from the same commercial vendor
(<https://sibesiah.com/>), whose terms claim exclusive distribution rights. They are in this
repository because the owner asked for them by name; the repo stays private and no APK containing
them should be published. See §1.6 for the quoted terms.

**35 source files, 34 recordings.** `azan_sib_05.mp3` is byte-identical to `azan_sib_04.mp3`
(both SHA-256 `EAEEC64D037F742AD17BD0627D58095CCD86CA8FEEAA2077946A1EC08292374D`), so it would have
put one recitation in the picker twice under two labels. The duplicate is dropped and the rest shift
down, which keeps `sibResources[index - 1]` positional and the numbering contiguous:

| resource | source file |
|---|---|
| `azan_sib_01` … `azan_sib_04` | `azan_sib_01.mp3` … `azan_sib_04.mp3` |
| `azan_sib_05` … `azan_sib_34` | `azan_sib_06.mp3` … `azan_sib_35.mp3` |

`BundledSoundTest.noTwoSibTracksAreTheSameRecording` hashes every shipped track and fails if two
are the same recording, so a future duplicate cannot slip back in.

**Encoding** (ffmpeg 9.0.1), two passes per file, always from the original MP3 so no generation loss
is stacked on top of the previous encode:

```bash
# pass 1 — measure only, nothing written
ffmpeg -hide_banner -nostats -i INPUT.mp3 -map 0:a:0 -vn \
  -af "highpass=f=70,loudnorm=I=-18:TP=-2:LRA=11:print_format=json" -f null -
# pass 2 — encode once, gain applied linearly using the measured values
ffmpeg -y -v error -i INPUT.mp3 -map 0:a:0 -vn \
  -af "highpass=f=70,loudnorm=I=-18:TP=-2:LRA=11:measured_I=<input_i>:measured_TP=<input_tp>:measured_LRA=<input_lra>:measured_thresh=<input_thresh>:offset=<target_offset>:linear=true" \
  -ar 22050 -ac 1 -c:a libvorbis -b:a 24k OUTPUT.ogg
```

**Size.** 34 files, **25 440 157 B = 24.26 MiB** (9 673.8 s ≈ 161.2 min of audio, ≈ 21 kbit/s
average). The previous `-q:a 4` encode of 35 files was 44 978 050 B = 42.89 MiB, so the set is
**19 537 893 B (43.4 %) smaller** and `res/raw` goes from 46.89 MiB to **28.25 MiB** (53 files,
29 629 608 B). Measured APK after a `clean` build: debug 38 510 481 B (36.73 MiB), release
31 900 057 B (30.42 MiB); in both all 53 `.ogg` entries are stored uncompressed
(`compressed == stored`), which `AdhanPlayer`'s `openRawResourceFd` path requires.

**Loudness.** Every shipped track was re-measured with `ebur128` rather than trusting loudnorm's own
report. 33 of the 34 landed between −17.8 and −19.0 LUFS. One did not: `azan_sib_03` measured
−27.3 LUFS, 9 dB below the rest, because its stereo channels partially cancel when folded to mono
(left −12.3 LUFS, right −12.4 LUFS, stereo sum −9.4 LUFS, mono fold −18.9 LUFS). Loudnorm measured
the stereo sum, decided the file was already loud, and attenuated it by 8.6 dB — a level a phone's
single speaker would reveal. It was re-encoded with the mono fold placed **before** loudnorm
(`aformat=sample_rates=22050:channel_layouts=mono` ahead of the filter) and now measures −17.9 LUFS.
Final range −17.8 … −19.0 LUFS, mean −18.0, sample peaks −0.3 … −14.0 dBFS.

### 1.8 Build compatibility notes



* File names are `adhan.ogg` / `chime.ogg` / `beep.ogg`, so AAPT emits exactly
  `R.raw.adhan`, `R.raw.chime`, `R.raw.beep` as used by
  `SoundResolver.bundledResId`. Lowercase a-z only, no digits or underscores.
* Ogg/Vorbis in `res/raw` is decoded by `MediaPlayer` on every supported API
  level, and `.ogg` is in AAPT2's default **do-not-compress** extension list.
  That matters: `AdhanPlayer.buildPlayer` uses
  `resources.openRawResourceFd(...)` + `setDataSource(fd, startOffset, length)`,
  which only works for uncompressed raw resources. Do not add a `noCompress`
  override that excludes `.ogg`.

---

## 2. Bundled gazetteer — `app/src/main/assets/cities.csv`

**Dataset:** GeoNames gazetteer extract, *cities15000* ("all cities with a
population > 15000 or capitals").
**Licence:** Creative Commons Attribution 4.0 — verified from the dataset itself,
`https://download.geonames.org/export/dump/readme.txt` lines 6-7:
"This work is licensed under a Creative Commons Attribution 4.0 License, see
https://creativecommons.org/licenses/by/4.0/". The same statement is served at
`https://download.geonames.org/export/dump/`. **Attribution required** — see §3.

**Downloads (all HTTP 200, fetched in this build):**

| file | URL | bytes | served Last-Modified |
|---|---|---|---|
| `cities15000.zip` | `https://download.geonames.org/export/dump/cities15000.zip` | 3 359 451 | Wed, 23 Sep 2026 01:52:12 GMT (ETag `"3342db-65c1cbb5cc721"`) |
| `cities15000.txt` (inside the zip) | — | 8 533 919 (34 148 tab-separated records) | — |
| `countryInfo.txt` | `https://download.geonames.org/export/dump/countryInfo.txt` | 31 678 | — |
| `timeZones.txt` | `https://download.geonames.org/export/dump/timeZones.txt` | 13 896 | — |

`countryCodes.txt`, referenced in the brief, **does not exist** (404);
`countryInfo.txt` column 5 ("Country") is the English country name actually used.

**Column-layout correction.** The brief said field 1 = name, 3 = lat, 4 = lon,
8 = country code, 14 = timezone, 16 = population. That is not what the downloaded
file contains. Verified against the file header documented in `readme.txt`
("main 'geoname' table"), 0-based:
`0 geonameid, 1 name, 2 asciiname, 3 alternatenames, 4 latitude, 5 longitude,
6 feature class, 7 feature code, 8 country code, 9 cc2, 10 admin1, 11 admin2,
12 admin3, 13 admin4, 14 population, 15 elevation, 16 gtopo30, 17 timezone,
18 modification date`. Spot-checked against the `Shanghai` record (population
24 874 500 at index 14, `Asia/Shanghai` at index 17). The script below uses these
real indices.

**Processing.** Exact retrieval and unzip:

```bash
curl -sSL "https://download.geonames.org/export/dump/cities15000.zip" -o cities15000.zip
unzip -o cities15000.zip cities15000.txt
curl -sSL "https://download.geonames.org/export/dump/countryInfo.txt" -o countryInfo.txt
curl -sSL "https://download.geonames.org/export/dump/timeZones.txt"   -o timeZones.txt
GEOSRC=/path/to/above python3 build_cities.py app/src/main/assets/cities.csv
```

where `build_cities.py` is verbatim:

```python
#!/usr/bin/env python3
import os, re, sys
from pathlib import Path

SRC = Path(os.environ.get("GEOSRC", "."))
OUT = Path(sys.argv[1])

# IANA zone ids published by GeoNames itself - used to validate column 17.
TZ_OK = set()
for line in (SRC / "timeZones.txt").read_text(encoding="utf-8").splitlines()[1:]:
    f = line.split("\t")
    if len(f) >= 2:
        TZ_OK.add(f[1].strip())

CC2NAME = {}
for line in (SRC / "countryInfo.txt").read_text(encoding="utf-8", errors="replace").splitlines():
    if line.startswith("#") or not line.strip():
        continue
    f = line.split("\t")
    if len(f) >= 5 and f[0].strip():
        CC2NAME[f[0].strip()] = f[4].strip()

BAD = re.compile(r"[^A-Za-z0-9 .'\-()/]")


def clean(s):
    """ASCII-safe, separator-safe display name (no commas, quotes or tabs)."""
    s = s.replace(",", " ").replace('"', " ").replace("\t", " ")
    s = BAD.sub("", s)
    return re.sub(r"\s+", " ", s).strip(" .-()/").strip()


rows, stats = [], dict.fromkeys(
    ("total", "short", "nontz", "badcoord", "noname", "nocountry",
     "ele_fallback", "ele_sentinel"), 0)

for line in (SRC / "cities15000.txt").read_text(encoding="utf-8").splitlines():
    stats["total"] += 1
    f = line.split("\t")
    if len(f) < 19:
        stats["short"] += 1; continue
    tz = f[17].strip()
    if tz not in TZ_OK:
        stats["nontz"] += 1; continue
    try:
        lat, lon = round(float(f[4]), 4), round(float(f[5]), 4)
    except ValueError:
        stats["badcoord"] += 1; continue
    if not (-90.0 <= lat <= 90.0 and -180.0 <= lon <= 180.0):
        stats["badcoord"] += 1; continue
    try:
        pop = int(f[14])
    except ValueError:
        pop = 0
    # column 15 (measured elevation) is empty for ~87% of cities15000 rows;
    # fall back to column 16 (gtopo30 = SRTM 30 m digital elevation model).
    ele_src = f[15].strip() or f[16].strip()
    if not f[15].strip():
        stats["ele_fallback"] += 1
    try:
        ele = int(round(float(ele_src)))
    except ValueError:
        ele = 0
    if ele == -9999:                      # GeoNames SRTM "no data" sentinel
        ele = 0; stats["ele_sentinel"] += 1
    cc = f[8].strip()
    country = clean(CC2NAME.get(cc, ""))
    name = clean(f[2] or f[1])
    if not name:
        stats["noname"] += 1; continue
    if not country:
        stats["nocountry"] += 1
    rows.append((pop, name.lower(), name, country, cc, lat, lon, ele, tz))

# population descending, name/country as a stable tie-break -> reproducible order
rows.sort(key=lambda r: (-r[0], r[1], r[4]))

OUT.parent.mkdir(parents=True, exist_ok=True)
with OUT.open("w", encoding="utf-8", newline="\n") as fh:
    fh.write("name,country,countryCode,latitude,longitude,elevation,timezoneId\n")
    for _, _, n, c, cc, lat, lon, ele, tz in rows:
        fh.write("%s,%s,%s,%.4f,%.4f,%d,%s\n" % (n, c, cc, lat, lon, ele, tz))
```

Run output:

```
input lines            : 34148     dropped short row      : 0
dropped unknown zone   : 0         dropped bad coords     : 0
dropped unusable name  : 0         rows without country   : 0
elevation from gtopo30 : 29656     elevation -9999 -> 0   : 56
data rows written      : 34148     distinct countries     : 244
distinct timezones     : 356       top-60 have a cc       : True
bytes                  : 1935452
```

**Result: 34 148 data rows + 1 header = 34 149 lines, 1 935 452 bytes (1.85 MB).**
Nothing from `cities15000.txt` was discarded — the dump's whole coverage
(population > 15 000, plus every national and provincial capital) is in the file,
which is why the curated-fallback list was not needed. Sorted by population
descending. First 5 lines:

```
name,country,countryCode,latitude,longitude,elevation,timezoneId
Shanghai,China,CN,31.2222,121.4581,12,Asia/Shanghai
Chongqing,China,CN,29.5603,106.5577,289,Asia/Shanghai
Chengdu,China,CN,30.6667,104.0667,499,Asia/Shanghai
Beijing,China,CN,39.9075,116.3972,49,Asia/Shanghai
```

The first 60 rows are what `CityRepository.popular` returns: Shanghai, Chongqing,
Chengdu, Beijing, Guangzhou, Shenzhen, Kinshasa, Istanbul, Lagos, Ho Chi Minh
City, Tianjin, Wuhan, Lahore, Xi'an, Mumbai, Sao Paulo, Mexico City, … — i.e.
world's-most-populous, not a curated "Muslim-world first" list. Every one of the
60 has a non-empty `countryCode`, so none is filtered out by `popular`.

**Validation performed:**

* Re-implemented `CityRepository.readAsset` (`split(',', limit = 7)`, ≥ 6 parts,
  `toDouble()` on columns 4-6): **34 148 rows parsed, 0 skipped, 0 empty
  `timezoneId`.**
* `awk -F, '{print NF}'` ⇒ every one of the 34 149 lines has exactly 7 fields;
  the file is pure ASCII, LF-only, no BOM, no `"` and no tab, so **no field can
  contain a comma**.
* All 356 distinct zone ids matched against `java.util.TimeZone.getAvailableIDs()`
  from a real JDK (632 ids): **0 unknown**, so `timezoneOf()` will never silently
  degrade to GMT. Spot coordinates checked: Tehran 35.6944/51.4215 1178 m
  `Asia/Tehran`, Cairo 30.0626/31.2497 23 m `Africa/Cairo`, Istanbul
  41.0138/28.9497 39 m `Europe/Istanbul`, Jakarta -6.2146/106.8451 16 m
  `Asia/Jakarta`.
* Coverage spot-check per requested country (capitals + provincial capitals):
  Iran 428 rows, Turkey 432, Pakistan 372, India 3 779, Indonesia 448, Egypt 241,
  Morocco 180, Iraq 105, Saudi Arabia 98, Algeria 295, Tunisia 130, Nigeria 270,
  Bangladesh 137, Malaysia 355, UK 866, France 692, Germany 1140, USA 3 408,
  Canada 510, Australia 313, Russia 1108, Kazakhstan 84, Uzbekistan 112, Georgia
  17, Armenia 29, Azerbaijan 65, UAE 63, Qatar 26, Kuwait 18, Bahrain 8, Oman 28,
  Jordan 34 — 244 distinct country codes in total.

**Known limitations of the source data (not introduced by this pipeline):**

1. `name` is GeoNames `asciiname` (the brief's allowed option), so English
   exonyms are absent: *Makkah* not "Mecca", *Koeln* not "Cologne", *Fes* not
   "Fez", *Hamadan*, *Basrah*, *Sulaymaniyah*, *Madinah*, *New York City*. The
   English forms live in GeoNames `alternateNamesV2.zip`, which is 204 799 221
   bytes — far too heavy to justify as a one-off build input. If "Mecca" must be
   findable, the fix is a small alias table in Kotlin or a follow-up that joins
   the EN-tagged alternate names.
2. ~87 % of `cities15000` rows have an empty measured elevation, so the column
   falls back to GeoNames' SRTM-30 m `gtopo30` DEM value (56 rows had the `-9999`
   "no data" sentinel, mapped to 0). Elevation only shifts sunrise/sunset by a
   few tens of seconds, so this is well within the app's tolerance.
3. 1 106 rows share a `(name, countryCode)` pair with another row (median
   pairwise distance 884 km — mostly Argentina and Angola: several distinct
   "San Pedro", "San Lorenzo", …). They are **kept** rather than deduplicated so
   that no town becomes unselectable; `byName()` returns the most populous match
   because the file is population-sorted.

---

## 3. Required third-party notice (keep verbatim in any distribution)

GeoNames (CC-BY 4.0) — `cities.csv` is derived from the GeoNames gazetteer:

> GeoNames geographical database (https://www.geonames.org), license:
> Creative Commons Attribution 4.0 (https://creativecommons.org/licenses/by/4.0/).
> Data provided "as is" without warranty or any representation of accuracy,
> timeliness or completeness.

The Adhan recording carries a Public Domain Mark, so no attribution is legally
required; it is credited here anyway for goodwill — archive.org item
`adhan.notifications` ("Adhan Notifications for Prayer Times"), reading by
Nasser Al-Qatami, uploaded to the Internet Archive by `abd.al.rahman@hushmail.com`
into the `folksoundomy` collection. `chime.ogg` and `beep.ogg` are original
syntheses of this project with no third-party input.

---

## 3b. Bundled Persian fonts (SIL Open Font License 1.1)

`app/src/main/res/font/` ships five Persian families so the user can change the app typeface
without Android's own Persian set (which on API 29 often falls back to a Latin-first font with
poor Persian shaping):

| file | family | upstream |
| --- | --- | --- |
| `vazir.ttf` | Vazirmatn Regular | https://github.com/rastikerdar/vazirmatn |
| `sahel.ttf` | Sahel | https://github.com/rastikerdar/sahel-font |
| `shabnam.ttf` | Shabnam | https://github.com/rastikerdar/shabnam-font |
| `samim.ttf` | Samim | https://github.com/rastikerdar/samim-font |
| `gandom.ttf` | Gandom | https://github.com/rastikerdar/gandom-font |

All five are by Saber Rastikerdar and released under the SIL Open Font License, Version 1.1.
The unmodified files live only in `app/src/main/res/font/` — copying them a second time under
`docs/` would double the repository size for no gain. Their licence texts are kept in
`docs/fonts-src/OFL-*.txt`.
Each file was checked before bundling: the Persian/Arabic letter set, the Persian digits ۰–۹,
U+200C and U+0654 all have glyphs, and the font carries GSUB and GPOS tables so Persian joining
and mark positioning work.

Required notice for the OFL families (keep verbatim in any distribution):

> Copyright (c) 2015–2016, Saber Rastikerdar (saber.rastikerdar@gmail.com).
> Copyright 2015 The Vazirmatn Project Authors.
> This Font Software is licensed under the SIL Open Font License, Version 1.1.
> This license is available with a FAQ at: https://scripts.sil.org/OFL

*Record generated during the asset build for Android 10 (Go edition).*
