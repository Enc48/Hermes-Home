<p align="center">
  <a href="https://knxxy205.github.io/hermes-home-website/"><img src="image/v1.5/cover.png" width="100%" alt="Hermes Home untuk Android bersama Kedip, Terminal, Folder, dan Hermes" /></a>
</p>

<p align="center"><a href="README.md">English</a> · <strong>Bahasa Indonesia</strong></p>

<p align="center">
  <strong>Halo, aku Kedip!</strong><br />
  Cek kondisi server dari HP, pindahkan berkas lewat SFTP, lalu buka terminal SSH saat ada yang perlu dibereskan.
</p>

<p align="center">
  <a href="https://github.com/knxxy205/Hermes-Home/releases/download/v1.5.0-beta.1/Hermes-Home-v1.5.0-beta.1.apk"><img src="image/v1.4/download.png" width="188" alt="Unduh APK beta" /></a><br />
  <sub><a href="https://github.com/knxxy205/Hermes-Home/releases/tag/v1.5.0-beta.1">v1.5.0-beta.1 · Catatan rilis dan SHA-256</a>　·　Android 7.0+　·　<a href="LICENSE">GPL-3.0-only</a></sub>
</p>

<p align="center">
  <a href="https://knxxy205.github.io/hermes-home-website/#demo"><strong>Coba demo</strong></a>　·　<a href="#mulai-pakai">Mulai pakai</a>　·　<a href="#pembaruan-aplikasi">Cara update</a>　·　<a href="docs/user-guide.md">Panduan lengkap</a>　·　<a href="CHANGELOG.md">Changelog</a>　·　<a href="https://github.com/knxxy205/Hermes-Home/issues">Laporkan bug</a>
</p>

<p align="center"><sub>Sudah pakai versi resmi 1.4? Buka <strong>Setelan → Pembaruan aplikasi → Cek pembaruan</strong>.</sub></p>

## Yang baru di 1.5

Pilih satu dari **sembilan maskot** untuk tiap profil server. Di Berkas, kamu bisa membedakan **17 jenis file dan folder** lewat ilustrasinya. Di Hermes Chat, ganti provider langsung dari pemilih model. Saat kamu membuka riwayat, ketuk **Obrolan baru** untuk kembali ke draf yang belum terkirim selama aplikasi masih terbuka.

<p align="center">
  <img src="image/v1.5/home.png" width="30%" alt="Beranda dengan statistik server dan jumlah container Docker" />
  &nbsp;
  <img src="image/v1.5/terminal.png" width="30%" alt="Terminal dengan daftar perintah tersimpan" />
  &nbsp;
  <img src="image/v1.5/files.png" width="28.7%" alt="Daftar folder dan file server lewat SFTP" />
</p>

| Menu | Yang bisa kamu lakukan |
| :--- | :--- |
| <img src="image/v1.5/server.svg" width="32" alt="" /> **Beranda** | Cek CPU, RAM, disk, uptime, dan container Docker yang berhenti. Buka layanan web favorit tanpa memasang agen pemantauan di server. |
| <img src="image/v1.5/shell.svg" width="32" alt="" /> **Terminal** | Buka hingga lima sesi SSH dan terminal HP sekaligus. Cari teks, salin bagian tertentu, simpan perintah, dan tinjau tempelan beberapa baris sebelum dikirim. |
| <img src="image/v1.5/folder.svg" width="32" alt="" /> **Berkas** | Cari file di subfolder, lihat pratinjau, unggah beberapa file di latar belakang, dan ulangi transfer yang gagal. |
| <img src="image/v1.5/hermes.svg" width="32" alt="" /> **Hermes** | Kirim foto atau Markdown, balas pesan lama, dan salin kode. Pindah mode tanpa kehilangan draf. |
| <img src="image/v1.5/gift.svg" width="32" alt="" /> **Setelan** | Ganti profil server, buat cadangan terenkripsi, pilih bahasa dan tema, lalu aktifkan notifikasi pembaruan. |

<details>
<summary><strong>Lihat koneksi baru, percakapan, dan setelan</strong></summary>

<p align="center">
  <img src="image/v1.4/connect.png" width="30%" alt="Pilihan koneksi SSH dan Terminal HP" />
  &nbsp;
  <img src="image/v1.5/chat.png" width="28.7%" alt="Halaman awal Hermes Chat dengan saran pertanyaan" />
  &nbsp;
  <img src="image/v1.5/settings.png" width="30%" alt="Profil server dan pengaturan pembaruan aplikasi" />
</p>

</details>

<sub>Tampilan aplikasi memakai data contoh. Gambar dialog koneksi berasal dari versi 1.4.</sub>

## Mulai pakai

Pasang APK resmi dari [rilis terbaru](https://github.com/knxxy205/Hermes-Home/releases/latest), lalu buka kunci aplikasi. Kamu bisa mulai dari salah satu cara ini.

### Coba tanpa server

Buka **Terminal** dan pilih **Terminal HP**. Kalau sudah ada sesi yang terbuka, ketuk **+** dulu. Ketik `pwd` untuk melihat direktori kerja. Terminal ini menjalankan `/system/bin/sh` milik Android, tanpa root dan tanpa paket Termux. Shell punya izin yang sama dengan aplikasi, jadi jalankan hanya perintah yang kamu pahami.

### Hubungkan homeserver

1. Pastikan HP bisa menjangkau server lewat LAN atau VPN yang sudah dikonfigurasi, misalnya Tailscale.
2. Buka **Setelan → Profil server → Koneksi SSH**. Masukkan host, port, nama pengguna, dan kata sandi, lalu simpan.
3. Hubungkan dari **Terminal**. Cocokkan sidik jari kunci host dengan sumber tepercaya sebelum menyetujuinya.
4. Buka **Beranda** untuk melihat statistik Linux atau **Berkas** untuk mengakses file. SFTP harus aktif di server. Daftar Docker mengikuti izin akun SSH kamu.

### Pilih AI dan mode chat

Di **Setelan → Profil server → Provider & model**, pilih OpenAI, Gemini, Claude, OpenRouter, 9router, atau endpoint lain yang kompatibel dengan OpenAI. Gunakan akun atau server milikmu sendiri. Chat tidak memerlukan koneksi SSH.

- **⋮ → Server & Web** untuk administrasi server, Docker, jaringan, dan pembuatan website. Ini mode bawaan.
- **⋮ → Bebas** untuk topik umum. Pilihan ini mengubah instruksi model, bukan menghapus riwayat. Kepatuhan pada batas topik bergantung pada model.

Contoh: buka `compose.yaml` di **Berkas**, pilih **Tanya Hermes**, lalu periksa draf dan tujuan pengiriman. Hapus informasi sensitif sebelum bertanya, *“Container mana yang memakai volume ini?”* File baru dikirim saat kamu menekan **Kirim**.

Tombol **+** di chat menerima satu foto hingga **25 MB** atau file teks UTF-8 hingga **512 KB**, termasuk `.md` dan `.txt`. Gunakan model yang mendukung gambar untuk foto. Perintah dari chat perlu konfirmasi sebelum dijalankan di server. Untuk Terminal HP, perintah masuk ke editor agar bisa diperiksa dulu.

## Pembaruan aplikasi

**Masih pakai 1.3.x?** Unduh dan pasang APK resmi terbaru satu kali di atas versi lama. Jangan hapus aplikasi atau datanya. Versi **Preview** terpasang terpisah dan tidak berbagi profil maupun chat dengan versi resmi.

1. Buka **Setelan → Pembaruan aplikasi → Cek pembaruan**.
2. Aktifkan **Cek otomatis** dan izinkan notifikasi jika ingin diberi tahu. Saat online, Android menjadwalkan pengecekan versi sekitar 12 jam sekali. APK tidak diunduh otomatis.
3. Simpan pekerjaan di terminal. Ketuk **Unduh pembaruan**, izinkan instalasi dari aplikasi ini jika diminta, lalu pilih **Pasang** dan konfirmasi di Android.

Aplikasi memeriksa ukuran file, SHA-256, nama paket, versi, kompatibilitas Android, dan tanda tangan APK. Jika tanda tangan berbeda, jangan hapus aplikasi lama untuk melewati peringatan.

## Privasi dan batasan beta

Kredensial SSH, kunci API, dan riwayat chat disimpan secara lokal dengan enkripsi AES-GCM dan Android Keystore. Pesan dan lampiran yang dikirim akan diterima oleh penyedia AI pilihanmu. Jangan unggah kredensial atau log pribadi ke issue publik.

Login SSH saat ini memakai kata sandi. Unduhan folder belum didukung, dan unduhan file tidak otomatis berlanjut jika proses aplikasi berhenti. Peralihan versi dengan data lama masih perlu diuji di HP fisik.

[Privasi](PRIVACY.md) · [Keamanan](SECURITY.md) · [Panduan build](docs/user-guide.md#build-and-test) · [Changelog](CHANGELOG.md) · [Lisensi GPL-3.0-only](LICENSE) · [Komponen pihak ketiga](THIRD_PARTY_NOTICES.md)

<p align="center"><img src="image/v1.5/guard.svg" width="116" alt="" /><br /><sub>Server aman? Waktunya istirahat.　·　<a href="https://knxxy205.github.io/hermes-home-website/">Website</a></sub></p>
