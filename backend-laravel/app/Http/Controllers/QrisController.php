<?php

namespace App\Http\Controllers;

use Carbon\Carbon;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

class QrisController extends Controller
{
    public function create(Request $request)
    {
        $nominalPokok = (float) $request->input('nominal_pokok', 0);
        if ($nominalPokok <= 0) {
            return response()->json([
                'success' => false,
                'message' => 'Nominal pokok wajib lebih dari 0',
                'error' => 'Nominal pokok wajib lebih dari 0',
            ], 400);
        }

        $user = $request->user();
        $now = Carbon::now('UTC');
        $nowStr = $now->format('Y-m-d\TH:i:s\Z');
        $expStr = $now->copy()->addMinutes(30)->format('Y-m-d\TH:i:s\Z');

        $kodeUnik = 0;
        $totalBayar = 0.0;
        $found = false;

        for ($attempt = 0; $attempt < 30; $attempt++) {
            $candidate = random_int(1, 999);
            $totalCandidate = $nominalPokok + (float) $candidate;
            $exists = DB::table('qris_payments')
                ->where('status', 'pending')
                ->where('total_bayar', $totalCandidate)
                ->where('expired_at', '>', $nowStr)
                ->exists();

            if (! $exists) {
                $kodeUnik = $candidate;
                $totalBayar = $totalCandidate;
                $found = true;
                break;
            }
        }

        if (! $found) {
            return response()->json([
                'success' => false,
                'message' => 'Kode unik sedang penuh, coba beberapa saat lagi',
            ], 500);
        }

        $orderCode = sprintf('QRIS-%d-%03d', $now->timestamp, $kodeUnik);
        $catatan = (string) $request->input('catatan', '');

        $id = DB::table('qris_payments')->insertGetId([
            'order_code' => $orderCode,
            'user_id' => (int) $user->user_id,
            'username' => (string) $user->username,
            'nominal_pokok' => $nominalPokok,
            'kode_unik' => $kodeUnik,
            'total_bayar' => $totalBayar,
            'status' => 'pending',
            'catatan' => $catatan,
            'expired_at' => $expStr,
            'paid_at' => null,
            'created_at' => $nowStr,
        ]);

        return response()->json([
            'success' => true,
            'data' => [
                'id' => (int) $id,
                'order_code' => $orderCode,
                'user_id' => (int) $user->user_id,
                'username' => (string) $user->username,
                'nominal_pokok' => $nominalPokok,
                'kode_unik' => $kodeUnik,
                'total_bayar' => $totalBayar,
                'status' => 'pending',
                'catatan' => $catatan,
                'expired_at' => $expStr,
                'paid_at' => null,
                'created_at' => $nowStr,
            ],
        ]);
    }

    public function listPending(Request $request)
    {
        $user = $request->user();
        $nowStr = Carbon::now('UTC')->format('Y-m-d\TH:i:s\Z');

        DB::table('qris_payments')
            ->where('status', 'pending')
            ->where('expired_at', '<=', $nowStr)
            ->update(['status' => 'expired']);

        $isStaff = $user->isAdmin() || $user->isKasir() || $user->hasRole('pengurus');

        $query = DB::table('qris_payments')->where('status', 'pending');
        if (! $isStaff) {
            $query->where('user_id', (int) $user->user_id)->limit(50);
        } else {
            $query->limit(100);
        }

        $items = $query->orderByDesc('id')->get()->map(fn ($row) => $this->formatItem($row))->values();

        return response()->json([
            'success' => true,
            'data' => $items,
        ]);
    }

    public function confirm(Request $request)
    {
        $user = $request->user();
        $isStaff = $user->isAdmin() || $user->isKasir() || $user->hasRole('pengurus');
        if (! $isStaff) {
            return response()->json([
                'success' => false,
                'message' => 'Hanya admin atau kasir yang dapat mengkonfirmasi pembayaran QRIS',
            ], 403);
        }

        $id = (int) $request->input('id', 0);
        $totalBayar = (float) $request->input('total_bayar', 0);
        $nowStr = Carbon::now('UTC')->format('Y-m-d\TH:i:s\Z');

        if ($id <= 0 && $totalBayar > 0) {
            $match = DB::table('qris_payments')
                ->where('status', 'pending')
                ->where('total_bayar', $totalBayar)
                ->where('expired_at', '>', $nowStr)
                ->orderByDesc('id')
                ->first();
            $id = $match ? (int) $match->id : 0;
        }

        if ($id <= 0) {
            return response()->json([
                'success' => false,
                'message' => 'Transaksi QRIS pending tidak ditemukan',
            ], 404);
        }

        $affected = DB::table('qris_payments')
            ->where('id', $id)
            ->where('status', 'pending')
            ->update([
                'status' => 'paid',
                'paid_at' => $nowStr,
            ]);

        if ($affected === 0) {
            return response()->json([
                'success' => false,
                'message' => 'Transaksi QRIS pending tidak ditemukan',
            ], 404);
        }

        $row = DB::table('qris_payments')->where('id', $id)->first();

        return response()->json([
            'success' => true,
            'message' => 'Pembayaran QRIS berhasil dikonfirmasi',
            'data' => $this->formatItem($row),
        ]);
    }

    public function cancel(Request $request, int $id)
    {
        if ($id <= 0) {
            return response()->json([
                'success' => false,
                'message' => 'ID transaksi tidak valid',
            ], 400);
        }

        $user = $request->user();
        $isStaff = $user->isAdmin() || $user->isKasir() || $user->hasRole('pengurus');

        $query = DB::table('qris_payments')
            ->where('id', $id)
            ->where('status', 'pending');

        if (! $isStaff) {
            $query->where('user_id', (int) $user->user_id);
        }

        $affected = $query->update(['status' => 'cancelled']);
        if ($affected === 0) {
            return response()->json([
                'success' => false,
                'message' => 'transaksi QRIS pending tidak ditemukan',
            ], 404);
        }

        return response()->json([
            'success' => true,
            'message' => 'Transaksi QRIS dibatalkan',
        ]);
    }

    private function formatItem(object $row): array
    {
        return [
            'id' => (int) $row->id,
            'order_code' => (string) $row->order_code,
            'user_id' => (int) $row->user_id,
            'username' => (string) $row->username,
            'nominal_pokok' => (float) $row->nominal_pokok,
            'kode_unik' => (int) $row->kode_unik,
            'total_bayar' => (float) $row->total_bayar,
            'status' => (string) $row->status,
            'catatan' => (string) $row->catatan,
            'expired_at' => (string) $row->expired_at,
            'paid_at' => $row->paid_at !== null ? (string) $row->paid_at : null,
            'created_at' => (string) $row->created_at,
        ];
    }
}
