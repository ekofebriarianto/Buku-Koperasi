package com.example.update

data class ChangelogRelease(
    val versionName: String,
    val releaseDate: String,
    val highlights: List<String>
)

object AppChangelog {
    val entries: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            versionName = "1.3.1",
            releaseDate = "6 Des 2026",
            highlights = listOf(
                "Desain ulang Dashboard modern: sapaan sesuai waktu berlatar aurora lembut, kartu saldo dinamis bermotif gelombang buku tabungan & bar rasio masuk/keluar yang otomatis mengecil saat di-scroll, pil aksi cepat kenyal, kartu rekening geser (bisa diubah ke mode daftar ringkas), kotak Bento donat porsi saldo interaktif, serta linimasa aktivitas dengan filter Semua/Masuk/Keluar.",
                "Mode Tamu (Guest Mode): bisa langsung masuk dan mencatat tabungan di penyimpanan lokal HP tanpa login Google, lengkap dengan auto-backup terpisah dan opsi migrasi data saat login Google nanti.",
                "Pilihan transaksi Bunga (BNG) di form catatan tabungan & edit mutasi, lengkap dengan nominal cepat khusus bunga (5rb–100rb), deteksi otomatis struk bunga, lencana emas Bunga, serta filter Bunga di Buku Tabungan.",
                "Grafik saldo kini bisa disembunyikan secara halus (Tutup / Lihat) dengan animasi lipat, ikon panah berputar, dan strip ringkas berisi persentase tren & mini sparkline (status tersimpan otomatis), plus nilai tertinggi dan garis panduan putus-putus saat dibuka.",
                "Perapihan deretan tulisan & angka tabular (tnum) di tabel Buku Tabungan agar kolom TGL, DEBET/KREDIT, dan SALDO sejajar presisi, serta penghapusan tombol ganda Scan/Manual di bawah sampul rekening.",
                "Perbaikan form scan agar data struk atau input manual sebelumnya tidak muncul kembali saat melakukan scan baru."
            )
        ),
        ChangelogRelease(
            versionName = "1.3.0",
            releaseDate = "5 Des 2026",
            highlights = listOf(
                "Scan struk 100% offline dengan ML Kit OCR — lebih cepat, akurat membaca nota koperasi/bank, tanpa kuota internet maupun token AI.",
                "Firebase mode offline-first: transaksi & auto-backup harian berjalan instan di lokal HP; koneksi cloud hanya aktif saat tekan Backup Cloud atau Restore Cloud (ada indikator titik jika ada data belum di-backup).",
                "Card saldo di Beranda, daftar rekening, dan sampul Buku Tabungan kini lebih compact serta fixed (tetap muncul di atas saat daftar digeser).",
                "Perbaikan loading simpan macet dengan penyimpanan lokal instan, pencegahan double-tap, dan form hanya dibersihkan jika simpan berhasil.",
                "Notifikasi status simpan, validasi, sinkron cloud, dan error kini memakai Toast native Android yang cepat dan jelas."
            )
        ),
        ChangelogRelease(
            versionName = "1.2.2",
            releaseDate = "5 Des 2026",
            highlights = listOf(
                "Perbaikan ikon aplikasi agar logo tampil normal di layar utama HP (Android 8+) dengan skala rapi di zona aman dan aset PNG kotak/bulat semua resolusi.",
                "Perbaikan gagal cek update HTTP 403 dengan cache ETag serta fallback otomatis ke redirect web GitHub Releases tanpa batas kuota API.",
                "Pesan error pembaruan lebih jelas (termasuk info estimasi waktu reset kuota jika dibatasi)."
            )
        ),
        ChangelogRelease(
            versionName = "1.2.1",
            releaseDate = "5 Des 2026",
            highlights = listOf(
                "Fitur Backup & Restore ke folder backups/BukuKoperasi (bisa pilih folder sendiri, bagikan file JSON, dan pratinjau mode Ganti Semua / Tambahkan).",
                "Auto-backup otomatis menimpa 1 file (buku_koperasi_backup.json) setiap ada perubahan agar tidak menumpuk banyak file.",
                "Dukungan restore file backup lama (kopera_backup.json) lengkap dengan perbaikan otomatis tanggal tidak valid dan saldo awal agar saldo akhir persis sesuai.",
                "Tampilan tabel mutasi Buku Tabungan kini pas di layar tanpa scroll kanan-kiri dengan urutan tanggal terbaru di atas.",
                "Auto-update in-app otomatis mengarah ke repo ekofebriarianto/Buku-Koperasi dengan popup pemberitahuan saat rilis baru tersedia."
            )
        ),
        ChangelogRelease(
            versionName = "1.2.0",
            releaseDate = "5 Des 2026",
            highlights = listOf(
                "Desain baru futuristik (Obsidian Vault dark mode & Frosted Titanium light mode) khusus catatan tabungan pribadi.",
                "Kartu Total Saldo Gabungan dengan tombol sembunyikan/tampilkan saldo, total nabung, total tarik, dan grafik tren halus.",
                "Database rekening lengkap: nama bank/koperasi, nomor rekening (bisa disalin), dan alamat hingga 160 karakter.",
                "Tampilan detail rekening model Buku Tabungan (Tgl, Keterangan, Debet, Kredit, Saldo otomatis berurutan), cetak PDF & bagikan rekap.",
                "Input langsung dari dalam detail rekening via Scan Struk AI (mendukung slip bank & koperasi) atau Catat Manual dengan pemilih tanggal & nominal cepat.",
                "Edit & hapus transaksi penuh dengan hitung ulang saldo otomatis, plus data contoh yang bisa diedit, dihapus sekaligus, atau dimuat ulang kapan saja."
            )
        ),
        ChangelogRelease(
            versionName = "1.1.2",
            releaseDate = "4 Des 2026",
            highlights = listOf(
                "Notifikasi detail (popup, Toast & kartu peringatan) saat login Google gagal beserta info SHA-1/SHA-256 APK.",
                "Tombol Cek Status Login di layar masuk dan perbaikan agar cek sesi otomatis tidak menahan tombol login.",
                "Perbaikan workflow rilis GitHub Actions dengan progres build yang lebih informatif."
            )
        ),
        ChangelogRelease(
            versionName = "1.1.1",
            releaseDate = "30 Nov 2026",
            highlights = listOf(
                "Pembaruan Application ID resmi menjadi com.bukukoperasi.tingwe untuk rilis APK/AAB.",
                "Sinkronisasi ulang konfigurasi Firebase Auth, Firestore, dan AI Logic untuk ID paket baru."
            )
        ),
        ChangelogRelease(
            versionName = "1.1.0",
            releaseDate = "29 Nov 2026",
            highlights = listOf(
                "In-App Update langsung dari GitHub Releases dengan pratinjau What's New.",
                "Riwayat versi & changelog terintegrasi di dasbor aplikasi.",
                "Dukungan auto-release APK/AAB di GitHub Actions beserta catatan rilis otomatis."
            )
        ),
        ChangelogRelease(
            versionName = "1.0",
            releaseDate = "29 Nov 2026",
            highlights = listOf(
                "Dasbor Multi-Koperasi dengan total tabungan, grafik saldo, dan rincian Simpanan Pokok, Wajib & Sukarela.",
                "Scan Struk OCR AI (Gemini) dan Input Manual Cepat dengan form konfirmasi.",
                "Buku Tabungan resmi (Passbook View) dengan paraf verifikasi, pencarian, filter periode, dan cetak PDF."
            )
        )
    )
}
