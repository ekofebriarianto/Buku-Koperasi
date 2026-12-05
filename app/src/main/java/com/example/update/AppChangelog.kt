package com.example.update

data class ChangelogRelease(
    val versionName: String,
    val releaseDate: String,
    val highlights: List<String>
)

object AppChangelog {
    val entries: List<ChangelogRelease> = listOf(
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
