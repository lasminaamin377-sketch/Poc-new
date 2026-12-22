=== 0.19-tampilan (versionCode 19) ===
Hanya tampilan; logika mic, root, pemicu, dan penjaga tidak diubah.
- Gaya gelap modern: kartu bulat bergaris tipis, satu warna aksen hijau-tosca, teks kecil dan rapi (12-14 sp).
- Judul bagian punya ikon bulat kecil; status atas berbentuk pil; tombol MULAI/STOP lebih tinggi (56 dp) dengan efek tekan.
- Slider volume berwarna aksen dengan area sentuh 40 dp; saklar tinggi 48 dp, aksen saat hidup.
- Pilihan (spinner) dibungkus kotak bulat dengan panah; daftar pilihan berteks kecil dan lega.

=== 0.18-pemicu (versionCode 18) ===
Ide pengguna: popup mungkin tidak perlu; cukup ada penjaga di "dapur" (service root).
- Pengintai di service root: tiap 100 ms cek perekam aktif (UID). Saat aplikasi siaran terpilih BARU mulai merekam
  (live/rekam dipencet) -> urutan pemicu setelah jeda 0,6 dtk:
    posisi 1 (jalan)   : stop, start            = 1 > 0 > 1
    posisi 0 (berhenti): start, stop, start     = 0 > 1 > 0 > 1
  Nilai akhir selalu START. Jeda antar-pemicu minimal 4 dtk.
- Parameter MULAI terakhir disimpan di service root (lastCfg) supaya pemicu bisa start sendiri.
- Switch "Pemicu siar/rekam" (default hidup) di kartu Siaran & monitor; wajib memilih Aplikasi siaran.
- Jendela kecil (0.17) dijadikan cadangan, default MATI (switch "Cadangan: jendela kecil").
- Layar utama tidak lagi mematikan layanan mic pada jeda berhenti < 3 dtk (pemicu stop/start).
- MicService: startForeground yang ditolak sistem tidak lagi membuat aplikasi crash.

=== 0.17-jangkar (versionCode 17) ===
Masalah: saat aplikasi siar/rekam mulai, sistem membisukan mic dan menghentikan internal karena DBX tidak tampil di layar.
Temuan pengguna: bila DBX dibuka sebagai jendela popup lalu kedua input diaktifkan ulang, siaran menerima keduanya lagi.
Baru:
- PopupActivity: jendela kecil "jangkar" (status mic, tombol Aktifkan ulang = STOP lalu MULAI, Tutup).
- Penjaga di service root: tiap 1 dtk cek aliran mic; bila berhenti/tersendat atau nol-murni 2 dtk berturut-turut,
  root membuka PopupActivity lewat "am start --windowingMode 5" (jendela mengambang; cadangan: tanpa windowingMode)
  dengan extra auto=true -> otomatis mengaktifkan ulang. Jeda ulang minimal 10 dtk; masa tenang 6 dtk setelah MULAI.
- Switch "Jaga otomatis" di kartu Mikrofon (cfg bertambah 1 angka di akhir; default hidup).
- Tombol "Uji jendela pengaktif" di Alat uji.
Catatan: hanya untuk sumber mic "Di aplikasi ini". Catatan status menulis hasil peluncuran jendela.

=== 0.16-lowlat-ui (versionCode 16) ===
Latensi mic:
- Blok mixer 10 ms -> 5 ms (FRAMES 240). Pre-buffer mic 2 blok (10 ms), antrean mic dirapikan di 6 blok.
- Antrean monitor dan virtual-mic dipangkas: maks ~20 ms, sisa ~10 ms (dulu 120 / 60 ms).
- Buffer AudioTrack monitor dan virtual-mic dimulai sekecil mungkin (2x burst perangkat) dan membesar otomatis
  selangkah demi selangkah hanya bila terjadi underrun (AdaptBuf).
- Jalur internal / balik broadcast: toleransi jitter tetap sama dalam milidetik (blok kini 5 ms).
- Layar menampilkan angka Tunda mic -> headset (perkiraan).
Tampilan: dirombak (panel MULAI/STOP tetap di atas, kartu per bagian, alat uji dilipat); teks penjelasan jadi simbol "i".
Status service bertambah 1 angka (buffer monitor ms) sebelum teks pesan.

=== 0.15-a11y-health (versionCode 15) ===
Baru:
- Layanan aksesibilitas KOSONG (DbxA11yService). Tujuan: UID DBX diperlakukan khusus oleh aturan capture
  mic bersamaan, supaya mic DBX tidak dibisukan saat aplikasi siaran merekam. Perlu diuji di HP.
  Aktifkan lewat tombol di layar DBX (Android 13+: Info aplikasi > menu > Izinkan pengaturan terbatas).
- Lampu pantau baru: audio balik dari aplikasi siaran (hanya monitor) dan keluaran ke monitor.
- Panel KESEHATAN SINYAL tiap +-1 detik: internal, balik broadcast, mic, hasil siaran/monitor, perkiraan tunda.
- Status mic dari MicService: dibisukan sistem / tersendat / nol-murni.
Tidak diubah: alur mixer, jalur master ke virtual mic, jalur monitor, file workflow GitHub.
Catatan: versionCode naik agar layanan Shizuku (daemon) dibuat ulang dengan kode baru.

# DBX PoC v0.12 RootRoute

## Basis
Project ini dikembangkan dari `dbx-poc-v11.zip`, bukan dibuat ulang dari proyek lain.

## Arsitektur jalur audio
- Audio aplikasi sumber ditangkap melalui `AudioPolicy` dengan `ROUTE_FLAG_LOOP_BACK`.
- UID aplikasi DBX dan UID aplikasi siaran dikecualikan dari capture playback agar monitor dan suara Smule tidak masuk kembali ke Input 1.
- Master (audio internal + mic fisik) dikirim ke virtual input melalui `createAudioTrackSource`.
- Master yang sama dipantau melalui `AudioTrack` terpisah ke headset/USB/speaker.
- Jika monitor tidak dipilih, aplikasi memilih keluaran fisik otomatis, dengan prioritas headset kabel lalu USB, Bluetooth, speaker.
- Jika jalur capture atau monitor gagal dibangun, aplikasi berhenti dan menampilkan alasan. Tidak berjalan dalam keadaan setengah aktif.

## Buffer dan kestabilan
- Buffer ring diperbesar menjadi 16 blok per input.
- Feeder menunggu pre-buffer 3 blok dan memberi toleransi jitter singkat.
- Buffer hanya dirapikan ketika antrean terlalu panjang, bukan pada ambang 4 blok.
- Mixer memakai clock blok 10 ms.
- Penulisan ke virtual mic berjalan pada thread dan antrean tersendiri. Jika aplikasi siaran belum membuka mic, penulis virtual boleh menunggu tanpa menghentikan monitor.
- Mixer tidak menunggu virtual-mic writer; clock mixer tetap 10 ms. Ini mencegah audio YouTube ikut tersendat hanya karena Smule belum membuka input mic.
- Monitor memiliki thread dan antrean sendiri agar penulisan ke headset tidak menahan mixer virtual.
- Status menampilkan jumlah blok monitor yang terbuang.

## Mikrofon
- Mic fisik ditangkap oleh `MicService` dalam proses aplikasi.
- Sumber mic dicoba berurutan: VOICE_PERFORMANCE, UNPROCESSED, MIC, VOICE_RECOGNITION, VOICE_COMMUNICATION.
- UID aplikasi DBX dikecualikan dari capture preset policy untuk mencegah mic fisik DBX tertangkap kembali sebagai audio internal.
- Izin Android `RECORD_AUDIO` tetap diperlukan.

## Hak akses
Shizuku tetap digunakan sebagai kanal IPC untuk menjalankan `ProbeService` dalam proses privileged. Hak akses sistem harus berasal dari backend Root Magisk, sehingga UID proses `ProbeService` wajib `0`. UID shell `2000` ditolak untuk memulai routing.

Langkah awal:
1. Jalankan Shizuku dengan backend Root (Magisk).
2. Berikan izin penghubung Shizuku kepada DBX.
3. Tekan `Tahap 1: cek`. Hasil harus menunjukkan `uid proses = 0` dan `ROOT AKTIF`.
4. Jika UID bukan 0, jangan mulai mix. Periksa mode backend Shizuku.
5. Pilih aplikasi siaran (misalnya Smule) agar UID-nya dikecualikan dari audio internal.
6. Pilih `Policy` sebagai cara tangkap jika perlu mengecualikan aplikasi siaran.
7. Mulai mix; monitor otomatis memakai headset kabel/USB yang terdeteksi.

Catatan: ini belum membuktikan kompatibilitas Audio HAL Samsung M31. Build Android dan uji audio nyata tetap harus dilakukan pada perangkat. Routing eksklusif hanya dianggap berhasil setelah tes menunjukkan sumber tidak terdengar langsung dan master hasil olahan terdengar di monitor serta diterima aplikasi siaran.

DUAL ROUTE UPDATE (0.13)
========================

Prinsip jalur:
- Input internal dari aplikasi lain masuk ke Input 1/master, kecuali UID aplikasi
  broadcast yang dipilih.
- UID aplikasi broadcast memiliki AudioMix capture tersendiri untuk jalur balik.
- Audio balik broadcast hanya dijumlahkan pada keluaran MONITOR/headset.
- Audio balik broadcast tidak ditambahkan ke buffer master dan tidak dikirim ke
  AudioTrack virtual microphone.
- Hasil master DBX tetap dikirim ke aplikasi broadcast dan juga ke monitor.

Catatan kompatibilitas:
- Jalur balik broadcast bergantung pada apakah Android/perangkat dan aplikasi
  broadcast mengizinkan playback capture untuk UID tersebut. Jika ditolak, DBX
  tetap menjalankan master dan siaran; log akan menampilkan alasan jalur balik
  tidak tersedia.
- Build hijau hanya membuktikan proyek dapat dikompilasi. Pemisahan jalur dan
  perilaku audio wajib diuji langsung pada perangkat.

DBX 0.14 - MIC COEXISTENCE REQUEST
- AudioRecord mic capture requests setPrivacySensitive(false) on Android 11+.
- MicService reports whether Android exposes the active capture as client-silenced.
- This is a request to Android's concurrent-capture policy, not a bypass of microphone privacy rules. If the broadcast app/system policy still silences DBX, the diagnostic will expose that state and the OS/vendor policy is the remaining boundary.
