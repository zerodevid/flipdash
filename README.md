# FlipDash

Dashboard always-on untuk **cover screen Samsung Galaxy Z Flip 3** — menyulap HP yang layar utamanya
rusak menjadi monitor kecil 1,9" yang menyala terus: sensor HP, kondisi server, harga token, cuaca,
sampai notifikasi masuk.

Semuanya diatur dari browser di komputer lain; layar kecilnya sendiri tidak perlu dipakai menata apa pun.

```
┌─────────────────────────────────────────────────────┐
│ SISTEM                          ▪▫▫   20:24    74%  │
│ ┌──────────┐ ┌──────────┐ ┌──────────┐              │
│ │  20:24   │ │   CPU    │ │  BATRE   │   512 × 260  │
│ │ Min, 9 A │ │   ◜32◝   │ │   ◜74◝   │   piksel     │
│ ├──────────┤ ├──────────┤ ├──────────┤              │
│ │ RAM 72%  │ │ DOWNLOAD │ │ SUHU CPU │              │
│ │ ▓▓▓▓▓░░  │ │  36k  ╱╲ │ │  62.4°C  │              │
│ └──────────┘ └──────────┘ └──────────┘              │
└─────────────────────────────────────────────────────┘
```

---

## Daftar isi

[Kenapa ada](#kenapa-ada) · [Contoh pemakaian](#contoh-pemakaian) · [Cara kerjanya](#cara-kerjanya) ·
[Persyaratan](#persyaratan) · [Pasang dari nol](#pasang-dari-nol) · [Halaman setting](#halaman-setting) ·
[Konsep](#konsep-sumber--widget--halaman) · [Sumber data](#referensi-sumber-data) ·
[Widget](#referensi-widget) · [Tema](#tema-gaya--palet) · [Chart token](#chart-token--pasar) ·
[ntfy.sh](#notifikasi-ntfysh) · [Mode layar](#mode-layar--rotasi) ·
[Keluar & berbagi layar](#keluar--berbagi-layar-dengan-samsprung) · [Monitor server lain](#monitor-server-lain) ·
[Perilaku penting](#perilaku-yang-perlu-diketahui) · [Skrip `fd`](#skrip-fd) · [Endpoint](#endpoint-http) ·
[Struktur kode](#struktur-kode) · [Pengembangan](#pengembangan) · [Catatan HP ini](#catatan-operasional-hp-ini) ·
[Keamanan](#keamanan) · [Lisensi](#lisensi)

---

## Kenapa ada

Layar utama Z Flip 3 ini rusak; yang tersisa cuma cover screen 1,9". HP-nya sendiri masih sehat —
Snapdragon 888, di-root, dan sudah dipakai sebagai server kecil (AdGuard Home, Uptime Kuma, Tailscale
exit node). Daripada jadi barang mati, layar kecil itu dijadikan **monitor yang menyala terus**.

Tiga konsekuensi yang menentukan seluruh desainnya:

- **Tanpa dependency.** `Canvas` + `org.json` + `HttpURLConnection` saja — tanpa AndroidX/Compose.
  APK ±2,9 MB dan prosesnya ringan, karena harus hidup 24 jam.
- **Semua pengaturan lewat jaringan.** Layar 1,9" tidak mungkin dipakai menyusun tata letak, jadi
  HP melayani sendiri halaman setting lengkap di port 8099.
- **Layar itu satu-satunya.** Hal penting (keluar dari dashboard, ganti halaman, refresh) tetap harus
  bisa dilakukan lewat sentuhan di layar kecil.

## Contoh pemakaian

| Kebutuhan | Caranya |
|---|---|
| Monitor server di rumah | Sumber `shell`/`http` ke node_exporter — lihat [Monitor server lain](#monitor-server-lain) |
| Jam + cuaca + suhu ruangan | Widget `clock` + sumber Open-Meteo + sensor `light`/`pressure` |
| Papan harga kripto & saham | [Chart token](#chart-token--pasar): Binance, Indodax (IDR), Bitget, Bybit, OKX, Yahoo |
| Status layanan up/down | Sumber `http` format `prom` ke Uptime Kuma + widget `status` |
| Papan notifikasi | [ntfy.sh](#notifikasi-ntfysh) — pesan masuk berbunyi dan menimpa layar |
| Kesehatan HP itu sendiri | Metrik bawaan: baterai, CPU, RAM, jaringan, penyimpanan, Wi-Fi, suhu SoC |
| Apa pun yang punya API | Sumber `http` + path JSON, atau `shell` untuk yang butuh olahan |

## Cara kerjanya

```
┌── HP (Galaxy Z Flip 3) ──────────────────────────────────┐
│                                                           │
│  DashService ── Engine ── sumber data ──► Store           │
│  (foreground)     │       (http/shell/                    │
│   wakelock        │        device/sensor)                 │
│   watchdog        ▼                                       │
│      │       DashActivity ── DashView ──► cover screen    │
│      │        (display 1)     (Canvas)                    │
│      │                                                    │
│  ConfigServer :8099 ◄────────── browser di komputer lain  │
│   (halaman setting + API)                                 │
└───────────────────────────────────────────────────────────┘
```

Satu file JSON jadi sumber kebenaran. Halaman setting hanya menulis file itu; HP memantau perubahannya
dan menggambar ulang tanpa restart.

## Persyaratan

**Di HP**

- Galaxy Z Flip 3 (atau perangkat lipat lain yang cover screen-nya display 1)
- Android 12+ (`minSdk 31`); diuji di Android 15 / One UI 7
- **Root (Magisk)** — dipakai untuk menaruh aplikasi di display 1, mengganti mode layar, dan membaca
  beberapa berkas sysfs. Tanpa root, dashboard tidak bisa mengklaim cover screen.
- adb aktif (USB atau nirkabel)

**Di komputer**

- JDK 17
- Android SDK (`compileSdk 35`, build-tools 35)
- Gradle 8.14.5 · AGP 8.13.2 · Kotlin 2.2.0 — dipanggil lewat wrapper, terunduh otomatis

## Pasang dari nol

```bash
git clone <repo> flipdash && cd flipdash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties     # sesuaikan
cp .fdrc.example .fdrc                     # isi serial adb & IP HP, atau biarkan kosong
./fd deploy                                # build + install + jalankan di cover screen
./fd ui                                    # buka halaman setting di browser
```

`.fdrc` menyimpan setelan mesin sendiri dan tidak ikut masuk git. Boleh dikosongkan: kalau
`FLIPDASH_SERIAL` kosong, skrip memakai satu-satunya perangkat adb yang tersambung, dan kalau
`FLIPDASH_HOST` kosong, IP HP ditanyakan langsung ke HP-nya. Isi keduanya kalau ada beberapa perangkat
tersambung atau HP diakses lewat VPN/tailnet. Nilai yang sama juga bisa dilempar sebagai environment
variable biasa.

`./fd deploy` melakukan empat hal, tiga di antaranya penting dan mudah terlewat kalau dipasang manual:

1. `./gradlew :app:assembleDebug`
2. `adb install -r -g --user 0` — **`--user 0` wajib.** Tanpa itu APK ikut terpasang di user *Dual App*
   (95) milik Samsung, dan salinan keduanya diam-diam ikut mengambil data serta memegang wakelock.
   Skripnya juga menjalankan `pm uninstall --user 95` untuk berjaga.
3. Pre-grant root di `magisk.db` (`policy=2, logging=0`) — **tanpa ini dialog izin Magisk muncul di layar
   utama yang rusak** dan `su` menggantung selamanya. `logging=0` karena helper pencatat log Magisk di
   ROM ini crash tiap kali `su` dipanggil.
4. `dumpsys deviceidle whitelist +id.zero.flipdash` supaya tidak dibunuh doze.

**Autostart.** `"startOnBoot": true` memakai `BOOT_COMPLETED`, yang baru dikirim Android **setelah HP
dibuka kuncinya** — aplikasi ini bukan `directBootAware` dan penyimpanannya masih terenkripsi sebelum
itu. Kalau HP-mu punya auto-unlock, itu sudah cukup; kalau tidak, `./fd autostart install` memasang skrip
Magisk `service.d` sebagai cadangan yang menunggu `RUNNING_UNLOCKED`.

**Pintasan.** Di macOS, berkas `.webloc` berisi URL halaman setting bisa ditaruh di Desktop supaya
tinggal dobel-klik.

## Halaman setting

Dilayani HP di `http://<ip-hp>:8099/` — bisa dibuka dari komputer, tablet, atau HP lain di jaringan yang
sama.

| Menu | Isinya |
|---|---|
| **Layar** | Pratinjau 512×260 yang menggambar persis seperti HP. Klik kotak → atur widget itu; kotak putus-putus → tambah; seret → tukar posisi |
| **Katalog** | Semua sensor & metrik yang **benar-benar terdeteksi di HP**, lengkap dengan nilainya saat itu, plus preset layanan siap pasang |
| **Chart token** | Cari token/saham di 6 bursa, cek dulu, lalu pasang |
| **Notifikasi** | Langganan ntfy.sh: daftar topic, suara, getar, durasi popup |
| **Sumber data** | Daftar seluruh sumber: lampu status, nilai terakhir, interval, tombol Ubah/Hapus/Coba lagi |
| **Umum** | Mode layar HP, rotasi, terang layar, ukuran teks, jadwal malam, tema, sistem |
| **JSON** | Mode ahli — semua tab lain sebenarnya menulis file ini |

Tampilannya memakai sistem desain **dark console, data-dense**: latar slate-950 dengan permukaan berlapis,
aksen biru untuk aksi dan kuning/hijau/merah khusus status, tipografi **Fira Sans + Fira Code** yang
dibundel di APK (±64 KB) dan dilayani dari HP lewat `/fonts/` — jadi halaman ini tetap utuh tanpa
internet. Ikon memakai SVG, bukan emoji.

**Pintasan.** `⌘K` / `Ctrl+K` membuka **pencarian & perintah**: satu kotak untuk melompat ke tab mana pun,
halaman, widget, sumber data, atau menjalankan perintah (ganti mode layar, rotasi, refresh, keluar, lihat
log). `⌘S` simpan · `⌘Z` urungkan · `Esc` tutup dialog.

Perubahan **terkirim otomatis** (±1 detik); bisa dimatikan lewat centang "kirim otomatis".

**Menghapus bisa diurungkan.** Menghapus widget, halaman, atau sumber tidak memunculkan kotak konfirmasi
— hasilnya langsung terjadi lalu muncul toast dengan tombol **Urungkan** selama 7 detik.

**Kalau ada sumber gagal**, lencana merah muncul di kanan atas; klik untuk melompat ke tab Sumber data,
tempat tiap baris error punya tombol **Coba lagi**. Log aplikasi ada di **Umum → Lihat log**.

**Pengaman tabrakan.** Tiap tab memegang versi config (mtime file) dan mengirimkannya saat menyimpan.
Kalau file di HP sudah berubah dari tempat lain, server menjawab **409** dan halaman menanyakan mau ambil
dari HP atau menimpa — supaya tab lama yang masih terbuka tidak diam-diam mengembalikan config usang.
Kalau APK di HP diperbarui sementara halaman terbuka, muncul banner "halaman ini versi lama".

## Konsep: sumber → widget → halaman

```jsonc
{
  "sources": {                       // dari mana angkanya diambil
    "batt": { "type": "device", "metric": "battery", "intervalSec": 10 }
  },
  "pages": [                         // halaman berputar otomatis
    { "name": "sistem", "cols": 3, "rows": 2,
      "widgets": [                   // bagaimana angkanya digambar
        { "type": "gauge", "title": "batre", "source": "batt", "path": "level", "unit": "%" }
      ] }
  ]
}
```

Config ada di `/sdcard/Android/data/id.zero.flipdash/files/config.json` dan hot-reload begitu berubah.
Baris yang diawali `//` boleh dipakai sebagai komentar.

Pengaturan tingkat atas:

```jsonc
{
  "brightness": 0.35,            // 0..1
  "pageIntervalSec": 15,         // 0 = jangan berputar otomatis
  "textScale": 1.15,             // 0,7–2,0 — ukuran teks kecil
  "rotate": 0,                   // 0/90/180/270
  "burnInShiftSec": 90,
  "cornerRadius": 16,            // kosongkan = deteksi otomatis
  "cornerClip": true,
  "schedule": { "from": "05:30", "to": "23:59", "mode": "dim" },   // dim | off
  "reclaim": true, "reclaimSec": 4,
  "staleFactor": 1,
  "style": "modern", "palette": "midnight",
  "configPort": 8099, "configToken": "",
  "startOnBoot": true
}
```

## Referensi sumber data

| type | Field | Hasil |
|---|---|---|
| `device` | `metric` | objek angka dari HP itu sendiri |
| `sensor` | `sensor` | `{value, x, y, z, magnitude}` |
| `http` | `url`, `method`, `headers`, `basicAuth`, `body`, `format`, `regex`, `timeoutSec` | JSON / teks |
| `shell` | `cmd`, `root`, `format`, `timeoutSec` | stdout yang diparse |
| `static` | `value` | apa adanya |

Semua sumber punya `intervalSec` dan `disabled`.

**`device.metric`** — `battery` · `cpu` · `mem` · `net` · `storage` · `uptime` · `wifi` · `thermal`

**`sensor.sensor`** — `light` · `proximity` · `pressure` · `humidity` · `ambient_temp` · `accelerometer` ·
`gyroscope` · `magnetic` · `rotation` · `step_counter`. Tab Katalog hanya menampilkan yang benar-benar
ada di perangkat, lengkap dengan pembacaan saat itu.

**`format`** — `json` (bawaan http) · `prom` (Prometheus: `/metrics` Uptime Kuma, node_exporter, AdGuard) ·
`text` (bawaan shell) · `number` · `lines` · `kv`.

`prom` menghasilkan `{ "nama_metrik": [ { "<label>": "…", "value": 1.0 }, … ] }` — pas untuk widget
`status`.

**URL berwaktu.** URL boleh memuat `{now}`, `{now_ms}`, `{now-48h}` (satuan `s`/`m`/`h`/`d`) yang diisi
saat pengambilan data — dibutuhkan API seperti Indodax yang minta rentang waktu.

**Menemukan path.** Kolom "Data yang ditampilkan" membuka pemilih dengan pencarian, dikelompokkan per
sumber, lengkap dengan nilai saat itu. Semua path juga bisa dilihat lewat `./fd state`.

> Bentuk data `thermal`: pembacaan mentah tiap zona ada di bawah `zones` (`therm.zones.cpu-0-0-usr`);
> akarnya cuma `tempC` (rata-rata), `maxC`, `zoneCount` — kalau tidak, satu sumber ini saja menyumbang
> ~76 baris ke daftar path.

## Referensi widget

`value` · `gauge` · `bar` · `spark` · `chart` · `candle` · `ntfy` · `status` · `list` · `text` · `clock` · `blank`

```jsonc
{ "type": "value", "title": "cpu",
  "source": "cpu", "path": "usage",       // atau "value": "cpu.usage"
  "unit": "%", "decimals": 0,
  "format": "compact|bytes|duration|int",
  "scale": 1, "offset": 0,
  "sub": "ram {mem.usedPct:0}%",           // template: {path:desimal} atau {path|format}
  "showSpark": true,
  "w": 2, "h": 1, "col": 0, "row": 1,      // col/row opsional, bawaannya mengalir otomatis
  "colorRules": [ { "gt": 85, "color": "bad" }, { "color": "accent" } ] }
```

- **`gauge` / `bar`** menambah `min`, `max`.
- **`spark`** menggambar riwayat yang dikumpulkan sejak app hidup (`points`).
- **`chart`** menggambar deret harga dari API: `index` (kolom pada array-of-array), `field` (nama field
  pada array-of-object), `maxPoints`, `reverse`, `showChange`, `timeframe`, `timePath`.
- **`candle`** menggambar lilin OHLC: `ohlc` (bawaan `[1,2,3,4]`), `maxPoints`, `reverse`. Dua bentuk data
  ditangani otomatis — array-of-array (klines) dan objek berisi empat array sejajar (Yahoo). Pakai `w: 2`.
- **`status`** menambah `nameKey`, `valueKey`, `upWhen`, `cols`, `filterKey`.
- **`list`** memakai `items: [{label, value, unit, decimals, format, colorRules}]`.
- **`ntfy`** menampilkan pesan ntfy terakhir (`lines`).
- **`text`** memakai `text` (boleh menyisipkan `{path}`), `size`, `align`.
- **`clock`** memakai `format` dan `sub` (pola tanggal atau template `{…}`).

Chart dan candle menampilkan **timeframe** di kanan atas (mis. `1j × 40`), diturunkan dari timestamp
datanya sendiri, bukan label yang ditulis manual.

## Tema: gaya + palet

Dua hal terpisah, bebas dicampur — di tab **Umum**:

```jsonc
"style": "modern",                 // modern | pixel | terminal | minimal
"palette": "catppuccin-mocha",
"theme": { "accent": "#FF00AA" }   // opsional, menimpa palet per warna
```

**Gaya** menentukan cara menggambar: `modern` (kotak bergradasi, garis melengkung, titik di ujung),
`pixel` (siku, gauge 18 blok, bar chart retro, font Press Start 2P, anti-aliasing mati),
`terminal` (bingkai sudut, garis pindai CRT, font VT323), `minimal` (datar, paling hemat).

**Palet (12)** memakai nilai resmi tema yang sudah matang: `midnight` · `catppuccin-mocha` ·
`tokyo-night` · `nord` · `dracula` · `gruvbox` · `rose-pine` · `everforest` · `solarized` ·
`phosphor` (CRT hijau) · `amber` (CRT kuning) · `neon`. Daftarnya dilayani HP di `/palettes.json`, jadi
halaman setting dan HP selalu sepakat.

`"textScale"` (0,7–2,0; bawaan 1,15) mengatur semua teks kecil — judul, satuan, baris `list`, teks `sub`.
Angka besar tidak ikut karena ukurannya sudah dipaskan ke selnya. Teks kecil otomatis mengecil kalau
tidak muat, jadi menaikkan skala tidak membuat tulisan bertabrakan.

## Chart token & pasar

Menu **Chart token**: pilih bursa → cari tokennya → klik hasilnya → **Cek dulu** → **Pasang chart**.

| Bursa | Isi | Catatan teknis |
|---|---|---|
| **Binance** | 3.600+ pasangan kripto | klines, kolom 1–4, urut lama→baru |
| **Indodax** | kripto **harga rupiah** | URL berwaktu, field `Open/High/Low/Close` huruf besar |
| **Bitget** | kripto | `data`, urut lama→baru |
| **Bybit** | kripto | `result.list`, **urutan dibalik** |
| **OKX** | kripto | `data`, **urutan dibalik** |
| **Yahoo** | saham, indeks, forex (`BBCA.JK`, `^JKSE`, `USDIDR=X`) | empat array sejajar di `quote.0` |

Semua gratis tanpa API key. Pencariannya menyesuaikan bursa: yang punya daftar simbol disaring lokal
(yang diawali kata kunci didahulukan), sedangkan Yahoo memakai API pencariannya — mengetik `BBCA`
memunculkan `BBCA.JK — Bank Central Asia Tbk · Jakarta`.

**Cek dulu** menarik data sekali lewat HP dan melaporkan jumlah lilin, harga terakhir, dan URL yang
dipakai — salah simbol ketahuan sebelum dipasang. **Cari di semua bursa** menyisir keenam daftar sekaligus
kalau token tidak ketemu di bursa yang sedang dipilih.

Widget chart/candle yang **sudah terpasang** bisa diganti tokennya lewat tombol **Ganti token…** di panel
pengaturan widget; kolom teknis (path, kolom OHLC, urutan data) ikut menyesuaikan bursa barunya.

## Notifikasi ntfy.sh

Berlangganan lewat **koneksi streaming** (bukan polling), jadi pesan muncul seketika.

```jsonc
"ntfy": {
  "enabled": true,
  "server": "https://ntfy.sh",
  "topics": ["flipdash-rahasia-123", "monitoring-rumah"],
  "token": "",                     // opsional, untuk topic terkunci
  "sound": true, "vibrate": true,
  "minPriority": 1,                // bunyi hanya kalau prioritas >= ini
  "popupSec": 20,                  // 0 = jangan tampilkan popup
  "keep": 20
}
```

Saat pesan masuk: HP **berbunyi + bergetar**, lalu **isi pesannya menimpa seluruh layar** selama
`popupSec` detik. Judul dan isi ditaruh **di tengah** dengan huruf sebesar mungkin — dicoba dari ~22 px
lalu mengecil sampai seluruh pesan muat. Warna bingkai mengikuti prioritas: biru (≤3), kuning (4),
merah (5). Tap sekali untuk menutup lebih cepat. Setelah popup hilang, widget `ntfy` menyimpan pesan
terakhir.

Datanya juga tersedia sebagai sumber biasa: `ntfy.last.title`, `ntfy.last.message`, `ntfy.count`,
`ntfy.status`, `ntfy.topics`.

Tiap topic punya baris sendiri dengan lampu status, tombol **Tes**, dan tombol hapus.

```bash
curl -d "Disk hampir penuh" -H "Title: zeroserver" -H "Priority: 4" -H "Tags: warning" \
  https://ntfy.sh/<topic>
```

> **Gotcha:** ntfy.sh membatasi jumlah *kirim* per hari per alamat IP; berlangganan tidak dibatasi.
> Untuk menguji tanpa kuota ada `tools-mockntfy.py` — tiruan protokolnya (`GET /<topic>/json` streaming +
> `POST /<topic>`); arahkan `ntfy.server` ke IP komputermu.

## Mode layar & rotasi

Kartu **Mode layar HP** di tab Umum (butuh root):

| Tombol | Efek | `device_state` |
|---|---|---|
| Belakang saja | layar depan mati, cover hidup | `0` CLOSED |
| Depan saja | layar depan hidup, cover mati | `3` OPENED |
| Keduanya hidup | dua-duanya menyala | `4` CONCURRENT |
| Mode tenda · Setengah terbuka | posisi engsel | `1` · `2` |
| Ikuti engsel | kembali normal | `reset` |
| Nyalakan · Matikan layar | WAKEUP · SLEEP | keyevent 224 · 223 |

**Kenapa mode kadang balik sendiri.** `CONCURRENT` dideklarasikan sistem dengan
`cancel_when_requester_not_on_top=true` — Android membatalkannya karena yang meminta adalah shell, yang
tidak pernah jadi aplikasi teratas. Karena itu watchdog memasang ulang mode pilihan tiap 15 detik kalau
keadaannya tidak sesuai (tercatat di log sebagai "mode layar tergeser").

**Rotasi** (`"rotate"`, tombol 0°/90°/180°/270°) memutar isi dashboard, bukan orientasi Android — jadi
tetap bekerja walau layar terkunci landscape. Pada 90°/270° tata letak dihitung ulang di ruang 260×512
dan koordinat sentuh ikut diputar.

Saat memilih "Depan saja", "Setengah terbuka", atau mematikan layar, watchdog **sengaja berhenti**
melempar dashboard ke cover screen — kalau tidak, keduanya saling rebut tiap 15 detik.

## Keluar & berbagi layar dengan SamSprung

Dashboard normalnya merebut cover screen tiap 15 detik, yang berarti SamSprung dan aplikasi lain tidak
kebagian. **Tahan layar ±1 detik** untuk membuka menu di HP:

- **Keluar** — dashboard menutup dirinya, berhenti merebut layar, lalu menyerahkan cover screen ke
  `com.eightbit.samsprung/.SamSprungOverlay`. Berlaku sampai dipanggil lagi.
- **Jeda 10 menit** — sama, tapi kembali sendiri setelah waktunya habis.
- **Refresh data sekarang** dan **Batal**.

Tombol yang sama ada di kartu Mode layar HP (Keluar · Jeda 10 menit · Jeda 1 jam) dan lewat `⌘K`.
Endpoint: `POST /exit {"minutes": 10}` — `0` berarti sampai dipanggil manual.

**Cara kembali** — ketiganya membatalkan status "dilepas":

1. **Dari HP:** buka FlipDash lewat daftar aplikasi SamSprung. Sebelum keluar, dashboard menampilkan
   pengingat ini selama ~2 detik.
2. **Dari halaman setting:** tombol "Tampilkan di cover screen".
3. **Otomatis**, kalau yang dipilih jeda berwaktu.

Yang **tidak** ikut berhenti: layanan latar, pengambilan data, langganan ntfy, dan halaman setting tetap
jalan — jadi saat kembali datanya sudah terkini.

> Handover hanya berhasil kalau FlipDash benar-benar `finish()` dulu. Memanggil SamSprung selagi FlipDash
> masih di depan cuma menghasilkan "task brought to front" tanpa efek.

## Monitor server lain

Contoh nyata: **zeroserver** (Linux, 12 core, 25 GB RAM) sudah menjalankan **node_exporter** di port 9100,
jadi metriknya bisa diambil tanpa memasang apa pun di sana.

Masalahnya, node_exporter memberi CPU sebagai **penghitung kumulatif**, bukan persentase — satu kali ambil
tidak cukup. `tools-zeroserver.sh` (dipasang di HP sebagai `/data/adb/flipdash/zeroserver.sh`) mengambil
dua kali lalu membagi selisihnya dengan **selisih jam server sendiri**, bukan mengasumsikan jedanya tepat
1 detik — asumsi itu membuat CPU selalu terbaca 0% (jeda sebenarnya 1,2–1,8 detik lewat relay).

Pasang skripnya ke HP, lalu tunjuk sumber `shell` ke sana — alamat node_exporter diberikan sebagai
argumen, jadi skripnya sendiri tidak menyimpan alamat apa pun:

```bash
adb push tools-zeroserver.sh /sdcard/zeroserver.sh
adb shell su -c 'mkdir -p /data/adb/flipdash && cp /sdcard/zeroserver.sh /data/adb/flipdash/ && chmod 755 /data/adb/flipdash/zeroserver.sh'
```

```jsonc
"zero": { "type": "shell", "root": true, "format": "json", "intervalSec": 30,
          "cmd": "sh /data/adb/flipdash/zeroserver.sh http://10.0.0.5:9100/metrics" }
```

Keluarannya: `cpuPct`, `cores`, `load1`, `loadPct`, `ramPct`, `ramUsedGb`, `ramTotalGb`, `diskPct`,
`diskFreeGb`, `uptimeSec`, `suhuC`. Untuk server tambahan, cukup salin baris sumbernya dengan alamat lain.

Kalau servernya mati, `curl` gagal → sumbernya error → semua widget halaman itu bertitik merah dan
meredup, jadi ketahuan tanpa perlu widget "status" terpisah.

## Perilaku yang perlu diketahui

**Data basi.** Angka yang berhenti diperbarui lebih berbahaya daripada angka yang hilang: tampilannya
normal padahal sudah bohong. Kalau sumber tidak berhasil diperbarui selama **3× intervalnya** (minimal
60 detik), widget yang memakainya diredupkan, judulnya kuning, dan muncul titik kuning di pojok — nilai
terakhirnya tetap ditampilkan. Ambangnya digeser lewat `"staleFactor"` (0,5–10). Sumber yang benar-benar
error ditandai titik merah.

**Halaman kosong dilewati** saat berpindah otomatis, supaya cover screen tidak pernah menampilkan layar
hampa satu putaran penuh; di daftar halaman ditandai "kosong".

**Widget yang tidak kebagian kotak tidak digambar sama sekali** — penata letak grid melewatinya diam-diam.
Halaman setting menanganinya otomatis (menambah baris atau membuat halaman baru), tapi kalau menulis
config manual, hitung sendiri `cols × rows` versus jumlah widget.

**Layar membulat.** Panel cover Z Flip 3 bukan kotak sempurna, jadi kanvasnya dipangkas mengikuti bentuk
itu **dan** isinya digeser masuk sejauh `0,293 × radius` — jarak aman agar sebuah persegi tetap utuh di
dalam persegi membulat. Sistem tidak melaporkan radius untuk display 1, jadi dipakai perkiraan 6% sisi
pendek; slider **Lengkungan sudut layar** di tab Umum untuk mencocokkannya dengan mata.

**Anti burn-in.** Latar hitam pekat, brightness rendah, seluruh frame digeser 2 px tiap 90 detik, dan di
luar jam `schedule` layar menjadi jam kecil redup yang berpindah-pindah posisi.

**Kontrol di layar kecil:**

| Aksi | Efek |
|---|---|
| Tap kiri / kanan | halaman sebelumnya / berikutnya |
| Tap tengah | pause / lanjut perputaran otomatis |
| Tahan ±1 detik | buka menu: Keluar · Jeda 10 menit · Refresh · Batal |
| Tap saat ada notifikasi | tutup popup |

## Skrip `fd`

```bash
./fd deploy              # build + install + jalankan di cover screen
./fd build|install|start|stop
./fd ui [tab]            # buka halaman setting (mis. ./fd ui katalog)
./fd shot [berkas]       # screenshot cover screen
./fd cover on|off|fold   # paksa dua layar nyala untuk pengujian
./fd config get|put|reset
./fd state               # semua nilai sumber + path yang bisa dipakai
./fd log                 # 40 baris log terakhir
./fd doctor              # proses, display 1, config server, crash terakhir
./fd autostart install|remove
```

Variabel lingkungan: `FLIPDASH_SERIAL` (serial adb), `FLIPDASH_HOST`, `FLIPDASH_PORT`.

## Endpoint HTTP

| Endpoint | Guna |
|---|---|
| `GET /` | halaman setting |
| `GET/POST /config.json` | baca / tulis config (POST menolak JSON salah dan versi usang) |
| `GET /state.json` | nilai semua sumber + umur data + error + info layar + build id |
| `GET /catalog.json` | sensor terdeteksi (dengan pembacaan live) + metrik HP + status root |
| `GET /palettes.json` | daftar palet & gaya |
| `POST /probe` | jalankan satu definisi sumber sekali (dipakai tombol "Coba dulu") |
| `POST /refresh` · `POST /relaunch` | tarik data sekarang · lempar dashboard ke cover screen |
| `POST /display` | ganti mode layar (`{"mode":"cover"}`); tanpa isi = baca keadaan |
| `POST /exit` | keluar/jeda dashboard (`{"minutes":10}`) |
| `POST /ntfy-test` | kirim pesan percobaan ke topic |
| `GET /log.txt` | 200 baris log terakhir |
| `GET /fonts/…` | font yang dibundel (dipakai pratinjau agar identik dengan HP) |
| `GET /health` | `ok` |

`"configToken": "rahasia"` mengaktifkan sandi; tambahkan `?t=rahasia` pada URL.

## Struktur kode

```
app/src/main/java/id/zero/flipdash/
  DashActivity.kt   activity di display 1: flag layar, ticker 1 detik, jadwal siang/malam
  DashView.kt       seluruh penggambaran: bar atas, grid, popup ntfy, menu, rotasi, sentuhan
  Widgets.kt        satu fungsi per jenis widget + deteksi data basi
  Skin.kt           gaya gambar (modern/pixel/terminal/minimal) + font tema
  Dc.kt             konteks gambar: font, ukuran yang dipaskan ke kotak, helper bentuk
  Palettes.kt       12 palet + 4 gaya, dilayani ke halaman setting
  Screen.kt         deteksi lengkungan sudut layar
  DashService.kt    foreground service, wakelock, watchdog, keadaan "dilepas"
  Engine.kt         penjadwal pengambilan data
  Sources.kt        http / shell / device / sensor / static + URL berwaktu + parser prom
  DeviceMetrics.kt  baterai, cpu, ram, jaringan, penyimpanan, uptime, wifi, termal
  SensorHub.kt      sensor fisik (+ probe semua sensor untuk katalog)
  Store.kt          nilai terakhir tiap sumber + riwayat untuk sparkline
  Ntfy.kt           langganan streaming, bunyi/getar, popup
  Displays.kt       mode layar HP + rotasi
  ConfigServer.kt   server HTTP kecil: halaman setting + API
  Cfg.kt            muat/simpan config, hot-reload, resolusi warna
  Fmt.kt  Log.kt  Shell.kt  BootReceiver.kt
app/src/main/assets/
  editor.html       halaman setting (~2.600 baris, tanpa framework)
  default_config.json
  fonts/            Fira Sans/Code (halaman setting), Press Start 2P & VT323 (tema)
tools-zeroserver.sh   pengambil metrik node_exporter
tools-mockntfy.py     tiruan server ntfy untuk pengujian
fd                    skrip kontrol dari komputer
```

> **Penting saat mengubah tampilan widget:** pratinjau di `editor.html` adalah **implementasi kedua** dari
> mesin gambar (JavaScript, terpisah dari Kotlin). Kalau `Widgets.kt`/`Skin.kt` diubah, padanannya di
> `editor.html` harus ikut diubah — kalau tidak, pratinjaunya berbohong.

## Pengembangan

```bash
./gradlew :app:assembleDebug        # build
```

Halaman setting diuji dengan **menyetir Chrome sungguhan** lewat DevTools Protocol, bukan memanggil
fungsinya langsung. Itu penting: bug "kolom teks hanya bisa diisi satu huruf" (render ulang mencuri fokus
tiap ketukan) tidak akan terlihat kalau pengujiannya cuma memanggil fungsi lewat `Runtime.evaluate`.

Dua pemeriksaan yang layak dijalankan setiap kali menyentuh `editor.html`:

1. **Uji asap** — buka semua tab lewat CDP dan tangkap `Runtime.exceptionThrown`.
2. **Geser horizontal** — di lebar 390 px, `scrollWidth` tiap tab tidak boleh melebihi `clientWidth`.
   Pemeriksaan ini pernah menangkap regresi tabel Sumber data.

## Catatan operasional HP ini

- **Screenshot cover harus pakai physical id** `4630947232161729155`; `-d 1` gagal dengan `Status: -2`.
  Kalau HP tidak terlipat, cover mati dan hasilnya hitam — jalankan `./fd cover on` dulu, dan
  **jangan lupa `./fd cover off`** setelahnya, kalau tidak HP tertinggal dalam mode terlipat.
- **Regex Android (ICU) menolak `}` dan `]` yang tidak di-escape**, padahal JVM biasa menerimanya.
  `Regex("\\{([^}]+)}")` membuat app crash di `<clinit>`. Selalu tulis `\\{…\\}` dan `\\]`.
- **Ukuran teks harus dipas ke tinggi tinta**, bukan ukuran nominal font — font pixel tidak punya ruang
  dalam seperti font sans. Gunakan `Dc.fitBox()` / `Dc.baselineFor()`.
- **Busur 270° lebarnya `2r` tapi tingginya hanya `1,707r`** — menghitung radius dari lebar sel saja
  membuat gauge gepeng.
- Phantom process killer Android 12+ sudah dimatikan permanen di HP ini; tanpa itu layanan latar mati
  sendiri dalam hitungan jam.

## Keamanan

- **Halaman setting bind ke `0.0.0.0:8099` tanpa autentikasi**, dan sumber `shell` bisa `root: true` —
  artinya siapa pun di jaringan yang sama bisa menjalankan perintah root lewat config. Isi
  `"configToken"` atau matikan `"configServer"` kalau jaringannya tidak tepercaya.
- **Topic ntfy.sh bersifat publik** — siapa pun yang tahu namanya bisa membaca notifikasimu dan mengirim
  pesan ke layarmu. Pakai nama acak (tombol "+ topic acak"), token akses, atau server ntfy sendiri.
- Root di-pre-grant ke uid aplikasi di `magisk.db`; mencabutnya membuat dashboard tidak bisa lagi
  mengklaim cover screen.

## Lisensi

Kode FlipDash: **MIT** — lihat [LICENSE](LICENSE).

### Pihak ketiga

Font dibundel di `app/src/main/assets/fonts/`, semuanya **SIL Open Font License 1.1** (teks lisensinya
ikut disertakan):

- **Fira Sans** & **Fira Code** — halaman setting
- **Press Start 2P** — gaya `pixel`
- **VT323** — gaya `terminal`

Nilai warna palet diambil dari proyek tema masing-masing (Catppuccin, Nord, Dracula, Gruvbox,
Tokyo Night, Rosé Pine, Everforest, Solarized). Ikon navigasi bergaya [Lucide](https://lucide.dev) (ISC),
ditulis inline sebagai SVG.
