# AbsensiOnlineV1

Fondasi aplikasi absensi Android untuk 20–100 pengguna dan 2–5 lokasi kantor.

## Isi tahap 1
- Dashboard Android menggunakan Kotlin + Jetpack Compose.
- Navigasi Beranda, Riwayat, dan Profil.
- Placeholder tombol absen masuk dan pulang.
- Struktur Gradle Kotlin DSL.

## Konfigurasi
- Package: `com.absensionline.app`
- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Java/JVM: 17
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21

## Membuka project
1. Ekstrak ZIP.
2. Buka folder `AbsensiOnlineV1` melalui Android Studio.
3. Pastikan JDK 17 dan Android SDK 35 tersedia.
4. Jalankan Gradle Sync.
5. Jalankan konfigurasi `app` pada emulator atau perangkat Android.

Catatan: project ini belum menyertakan Gradle Wrapper. Android Studio dapat membuka project dan menggunakan instalasi Gradle yang sesuai. Untuk build otomatis GitHub Actions, tambahkan Gradle Wrapper pada tahap penyiapan build.

## Belum tersedia pada tahap 1
Login, Supabase, GPS, QR dinamis, kamera selfie, dashboard admin, dan ekspor Excel.
