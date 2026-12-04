package com.example.update

data class ChangelogRelease(
    val versionName: String,
    val releaseDate: String,
    val highlights: List<String>
)

object AppChangelog {
    val entries: List<ChangelogRelease> = listOf(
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
