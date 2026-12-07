<div align="center">
  <img src="app/src/main/res/drawable/logo_koperasi_tingwe.png" alt="Logo Buku Koperasi" width="112" height="112" />

  <h1>Buku Koperasi</h1>
  <p><strong>Aplikasi Android pencatat &amp; pemantau tabungan pribadi lintas koperasi dan bank dengan tampilan Buku Tabungan (Passbook View), Scan Struk OCR Offline, dan Sinkron Cloud On-Demand.</strong></p>

  <p>
    <a href="https://github.com/ekofebriarianto/Buku-Koperasi/releases/latest">
      <img src="https://img.shields.io/github/v/release/ekofebriarianto/Buku-Koperasi?label=Rilis%20Terbaru&color=10b981&style=for-the-badge" alt="Latest Release" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3ddc84?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose" />
    <img src="https://img.shields.io/badge/OCR-ML%20Kit%20Offline-0ea5e9?style=for-the-badge" alt="Offline OCR" />
  </p>

  <p>
    <a href="#fitur-utama">Fitur Utama</a> •
    <a href="#apa-yang-baru-di-v131">What's New</a> •
    <a href="#unduh--instalasi">Unduh APK</a> •
    <a href="#arsitektur--teknologi">Teknologi</a> •
    <a href="#build--rilis-otomatis">Build &amp; Rilis</a> •
    <a href="CHANGELOG.md">Changelog</a>
  </p>
</div>

---

## Tentang Aplikasi

**Buku Koperasi** membantu mencatat seluruh rekening tabungan koperasi maupun bank pribadi dalam satu aplikasi yang cepat, rapi, dan hemat kuota. Aplikasi bekerja **offline-first** di perangkat dengan auto-backup file JSON lokal, pemindai struk **100% offline** (tanpa koneksi internet atau token AI), serta opsi **Backup / Restore Cloud Firebase manual** kapan pun dibutuhkan.

- **Package / Application ID**: `com.bukukoperasi.tingwe`
- **Versi Saat Ini**: `v1.3.1` (`versionCode = 9`)
- **Minimal Android**: Android 7.0 Nougat (`minSdk = 24`, `targetSdk = 36`)

---

## Fitur Utama

- **Dasbor Multi-Rekening Modern & Fleksibel**
  - Sapaan sesuai waktu berlatar aurora lembut, kartu **Total Saldo Gabungan** dinamis bermotif gelombang buku tabungan & bar rasio masuk/keluar yang otomatis mengecil jadi *mini bar* ringkas saat di-scroll.
  - Pilihan tampilan rekening fleksibel: **Kartu Geser** bermotif (lengkap dengan *mini sparkline* & persentase porsi) atau **Daftar Ringkas**.
  - Kotak **Bento Interaktif** (grafik donat porsi saldo yang bisa diketuk + indikator saldo terjaga), grafik tren saldo yang dapat dilipat (*collapsible*), dan linimasa aktivitas terbaru dengan filter **Semua / Masuk / Keluar**.
  - Database rekening lengkap: nama koperasi/bank, nomor rekening (sekali ketuk untuk salin), atas nama pemilik, cabang/alamat, dan 4 pilihan warna kartu.
- **Mode Tamu (Guest Mode)**
  - Dapat langsung menggunakan aplikasi secara lokal tanpa login Google dengan auto-backup terpisah, serta opsi migrasi data tamu ke akun Google kapan pun login.
- **Tampilan Buku Tabungan (Passbook View)**
  - Kartu sampul rekening compact & *fixed* di bagian atas dengan grafik saldo yang bisa dilipat halus menjadi strip *mini sparkline*.
  - Tabel mutasi (`Tgl`, `Debet / Kredit`, `Saldo` berjalan) sejajar presisi dengan angka tabular (`tnum`) pas di satu layar tanpa scroll kanan-kiri, urutan default tanggal terbaru di atas.
  - Pencarian, filter periode & jenis transaksi (**Nabung / Kredit**, **Bunga**, **Tarik / Debet**), edit/hapus transaksi dengan hitung ulang saldo otomatis, **cetak/simpan PDF**, dan **bagikan rekap**.
- **Scan Struk 100% Offline (ML Kit OCR) & Catat Manual**
  - Membaca foto nota/slip setoran, penarikan, maupun bunga langsung di perangkat menggunakan Google ML Kit Text Recognition (`16.0.1`) yang tertanam di APK.
  - Mendukung 3 jenis pencatatan: **Nabung (Kredit)**, **Bunga (Kredit / BNG)** lengkap dengan nominal cepat khusus bunga (`5rb`–`100rb`), dan **Tarik (Debet)**.
  - Tanpa biaya token AI dan tetap berjalan tanpa koneksi internet.
- **Offline-First & Sinkron Cloud Firebase Manual**
  - Firestore otomatis masuk mode *offline* sejak aplikasi dibuka agar tidak boros kuota dan proses simpan terasa instan.
  - Koneksi cloud hanya dibuka sementara saat pengguna menekan **Backup Cloud** atau **Restore Cloud** pada menu Backup.
  - Dilengkapi indikator titik pada ikon Backup di header bila ada perubahan lokal yang belum di-backup ke cloud.
- **Auto-Backup Lokal & Restore JSON**
  - Setiap perubahan otomatis menimpa 1 file yang sama (`buku_koperasi_backup.json`) di folder `Documents/backups/BukuKoperasi` agar penyimpanan tetap rapi.
  - Mendukung pilih folder sendiri (SAF), bagikan file backup, pratinjau sebelum restore (*Ganti Semua* atau *Tambahkan*), serta kompatibel dengan format backup lama (`kopera_backup.json`).
- **Auto-Update In-App via GitHub Releases**
  - Pemeriksaan versi terbaru langsung dari dalam aplikasi dengan cache `ETag` dan fallback redirect halaman GitHub Releases agar aman dari limit kuota API (HTTP 403/429).
  - Dialog **What's New & Riwayat Versi** terintegrasi di indikator versi pada header Beranda.
- **Tampilan Modern & Adaptif**
  - Mendukung mode gelap & mode terang (*Material Design 3*), tipografi *Plus Jakarta Sans* + angka monospaced *JetBrains Mono*, serta notifikasi **Toast** native Android yang cepat dan informatif.

---

## Apa yang Baru di `v1.3.1`

- **Rombakan Tampilan Dashboard Modern**: Sapaan sesuai waktu, latar aurora lembut, kartu saldo dinamis bermotif gelombang buku tabungan & bar rasio masuk/keluar (*sticky mini bar* saat di-scroll), pil aksi cepat kenyal, tampilan rekening fleksibel (**Kartu Geser** / **Daftar Ringkas**), kotak **Bento** donat porsi saldo interaktif, dan linimasa aktivitas dengan filter **Semua / Masuk / Keluar**.
- **Mode Tamu (Tanpa Login Google)**: Bisa langsung masuk & mencatat tabungan secara lokal dengan auto-backup terpisah serta opsi migrasi data saat login Google.
- **Transaksi Bunga Tabungan**: Tambahan pilihan **Bunga** (`BNG`) di form input & edit transaksi, nominal cepat khusus bunga (`5rb`–`100rb`), deteksi otomatis OCR struk bunga, lencana **Bunga** emas, dan filter **Bunga** di Buku Tabungan.
- **Grafik Saldo Collapsible Profesional**: Grafik dapat dilipat halus dengan tombol **Tutup / Lihat** berpanah putar menjadi strip tipis dengan persentase tren & *mini sparkline* (status tersimpan otomatis), dilengkapi nilai tertinggi & garis panduan putus-putus saat dibuka.
- **Perapihan Buku Tabungan & Perbaikan Scan**: Deretan angka tabular (`tnum`) lebih sejajar rapi, tombol ganda Scan/Manual di bawah sampul dihapus, dan perbaikan agar data scan/input lama tidak muncul kembali saat scan baru.

Lihat riwayat pembaruan lengkap di [CHANGELOG.md](CHANGELOG.md).

---

## Unduh & Instalasi

1. Buka halaman [**GitHub Releases Terbaru**](https://github.com/ekofebriarianto/Buku-Koperasi/releases/latest).
2. Unduh berkas `BukuKoperasi-v1.3.1.apk`.
3. Pasang APK di perangkat Android (aktifkan izin *Install unknown apps* jika diminta).
4. Untuk pembaruan berikutnya, cukup ketuk tombol versi (`v1.3.1`) di pojok kanan atas Beranda aplikasi.

---

## Arsitektur & Teknologi

| Komponen | Teknologi |
| --- | --- |
| Bahasa & UI | Kotlin, Jetpack Compose, Material Design 3 |
| Arsitektur | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| Navigasi | Jetpack Navigation Compose |
| OCR Offline | Google ML Kit Text Recognition (`16.0.1`) |
| Autentikasi | Firebase Auth + Google Sign-In (`CredentialManager`) |
| Database & Cloud Sync | Cloud Firestore (Offline-First SQLite cache + Manual Sync) |
| Keamanan | Firebase App Check + `firestore.rules` per-user isolation |
| Backup Lokal | JSON v2 + Legacy Kopera Importer, Android SAF & FileProvider |
| Pembaruan Aplikasi | GitHub Releases In-App Checker (`ETag` + Web Redirect Fallback) |
| CI/CD | GitHub Actions Auto-Release APK & AAB |

---

## Struktur Proyek

```text
.
├── .github/workflows/
│   └── release.yml                 # Workflow build & publish GitHub Release otomatis
├── app/
│   ├── build.gradle.kts            # Konfigurasi modul Android, versi & dependensi
│   └── src/main/
│       ├── java/com/example/
│       │   ├── MainActivity.kt     # Entry point, navigasi & Toast status observer
│       │   ├── auth/               # Autentikasi Google Sign-In (Credential Manager)
│       │   ├── data/               # Repository offline-first, OCR parser, BackupManager
│       │   ├── ui/                 # Screen (Dashboard, Passbook, Scan), dialog & tema M3
│       │   ├── update/             # AppChangelog & GitHubUpdateRepository
│       │   └── util/               # Format Rupiah, tanggal & helper PDF
│       └── res/                    # Drawable logo, adaptive icon, font & string resources
├── CHANGELOG.md                    # Catatan perubahan tiap versi (dibaca otomatis oleh CI)
├── firestore.rules                 # Aturan keamanan database Firestore
└── gradle/libs.versions.toml       # Version catalog dependensi Gradle
```

---

## Build & Rilis Otomatis

### Build Lokal
Pastikan **JDK 17**, **Android SDK**, dan **Gradle 9.3.1** tersedia, lalu tempatkan `app/google-services.json` yang sesuai dengan package `com.bukukoperasi.tingwe`.

```bash
# Build Debug APK
gradle assembleDebug

# Jalankan Unit Test lokal
gradle :app:testDebugUnitTest

# Build Release APK (memerlukan upload keystore & env variable)
gradle assembleRelease
```

### GitHub Actions Auto-Release
Setiap kali ada *push* ke branch `main`/`master` dengan `versionName` baru di `app/build.gradle.kts` (atau *push* tag `v*` / *manual trigger*), workflow [`.github/workflows/release.yml`](.github/workflows/release.yml) akan:
1. Membaca `versionName` & `versionCode` dari `app/build.gradle.kts`.
2. Mengambil catatan rilis otomatis dari bagian `## [<versionName>]` di `CHANGELOG.md`.
3. Membangun **APK & AAB** bertanda tangan dan menerbitkannya di **GitHub Releases**.

Tambahkan **Repository Secrets** berikut di *Settings → Secrets and variables → Actions*:

| Secret | Keterangan |
| --- | --- |
| `GOOGLE_SERVICES_JSON_BASE64` | Isi file `app/google-services.json` dalam format Base64 |
| `KEYSTORE_BASE64` | File upload keystore (`my-upload-key.jks`) dalam format Base64 |
| `STORE_PASSWORD` | Kata sandi keystore |
| `KEY_PASSWORD` | Kata sandi alias key `upload` |

> Jika secret keystore belum diisi, workflow otomatis membangun **Debug APK** sebagai *fallback*.

---

## Privasi & Izin

- **Tanpa izin penyimpanan luas**: Memilih gambar memakai **Android Photo Picker** dan manajemen backup memakai **MediaStore / Storage Access Framework (SAF)** tanpa `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`.
- **Scan struk sepenuhnya lokal**: Foto nota diproses langsung di perangkat oleh ML Kit OCR dan tidak dikirim ke server AI mana pun.
- **Data pribadi terisolasi**: Backup cloud Firestore diproteksi oleh autentikasi akun Google dan aturan keamanan per pengguna (`firestore.rules`).
