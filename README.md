# G'Oclone
adalah aplikasi clone berbasis container untuk menjalankan beberapa akun dari aplikasi yang sama dalam satu perangkat. Setiap clone berjalan di ruang terpisah dengan data yang tidak saling bercampur. _Aplikasi ini tidak memiliki iklan, pelacak (tracker), maupun koneksi ke server eksternal._

**Fitur:**

- Menggandakan aplikasi yang sama berkali-kali dalam ruang terpisah dengan data mandiri.

- Dukungan Layanan Google Play yang bisa dipasang per ruang, lengkap dengan pilihan ruang dan info ukuran data.

- Permintaan izin bertahap: izin notifikasi diminta di awal, sedangkan izin lainnya hanya diminta saat aplikasi clone yang membutuhkannya dibuka.

- Tampilan antarmuka dan dialog bergaya Material 3

**Catatan keamanan:**

**Deteksi Riskware:** Beberapa antivirus mungkin menandai aplikasi ini sebagai riskware karena cara kerjanya yang menggunakan **_virtualisasi/hook,_** target Android 9, dan daftar izin yang banyak. Ini **_bukan malware,_** melainkan pola teknis yang umum pada aplikasi cloner.

**Batasan penggunaan:** Jangan gunakan untuk **_m-banking, e-wallet, atau akun utama._** Aplikasi yang berjalan di dalam container juga berisiko **_dibatasi_** atau **_diblokir_** oleh layanan aslinya.

**Penyimpanan data:** _Menghapus G'Oclone atau membersihkan data aplikasinya akan menghapus seluruh aplikasi clone beserta datanya._

**G'Oclone** ini *fork* lanjutan dari MaxCloner (berbasis [ALEX5402/NewBlackbox](https://github.com/ALEX5402/NewBlackbox) dan mesin virtual BlackBox), dengan fokus pada privasi yang lebih bersih, penghapusan *log collector*, serta dukungan penuh *split APK*.

## Instalasi

Unduh APK terbaru dari halaman [Releases](https://github.com/GREO27/G-Oclone/releases):

> Google Play Protect dapat menandai mesin kloning aplikasi sebagai kategori berisiko. Jika muncul peringatan, ketuk **Detail selengkapnya → Tetap instal**.

* **Pembaruan Otomatis via Obtainium**
Tambahkan URL `https://github.com/GREO27/G-Oclone` ke [Obtainium](https://github.com/ImranR98/Obtainium) untuk melacak rilis terbaru secara otomatis.

## Perubahan Utama & Catatan Privasi

* **Dukungan Split APK (Android App Bundle):** Mengekstrak *native library* (`.so`) dan *resource* dari seluruh file `split_config.<abi>.apk`, bukan hanya dari *base APK*.
* **Lebih bersih:** Seluruh pengumpul log (*log collectors*) telah dihapus; tidak mengandung SDK iklan maupun pelacak pihak ketiga.
* **Alasan banyaknya izin teknis:** *Container* virtualisasi membutuhkan deklarasi izin yang luas di dalam manifes host karena **identitas kloning yang berbagi (*shared clone identity*)**, ***virtualization hooks***, **komponen *stub***, serta `targetSdkVersion` yang dikunci di **28 (Android 9)**—sehingga aplikasi host wajib mendeklarasikan izin yang mungkin diminta oleh aplikasi mana pun yang dikloning di dalamnya.

## Kredit & Lisensi

Dikembangkan dan dikelola oleh **GREO27**. Dibangun di atas proyek:
* **MaxCloner**
* **[ALEX5402/NewBlackbox](https://github.com/ALEX5402/NewBlackbox)**
* Mesin virtual **BlackBox**

Dilisensikan di bawah **Apache License 2.0** — lihat file [LICENSE](LICENSE) dan [NOTICE](NOTICE) untuk rinciannya.
