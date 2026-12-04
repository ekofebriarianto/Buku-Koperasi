# Changelog Buku Koperasi

Semua perubahan penting pada aplikasi **Buku Koperasi (Koperasi Eco-Tembakau Tingwe)** dicatat di file ini.

## [1.1.2] - 2026-12-04
### Perbaikan & Peningkatan
- **Notifikasi & Diagnostik Login Google**: Menampilkan popup dialog, Toast, dan kartu detail apabila proses masuk dengan Google gagal atau ditolak, lengkap dengan informasi SHA-1/SHA-256 APK dan status konfigurasi Firebase.
- **Tombol Cek Status Login**: Menambahkan akses cek status konfigurasi dan sidik jari APK langsung di layar masuk tanpa terblokir oleh pengecekan sesi otomatis.
- **Peningkatan Workflow Auto-Release**: Memperbarui GitHub Actions ke runtime Node 24 serta menampilkan progres verifikasi secret dan kompilasi APK/AAB secara bertahap.

## [1.1.1] - 2026-11-30
### Perubahan & Pembaruan
- **Identitas Aplikasi Resmi (`com.bukukoperasi.tingwe`)**: Memperbarui Application ID aplikasi menjadi `com.bukukoperasi.tingwe` untuk kesesuaian distribusi dan rilis GitHub/Play Store.
- **Konfigurasi Firebase & App Check**: Mendaftarkan ulang paket `com.bukukoperasi.tingwe` pada layanan autentikasi Google Sign-In, Firestore, dan Firebase AI Logic.

## [1.1.0] - 2026-11-29
### Baru (What's New)
- **In-App Update via GitHub Releases**: Pemeriksaan versi terbaru otomatis langsung dari aplikasi dengan catatan rilis (What's New) dan tombol unduh APK aman melalui browser.
- **Halaman Riwayat Versi & Apa yang Baru**: Dialog khusus di aplikasi untuk melihat detail pembaruan setiap versi dan mengatur repositori GitHub rilis.
- **GitHub Actions Auto-Release**: Workflow otomatis untuk membangun APK/AAB tertandatangani (upload key) dan menerbitkan GitHub Release beserta catatan changelog setiap ada versi atau tag baru.

### Peningkatan
- Menambahkan indikator versi `v1.1.0` di header Dasbor untuk akses cepat pengecekan pembaruan dan changelog.

## [1.0] - 2026-11-29
### Rilis Awal
- **Dasbor Multi-Koperasi Interaktif**: Ringkasan total tabungan lintas koperasi, grafik pergerakan saldo, dan rincian Simpanan Pokok, Simpanan Wajib, serta Tabungan Sukarela.
- **Scan Struk OCR AI & Input Manual Cepat**: Ekstraksi otomatis tanggal, nama koperasi, nominal, jenis transaksi, dan keterangan menggunakan Gemini AI (`gemini-3.8-flash`).
- **Tampilan Buku Tabungan Resmi (Passbook View)**: Tabel mutasi Tgl, Sandi, Debet, Kredit, Saldo Berjalan, Paraf verifikasi, filter periode, pencarian, dan cetak/simpan PDF.
- **Sinkronisasi Cloud Aman**: Autentikasi Google Sign-In dan penyimpanan persisten Firestore.
