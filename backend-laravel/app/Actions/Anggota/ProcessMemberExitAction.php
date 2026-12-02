<?php

namespace App\Actions\Anggota;

use App\Models\Anggota;
use App\Models\CashAdjustment;
use App\Models\JabatanAnggota;
use App\Models\User;
use Carbon\Carbon;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use RuntimeException;

/**
 * Penyelesaian hak & kewajiban anggota yang keluar dari koperasi (Opsi A: cair penuh).
 *
 * Hak      = simpanan pokok + simpanan wajib + saldo e-wallet + SHU 60% terkumpul
 * Kewajiban = sisa hutang belanja
 * Pencairan bersih = hak - kewajiban
 *
 * SHU 10% (pengurus) dan 30% (cadangan) tidak ikut dicairkan; baris shu_distribusi
 * dan seluruh riwayat transaksi tetap disimpan untuk audit.
 */
class ProcessMemberExitAction
{
    /**
     * Hitung rincian penyelesaian tanpa mengubah data.
     *
     * @return array<string, mixed>
     */
    public function preview(Anggota $anggota): array
    {
        $simpananPokok = round((float) $anggota->simpanan_pokok, 2);
        $simpananWajib = round((float) $anggota->simpanan_wajib, 2);
        $saldo = round((float) $anggota->saldo, 2);
        $shu = round((float) $anggota->shu, 2);
        $hutang = round((float) $anggota->hutang, 2);

        $totalHak = round($simpananPokok + $simpananWajib + $saldo + $shu, 2);
        $totalKewajiban = $hutang;
        $pencairanBersih = round($totalHak - $totalKewajiban, 2);

        $anggotaId = (int) $anggota->anggota_id;
        $pendingTransaksi = (int) DB::table('transaksi')
            ->where('anggota_id', $anggotaId)->where('status', 'pending')->count();
        $pendingTarikTunai = (int) DB::table('tarik_tunai')
            ->where('anggota_id', $anggotaId)->where('status', 'pending')->count();
        $pendingBayarHutang = (int) DB::table('pembayaran_hutang')
            ->where('anggota_id', $anggotaId)->where('status', 'pending')->count();

        $blockers = [];
        if (($anggota->status_keanggotaan ?? 'aktif') === 'keluar') {
            $blockers[] = 'Anggota ini sudah berstatus keluar.';
        }
        if ($pendingTransaksi > 0) {
            $blockers[] = "Masih ada {$pendingTransaksi} pesanan belanja pending. Selesaikan atau tolak di kasir terlebih dahulu.";
        }
        if ($pendingTarikTunai > 0) {
            $blockers[] = "Masih ada {$pendingTarikTunai} tiket tarik tunai pending.";
        }
        if ($pendingBayarHutang > 0) {
            $blockers[] = "Masih ada {$pendingBayarHutang} pengajuan bayar hutang pending.";
        }
        if ($pencairanBersih < 0) {
            $kurang = 'Rp '.number_format(abs($pencairanBersih), 0, ',', '.');
            $blockers[] = "Hutang melebihi total hak anggota. Anggota wajib melunasi kekurangan {$kurang} sebelum keluar.";
        }

        return [
            'anggota_id' => $anggotaId,
            'user_id' => $anggota->user_id,
            'nama_lengkap' => $anggota->nama_lengkap,
            'status_keanggotaan' => $anggota->status_keanggotaan ?? 'aktif',
            'simpanan_pokok' => $simpananPokok,
            'simpanan_wajib' => $simpananWajib,
            'saldo' => $saldo,
            'shu' => $shu,
            'hutang' => $hutang,
            'total_hak' => $totalHak,
            'total_kewajiban' => $totalKewajiban,
            'pencairan_bersih' => max(0.0, $pencairanBersih),
            'kekurangan_bayar' => $pencairanBersih < 0 ? abs($pencairanBersih) : 0.0,
            'pending_transaksi' => $pendingTransaksi,
            'pending_tarik_tunai' => $pendingTarikTunai,
            'pending_bayar_hutang' => $pendingBayarHutang,
            'can_process' => count($blockers) === 0,
            'blockers' => $blockers,
        ];
    }

    /**
     * Proses keluar: nolkan hak & kewajiban, catat kas keluar, nonaktifkan akun.
     *
     * @return array<string, mixed>
     *
     * @throws RuntimeException
     */
    public function execute(int $anggotaId, string $metode, ?string $alasan, int $adminId): array
    {
        $metode = strtoupper(trim($metode)) === 'BANK' ? 'BANK' : 'CASH';

        return DB::transaction(function () use ($anggotaId, $metode, $alasan, $adminId) {
            $anggota = Anggota::lockForUpdate()->find($anggotaId);
            if (! $anggota) {
                throw new RuntimeException('Anggota tidak ditemukan.');
            }
            if ($anggota->user_id !== null && (int) $anggota->user_id === $adminId) {
                throw new RuntimeException('Anda tidak dapat memproses keluar akun Anda sendiri.');
            }
            if ($anggota->user_id !== null && (int) $anggota->user_id === 1) {
                throw new RuntimeException('Administrator Utama tidak dapat diproses keluar.');
            }

            $preview = $this->preview($anggota);
            if (! $preview['can_process']) {
                throw new RuntimeException(implode(' ', $preview['blockers']));
            }

            $now = Carbon::now();
            $cashAdjustmentId = null;
            if ($preview['pencairan_bersih'] > 0) {
                $adjustment = CashAdjustment::create([
                    'adjustment_date' => $now->toDateString(),
                    'type' => 'PENCAIRAN_ANGGOTA_KELUAR',
                    'amount' => $preview['pencairan_bersih'],
                    'direction' => 'OUT',
                    'source' => $metode,
                    'reason' => sprintf(
                        'Pencairan hak anggota keluar: %s (Simpanan Pokok %s + Wajib %s + Saldo %s + SHU %s - Hutang %s)',
                        $anggota->nama_lengkap ?: 'Anggota #'.$anggotaId,
                        $this->rupiah($preview['simpanan_pokok']),
                        $this->rupiah($preview['simpanan_wajib']),
                        $this->rupiah($preview['saldo']),
                        $this->rupiah($preview['shu']),
                        $this->rupiah($preview['hutang']),
                    ),
                    'reference' => sprintf('KELUAR-%d-%s', $anggotaId, $now->format('YmdHis')),
                    'status' => 'APPROVED',
                    'created_by' => $adminId,
                    'approved_by' => $adminId,
                    'approved_at' => $now,
                ]);
                $cashAdjustmentId = $adjustment->adjustment_id;
            }

            $keluarId = DB::table('anggota_keluar')->insertGetId([
                'anggota_id' => $anggotaId,
                'user_id' => $anggota->user_id,
                'nama_lengkap' => $anggota->nama_lengkap,
                'simpanan_pokok' => $preview['simpanan_pokok'],
                'simpanan_wajib' => $preview['simpanan_wajib'],
                'saldo' => $preview['saldo'],
                'shu' => $preview['shu'],
                'hutang' => $preview['hutang'],
                'total_hak' => $preview['total_hak'],
                'total_kewajiban' => $preview['total_kewajiban'],
                'pencairan_bersih' => $preview['pencairan_bersih'],
                'metode_pencairan' => $metode,
                'alasan' => $alasan !== null && trim($alasan) !== '' ? trim($alasan) : null,
                'processed_by' => $adminId,
                'cash_adjustment_id' => $cashAdjustmentId,
                'created_at' => $now,
            ], 'keluar_id');

            $anggota->simpanan_pokok = 0;
            $anggota->simpanan_wajib = 0;
            $anggota->saldo = 0;
            $anggota->shu = 0;
            $anggota->hutang = 0;
            $anggota->status_keanggotaan = 'keluar';
            $anggota->tanggal_keluar = $now;
            $anggota->save();

            if ($anggota->user_id !== null) {
                JabatanAnggota::where('user_id', $anggota->user_id)
                    ->where('status', 'aktif')
                    ->update([
                        'status' => 'nonaktif',
                        'revoked_at' => $now,
                        'updated_at' => $now,
                    ]);

                $user = User::find($anggota->user_id);
                if ($user) {
                    $user->tokens()->delete();
                }
            }

            Cache::forget('kasir_all_anggota_slim');

            return array_merge($preview, [
                'keluar_id' => (int) $keluarId,
                'metode_pencairan' => $metode,
                'cash_adjustment_id' => $cashAdjustmentId,
                'tanggal_keluar' => $now->toIso8601String(),
                'status_keanggotaan' => 'keluar',
            ]);
        });
    }

    private function rupiah(float $value): string
    {
        return 'Rp '.number_format($value, 0, ',', '.');
    }
}
