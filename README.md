# musefullcontrolhp

Agent AI mandiri yang jalan **langsung di HP Android**: kamu ketik perintah di
aplikasi, model AI pilihanmu (lewat API key kamu sendiri) memutuskan langkahnya,
dan aplikasi ini mengeksekusinya di HP lewat AccessibilityService + Shizuku.

Tidak ada relay, tidak ada VPS, tidak ada server perantara. Otaknya di HP,
tangannya di HP. Data layar hanya dikirim ke endpoint model yang kamu isi sendiri.

Berjalan di **HP Android umum, Android 8.0 ke atas** (minSdk 26) — bukan
khusus satu merek atau model. HP yang lebih baru justru lebih enak:
di Android 11+ screenshot bisa lewat aksesibilitas, dan Shizuku bisa
distart tanpa PC lewat wireless debugging.

**Anjuran keamanan:** pasang di HP cadangan/nganggur, jangan di HP utama
yang ada m-banking/e-wallet-nya.

## Cara kerja

1. Kamu ketik perintah, mis. "buka WhatsApp, cek chat terakhir dari Budi".
2. Aplikasi mengirim perintah + keadaan layar (teks node aksesibilitas ringkas)
   ke API model OpenAI-compatible pilihanmu.
3. Model membalas dengan tool call: `snap`, `tap`, `swipe`, `scroll`, `text`,
   `open`, `apps`, `global`, `screenshot`, `notifications`, `shell`, `wait`,
   `finish`, `file_list/read/write/download/open`, `clipboard_get/set`,
   `intent`, `memory_get/set/list`.
4. Aplikasi mengeksekusi tool itu di HP (semua pengaman di bawah berlaku),
   mengirim hasilnya ke model, dan loop berlanjut **tanpa batas langkah**
   sampai tugas selesai atau kamu menekan **STOP darurat**.
5. Pemakaian token dan perkiraan biaya ditampilkan berjalan di log
   (isi harga per 1 juta token di pengaturan untuk perkiraan biaya USD).

Screenshot hanya dikirim ke model bila saklar vision kamu aktifkan dan model
mendukung vision. Gambar dikirim sebagai pesan `image_url` data URI standar
OpenAI-compatible (JPEG lebar maks 720, kualitas 70), dan screenshot lama
dihapus dari konteks agar hemat token. Di Android 10 screenshot butuh shell
Shizuku aktif; Android 11+ lewat aksesibilitas.

## Fitur (semua gratis untuk semua pengguna)

Tidak ada tingkatan berbayar dan tidak ada fitur terkunci. Semua fitur di
bawah terbuka untuk semua; iklan Adsterra (banner di bawah layar utama +
iklan layar penuh sekali sebelum tugas dari UI) adalah jalur penghasilan
pemilik aplikasi.

- **Vision beneran** — screenshot sebagai gambar `image_url` ke model.
- **File & clipboard** — baca/tulis/daftar/unduh/buka dokumen hanya di folder
  izin (`Download/musefullcontrolhp`, `Documents/musefullcontrolhp`, folder aplikasi);
  data privat aplikasi lain tidak disentuh.
- **Intent & deep link** — buka halaman spesifik aplikasi; package tujuan
  tetap kena allowlist + blokir keuangan.
- **Pemicu notifikasi** — aturan buatanmu (aplikasi + kata kunci -> perintah),
  opt-in, hanya jalan bila sesi aktif, tiap pemicu dicatat di log audit,
  jeda anti-spam 60 detik per aturan. `{title}`/`{text}`/`{package}` bisa
  dipakai di perintah.
- **Jadwal tugas** — perintah jalan pada jam/hari tertentu (AlarmManager,
  dipasang ulang setelah reboot). Sesi mati = tidak jalan, hanya notifikasi.
- **Perintah suara** — tombol mic mendikte perintah (SpeechRecognizer
  perangkat, bahasa Indonesia). Izin mikrofon hanya diminta saat dipakai;
  audio diproses layanan pengenalan suara perangkat/Google sesuai perangkatmu.
  Hasilnya masuk kotak perintah, kamu yang menekan Jalankan.
- **Memori per aplikasi** — agent mencatat cara pakai tiap package secara
  lokal; kamu bisa lihat/hapus di aplikasi. Hanya dikirim sebagai konteks ke
  model pilihanmu saat tugas berjalan.
- **Multi-model + fallback** — model utama, model cadangan (pindah otomatis
  saat error/rate-limit, diberitahu di log), model murah untuk tugas
  sederhana bila routing kamu aktifkan. Biaya tercatat per model.
- **Resep** — perintah sering pakai jadi tombol satu ketuk; edit/hapus,
  ekspor JSON ke `Download/musefullcontrolhp/resep.json`, impor dari JSON tempel.
- **Dashboard pemakaian** — riwayat tugas, token, perkiraan biaya per
  hari/model, tingkat keberhasilan, grafik 7 hari.
- **Update GitHub Releases** — isi repo `owner/repo` milikmu di aplikasi
  (default kosong = nonaktif). APK rilis diunduh dan **tanda tangannya
  diverifikasi sama** dengan aplikasi terpasang sebelum installer dibuka.
  Tidak pernah install diam-diam.

## Izin dan alasannya

- Aksesibilitas: mata + tangan agent. Overlay: dialog konfirmasi.
- Listener notifikasi (opsional): baca notifikasi + pemicu buatanmu.
- Mikrofon (opsional, saat tombol suara dipakai): dikte perintah.
- Penyimpanan maks Android 10: folder `Download/Documents/musefullcontrolhp`.
- Boot completed + alarm tepat: jadwal tugas.
- Install packages: menawarkan install APK update yang sudah terverifikasi.
- Shizuku API: shell opt-in + screenshot Android 10.
- Internet: ke endpoint model pilihanmu, URL unduhan yang kamu minta,
  GitHub API bila kamu mengisi repo update, dan jaringan iklan Adsterra
  untuk banner + iklan layar penuh sebelum tugas (lihat bagian Iklan).

## Pengaman (selalu aktif)

- Sesi hanya aktif bila kamu menyalakan saklar sesi; mati saat layar
  mati/terkunci, idle 30 menit, atau STOP darurat.
- **Allowlist aplikasi**: hanya aplikasi yang kamu tambahkan sendiri di UI
  yang boleh dioperasikan. Model tidak bisa mengubah allowlist.
- **Blokir permanen** aplikasi keuangan Indonesia (BCA, BRI, Mandiri/Livin,
  BNI, Jenius, LinkAja, OVO, DANA, GoPay, ShopeePay, Neo, SeaBank, Blu, dll)
  dan layar kunci — tidak bisa masuk allowlist.
- Field password/PIN/OTP selalu ditolak.
- Aksi sensitif (kirim/bayar/hapus/transfer/…) minta konfirmasi di HP:
  izinkan sekali / izinkan sesi ini / tolak. Timeout 60 detik = tolak.
- Shell Shizuku opt-in terpisah, konfirmasi per perintah dengan perintah
  penuh ditampilkan, deny-list kredensial/data privat/perintah destruktif.
- Log audit lokal di aplikasi.
- API key disimpan terenkripsi Android Keystore, tanpa fallback plaintext.

## Iklan

Aplikasi ini menampilkan **iklan Adsterra untuk semua pengguna** — tidak
ada tingkatan berbayar dan tidak ada yang bebas iklan. Iklan hanya di
**dua tempat**:

- **Banner kotak 320x50 di bawah layar utama**, tetap di bawah layar
  walau isi layar di-scroll, berlabel "Iklan" dengan placeholder bila
  banner belum termuat, dimuat di WebView terisolasi (JavaScript hanya
  untuk slot itu, tanpa akses file, tanpa bridge ke aplikasi). Banner
  disembunyikan saat agent bekerja. Klik iklan membuka browser eksternal.
- **Iklan layar penuh sebelum tugas dari UI.** Setiap kamu menekan
  Jalankan tugas atau tombol resep, satu iklan layar penuh berlabel
  "Iklan" tampil dulu dengan hitung mundur 5 detik. Tutup iklannya,
  tugas yang kamu minta langsung jalan, dan **selama tugas berjalan
  tidak ada iklan lagi**. Bila iklan gagal dimuat atau HP offline,
  tombol tutup tetap aktif setelah hitung mundur dan tugas tetap bisa
  jalan — kamu tidak terkunci iklan. Tugas dari pemicu notifikasi dan
  jadwal yang jalan di latar **tidak** menampilkan iklan ini (tidak ada
  yang menonton), dan itu dicatat di log audit.

Tidak ada iklan di tempat lain: tidak ada overlay di atas aplikasi lain dan tidak ada popunder. Iklan
layar penuh hanya muncul di dalam aplikasi ini sebelum tugas dari UI,
tidak pernah menutupi tombol STOP darurat. Tidak ada data layar, isi
tugas, atau log agent yang dikirim ke jaringan iklan.

Soal kategori iklan, jujur saja: **iklan dewasa dimatikan** di dashboard
Adsterra pemilik, tetapi dashboard **tidak menyediakan filter kategori
lain**, jadi kategori iklan lain bisa saja tampil. **Jangan klik iklan
sendiri** berulang-ulang — itu melanggar aturan jaringan iklan dan bisa
membuat akun pemilik ditutup.

Konfigurasi iklan ada di satu tempat: `AdsConfig` di
`app/src/main/java/id/ravinda/musefullcontrolhp/Ads.kt`
(`BANNER_KEY`, `BANNER_SCRIPT_URL`, `SOCIALBAR_SCRIPT_URL`,
`INTERSTITIAL_ENABLED`, dan `ENABLED` untuk mematikan total). Tanpa SDK iklan, jadi aplikasi tetap ringan
termasuk di HP lama.

## Install

Untuk HP Android 8.0+ pada umumnya:

1. Siapkan **HP cadangan/nganggur**. Bila perlu, reset pabrik dulu. Login
   akun Google cadangan saja — jangan ada m-banking, e-wallet, atau email
   utama.
2. Aktifkan **mode pengembang + USB debugging**
   (Pengaturan > Tentang ponsel > ketuk Nomor versi 7x, lalu
   Pengaturan > Opsi pengembang > Debugging USB).
3. Install **Shizuku** dari Play Store / GitHub resminya.
4. Start Shizuku:
   - **Android 11+:** bisa langsung dari HP lewat wireless debugging di
     aplikasi Shizuku, tanpa PC.
   - **Android 10 ke bawah:** lewat PC, ulangi tiap habis reboot. Colok HP
     ke PC, izinkan debugging, lalu di PC jalankan
     `adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh`
     (perintah persisnya juga ditampilkan aplikasi Shizuku di HP).
5. Install APK musefullcontrolhp (`dist/musefullcontrolhp.apk`):
   `adb install dist/musefullcontrolhp.apk` atau salin file ke HP lalu buka.
   Catatan: versi lama bernama fullkontrolhp (package
   `id.ravinda.fullkontrolhp`) harus di-uninstall dulu — package berubah
   menjadi `id.ravinda.musefullcontrolhp`, jadi Android menganggapnya
   aplikasi berbeda dan data lama tidak terbawa.
6. Matikan optimasi baterai untuk **musefullcontrolhp** dan **Shizuku**
   agar layanan latarnya tidak dibunuh sistem (nama menunya beda-beda tiap
   merek; cari pengaturan baterai per aplikasi dan pilih tidak dibatasi).
   **Catatan khusus Samsung (One UI):** Pengaturan > Aplikasi > (aplikasi) >
   Baterai > Tidak dibatasi, dan Pengaturan > Perawatan perangkat > Baterai >
   Batas penggunaan latar belakang: pastikan keduanya tidak masuk daftar
   tidur. Ini catatan untuk Samsung saja, bukan syarat umum.
7. Buka musefullcontrolhp. Layar utama hanya menampilkan yang penting.
   Ikuti **Penyiapan sekali jalan** bernomor di aplikasi:
   1. Aktifkan aksesibilitas.
   2. Tempel API key OpenRouter, tekan **Simpan API key**.
      Base URL (`https://openrouter.ai/api/v1`) dan model
      (`openai/gpt-4o-mini`) sudah terisi otomatis.
   3. Tekan **Pilih aplikasi yang boleh dikontrol**, centang aplikasinya,
      tekan Simpan. Tidak perlu mengetik package name.
   4. Nyalakan saklar sesi.
8. Ketik perintah, tekan **Jalankan tugas**. Tombol **STOP darurat**
   selalu ada di layar utama.
9. Semua pengaturan lain (penyedia/model lain, shell, resep, jadwal,
   pemicu, memori, dashboard, update, log audit, izin tambahan) ada di
   **Pengaturan lanjutan** di bagian bawah layar utama, tertutup secara
   bawaan dan dibuka sekali ketuk.

## Penyedia model yang didukung

Endpoint apa pun yang kompatibel OpenAI chat completions + tool calling,
misalnya OpenAI (`https://api.openai.com/v1`), OpenRouter
(`https://openrouter.ai/api/v1`), atau gateway lain. Model harus mendukung
tool/function calling. Biaya API ditanggung pemilik API key; aplikasi
menampilkan token terpakai dan perkiraan biaya bila harga diisi.

## Build ulang

Prasyarat: JDK 17, Android SDK (platform android-34, build-tools 36.0.0),
kotlin-compiler di `tools/kotlinc`, jar Shizuku di `tools/shizuku-api` dan
`tools/shizuku-provider` (dari Maven Central `dev.rikka.shizuku:api:13.1.5`
dan `:provider:13.1.5`).

```sh
./build.sh
```

Hasil: `dist/musefullcontrolhp.apk`, terverifikasi apksigner di akhir script.
Keystore signing dibuat di luar repo (`~/workspace/.fullkontrolhp-signing/`,
mode 600) — backup folder itu, jangan pernah commit.

## Struktur

- `app/src/main/java/id/ravinda/musefullcontrolhp/` — kode Kotlin aplikasi
  (MainActivity, Agent, ModelClient, Executor, ControlService, Guard,
  Session, Confirm, ShellClient/ShellUserService, Store, DataStore,
  FileTools, Scheduler, NotifService, Dashboard, Updater, ApkProvider, Ads)
- `app/src/main/aidl/` — antarmuka shell Shizuku UserService
- `build.sh` — build manual aapt2 + kotlinc + d8, tanpa Gradle

## Batasan jujur

- Belum teruji di perangkat asli oleh pembuatnya; uji pertama di HP
  cadangan/nganggur. Fitur baru 0.2.0 (vision, file/clipboard, intent,
  pemicu, jadwal, suara, memori, multi-model, resep, dashboard, update)
  baru terverifikasi build, belum terbukti di perangkat asli.
- Pemicu/jadwal hanya jalan bila sesi kontrol aktif dan layar tidak terkunci;
  itu disengaja demi keamanan.
- Pengenalan suara bergantung layanan perangkat; di sebagian HP butuh internet
  dan diproses Google.
- Update GitHub hanya bekerja bila repo diisi, rilis punya aset `.apk`, dan
  APK ditandatangani keystore yang sama.
- Model bisa salah membaca layar atau berputar-putar; tanpa batas langkah,
  tugas yang macet akan terus memakai token sampai kamu tekan Stop.
- Screenshot di Android 10 ke bawah hanya lewat shell Shizuku aktif;
  Android 11+ bisa lewat aksesibilitas.
- Shizuku harus distart ulang tiap reboot: Android 10 ke bawah lewat PC,
  Android 11+ bisa dari HP lewat wireless debugging.
- Aplikasi yang memblokir aksesibilitas/screenshot tidak bisa dioperasikan.

## Lisensi

MIT. Lihat `LICENSE`.


## Kalau aplikasi berhenti / Play Protect memblokir

- APK dari GitHub Releases (di luar Play Store) yang meminta aksesibilitas
  wajar dicurigai Play Protect. Di layar peringatan pilih **Detail
  selengkapnya → Tetap install**. Bila tombol itu tidak ada, matikan
  sementara pemindaian Play Protect (Play Store → profil → Play Protect →
  gir), install, lalu nyalakan lagi.
- Bila aplikasi berhenti saat dibuka, crash terakhir dicatat lokal di
  `Android/data/id.ravinda.musefullcontrolhp/files/crash.log` dan
  ditampilkan di Log audit dalam Pengaturan lanjutan. Kirim isi file itu ke
  pengembang agar penyebabnya bisa diperbaiki. Log tidak dikirim otomatis
  ke mana pun.
