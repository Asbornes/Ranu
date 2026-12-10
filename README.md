# Ranu untuk Android

Unduh satu video publik melalui tautan TikTok, Instagram Reels, YouTube, Shorts, atau situs lain yang dikenali yt-dlp. Aplikasi memproses berkas di perangkat. Target perangkat adalah Android 10 ke atas dengan CPU ARM64 atau emulator x86_64.

## Membuat APK di Windows

1. Ekstrak ZIP lalu buka folder Ranu di VS Code. Pasang Android Studio beserta Android SDK di laptop.
2. Di Android Studio buka **SDK Manager**. Pasang Android SDK Platform 36. Pada **SDK Tools** aktifkan **Show Package Details**, lalu pasang Android SDK Build-Tools 35.0.0 dan NDK (Side by side) 28.2.13676358. Terima lisensinya.
3. Di terminal PowerShell pada folder yang berisi Bangun-APK.ps1, jalankan perintah di bawah. Build pertama memerlukan internet untuk mengambil Gradle dan dependensi. Skrip mendeteksi JDK bawaan Android Studio jika JAVA_HOME kosong. Jika memakai JDK tersendiri gunakan JDK 17 atau 21.
   
   ```powershell
   powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\Bangun-APK.ps1
   ```

   Jika Windows menandai skrip hasil ekstraksi sebagai unduhan, tinjau isinya, lalu gunakan Properties → Unblock pada berkas skrip tersebut. Setelah proses sukses APK ada di `app/build/outputs/apk/debug/app-debug.apk`.
4. Salin APK ke HP lalu buka untuk memasangnya. Untuk instalasi via USB debugging jalankan `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## Opsi build lewat GitHub

Simpan isi folder Ranu di root repository milikmu, termasuk .github/workflows/apk.yml. Di tab Actions pilih **Bangun APK Android**. Setelah build berhasil, unduh artefak **Ranu-Android**, ekstrak, lalu pasang APK di dalamnya.

## Mengunduh

1. Tempel tautan di Ranu, atau gunakan **Bagikan → Ranu** di aplikasi sumber.
2. Ranu menyiapkan pratinjau secara otomatis. Periksa judul, gambar, durasi, dan perkiraan ukuran jika tersedia. Ukuran akhir dapat berubah setelah konversi.
3. Pilih MP4, MKV, atau WebM untuk video. Resolusi diambil dari dimensi asli yang dilaporkan sumber, termasuk untuk konten vertikal. Untuk audio, pilih MP3, M4A, Opus, AAC, Vorbis (OGG), FLAC, atau WAV. Bitrate lossy adalah target encoder.
4. Jika tersedia, pilih satu bahasa subtitle manual atau otomatis. Ranu menyimpan subtitle sebagai berkas SRT atau VTT terpisah di samping media.
5. Tekan **Unduh sekarang**. Izinkan notifikasi untuk melihat progres dan hasil saat aplikasi berada di latar belakang. Unduhan dapat dibatalkan dari aplikasi atau notifikasi sebelum penyimpanan dimulai.
6. Buka tab **Riwayat** untuk memutar media atau menghapus berkas dari perangkat.

Penggabungan video dan audio serta konversi membutuhkan ruang sementara. Durasi konversi bergantung pada ukuran video dan kecepatan HP. Saat aplikasi dibuka, Ranu memeriksa pembaruan mesin sebelum menyiapkan pratinjau pertama. Jika pembaruan gagal, Ranu menggunakan mesin yang sudah terpasang. Konten yang membutuhkan sesi login, siaran langsung aktif, dan media ber-DRM berada di luar cakupan versi ini. Video tanpa track subtitle tidak menampilkan pilihan bahasa.

## Pengaturan

Pilih folder tujuan melalui pemilih folder Android. Lokasi awal adalah **Download/Ranu**. Aktifkan **Deteksi Tautan Otomatis** untuk mengambil tautan dari clipboard ketika Ranu dibuka. **Unduh Hanya Lewat Wi-Fi** membatasi transfer media dan menghentikan unduhan jika koneksi Wi-Fi terputus.

**Bersihkan Cache** membersihkan folder sementara unduhan. **Hapus Semua Riwayat** mengosongkan daftar dan mempertahankan berkas di perangkat. Tema tersedia dalam pilihan **Terang**, **Gelap**, dan **Ikuti Sistem**.

## Komponen

Antarmuka Kotlin native, penyimpanan Android MediaStore, ekstraksi yt-dlp dan pemrosesan FFmpeg melalui youtubedl-android 0.18.1. Kode proyek Ranu menggunakan GPL-3.0. Sumber upstream dan informasi lisensi komponen tersedia di https://github.com/yausername/youtubedl-android, https://github.com/yt-dlp/yt-dlp dan https://ffmpeg.org/legal.html.
