**Superseded 2026-12-03.** The recordings this document discusses were supplied by the app
owner, who states that he holds the rights to them and intends commercial distribution. The
licensing concerns raised below therefore do not apply, and the numbered/Sibseiah sets are no
longer shipped. See `ASSETS.md` §1.6.

# More muezzins — contract

Task: let the user pick from several real adhan recordings instead of a single bundled one.

Measured 2026-11-18. Every number below was produced by a command that ran; nothing is estimated.

## 1. Why the named Iranian muezzins are not in this delivery

The user asked for Moazzenzadeh Ardabili and other Iranian muezzins. They are **not** bundled,
and that is a licensing decision, not an oversight:

| search | where | result |
|---|---|---|
| `moazzenzadeh` | archive.org advancedsearch | 4 hits, none an adhan, none with a licence field |
| `HajSalimMoazzenzadehArdabili…` | archive.org metadata | item exists; the two mp3/ogg files are **a «زینب» demo recording, not the adhan**, and the item declares **no** `licenseurl` |
| `Azan Qeshm`, `Beautiful Azan From Iran` | archive.org metadata | no `licenseurl` at all — uploader retained all rights |
| `adhan AND tehran`, `اذان AND ایران` | archive.org | 0 results |
| `moazzenzadeh` / `مؤذن زاده` | Wikimedia Commons | no audio, only photographs of him |
| `adhan` with a CC0/PD/by filter | Commons | six files, none Iranian (see §2 for the three usable ones) |

A recording of a named living-or-recent muezzin is that person's performance and is normally
rights-managed. Bundling one without a licence would put the repository and the Play listing at
risk. If the user supplies a file he owns, it can be added in a later pass with no code change
(the sound list is data).

## 2. What was added, and under which licence

All four are free for commercial reuse. Source and evidence are in `ASSETS.md` §1.2; the hashes
there are of the files now in `res/raw/`.

| file | muezzin / place | licence | source |
|---|---|---|---|
| `azan_qatar.ogg` | Adhan from Doha, Qatar — Fajr | CC Public Domain Mark 1.0 | archive.org `adhan.recordings.from.doha.qatar` |
| `azan_fouad.ogg` | Fouad Adan | CC Public Domain Mark 1.0 | archive.org `AdanAlfajrFouadAdan` |
| `azan_suraihi.ogg` | Abdulmajid al-Suraihi | CC Public Domain Mark 1.0 | archive.org `abdulmajid-al-suraihi-hayya-ala-salah-adhan-clip` |
| `azan_harak.ogg` | Abdulnasser Harak — Egypt | CC Public Domain Mark 1.0 | archive.org `adhan-from-egypt-abdulnasser-harak` |

Deliberately excluded: `Azan.ogg` and `Adhan wiki.oga` on Commons are CC BY-SA, which would put a
share-alike obligation on the whole APK; `Call to prayer by Sabah Fakhry.mp3` is marked Public
domain but its Commons page gives no provenance line, so it cannot be relied on.

## 3. The audio, as shipped

| file | duration | size | mean volume |
|---|---|---|---|
| `azan_qatar.ogg` | 70.0 s | 205 289 B | -18.9 dB |
| `azan_fouad.ogg` | 64.3 s | 152 217 B | -19.2 dB |
| `azan_suraihi.ogg` | 94.0 s | 298 298 B | -19.4 dB |
| `azan_harak.ogg` | 66.5 s | 174 878 B | -18.3 dB |

Total **830 682 B ≈ 0.79 MiB**, inside the one-megabyte budget the user chose. All four are mono
22.05 kHz Vorbis at 24–26 kbit/s, loudness-normalised to -18 LUFS with a -2 dBTP ceiling so no clip
is 8 dB louder than its neighbour (the raw sources differed by exactly that much).

Every cut lands on a detected pause, not mid-phrase: the ends were taken from
`silencedetect=noise=-35dB:d=0.5` output (Fouad 64.3 s, Harak 66.5 s after a 1.6 s lead-in trim),
and the tail is a 1.5–2.0 s fade so the clip never ends on a chopped syllable.

Nothing was resampled up; the originals were already 22.05 kHz mono.

## 4. Code shape — do not fight it

`SoundSpec` already models a bundled sound as `bundled:<asset>`; the picker already lists
`SoundSpec.bundledOptions`. Adding a muezzin is therefore **data plus one table entry plus one
string**, not a new code path:

1. `SoundSpec.kt` — a `BUNDLED_AZAN_*` constant per file, added to `bundledOptions`, and one row in
   `SoundResolver.bundledResId`'s `mapOf("azan_qatar" to R.raw.azan_qatar, …)`.
2. `SettingsActivity.soundName` — one `when` branch per constant.
3. `strings.xml` + `values-fa/strings.xml` — a display name per muezzin, translated in both files.

Requirements that are easy to break:

- The names shown to the user must say **whose voice** it is. «اذان دوحه» is not enough for a user
  choosing between four Arabic recordings; write «اذان فجر — دوحه (قطر)» and the muezzin's name
  where it is known.
- `SoundSpec.decode` must keep returning a valid spec for every stored value. A user who picked
  `bundled:adhan` before this change must still get Najat Qatami after it; do not rename or remove
  `adhan.ogg`.
- The default stays `BUNDLED_ADHAN`. Do not switch the default sound of an installed app.
- `Notifier.CHANNEL_RINGING` uses `BUNDLED_ADHAN` for its channel sound, and an Android channel's
  sound is fixed at creation. Do not point the channel at a new file: on an upgrade the channel
  would keep the old sound while the code says otherwise, and the only repair is deleting the
  channel, which throws away the user's mute choice.
- `AdhanPlayer` falls back to `BUNDLED_ADHAN` when a selected file cannot be opened. Keep that
  behaviour; a new file must never become the fallback.
- No new permission, no download at runtime, no streaming: the APK carries the audio.

## 5. The guard

`app/src/test/kotlin/com/azangoo/adhan/ui/BundledSoundTest.kt` must fail if:

- a constant in `bundledOptions` has no `R.raw` row in `bundledResId`, or the row points at an
  asset name that does not exist in `res/raw`;
- a file exists in `res/raw` starting with `azan_` but is not offered in the picker;
- a name pushed into `bundledOptions` has no string in **either** `values/strings.xml` or
  `values-fa/strings.xml`.

Prove it red once by deleting a `bundledResId` row, then restore.
