<?php

namespace App\Actions\Finance;

use App\Models\Anggota;
use App\Models\KonversiShu;
use App\Models\Transaksi;
use Illuminate\Support\Facades\DB;
use Exception;

class ProsesKonversiShuAction
{
    /**
     * Execute the SHU conversion workflow across supported modes.
     *
     * @param array $data Validated request data
     * @param int $adminId ID of the acting admin
     * @return string Success message
     * @throws Exception
     */
    public function execute(array $data, int $adminId): string
    {
        DB::beginTransaction();
        try {
            $mode = $data['mode'];

            if ($mode === 'individual' || $mode === 'ke_saldo_belanja') {
                $message = $this->convertKeSaldoBelanja(
                    (int) ($data['anggota_id'] ?? 0),
                    (float) ($data['nominal'] ?? 0),
                    $data['keterangan'] ?? null,
                    $adminId
                );
            } elseif ($mode === 'pelunasan_hutang') {
                $nominal = isset($data['nominal']) && $data['nominal'] !== null ? (float) $data['nominal'] : null;
                $message = $this->convertPelunasanHutang(
                    (int) ($data['anggota_id'] ?? 0),
                    $nominal,
                    $data['keterangan'] ?? null,
                    $adminId
                );
            } elseif ($mode === 'massal_ke_saldo') {
                $persentase = isset($data['persentase']) && $data['persentase'] !== null ? (float) $data['persentase'] : null;
                $message = $this->convertMassalKeSaldo(
                    $persentase,
                    $data['keterangan'] ?? null,
                    $adminId
                );
            } elseif ($mode === 'rekonsiliasi_pending') {
                $message = $this->reconcilePendingTransaction(
                    (int) ($data['transaksi_id'] ?? 0),
                    $data['keterangan'] ?? null,
                    $adminId
                );
            } else {
                throw new Exception('Mode konversi tidak valid.');
            }

            DB::commit();

            return $message;
        } catch (Exception $e) {
            DB::rollBack();
            throw $e;
        }
    }

    /**
     * Converts member SHU to e-wallet shopping balance.
     */
    private function convertKeSaldoBelanja(int $anggotaId, float $nominal, ?string $keterangan, int $adminId): string
    {
        $anggota = Anggota::lockForUpdate()->find($anggotaId);
        if (! $anggota) {
            throw new Exception('Data anggota tidak ditemukan.');
        }

        if ($nominal <= 0 || $nominal > $anggota->shu) {
            throw new Exception('Nominal konversi tidak valid atau melebihi saldo SHU (Tersedia: Rp '.number_format($anggota->shu, 0, ',', '.').').');
        }

        $anggota->shu -= $nominal;
        $anggota->saldo += $nominal;
        $anggota->save();

        KonversiShu::create([
            'anggota_id' => $anggota->anggota_id,
            'admin_id' => $adminId,
            'nominal' => $nominal,
            'tipe_konversi' => 'ke_saldo_belanja',
            'keterangan' => $keterangan ?: 'Konversi SHU ke Saldo Belanja E-Wallet',
        ]);

        return 'Berhasil memindahkan SHU sebesar Rp '.number_format($nominal, 0, ',', '.').' ke Saldo Belanja '.$anggota->nama_lengkap.'.';
    }

    /**
     * Offsets outstanding member debt using available SHU.
     */
    private function convertPelunasanHutang(int $anggotaId, ?float $requestedNominal, ?string $keterangan, int $adminId): string
    {
        $anggota = Anggota::lockForUpdate()->find($anggotaId);
        if (! $anggota) {
            throw new Exception('Data anggota tidak ditemukan.');
        }

        if ($anggota->hutang <= 0) {
            throw new Exception('Anggota tidak memiliki tunggakan hutang.');
        }

        $maxPotong = min($anggota->shu, $anggota->hutang);
        $nominal = $requestedNominal !== null ? min($requestedNominal, $maxPotong) : $maxPotong;

        if ($nominal <= 0) {
            throw new Exception('Saldo SHU tidak mencukupi untuk memotong hutang.');
        }

        $anggota->shu -= $nominal;
        $anggota->hutang -= $nominal;
        $anggota->save();

        KonversiShu::create([
            'anggota_id' => $anggota->anggota_id,
            'admin_id' => $adminId,
            'nominal' => $nominal,
            'tipe_konversi' => 'pelunasan_hutang',
            'keterangan' => $keterangan ?: 'Kompensasi Pelunasan Hutang dari Saldo SHU',
        ]);

        return 'Berhasil memotong SHU sebesar Rp '.number_format($nominal, 0, ',', '.').' untuk pelunasan hutang '.$anggota->nama_lengkap.'.';
    }

    /**
     * Mass converts a percentage of SHU to shopping balance for all members with positive SHU.
     */
    private function convertMassalKeSaldo(?float $persentaseInput, ?string $keterangan, int $adminId): string
    {
        $persentase = $persentaseInput ?: 100.0;
        $ratio = $persentase / 100.0;
        $totalConverted = 0;
        $countMembers = 0;

        $now = now();
        $desc = $keterangan ?: "Distribusi Massal SHU ({$persentase}%) ke Saldo Belanja Hari Raya";
        $konversiRecords = [];

        $anggotas = Anggota::lockForUpdate()->where('shu', '>', 0)->get();
        foreach ($anggotas as $a) {
            $nominalToConvert = round($a->shu * $ratio, 2);
            if ($nominalToConvert > 0) {
                $a->shu -= $nominalToConvert;
                $a->saldo += $nominalToConvert;
                $a->save();

                $konversiRecords[] = [
                    'anggota_id' => $a->anggota_id,
                    'admin_id' => $adminId,
                    'nominal' => $nominalToConvert,
                    'tipe_konversi' => 'distribusi_hari_raya',
                    'keterangan' => $desc,
                    'created_at' => $now,
                    'updated_at' => $now,
                ];

                $totalConverted += $nominalToConvert;
                $countMembers++;
            }
        }

        if (! empty($konversiRecords)) {
            KonversiShu::insert($konversiRecords);
        }

        return 'Distribusi massal berhasil! Rp '.number_format($totalConverted, 0, ',', '.')." dipindahkan ke saldo belanja {$countMembers} anggota.";
    }

    /**
     * Reconciles an unpaid pending member transaction ('cash'/'qr'/'transfer') using surplus SHU above debt collateral.
     */
    private function reconcilePendingTransaction(int $transaksiId, ?string $keterangan, int $adminId): string
    {
        if ($transaksiId <= 0) {
            throw new Exception('ID transaksi pending tidak valid.');
        }

        $trx = Transaksi::where('transaksi_id', $transaksiId)->lockForUpdate()->first();
        if (! $trx) {
            throw new Exception('Transaksi tidak ditemukan.');
        }
        if ($trx->status !== 'pending') {
            throw new Exception('Transaksi ini sudah tidak berstatus pending.');
        }
        if (! $trx->anggota_id) {
            throw new Exception('Transaksi tidak terhubung dengan data anggota.');
        }

        $metodeAwal = strtolower((string) ($trx->metode_pembayaran ?: 'cash'));
        if (! in_array($metodeAwal, ['cash', 'tunai', 'qr', 'qris', 'transfer'], true)) {
            throw new Exception("Metode pembayaran '{$metodeAwal}' sudah dipotong di awal dan tidak dapat direkonsiliasi ulang dengan SHU.");
        }

        $totalHarga = (float) $trx->total_harga;
        if ($totalHarga <= 0) {
            throw new Exception('Nominal transaksi tidak valid untuk rekonsiliasi.');
        }

        $anggota = Anggota::where('anggota_id', $trx->anggota_id)->lockForUpdate()->first();
        if (! $anggota) {
            throw new Exception('Data anggota tidak ditemukan.');
        }

        $surplusShu = round(max(0.0, (float) $anggota->shu - (float) $anggota->hutang), 2);
        if ($surplusShu < $totalHarga) {
            throw new Exception(
                'Surplus SHU di atas kolateral hutang tidak mencukupi (Surplus bebas: Rp '.number_format($surplusShu, 0, ',', '.')
                .', Tagihan: Rp '.number_format($totalHarga, 0, ',', '.')
                .', Kolateral hutang terkunci: Rp '.number_format((float) $anggota->hutang, 0, ',', '.').').'
            );
        }

        // Deduct strictly from surplus SHU while leaving anggota->hutang completely untouched
        $anggota->shu = (float) $anggota->shu - $totalHarga;

        // Mark transaction selesai via 'ewallet' (SHU-funded) so cashier drawer & bank QR/Transfer stay exact
        $trx->status = 'selesai';
        $trx->metode_pembayaran = 'ewallet';
        if (! $trx->kasir_id) {
            $trx->kasir_id = $adminId;
        }
        $trx->save();

        // Distribute earned SHU now that transaction is completed
        $totalKeuntungan = (float) $trx->total_keuntungan;
        if ($totalKeuntungan > 0) {
            $shu60 = round($totalKeuntungan * 0.60, 2);
            $shu10 = round($totalKeuntungan * 0.10, 2);
            $shu30 = round($totalKeuntungan * 0.30, 2);

            $anggota->shu += $shu60;

            DB::table('shu_distribusi')->insert([
                'anggota_id' => $anggota->anggota_id,
                'tahun' => date('Y'),
                'shu_60_percent' => $shu60,
                'shu_10_percent' => $shu10,
                'shu_30_percent' => $shu30,
                'created_at' => now(),
            ]);
        }

        $anggota->save();

        $desc = $keterangan ?: 'Rekonsiliasi Transaksi Pending #'.$trx->transaksi_id.' (awal: '.strtoupper($metodeAwal).') via Surplus SHU — Kolateral Hutang Terjaga';
        KonversiShu::create([
            'anggota_id' => $anggota->anggota_id,
            'admin_id' => $adminId,
            'nominal' => $totalHarga,
            'tipe_konversi' => 'rekonsiliasi_pending',
            'keterangan' => $desc,
        ]);

        return 'Transaksi #'.$trx->transaksi_id.' ('.$anggota->nama_lengkap.') berhasil direkonsiliasi sebesar Rp '.number_format($totalHarga, 0, ',', '.').' menggunakan Surplus SHU tanpa mengurangi kolateral hutang.';
    }
}
