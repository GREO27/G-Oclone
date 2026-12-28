# G'Oclone

Jalankan beberapa salinan independen dari aplikasi Android yang sama di dalam satu *container* virtualisasi *userspace* yang terisolasi—tanpa *root*, tanpa iklan, tanpa pelacak, dan tanpa batas jumlah kloning.

**G'Oclone** adalah *fork* lanjutan dari MaxCloner (berbasis [ALEX5402/NewBlackbox](https://github.com/ALEX5402/NewBlackbox) dan mesin virtual BlackBox), dengan fokus pada privasi yang lebih bersih, penghapusan *log collector*, serta dukungan penuh *split APK*.

## Instalasi

Unduh APK terbaru dari halaman [Releases](https://github.com/GREO27/G-Oclone/releases):

> Google Play Protect dapat menandai mesin kloning aplikasi sebagai kategori berisiko. Jika muncul peringatan, ketuk **Detail selengkapnya → Tetap instal**.

### Pembaruan Otomatis via Obtainium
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
