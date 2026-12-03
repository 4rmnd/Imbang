# Findings — Spike Accessibility Dump

Hasil riset: "apakah bisa ngenalin layar Reels (Instagram) / For You (TikTok) /
Shorts (YouTube) lewat Accessibility Service, dan signature apa yang
membedakannya dari tab lain?"

Log mentah ada di:
- `spike-log-instagram.txt` — Instagram (tab Reels vs Home/Profil)
- `spike-log-tiktok-youtube-1.txt` — TikTok (Home vs Search/Explore) + YouTube (Shorts vs Home/Search)
- `spike-log.txt` — TikTok percobaan kedua (Home vs Profil)

## Instagram Reels — signature RELIABLE

Resource-id berikut **hanya** muncul saat di tab Reels, dan **tidak pernah**
muncul di tab lain (Home/Profil/dll), dari 176 event Reels vs 58 event non-Reels:

- `com.instagram.android:id/clips_viewer_view_pager`
- `com.instagram.android:id/clips_expanded_touch_view`

Catatan: node-tree Instagram kadang tetap menyertakan id milik Home feed
(`row_feed_profile_header`, dst) bareng dengan node Reels — kemungkinan Home
feed tetap ada di belakang layar sebagai fragment/backstack. Tapi dua id di
atas tidak pernah salah muncul di luar konteks Reels, jadi aman dipakai
sebagai sinyal utama.

## YouTube Shorts — signature RELIABLE

Resource-id berikut **hanya** muncul saat di tab Shorts, dan **tidak pernah**
muncul di tab lain (Home/Search), dari 403 event Shorts vs 319 event non-Shorts:

- `com.google.android.youtube:id/reel_time_bar`

Sama seperti Instagram, node Home (`browse_fragment_layout_coordinator_layout`)
kadang ikut muncul bareng node Shorts, tapi `reel_time_bar` sendiri tidak
pernah salah muncul.

## TikTok For You — TIDAK ditemukan signature yang reliable

Dicoba 2x (percobaan 1: Home vs Search; percobaan 2: Home vs Profil), hasilnya
konsisten negatif:

- Semua resource-id TikTok **ter-obfuscate** (contoh: `g68`, `v_x`, `n0t`,
  `jbp`, `oxb`) — kecuali `viewpager` dan `long_press_layout` yang masih
  human-readable.
- `viewpager` ternyata muncul di **semua** layar TikTok yang diuji (Home,
  Search, Profil) — jadi bukan penanda spesifik Home/For You, kemungkinan
  dia adalah container level root (bottom-nav ViewPager).
- Content-description `"Video"` muncul di 173-181 event, tapi di percobaan ke-2
  terbukti 41 dari event itu juga ada di layar **Profil** (bareng marker
  `Pengikut`/`Suka`) — jadi label ini dipakai juga buat thumbnail video di
  grid Profil, bukan eksklusif ke feed Home.

**Implikasi:** deteksi "ini TikTok For You" lewat resource-id/content-description
statis tidak bisa diandalkan — ID bisa berubah tiap versi app karena code
shrinking/obfuscation, dan label yang ada dipakai ulang di banyak layar.
Kalau mau lanjut, pendekatan yang mungkin masih relevan: heuristic dari
struktur UI (misal nested ViewPager + full-screen video item tunggal +
scroll vertikal), bukan resource-id tetap — tapi ini perlu riset tambahan
dan kemungkinan tetap rapuh terhadap update TikTok.

## Ringkasan

| App | Target screen | Signature ditemukan? | Signal |
|---|---|---|---|
| Instagram | Reels | ✅ Reliable | `clips_viewer_view_pager`, `clips_expanded_touch_view` |
| YouTube | Shorts | ✅ Reliable | `reel_time_bar` |
| TikTok | For You | ❌ Tidak reliable | — (ID obfuscated, label dipakai ulang) |

Sesuai README-SPIKE.md: kode spike ini throwaway, jangan dilanjutin jadi app
utama. Kalau bikin app final nanti, pakai dua signature Instagram/YouTube di
atas langsung; untuk TikTok butuh riset ulang atau strategi deteksi yang
berbeda sebelum bisa diimplementasikan dengan percaya diri.
