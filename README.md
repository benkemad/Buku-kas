# Buku Kas

Aplikasi Android untuk mencatat pemasukan dan pengeluaran. Semua data disimpan di HP. Aplikasi ini jalan tanpa akun dan tidak punya izin internet.

## Pasang di HP

1. Buka tab **Releases** di repo ini dari browser HP.
2. Unduh `buku-kas.apk` dari rilis paling atas, lalu buka filenya.
3. Kalau Android bertanya, izinkan browser memasang aplikasi.

Untuk memperbarui, pasang APK yang baru di atas yang lama. Catatan tetap ada. Jangan hapus aplikasinya dulu, karena catatan ikut terhapus.

## Fitur

- Catat uang masuk dan keluar dengan papan angka, kategori, tanggal, dan catatan.
- Saldo, batas belanja bulanan, dan grafik harian.
- Rekap per kategori, enam bulan terakhir, dan perbandingan dengan bulan lalu.
- Ekspor ke Excel, salin ringkasan, buat dan pulihkan cadangan.

## Cadangan

Menu **Atur > Buat cadangan** menyimpan satu file `.json` ke lokasi pilihan, termasuk Google Drive. **Pulihkan cadangan** menggabungkan isinya dengan catatan yang sudah ada, tanpa dobel.

## Isi repo

| Lokasi | Isi |
| --- | --- |
| `app/src/main/assets/` | Tampilan dan logika aplikasi (HTML, CSS, JavaScript) |
| `app/src/main/java/` | Pembungkus Android: simpan file, pemilih file, tombol kembali |
| `.github/workflows/apk.yml` | Membangun, menguji di emulator, dan merilis APK tiap ada perubahan di `main` |

Untuk mencoba tampilannya di komputer, jalankan `python3 -m http.server -d app/src/main/assets`, lalu buka `http://localhost:8000`. Di browser, data disimpan di localStorage.

## Kunci tanda tangan

APK ditandatangani dengan `app/debug.keystore`, kunci debug dengan sandi umum `android`. Kunci ini sengaja disimpan di repo supaya setiap APK baru bisa dipasang di atas yang lama. Artinya siapa pun bisa membuat APK dengan tanda tangan yang sama, jadi pasang APK hanya dari Releases di repo ini. Sebelum dibagikan luas atau masuk Play Store, buat kunci rilis sendiri dan simpan di GitHub Secrets.

## Lisensi pihak ketiga

Marcellus dan Albert Sans (SIL OFL 1.1), ikon Lucide (ISC), SheetJS Community Edition (Apache 2.0). Teksnya ada di `app/src/main/assets/licenses/`.
