# Panduan Setup Sistem Cuti

Semua langkah di bawah bisa dilakukan dari **browser tablet**. Ikuti berurutan.

> **Siapa yang dibutuhkan:** Tuan (pemilik repo GitHub) + seseorang dengan akses
> **Global Admin / Application Admin** Microsoft 365 dan **pemilik situs SharePoint**.

---

## Bagian A — Amankan repositori GitHub

1. **Jadikan repositori Private.**
   github.com/andikasidiq08-ai/Tes-apk → **Settings** → paling bawah *Danger Zone* →
   **Change visibility** → **Private**.
2. **Buat kata sandi kunci aplikasi.**
   Settings → **Secrets and variables** → **Actions** → tab *Secrets* →
   **New repository secret**
   - Name: `KEYSTORE_PASSWORD`
   - Secret: kata sandi acak **minimal 20 karakter** (gunakan generator di password manager).
   - **Simpan kata sandi ini di password manager.** Jika hilang, aplikasi tidak bisa diperbarui lagi.
   - Jangan pernah mengirim kata sandi ini lewat chat, termasuk ke Claude.
3. **Buat kunci rilis (sekali saja).**
   Tab **Actions** → pilih **Buat Kunci Rilis (sekali saja)** → **Run workflow**.
   Setelah hijau ✅, buka hasil run-nya dan **salin Signature hash** dari ringkasan.

## Bagian B — Daftarkan aplikasi di Microsoft Entra ID

Buka **entra.microsoft.com** (akun admin).

1. **Identity → Applications → App registrations → New registration**
   - Name: `Sistem Cuti`
   - Supported account types: **Accounts in this organizational directory only (Single tenant)**
   - Redirect URI: kosongkan → **Register**
2. Di halaman Overview, **catat**:
   - *Application (client) ID* → untuk `CUTI_CLIENT_ID`
   - *Directory (tenant) ID* → untuk `CUTI_TENANT_ID`
3. **Authentication → Add a platform → Android**
   - Package name: `com.tuan.cuti`
   - Signature hash: tempel dari Bagian A langkah 3 → **Configure**
   - Pastikan **Allow public client flows = No**.
4. **Certificates & secrets**: **jangan buat secret apa pun.** Aplikasi ini sengaja tidak memakai secret.
5. **API permissions → Add a permission → Microsoft Graph → Delegated permissions**, centang:
   - `User.Read`
   - `Sites.ReadWrite.All`
   - `Sites.Manage.All` (hanya dipakai admin untuk membuat daftar)

   Lalu klik **Grant admin consent for (organisasi)**.
6. **Batasi siapa yang boleh memakai aplikasi:**
   Identity → Applications → **Enterprise applications** → *Sistem Cuti* → **Properties** →
   **Assignment required? = Yes** → Save. Lalu **Users and groups** → tambahkan grup karyawan yang berhak.
7. **(Sangat disarankan, butuh lisensi Entra ID P1)** Protection → **Conditional Access → New policy**:
   - Target resources: *Sistem Cuti* (atau Office 365 SharePoint Online)
   - Grant: **Require multifactor authentication**
   - Opsional: **Require device to be marked as compliant** (jika memakai Intune)

> **Catatan:** izin "Delegated" berarti aplikasi **hanya bisa melakukan apa yang boleh dilakukan
> pengguna yang sedang login**. Batas akses sebenarnya ditentukan oleh hak akses SharePoint di Bagian D.

## Bagian C — Situs SharePoint & konfigurasi build

1. Buat situs khusus: SharePoint → **Create site → Team site** (private), contoh nama `SistemCuti`.
   Alamatnya akan seperti `https://namaperusahaan.sharepoint.com/sites/SistemCuti`.
2. GitHub → Settings → **Secrets and variables → Actions → tab Variables → New repository variable**:

   | Name | Contoh nilai |
   |---|---|
   | `CUTI_TENANT_ID` | `xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx` |
   | `CUTI_CLIENT_ID` | `xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx` |
   | `CUTI_SP_HOST` | `namaperusahaan.sharepoint.com` |
   | `CUTI_SP_SITE` | `/sites/SistemCuti` |

3. Tab **Actions → Build APK → Run workflow**. Setelah hijau, APK ada di **Releases**.
4. Pasang APK di tablet admin, login sebagai **pemilik situs**, buka
   **Pengaturan & Keamanan → Admin → Siapkan SharePoint**. Aplikasi akan membuat 7 daftar.

## Bagian D — Hak akses SharePoint (WAJIB — inilah pertahanan utamanya)

Buat 3 grup SharePoint di situs (Settings ⚙ → Site permissions → Advanced permissions settings → Create Group):
**Cuti-Karyawan** (semua karyawan), **Cuti-Atasan** (semua atasan penyetuju), **Cuti-HR** (HR/admin).
Hapus akses "Everyone"/"Everyone except external users" dari situs.

Buat juga permission level baru **"Baca Semua Item"** (Advanced permissions → Permission Levels → Add):
centang *View Items*, *Open Items*, *View Versions*, *Override List Behaviors*, *View Pages*, *Open*.

Untuk **setiap daftar**: buka daftar → ⚙ **List settings** → **Permissions for this list** →
**Stop Inheriting Permissions**, lalu atur seperti tabel:

| Daftar | Cuti-Karyawan | Cuti-Atasan | Cuti-HR |
|---|---|---|---|
| `CutiKaryawan` | Read | Read | Edit |
| `CutiHariLibur` | Read | Read | Edit |
| `CutiRencana` | Contribute | — | Read |
| `CutiPengajuan` | Contribute | Baca Semua Item | Baca Semua Item |
| `CutiLemburInput` | Contribute | Baca Semua Item | Baca Semua Item |
| `CutiLemburPengajuan` | Contribute | Baca Semua Item | Baca Semua Item |
| `CutiKeputusan` | Read | Contribute | Read |

Lalu di **semua daftar kecuali CutiKaryawan & CutiHariLibur** → List settings → **Advanced settings**:
- **Item-level Permissions**
  - Read access: **Read items that were created by the user**
    (kecuali `CutiKeputusan`: *Read all items*)
  - Create and Edit access: **Create items and edit items that were created by the user**
- **Allow items from this list to appear in search results? = No**

Dan di **semua daftar** → List settings → **Versioning settings** → **Create a version each time you edit = Yes**
(jejak audit siapa mengubah apa).

## Bagian E — Isi data awal (oleh HR)

**CutiKaryawan** — satu baris per karyawan:

| Title | EmployeeEmail | EmployeeName | ApproverEmail | AnnualQuota |
|---|---|---|---|---|
| Budi | budi@perusahaan.com | Budi Santoso | sari@perusahaan.com | 12 |

**CutiHariLibur** — Title = nama libur, HolidayDate = `2026-12-25` (format tahun-bulan-tanggal).

## Bagian F — Distribusi ke karyawan

- Terbaik: unggah APK ke **Microsoft Intune** (Line-of-business app) atau **Managed Google Play** (private app),
  sehingga hanya perangkat terkelola yang bisa memasang.
- Alternatif sederhana: bagikan file APK dari Releases. Karyawan perlu mengizinkan "Instal aplikasi tidak dikenal".
- File `.sha256` di Releases dapat dipakai untuk memastikan APK tidak diubah orang lain.

---

## Apa yang dilindungi dan apa yang tidak

**Dilindungi:**
- Tidak ada service account, password, atau client secret di APK. Tidak ada yang bisa dicuri dari aplikasinya.
- Login memakai akun masing-masing + MFA/Conditional Access. Token disimpan terenkripsi oleh Android Keystore.
- Karyawan hanya bisa melihat dan mengubah pengajuannya sendiri (ditegakkan oleh SharePoint, bukan oleh aplikasi).
- Keputusan hanya sah jika dibuat oleh atasan yang tercatat di `CutiKaryawan`, dan bukan oleh pengaju sendiri.
- Pengajuan yang diubah setelah disetujui otomatis menjadi "Tidak valid".
- Kunci biometrik/PIN, blokir screenshot, HTTPS-only, backup dimatikan, kode diobfuskasi (R8).

**Tetap perlu diwaspadai** (tidak ada sistem yang 100% kebal):
- Perangkat yang sudah di-root atau terinfeksi malware. Mitigasi: Intune + Conditional Access "compliant device".
- Admin SharePoint/Entra dan HR memiliki akses penuh. Batasi jumlahnya dan aktifkan MFA untuk mereka.
- Atasan dapat menyalahgunakan wewenang. Mitigasi: version history dan audit log Microsoft Purview.
- Siapa pun yang punya akses ke repo GitHub dan `KEYSTORE_PASSWORD` bisa merilis versi aplikasi palsu.
  Aktifkan MFA di akun GitHub Tuan.

**Peningkatan berikutnya (opsional):** backend Azure Functions dengan *Managed Identity*
(tanpa password sama sekali), sehingga semua aturan, termasuk saldo, diperiksa di server
dan karyawan tidak perlu punya akses tulis langsung ke SharePoint.
