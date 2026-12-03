# SPIKE — Throwaway, bukan kode produksi

Ini bukan app beneran. Tujuannya cuma satu: jawab pertanyaan "apakah kita bisa
ngenalin layar Reels (Instagram) / For You (TikTok) / Shorts (YouTube) lewat
Accessibility Service, dan signature apa yang membedakannya dari tab lain?"

Jangan dilanjutin jadi app utama — begitu hasilnya kekumpul, kode ini dibuang,
dan logic beneran dibikin dari nol berdasarkan temuannya (biar arsitekturnya
bersih, bukan ketempelan kode debug).

## Yang dibutuhkan

- HP Android asli (bukan emulator — Instagram/TikTok/YouTube kadang beda
  perilaku di emulator), dengan Instagram, TikTok, dan YouTube ter-install
  dan sudah login seperti biasa.
- Android Studio (buat build & install ke HP), atau `adb` + command line kalau
  sudah familiar.

## Cara pakai

1. Buka folder `spike-accessibility-dump/` ini di Android Studio, biarin
   gradle sync.
2. Sambungkan HP (USB debugging aktif), klik Run — install ke HP.
3. Buka app "Spike Dump" di HP, tekan tombol **"Buka Pengaturan Aksesibilitas"**,
   aktifkan toggle untuk "Spike Dump" di situ.
4. Di terminal/Android Studio Logcat, filter dengan tag `SPIKE_DUMP`:
   ```
   adb logcat -s SPIKE_DUMP
   ```
5. Buka Instagram → masuk ke tab **Reels**, scroll beberapa kali. Lihat logcat
   jalan terus.
6. Keluar, buka tab lain di Instagram (Home/Profil) sebentar — buat
   perbandingan "ini BUKAN Reels".
7. Ulangi langkah 5-6 buat **TikTok** (tab Home vs tab lain) dan **YouTube**
   (tab Shorts vs tab lain).
8. Simpan logcat-nya ke file:
   ```
   adb logcat -s SPIKE_DUMP > spike-log.txt
   ```
9. Kirim `spike-log.txt` itu balik — dari situ saya bisa cari resource-id /
   struktur yang konsisten muncul pas di Reels/For You/Shorts tapi gak muncul
   di tab lain.

## Yang dicari dari log-nya

Tiap event, service ini nge-dump: nama package, class screen-nya, dan isi
pohon UI (resource-id tiap view, teks/content-description-nya, kelasnya) —
dangkal aja (gak sampe ke detail layout tiap pixel), cukup buat nyari pola
yang membedakan satu tab dari tab lain.

## Batasan yang disengaja (ini throwaway, bukan final)

- Belum ada logic "ini Reels vs bukan" — itu justru yang mau kita cari dari
  hasil dump-nya.
- Belum ada overlay/blocking apa pun.
- Dump-nya berisik (log semua event), nanti kita saring manual dari file-nya.
