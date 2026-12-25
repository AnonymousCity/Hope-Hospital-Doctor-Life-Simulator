# Hope Hospital: Doctor Life Simulator

Game 3D first-person bergenre **Open World + Doctor Life Simulator** untuk Android,
dibangun dengan **Kotlin + LibGDX 1.14.2**. Kamu adalah dokter baru di **RS Harapan**,
rumah sakit kota yang sedang krisis kekurangan dokter akibat lonjakan pasien.

Seluruh dunia — kota open world, rumah sakit 3 lantai, dan rumah pribadi — berada dalam
**satu scene 3D tanpa loading**, dengan grafis kotak prosedural semi-realistis yang ringan
untuk HP kelas bawah.

## Fitur

- **Buat karakter**: input nama dokter + 4 pilihan avatar (pria/wanita, jas putih/teal),
  dilanjutkan prolog krisis RS. Save lama bisa dilanjutkan; game baru meminta konfirmasi.
- **RS Harapan 3 lantai** yang bisa dimasuki langsung dari kota:
  - Lantai 1: Lobby, Administrasi, IGD/UGD (bed darurat + monitor vital), Farmasi
  - Lantai 2: Poli Umum & Spesialis, Laboratorium, Radiologi/X-Ray
  - Lantai 3: Ruang Operasi (OK), ICU, Ruang Istirahat Dokter, Kantin
  - Koridor lebar, signage ruangan, lift & tangga aktif, NPC perawat/staf/pasien berjalan.
- **Triage IGD**: antrean berlabel **Merah** (kritis), **Kuning** (mendesak), **Hijau** (ringan)
  dengan timer urgensi. Loop medis lengkap: tanda vital (tensi, suhu, detak jantung, SpO2)
  → anamnesis → pilih diagnosis (3 opsi) → tindakan/rujukan (Farmasi, Lab, X-Ray, OK, ICU,
  Pulang) → hasil (XP, uang, reputasi, stamina).
- **Kasus bertingkat sesuai level**: Lv1–2 demam/flu & gastritis; Lv3–5 keseleo, fraktur
  ringan, dehidrasi, heatstroke; Lv6+ trauma kecelakaan & serangan jantung; plus event
  keracunan makanan massal (triage massal + rujukan lab toksikologi).
- **Shift harian**: Pagi 07.00–15.00, Siang/Sore 15.00–23.00, Malam 23.00–07.00 dengan
  komposisi kasus, urgensi, dan multiplier gaji berbeda (x1,0 / x1,2 / x1,5).
  Akhir shift menampilkan rekap: pasien, ketepatan, reputasi, gaji, XP.
- **Stamina & mood**: turun saat menangani kasus beruntun; pulih parsial di kantin/ruang
  istirahat, pulih penuh + bonus mood dengan tidur di rumah.
- **Kota open world**: jalan raya dengan lalu lintas, taman kota, apotek, dealer mobil,
  motor yang bisa dinaiki, mobil yang bisa dibeli (Rp25jt), dan event kota acak
  (hujan deras, panas ekstrem, jam sibuk, kecelakaan, keracunan massal).
- **Rumah pribadi** tanpa loading: halaman + carport, ruang tamu, kamar tidur, dapur,
  dengan 3 level upgrade visual (pagar & cat, taman bunga & dekorasi, kolam & gazebo).
- **Ekonomi terhubung**: gaji shift, biaya tindakan, harga kendaraan, upgrade rumah,
  makan kantin, vitamin farmasi, obat apotek.
- **HUD bersih**: minimap kota (RS/rumah/pemain/pasien), jam & shift, stamina, uang,
  reputasi, level/XP, prompt interaksi konteks, joystick + tombol AKSI/LARI.
- **Audio ambien** terpisah untuk kota dan interior RS (loop, volume rendah).
- **Save/Load** otomatis (tiap 30 detik) & manual: nama, avatar, level, XP, uang,
  reputasi, stamina, hari, level rumah, kendaraan, posisi, dan progres shift.

## Cara Main / Kontrol

| Kontrol | Fungsi |
| --- | --- |
| Joystick kiri | Jalan |
| Geser layar kanan | Melihat sekeliling |
| Tombol **AKSI** | Interaksi (pasien, lift, tangga, motor, dll) |
| Tombol **LARI** (tahan) | Berlari |
| Tombol **II** | Jeda (simpan/muat/menu) |
| WASD + Q/E + F + Shift | Alternatif keyboard (desktop) |

Alur main: buat karakter → baca prolog → pilih shift di Administrasi (atau nanti saja)
→ tangani antrean pasien di IGD lantai 1 → jaga stamina di kantin/ruang istirahat →
akhir shift terima gaji → pulang naik motor/mobil → tidur di rumah → ulangi, naik level,
upgrade rumah, beli mobil.

## Build

- **Android (GitHub Actions)**: push ke repo akan menjalankan workflow
  `.github/workflows/build.yml` dan menghasilkan artifact `hope-hospital-debug-apk`.
- **Lokal dengan Gradle**: `./gradlew :android:assembleDebug`
- **Desktop (LWJGL3)**: `./gradlew :lwjgl3:run`
- **Kompilasi core tanpa Gradle**: `./compile.sh` (memakai jar di folder tools lokal)
- **Tes logika**: kompilasi `tests/LogicTest.kt` dan `tests/WorldAudit.kt` melawan
  hasil compile core, lalu jalankan `tests.LogicTestKt` / `tests.WorldAuditKt`.

Package: `com.hopehospital.life` · versionName `1.0.0` · versionCode `1`

## Struktur Modul

```
core/src/main/kotlin/com/hopehospital/life/
├── HopeHospitalGame.kt        # orkestrasi: layar, input, shift, event, HUD, overlay
├── model/GameState.kt         # state permainan, shift, avatar, format uang/jam
├── medical/MedicalSystem.kt   # kasus, triage, diagnosis, penilaian, gaji (logika murni)
├── world/WorldBuilder.kt      # kota + RS 3 lantai + rumah: kotak, collider, NPC, signage
├── render/WorldRenderer.kt    # renderer kotak ter-cache + humanoid prosedural + kendaraan
├── save/SaveSystem.kt         # serialisasi save string + Preferences LibGDX
└── ui/Hud.kt                  # panel, tombol, bar, teks wrap (antrean gambar 2D)
android/                       # launcher Android + ikon + manifest (landscape)
lwjgl3/                        # launcher desktop
assets/audio/                  # ambien kota & RS (.wav hasil generate)
tests/                         # tes logika murni + audit dunia (di luar core)
```

State dan modul dipisah agar mudah dikembangkan: tambah kasus cukup di
`MedicalSystem.CASES`, tambah ruangan/furnitur di `WorldBuilder`, dan aturan
ekonomi/shift di `GameState` + `MedicalSystem.shiftSalary`.
