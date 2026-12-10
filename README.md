# Ranu untuk Android
**[⬇ Unduh Ranu untuk Android (.apk)](https://github.com/Asbornes/Ranu/releases/latest/download/Ranu.apk)**

Ranu adalah aplikasi Android untuk menyimpan video publik atau audionya agar bisa diputar kembali secara luring. Kamu bisa membagikan tautan dari TikTok, Instagram Reels, YouTube Shorts, dan situs lain yang didukung langsung ke Ranu. Pengunduhan dan konversi berlangsung di perangkatmu.

## Sebelum mengunduh

Saat kamu menempelkan tautan, Ranu otomatis menyiapkan pratinjau. Jika informasinya tersedia, kamu bisa melihat gambar, judul, durasi, dan perkiraan ukuran berkas. Unduhan dimulai setelah kamu memilih **Unduh sekarang**.

Untuk video, tersedia pilihan MP4, MKV, dan WebM dengan resolusi sesuai sumber. Kalau hanya ingin mendengarkan audionya, kamu bisa memilih format seperti MP3, M4A, atau FLAC. Video yang menyediakan subtitle juga dapat disimpan bersama berkas teks terpisah dalam format SRT atau VTT.

## Saat dan sesudah mengunduh

- **Progres dan notifikasi.** Pantau transfer dari layar unduhan atau notifikasi Android. Kamu bisa membatalkannya sebelum tahap penyimpanan dimulai. Ranu memberi tahu saat unduhan selesai atau gagal.
- **Riwayat.** Cari unduhan berdasarkan nama, saring berdasarkan situs asal, lalu ketuk judul untuk memutarnya. Kamu juga bisa menghapus berkas yang dipilih dari perangkat.
- **Folder tujuan.** Secara bawaan, hasil unduhan tersimpan di `Download/Ranu`. Kamu bisa memilih folder lain di Pengaturan.

## Sesuai kebiasaanmu

Di tab **Pengaturan**, kamu bisa mengaktifkan deteksi tautan dari clipboard agar Ranu langsung menyiapkan pratinjau ketika dibuka. Pilihan **Unduh Hanya Lewat Wi-Fi** menghentikan transfer jika Wi-Fi terputus. Tersedia juga tema terang, gelap, atau mengikuti sistem, semuanya dengan aksen hijau danau.

**Bersihkan Cache** membersihkan sisa berkas sementara. Jika ingin mengosongkan daftar unduhan sambil menyimpan koleksimu, **Hapus Semua Riwayat** menghapus catatan dan mempertahankan file video serta audio di perangkat.

## Tentang proyek

Ranu 1.2 mendukung Android 10 ke atas pada perangkat ARM64 dan emulator x86_64. Aplikasi ini ditujukan untuk tautan satu video publik yang bisa diakses tanpa login. Ketersediaan unduhan, resolusi, dan subtitle bergantung pada situs sumber.

Ranu dibangun dengan Kotlin. Mesin yt-dlp membaca tautan media, sedangkan FFmpeg menangani penggabungan dan konversi melalui youtubedl-android. [yt-dlp](https://github.com/yt-dlp/yt-dlp) · [FFmpeg](https://ffmpeg.org/legal.html) · [youtubedl-android](https://github.com/yausername/youtubedl-android)

Kode sumber Ranu menggunakan lisensi [GNU GPL v3](LICENSE).
