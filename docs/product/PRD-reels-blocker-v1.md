---
artifact: prd
version: "1.0"
created: 2026-12-06
status: draft
---

# PRD: Reels/Shorts Blocker (Android) — v1

> **Task 0 — Verifikasi Wajib (BLOCKING, kerjakan sebelum task lain manapun)**
>
> **Yang harus dicek**: apakah signature deteksi yang tercatat di
> `spike-accessibility-dump/FINDINGS.md` (Instagram:
> `clips_viewer_view_pager`/`clips_expanded_touch_view`, YouTube:
> `reel_time_bar`, TikTok: chip-label `"Mengikuti"+"Komunitas"+"Saran"`)
> masih cocok dengan versi Instagram/TikTok/YouTube yang ter-install di HP
> yang dipakai build sekarang. Signature ini divalidasi 2026-12-06 — kalau
> implementasi dimulai jauh setelah tanggal itu, app-app tersebut mungkin
> sudah update.
>
> **Cara cek**: install ulang `spike-accessibility-dump/` (lihat
> `README-SPIKE.md`) di HP yang akan dipakai, ulangi capture singkat (buka
> tab target vs tab lain di tiap app), bandingkan hasilnya ke
> `FINDINGS.md`. Hitungan menit, bukan jam.
>
> **Sinyal STOP**: kalau resource-id Instagram/YouTube di atas tidak lagi
> muncul, atau kombinasi chip-label TikTok di atas tidak lagi konsisten
> memisahkan Home dari tab lain — **HENTIKAN implementasi fitur deteksi
> app itu**, laporkan balik ke Arm, **JANGAN** menebak signature baru
> sendiri tanpa re-validasi lewat spike yang sama.

## Overview

### Problem Statement

Arm ingin mengurangi konsumsi pribadi atas feed video pendek ("brainrot")
— Instagram Reels, TikTok For You, YouTube Shorts. Ada produk komersial
yang sudah menyelesaikan ini dengan baik (BrainPal), tapi closed-source
dan berbayar. Brainstorming dan stress-test (grilling +
validate-before-build) sudah menyepakati pendekatan, scope, dan
memvalidasi bahwa deteksi layar feed di ketiga app itu bisa dibangun
sendiri tanpa menyalin kode BrainPal. Lihat
`docs/superpowers/specs/2026-12-03-reels-blocker-design.md` untuk riwayat
lengkap diskusi.

### Solution Summary

Aplikasi Android native (Kotlin + Jetpack Compose) yang memakai
`AccessibilityService` untuk mendeteksi saat pengguna membuka tab
Reels/For You/Shorts di Instagram, TikTok, atau YouTube; menghitung satu
limit harian gabungan lintas ketiga app; dan mengunci layar dengan
overlay begitu limit tercapai, sampai pengguna menyelesaikan salah satu
dari beberapa mekanisme unlock. Gratis, open source, tanpa akun, tanpa
data yang dikirim keluar perangkat.

### Target Users

v1: Arm pribadi (proyek individual, lihat gate `validate-before-build` —
belum dikonfirmasi ke Doni). Target berikutnya kalau berjalan lancar:
publik lewat GitHub (siapa pun yang mau install & pakai sendiri).

## Goals & Success Metrics

### Goals

1. Arm benar-benar memakai app ini tiap hari dan merasa konsumsi
   Reels/Shorts/For You-nya berkurang.
2. Deteksi bekerja tanpa false-negative yang jelas (reel lolos gak
   kehitung) di penggunaan nyata sehari-hari.
3. Repo siap di-publish ke GitHub dengan v1 yang fiturnya lengkap sesuai
   scope di bawah (bukan versi "secukupnya").

### Success Metrics

| Metric | Current Baseline | Target | Timeline |
|--------|-------------------|--------|----------|
| App terpasang & dipakai aktif oleh Arm | Tidak ada (belum ada app) | Dipakai harian tanpa dimatikan permanen | Setelah M1 (loop inti Instagram) selesai |
| Jumlah app target yang deteksinya jalan di device nyata | 0/3 | 3/3 (Instagram, TikTok, YouTube) | Setelah M2 |
| Repo publik di GitHub | Belum ada | Repo publik, README lengkap, release APK tersedia | Setelah M7 |

Ini proyek personal/open-source, bukan produk komersial — tidak ada
metrik bisnis (DAU, revenue, dst) yang relevan ditambahkan di sini.

### Non-Goals

- Mengukur/mengoptimasi engagement, retention, atau funnel ala produk
  komersial.
- Mendukung Facebook, Snapchat, atau iOS di v1.
- Monetisasi dalam bentuk apa pun.

## User Stories

| ID | User Story | Priority |
|----|-----------|----------|
| US-1 | Sebagai pengguna, saya ingin limit harian gabungan buat Reels/TikTok/YouTube biar gak kebablasan scroll | P0 |
| US-2 | Sebagai pengguna, saya ingin pilihan cara buka kunci (scroll paksa/jeda waktu/jalan kaki/NFC) sesuai device & preferensi saya | P0 |
| US-3 | Sebagai pengguna, saya ingin Mode Ketat biar gak gampang nyerah ke diri sendiri pas craving | P0 |
| US-4 | Sebagai pengguna, saya ingin lihat statistik/streak harian dan recap periodik ("Wrapped") | P1 |
| US-5 | Sebagai pengguna, saya ingin tau kalau deteksi sedang gak berfungsi (bukan diam-diam berhenti) | P0 |
| US-6 | Sebagai calon kontributor open source, saya ingin tau persis apa yang app ini simpan & kirim (jawabnya: lokal semua, gak ada network call) | P1 |

## Scope

### In Scope

- Deteksi & kunci: Instagram Reels, TikTok For You, YouTube Shorts (lihat
  Technical Considerations untuk signature per app).
- Satu limit harian gabungan (bukan per-app), user-configurable.
- 4 mekanisme unlock dengan deteksi hardware otomatis (scroll paksa &
  jeda waktu selalu ada; jalan kaki & NFC cuma kalau hardware-nya ada).
- Mode Biasa & Mode Ketat, dengan gerbang friksi di Mode Ketat yang reuse
  mekanisme unlock yang sama.
- Streak harian + recap periodik ("Wrapped").
- Distribusi: GitHub (source + Releases APK).
- Onboarding: README manual (bukan guided in-app flow).
- Tanpa telemetry/analytics/network call sama sekali.

### Out of Scope

- Facebook, Snapchat.
- iOS.
- Paywall/langganan/in-app purchase.
- Fitur referral/ajak-teman.
- Distribusi Play Store.
- Deteksi TikTok di locale selain Bahasa Indonesia (belum tervalidasi,
  lihat Risks).

### Future Considerations

- Dukungan Facebook & Snapchat — setelah 3 app utama solid.
- Daftar chip-label TikTok per-locale lain (Inggris, dst).
- Onboarding guided in-app — baru relevan begitu rilis publik ke orang
  asing, bukan buat pemakaian pribadi di v1.

## Solution Design

### Functional Requirements

#### Deteksi & Blocking

- FR-1: Deteksi tab Reels Instagram via resource-id
  `clips_viewer_view_pager` dan/atau `clips_expanded_touch_view`.
- FR-2: Deteksi tab Shorts YouTube via resource-id `reel_time_bar`.
- FR-3: Deteksi tab Home/For You TikTok via kombinasi chip-label text
  `"Mengikuti"` + `"Komunitas"` + `"Saran"` (locale Indonesia).
- FR-4: Begitu limit harian gabungan tercapai dan user ada di salah satu
  layar FR-1/2/3, tampilkan overlay full-screen yang mengunci feed.
- FR-5: Overlay tidak boleh mengunci bagian app lain yang bukan
  feed (mis. DM Instagram, upload TikTok) begitu limit tercapai.

#### Limit & Pencatatan

- FR-6: Satu counter harian gabungan lintas Instagram+TikTok+YouTube.
- FR-7: Limit harian diatur bebas oleh user (tidak ada default yang
  dihardcode).
- FR-8: Simpan timestamp tiap reel/short yang ditonton (bukan cuma
  counter harian).
- FR-9: Counter reset di batas hari lokal (detail timezone/edge-case
  jam 00:00 — lihat Open Questions).

#### Mekanisme Unlock

- FR-10: Scroll-paksa tersedia di semua device.
- FR-11: Jeda waktu/cooldown tersedia di semua device.
- FR-12: Jalan kaki (step counter) tersedia hanya kalau device punya
  sensor `TYPE_STEP_COUNTER`/`TYPE_STEP_DETECTOR`.
- FR-13: Tap NFC tersedia hanya kalau device punya hardware NFC.
- FR-14: User memilih metode unlock default/preferensi di pengaturan.

#### Mode Biasa & Mode Ketat

- FR-15: Dua mode, Mode Biasa (default saat install pertama) dan Mode
  Ketat, bisa di-switch user.
- FR-16: Satu aksi "matikan blokir sementara" dengan durasi yang user
  pilih sendiri, tersedia di kedua mode.
- FR-17: Di Mode Biasa, aksi di FR-16 langsung jalan tanpa friksi
  tambahan.
- FR-18: Di Mode Ketat, aksi di FR-16 harus menyelesaikan salah satu
  mekanisme unlock (FR-10–13, sesuai pilihan user) dulu sebelum efektif.

#### Streak & Wrapped

- FR-19: Hitung streak harian (hari berturut-turut di bawah limit).
- FR-20: Tampilkan recap periodik ("Wrapped") dari data di FR-8 (konten
  & kadensi persis — lihat Open Questions).

#### Keandalan & Privasi

- FR-21: Notifikasi foreground persisten + alur minta pengecualian
  battery-optimization, supaya kalau OEM "bunuh" Accessibility Service,
  user tau & bisa re-enable — bukan diam-diam berhenti kerja.
- FR-22: Kalau signature deteksi (FR-1/2/3) berhenti cocok secara
  konsisten, tampilkan peringatan jelas di app ("deteksi mungkin
  ketinggalan zaman") — bukan diam berhenti ngeblokir.
- FR-23: Tidak ada network call terkait data pengguna dalam bentuk apa
  pun; semua penyimpanan lokal (Room/SQLite).

### User Experience

Alur inti: user pasang app → aktifkan Accessibility Service manual
(lihat README) → atur limit harian & pilih mode → pakai HP seperti biasa
→ begitu limit kena, overlay muncul dengan pilihan unlock sesuai
hardware & mode aktif.

### Edge Cases

| Scenario | Expected Behavior |
|----------|------------------|
| Device tanpa sensor step-counter | Opsi "jalan kaki" tidak ditampilkan di daftar unlock |
| Device tanpa NFC | Opsi "tap NFC" tidak ditampilkan |
| TikTok di-install dengan locale selain Bahasa Indonesia | Deteksi TikTok tidak dijamin bekerja (out of scope v1, lihat Risks) — jangan diam-diam klaim bekerja |
| User scroll Reels persis di sekitar jam 00:00 lokal | Belum didefinisikan presisinya — lihat Open Questions |
| Signature deteksi (FR-1/2/3) tidak cocok lagi setelah update app target | FR-22 — tampilkan peringatan, jangan silently stop |

## Technical Considerations

### Constraints

- Android only (perlu `AccessibilityService`, tidak ada ekuivalen di
  iOS untuk deteksi per-layar).
- Tanpa root.
- Kotlin + Jetpack Compose.
- Logic deteksi terpisah & independen per app target (Instagram, TikTok,
  YouTube) — bukan satu logic generik, karena struktur UI beda-beda dan
  berubah independen satu sama lain.
- Tidak boleh menyalin/menurunkan kode dari hasil decompile BrainPal
  (anti-goal, lihat design doc).

### Integration Points

- `AccessibilityService` API — baca `AccessibilityNodeInfo` tree.
- `SYSTEM_ALERT_WINDOW` — overlay blocking.
- `Sensor.TYPE_STEP_COUNTER` / `TYPE_STEP_DETECTOR` — unlock jalan kaki.
- `NfcAdapter` (tag read, bukan HCE) — unlock NFC.
- Foreground Service + Notification — FR-21.
- Room (SQLite) — semua penyimpanan lokal.

### Data Requirements

Semua data (counter harian, timestamp per-reel, streak, pengaturan,
metode unlock pilihan) disimpan lokal di Room. Tidak ada koneksi
jaringan untuk data pengguna dalam bentuk apa pun (FR-23). Tidak ada PII
yang keluar perangkat.

## Agent Execution Contract

### Authoritative Sources

| Source | Path or link | Definitif untuk |
|--------|--------------|------------------|
| Design doc | `docs/superpowers/specs/2026-12-03-reels-blocker-design.md` | Semua keputusan scope/produk dari brainstorming+grilling |
| Findings spike | `spike-accessibility-dump/FINDINGS.md` | Signature deteksi tiap app (resource-id/chip-label) |
| PRD ini | `docs/product/PRD-reels-blocker-v1.md` | Requirement fungsional & scope final buat eksekusi |

Kalau ada yang bertentangan dengan apa pun yang terlihat di kode/perilaku
BrainPal: dua dokumen di atas yang menang. BrainPal bukan sumber yang
boleh disalin (anti-goal).

### Do Not Touch

| Path or system | Alasan dilarang disentuh |
|----------------|---------------------------|
| `spike-accessibility-dump/` | Kode riset throwaway (lihat `README-SPIKE.md`) — jangan dijadikan basis kode produksi. Logic deteksi produksi ditulis baru berdasarkan kesimpulan di `FINDINGS.md`, bukan copy-paste dari service dump-nya. |

### Requirement Verification Map

| Requirement | How it is verified | Who verifies |
|-------------|--------------------|--------------|
| FR-1, FR-2, FR-3 | Manual test di device nyata: buka tab target vs tab lain, pastikan overlay/log cocok sesuai FINDINGS.md | Arm (manual) |
| FR-4, FR-5 | Manual test: capai limit, pastikan overlay muncul di tab target tapi tidak di tab lain | Arm (manual) |
| FR-6, FR-7, FR-8, FR-9 | Manual test + cek isi Room DB langsung (DB inspector Android Studio) | Arm (manual) |
| FR-10, FR-11 | Manual test di device apa pun | Arm (manual) |
| FR-12 | Manual test di device dengan & tanpa sensor step-counter (atau cek `PackageManager.hasSystemFeature`) | Arm (manual) |
| FR-13 | Manual test di device dengan & tanpa NFC | Arm (manual) |
| FR-14 | Manual test: ganti pilihan di pengaturan, pastikan metode yang dipakai berubah | Arm (manual) |
| FR-15, FR-16, FR-17, FR-18 | Manual test tiap kombinasi mode x aksi pause | Arm (manual) |
| FR-19, FR-20 | Manual test selama beberapa hari + cek isi recap vs data mentah di DB | Arm (manual) |
| FR-21 | Manual test: paksa OEM battery-kill service (atau tunggu beberapa jam di device Samsung/Xiaomi), pastikan notifikasi/alur muncul | Arm (manual) |
| FR-22 | Manual test dengan signature yang sengaja diubah/disable, pastikan peringatan muncul | Arm (manual) |
| FR-23 | Cek source code (grep semua pemanggilan network) + Network Profiler Android Studio selama pemakaian | Arm (manual) |

Tidak ada CI/automated test suite di v1 — semua verifikasi manual oleh
Arm sendiri, konsisten dengan skala proyek personal/open-source ini.

### Stop and Escalate

| Condition | Escalate to |
|-----------|-------------|
| Signature di FINDINGS.md tidak lagi cocok saat implementasi (app target sudah update) | Arm — re-validasi via spike, jangan menebak signature baru sendirian |
| Estimasi milestone meleset jauh dari perkiraan relatif yang disepakati (lihat Timeline) | Arm |
| Ada dorongan buat nambahin balik fitur yang sudah di-drop (referral, paywall) | Arm — ini keputusan eksplisit, bukan dilupakan |
| Ada dorongan buat lihat/salin kode hasil decompile BrainPal sebagai jalan pintas | STOP keras, lapor ke Arm — ini pelanggaran anti-goal, bukan keputusan teknis biasa |

## Dependencies & Risks

### Dependencies

| Dependency | Owner | Status | Impact if Delayed |
|------------|-------|--------|---------------------|
| Struktur UI Instagram/TikTok/YouTube saat ini (di luar kendali proyek) | — | Tervalidasi 2026-12-06 (lihat Task 0) | Deteksi gagal, perlu re-riset |

### Risks

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| TikTok redesign chip-row (ganti label "Mengikuti"/"Komunitas"/"Saran") | M | M | FR-22 (peringatan visible) + re-riset manual saat ketahuan |
| Instagram/YouTube redesign resource-id besar-besaran | L | M | FR-22 sama berlaku untuk ketiga app |
| TikTok locale selain Bahasa Indonesia tidak terdeteksi | H (kalau dipakai user non-ID) | M | Didokumentasikan sebagai batasan v1, bukan diklaim bekerja |
| OEM membunuh Accessibility Service di background | H (Samsung/Xiaomi dkk) | H | FR-21 |
| Estimasi waktu solo-project meleset ("secepatnya" vs realita milestone berminggu) | M | M | Milestone kecil (M0–M7), reassess tiap milestone selesai, bukan janji tanggal pasti |

## Timeline & Milestones

Estimasi ukuran relatif (bukan tanggal pasti — disepakati saat
validate-before-build bahwa belum ada proyek serupa buat pembanding
waktu nyata):

| Milestone | Description | Ukuran relatif |
|-----------|-------------|-----------------|
| M0 | Spike deteksi (selesai) | Kecil — selesai |
| M1 | Loop inti Instagram: deteksi + hitung + overlay + 1 unlock (scroll) | Sedang |
| M2 | Tambah TikTok + YouTube (reuse arsitektur M1) | Sedang |
| M3 | Sisa mekanisme unlock (cooldown, steps, NFC) + deteksi hardware | Sedang |
| M4 | Mode Ketat/Biasa + gerbang friksi | Kecil–Sedang |
| M5 | Streak + Wrapped recap | Sedang |
| M6 | Penanganan OEM battery-kill | Sedang (sering lebih lama dari perkiraan) |
| M7 | README, polish, repo publik | Kecil |

## Open Questions

- [ ] NFC pairing flow — bagaimana user daftarin kartu/tag fisik mereka? — Owner: Arm
- [ ] Konten & format share persis buat recap "Wrapped" — Owner: Arm
- [ ] Minimum Android API level yang didukung — Owner: Arm
- [ ] Nama repo & Android package ID (tidak boleh pakai `com.brainrot.android` milik BrainPal) — Owner: Arm
- [ ] Lisensi open source buat rilis GitHub — Owner: Arm
- [ ] Presisi reset counter di batas hari (timezone/edge-case tengah malam) — Owner: builder (keputusan teknis kecil, bukan butuh Arm, tapi dicatat di sini biar gak lupa)
- [ ] Apakah akan ada upaya riset chip-label TikTok locale lain sebelum rilis publik — Owner: Arm (keputusan scope masa depan)

## Appendix

### Related Documents

- Design doc (brainstorming + grilling): `docs/superpowers/specs/2026-12-03-reels-blocker-design.md`
- Spike findings (validate-before-build): `spike-accessibility-dump/FINDINGS.md`

### Revision History

| Version | Date | Author | Changes |
|---------|------|--------|---------|
| 1.0 | 2026-12-06 | Claude (buat Arm) | Draf awal, berdasarkan brainstorming + grilling + validate-before-build yang sudah disepakati |
