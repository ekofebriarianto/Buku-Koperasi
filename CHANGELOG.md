# Changelog Buku Koperasi

Semua perubahan penting pada aplikasi **Buku Koperasi** dicatat di file ini.

## [1.3.1] - 2026-12-06
### Baru (What's New)
- **Rombakan Tampilan Dashboard Modern**: Desain baru yang lebih fleksibel dan hidup dengan sapaan sesuai waktu, latar aurora lembut, kartu total saldo bermotif gelombang buku tabungan & rasio masuk/keluar (otomatis mengecil menjadi bar ringkas saat di-scroll), pil aksi cepat dengan efek tekan kenyal, mode tampilan rekening ganda (**Kartu Geser** bermotif + mini sparkline & persentase porsi atau **Daftar Ringkas**), kotak **Bento Interaktif** (grafik donat porsi saldo yang bisa diketuk + indikator saldo terjaga), serta linimasa aktivitas terbaru dengan filter **Semua / Masuk / Keluar**.
- **Mode Tamu (Masuk Tanpa Login Google)**: Pengguna kini dapat langsung memakai aplikasi secara 100% lokal tanpa akun Google. Data tamu disimpan terisolasi di perangkat (termasuk file auto-backup khusus tamu `buku_koperasi_guest_backup.json`) dengan opsi migrasi otomatis ke akun Google kapan pun pengguna memutuskan masuk.
- **Kategori Transaksi Bunga Tabungan**: Menambahkan opsi **Bunga** (`BNG`) di form catatan tabungan dan dialog edit transaksi bersama **Nabung** dan **Tarik**, dilengkapi pilihan nominal cepat khusus bunga (`5rb`, `10rb`, `25rb`, `50rb`, `100rb`), deteksi otomatis saat scan struk bunga/bagi hasil, lencana **Bunga** berwarna emas di buku kas/detail mutasi/aktivitas terbaru, serta filter **Bunga** di halaman Buku Tabungan.
- **Grafik Saldo Collapsible Profesional**: Grafik saldo di Dashboard dan Buku Tabungan kini dapat disembunyikan dengan animasi lipat halus, tombol pil **Tutup / Lihat** berpanah putar, serta umpan balik getar ringan. Saat disembunyikan, grafik menyusut menjadi strip tipis satu baris lengkap dengan persentase tren dan *mini sparkline* (status tampil/sembunyi tersimpan otomatis). Saat dibuka, grafik menampilkan saldo terbaru, lencana persentase naik/turun, nilai tertinggi, dan garis panduan putus-putus.

### Perbaikan & Peningkatan
- **Perapihan Tabel & Kartu Buku Tabungan**: Menyelaraskan kolom `TGL`, `DEBET / KREDIT`, dan `SALDO` menggunakan angka tabular (`tnum`) dalam satu baris presisi, merapikan posisi lencana `Kredit`/`Debet`/`Bunga` di samping indikator `OCR`/centang, serta menghilangkan tombol duplikat Scan Struk & Catat Manual di bawah kartu sampul rekening agar daftar mutasi lebih lega.
- **Perbaikan Riwayat Scan & Input Manual**: Mengatasi bug nilai hasil scan atau input manual sebelumnya yang masih muncul saat melakukan pemindaian struk berikutnya dengan pembersihan *state* form secara penuh setiap kali scan baru dimulai.

## [1.3.0] - 2026-12-05
### Baru (What's New)
- **Scan Struk 100% Offline (ML Kit OCR)**: Mengganti pemindaian struk berbasis AI cloud menjadi OCR offline **Google ML Kit Text Recognition** yang tertanam langsung di aplikasi. Lebih cepat, akurat membaca format nota koperasi/bank Indonesia (termasuk koreksi angka pada nomor rekening, tanggal, nominal, dan jenis transaksi), tanpa kuota internet maupun token AI.
- **Mode Offline-First & Sinkron Cloud Manual**: Firebase Firestore kini otomatis berjalan *offline* sejak aplikasi dibuka agar tidak boros kuota/token. Semua baca-tulis dan auto-backup harian bekerja instan di penyimpanan lokal HP. Koneksi cloud hanya dibuka sementara saat pengguna menekan tombol **Backup Cloud** atau **Restore Cloud** di dialog Backup (lengkap dengan indikator titik di ikon Backup jika ada perubahan lokal yang belum disinkronkan).
- **Card Saldo Compact & Fixed (Pinned)**: Kartu ringkasan saldo gabungan di Beranda, kartu daftar rekening, dan kartu sampul rekening di Buku Tabungan didesain ulang lebih ringkas dan efisien tanpa mengurangi informasi. Header beserta kartu ringkasan kini **tetap tampil (fixed)** di bagian atas saat daftar mutasi/rekening digeser ke bawah (otomatis ikut scroll pada layar pendek/landscape).

### Perbaikan & Peningkatan
- **Perbaikan Loading Simpan Macet**: Menyelesaikan masalah indikator *"Menyimpan..."* yang terus berputar saat input transaksi dengan penyimpanan cache lokal instan, pengaman `try/finally` pada seluruh status loading, pencegahan ketuk ganda, serta pembersihan form hanya jika simpan benar-benar berhasil.
- **Notifikasi Toast Native Android**: Mengganti banner snackbar dengan notifikasi **Toast** bawaan Android untuk status simpan, validasi input, backup/restore, dan pesan error Firestore yang ramah dalam bahasa Indonesia.
- **Dokumentasi GitHub (`README.md`)**: Menambahkan dokumentasi lengkap repositori, fitur utama, cara instalasi rilis APK, konfigurasi GitHub Actions, serta panduan privasi dan izin.

## [1.2.2] - 2026-12-05
### Perbaikan & Peningkatan (What's New)
- **Perbaikan Logo / Ikon Aplikasi**: Memperbaiki format XML background *adaptive icon* sehingga logo **Buku Koperasi** tampil normal di layar utama Android 8+, menyesuaikan skala layer depan di zona aman `66dp/108dp`, dan memperbarui ikon PNG kotak & bulat untuk semua resolusi layar.
- **Perbaikan Gagal Cek Update (HTTP 403)**: Menambahkan cache `ETag` agar pengecekan ulang tidak menghabiskan kuota GitHub API, serta **fallback otomatis** lewat redirect halaman GitHub Releases (tanpa limit 60/jam) saat terkena batas kuota HTTP 403/429.
- **Pesan Error & Parsing URL Lebih Baik**: Menampilkan detail penyebab dan estimasi waktu reset kuota jika akses API tetap terblokir, serta otomatis merapikan tautan repo lengkap (termasuk akhiran `/releases`).

## [1.2.1] - 2026-12-05
### Baru (What's New)
- **Backup & Restore JSON (`backups/BukuKoperasi`)**: Simpan dan pulihkan seluruh data rekening beserta riwayat mutasi lewat ikon Backup di header Beranda, menu titik tiga (`⋮`), atau tombol restore saat rekening kosong. Dilengkapi fitur pilih folder sendiri, bagikan file backup, serta pratinjau sebelum restore (*Ganti Semua* atau *Tambahkan*).
- **Auto-Backup Menimpa 1 File**: Setiap perubahan data otomatis tersimpan ke 1 file yang sama (`buku_koperasi_backup.json`) agar penyimpanan rapi dan tidak menumpuk banyak file (tanpa izin penyimpanan luas).
- **Kompatibel Restore Backup Lama (`kopera_backup.json`)**: Mendukung pemulihan langsung dari format backup aplikasi Kopera lama, lengkap dengan perbaikan otomatis tanggal tidak valid/negatif serta penambahan saldo awal agar saldo akhir setiap rekening tetap akurat.

### Peningkatan & Perbaikan
- **Buku Tabungan Tanpa Scroll Kanan-Kiri**: Tabel mutasi didesain ulang agar muat penuh satu layar di HP maupun tablet, dengan urutan default **tanggal terbaru di atas**.
- **Auto-Update In-App Siap Pakai**: Repositori rilis **ekofebriarianto/Buku-Koperasi** kini tertanam otomatis sebagai default (baik build lokal maupun GitHub Actions), popup update muncul otomatis saat versi baru tersedia, dan pesan error/404 serta tombol unduh APK lebih aman.

## [1.2.0] - 2026-12-05
### Baru (What's New)
- **Desain Futuristik & Fokus Tabungan Pribadi**: Tampilan baru bergaya neo-fintech (Obsidian Vault mode gelap & Frosted Titanium mode terang) dengan tipografi geometris *Plus Jakarta Sans* dan angka monospaced *JetBrains Mono*.
- **Total Saldo Gabungan & Privasi Saldo**: Kartu ringkasan saldo gabungan lintas bank/koperasi lengkap dengan tombol ikon mata untuk menyembunyikan/menampilkan nominal, ringkasan Total Nabung/Tarik, dan grafik pertumbuhan saldo.
- **Database Rekening Lebih Lengkap**: Menyimpan **Nama Bank / Koperasi**, **Nomor Rekening** (sekali ketuk untuk salin), **Alamat Bank / Koperasi** (hingga 160 karakter), atas nama pemilik, dan pilihan 4 warna kartu.
- **Tampilan Buku Tabungan (Passbook) + Input Langsung**: Membuka rekening langsung menampilkan tabel mutasi (`Tgl`, `Keterangan`, `Debet`, `Kredit`, `Saldo` terhitung kronologis), filter periode/arah, pencarian, cetak PDF, bagikan rekap, serta tombol **Scan Struk (AI)** dan **Catat Manual** langsung untuk rekening tersebut.
- **Scan Struk Bank & Koperasi (AI)**: Pemindai struk otomatis kini mengenali slip setoran/penarikan dari bank maupun koperasi, dilengkapi pemilih tanggal kalender dan tombol nominal cepat (`50rb`, `100rb`, `200rb`, `500rb`, `1jt`).
- **Data Contoh Fleksibel & Edit Penuh**: Data contoh awal dapat diedit, dihapus satu per satu, dihapus semua sekaligus lewat tombol **Hapus Contoh** (tidak muncul ulang otomatis), atau dimuat lagi dari menu titik tiga.

### Peningkatan
- **Edit & Hapus Transaksi Akurat**: Mengubah nominal, tanggal, arah (Debet/Kredit), atau menghapus mutasi kini otomatis menghitung ulang seluruh saldo berjalan dan saldo akhir di Firestore.
- **Pembaruan Aturan Keamanan Firestore**: Mendukung penyimpanan alamat hingga 160 karakter, pengeditan transaksi penuh, dan sinkronisasi nama rekening pada riwayat mutasi.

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
