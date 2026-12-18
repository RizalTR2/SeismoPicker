# SeismoPicking

Aplikasi Android Kotlin untuk picking fase P dan S pada tiga komponen gelombang X, Y, Z.

## Fitur
- Memuat file ASCII/TXT secara terpisah untuk X, Y, dan Z.
- Menampilkan tiga waveform.
- Tap pada waveform untuk memilih sample; tombol Pick P / Pick S menyimpan waktu pada komponen aktif.
- Garis picking ditampilkan pada ketiga chart.
- Pan dan pinch-zoom disinkronkan antar-chart.
- Undo, Clear, dan ekspor satu file TXT.

## Format input yang didukung
Parser membaca baris teks yang memiliki setidaknya satu kolom numerik. Pemisah kolom yang didukung: koma, titik koma, tab, atau spasi. Kolom numerik terakhir digunakan sebagai amplitudo. Jika ada kolom pertama sebelum amplitudo, kolom pertama disimpan sebagai label waktu.

Contoh CSV:
```text
Time,Count
00:00:00.000,123
00:00:00.010,128
00:00:00.020,119
```

Contoh ASCII dua kolom dipisahkan spasi:
```text
Time Count
00:00:00.000 123
00:00:00.010 128
00:00:00.020 119
```

Baris header dan komentar non-numerik akan dilewati. Untuk data tiga komponen, pilih file X pada Load X, file Y pada Load Y, dan file Z pada Load Z.

## Catatan sinkronisasi
Sinkronisasi horizontal dan posisi picking menggunakan nomor sample (indeks). Karena itu, file X, Y, dan Z harus berasal dari rekaman yang sama, memiliki interval sampling yang sama, dan memiliki awal waktu/sample yang sejajar agar garis picking mewakili waktu yang sama secara fisik. Aplikasi belum melakukan resampling atau koreksi perbedaan sample rate.

## Membuka dan membangun APK
1. Ekstrak ZIP.
2. Buka Android Studio, pilih **Open**, lalu pilih folder `SeismoPicking`.
3. Tunggu Gradle Sync selesai. Gunakan JDK 17 jika diminta.
4. Pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Setelah berhasil, pilih **locate** pada notifikasi build. APK debug biasanya berada di `app/build/outputs/apk/debug/app-debug.apk`.
6. Pindahkan APK ke ponsel Android dan instal. Jika diminta, izinkan instalasi dari sumber tersebut.

Minimum Android: API 24 (Android 7.0). Compile SDK: 35.
