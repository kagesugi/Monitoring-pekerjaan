# Monitoring Pekerjaan — PT Pelita Hati SLO

Aplikasi yang bisa dipasang (diunduh) di HP dan komputer untuk membuka web app **Monitoring Pekerjaan** (Google Apps Script). Repo ini hanya berisi pembungkus aplikasi: halaman pembuka, ikon, manifest, dan service worker. Data dan kode utama tetap berada di Google Sheets dan Apps Script (repo privat).

**Alamat aplikasi:** https://kagesugi.github.io/monitoring-pekerjaan/

## Cara memasang
- **Android (Chrome):** buka alamat di atas → ketuk **Pasang** pada banner, atau menu ⋮ → **Instal aplikasi** / **Tambahkan ke layar utama**.
- **iPhone/iPad (Safari):** buka alamat di atas → tombol **Bagikan** → **Tambah ke Layar Utama**.
- **Komputer (Chrome/Edge):** ikon instal di bilah alamat → **Instal**.

## Isi repo
| File | Fungsi |
|---|---|
| `index.html` | Layar pembuka (logo + animasi) lalu membuka web app layar penuh; banner pasang aplikasi |
| `config.js` | `EXEC_URL` bawaan (kosong: link diminta saat pertama dibuka) |
| `manifest.webmanifest` | Nama, warna, dan ikon aplikasi untuk instalasi |
| `sw.js` | Service worker: menyimpan halaman pembuka agar tetap terbuka saat sinyal lemah (data tidak disimpan) |
| `icons/` | Ikon 192/512, ikon adaptif Android (maskable), ikon iPhone, favicon |

## Pengaturan
1. Saat pertama dibuka, aplikasi meminta **Link Web App** (URL Apps Script berakhiran `/exec`, dari **Deploy → Manage deployments**) dan menyimpannya di perangkat — sama seperti aplikasi Jadwal Tim PHSLO. Untuk mengganti link, buka `…/?setup` atau tombol **Ganti link**. (Opsional: isi `EXEC_URL` di `config.js` sebagai bawaan.)
2. Web app Apps Script harus di-deploy dengan **Execute as: Me** dan **Who has access: Anyone**, dan `doGet` mengizinkan ditampilkan di dalam aplikasi ini (`setXFrameOptionsMode(ALLOWALL)`, sudah ada di kode utama).
3. GitHub Pages: **Settings → Pages → Deploy from a branch → `main` / root**.

URL `/exec` tetap sama setiap kali membuat versi deployment baru, jadi aplikasi yang sudah terpasang otomatis memakai versi terbaru.

## Bila muncul "Koneksi diblokir … jaringan lokal"
Chrome memblokir tampilan di dalam aplikasi bila jaringan/DNS mengarahkan alamat Google ke alamat lokal (mis. Private DNS pemblokir iklan, filter operator, VPN). Aplikasi mendeteksinya (web app mengirim sinyal *ready*; bila tidak datang dalam 12 detik) dan menawarkan **Buka langsung** atau **Selalu buka langsung**. Pilihan ini disimpan di perangkat dan dapat diubah lewat `…/?setup`.

## Aplikasi Android (APK)
Folder `android/` berisi aplikasi Android kecil yang membuka halaman ini layar penuh (WebView): ikon dan layar pembuka berlogo, tombol Kembali, halaman "Tidak ada koneksi", dan link luar (Maps, file) dibuka di aplikasi lain. Dipasang langsung dari file APK (tanpa Play Store).

Versi 1.1 menambahkan **notifikasi pengingat permohonan**: aplikasi memeriksa `…/exec?api=reminders` kira-kira setiap 3 jam (juga setelah HP dinyalakan ulang) dan memberi notifikasi bila foto uji tinggal ≤ 2 hari lagi (atau sudah lewat) sementara tanggal permohonan belum diisi; satu notifikasi per proyek per hari. Halaman pembuka meneruskan link web app ke aplikasi lewat `window.AndroidApp.setExecUrl`.

Membangun ulang (tanpa Gradle):
```bash
ANDROID_HOME=/path/android-sdk KEYSTORE=/path/monitoring-pekerjaan.jks KS_PASS=... android/build.sh
```
Butuh JDK 17+ dan paket SDK `platforms;android-35` serta `build-tools;35.0.0`. **Keystore dan password tidak disimpan di repo**; gunakan keystore yang sama untuk setiap versi baru (naikkan `versionCode` di `AndroidManifest.xml`) agar aplikasi dapat diperbarui tanpa dihapus.

