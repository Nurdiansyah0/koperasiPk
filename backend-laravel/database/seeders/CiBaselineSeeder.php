<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;

class CiBaselineSeeder extends Seeder
{
    /**
     * Seed baseline records required by Feature characterization tests on fresh CI SQLite databases.
     * Completely idempotent: only inserts records that do not already exist.
     */
    public function run(): void
    {
        $passwordHash = Hash::make('password123');
        $now = now();

        // 1. Primary Admin (user_id = 1)
        $admin = DB::table('users')->where('user_id', 1)->first();
        if (! $admin) {
            DB::table('users')->insert([
                'user_id' => 1,
                'username' => 'Admin',
                'password_hash' => $passwordHash,
                'role' => 'admin',
                'created_at' => $now,
            ]);
        } else {
            DB::table('users')->where('user_id', 1)->update([
                'username' => 'Admin',
                'role' => 'admin',
            ]);
        }

        if (! DB::table('anggota')->where('user_id', 1)->exists()) {
            DB::table('anggota')->insert([
                'user_id' => 1,
                'nama_lengkap' => 'Administrator Utama',
                'email' => 'admin@koperasi.local',
                'saldo' => 0,
                'simpanan_pokok' => 300000,
                'simpanan_wajib' => 0,
                'hutang' => 0,
                'shu' => 0,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        } else {
            DB::table('anggota')
                ->where('user_id', 1)
                ->where('simpanan_pokok', '<=', 0)
                ->update(['simpanan_pokok' => 300000]);
        }

        if (! DB::table('jabatan_anggota')->where('user_id', 1)->where('role', 'admin')->where('status', 'aktif')->exists()) {
            DB::table('jabatan_anggota')->insert([
                'user_id' => 1,
                'role' => 'admin',
                'status' => 'aktif',
                'ditugaskan_oleh' => 1,
                'catatan' => 'Administrator Utama Sistem',
                'assigned_at' => $now,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }

        // 2. Two Kasir users (required by SerahTerimaTest & KasirSopAuditTest)
        foreach ([
            ['username' => 'Tanggang', 'nama' => 'Sufridanto'],
            ['username' => 'Daniel', 'nama' => 'Daniel Firmansyah'],
        ] as $kasirSeed) {
            $kasir = DB::table('users')->where('username', $kasirSeed['username'])->first();
            $kasirId = $kasir ? $kasir->user_id : DB::table('users')->insertGetId([
                'username' => $kasirSeed['username'],
                'password_hash' => $passwordHash,
                'role' => 'kasir',
                'created_at' => $now,
            ]);

            if (! DB::table('anggota')->where('user_id', $kasirId)->exists()) {
                DB::table('anggota')->insert([
                    'user_id' => $kasirId,
                    'nama_lengkap' => $kasirSeed['nama'],
                    'email' => strtolower($kasirSeed['username']).'@koperasi.local',
                    'saldo' => 150000,
                    'simpanan_pokok' => 300000,
                    'simpanan_wajib' => 50000,
                    'hutang' => 0,
                    'shu' => 200000,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }

            if (! DB::table('jabatan_anggota')->where('user_id', $kasirId)->where('role', 'kasir')->where('status', 'aktif')->exists()) {
                DB::table('jabatan_anggota')->insert([
                    'user_id' => $kasirId,
                    'role' => 'kasir',
                    'status' => 'aktif',
                    'ditugaskan_oleh' => 1,
                    'catatan' => 'Petugas Kasir Toko Koperasi',
                    'assigned_at' => $now,
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }
        }

        // 3. Suryadi (username = 'suryadi', linked to anggota_id = 65 + active admin mandate)
        $suryadi = DB::table('users')->whereRaw('LOWER(username) = ?', ['suryadi'])->first();
        $suryadiUserId = $suryadi ? $suryadi->user_id : DB::table('users')->insertGetId([
            'username' => 'suryadi',
            'password_hash' => $passwordHash,
            'role' => 'anggota',
            'created_at' => $now,
        ]);

        // Remove any extra anggota rows accidentally attached to suryadi other than 65
        DB::table('anggota')
            ->where('user_id', $suryadiUserId)
            ->where('anggota_id', '!=', 65)
            ->delete();

        if (DB::table('anggota')->where('anggota_id', 65)->exists()) {
            DB::table('anggota')->where('anggota_id', 65)->update([
                'user_id' => $suryadiUserId,
                'nama_lengkap' => 'Suriyadi',
            ]);
        } else {
            DB::table('anggota')->insert([
                'anggota_id' => 65,
                'user_id' => $suryadiUserId,
                'nama_lengkap' => 'Suriyadi',
                'email' => 'suryadi@koperasi.local',
                'saldo' => 100000,
                'simpanan_pokok' => 300000,
                'simpanan_wajib' => 50000,
                'hutang' => 0,
                'shu' => 250000,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }

        if (! DB::table('jabatan_anggota')->where('user_id', $suryadiUserId)->where('role', 'admin')->where('status', 'aktif')->exists()) {
            DB::table('jabatan_anggota')->insert([
                'user_id' => $suryadiUserId,
                'role' => 'admin',
                'status' => 'aktif',
                'ditugaskan_oleh' => 1,
                'catatan' => 'Mandat Pengurus / Admin - Suryadi',
                'assigned_at' => $now,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }

        // 4. Regular Anggota accounts
        foreach ([
            ['username' => 'budi_anggota', 'nama' => 'Budi Santoso', 'saldo' => 250000, 'hutang' => 20000, 'shu' => 180000],
            ['username' => 'siti_anggota', 'nama' => 'Siti Rahma', 'saldo' => 300000, 'hutang' => 0, 'shu' => 120000],
        ] as $memberSeed) {
            $member = DB::table('users')->where('username', $memberSeed['username'])->first();
            $memberUserId = $member ? $member->user_id : DB::table('users')->insertGetId([
                'username' => $memberSeed['username'],
                'password_hash' => $passwordHash,
                'role' => 'anggota',
                'created_at' => $now,
            ]);

            if (! DB::table('anggota')->where('user_id', $memberUserId)->exists()) {
                DB::table('anggota')->insert([
                    'user_id' => $memberUserId,
                    'nama_lengkap' => $memberSeed['nama'],
                    'email' => $memberSeed['username'].'@koperasi.local',
                    'saldo' => $memberSeed['saldo'],
                    'simpanan_pokok' => 300000,
                    'simpanan_wajib' => 50000,
                    'hutang' => $memberSeed['hutang'],
                    'shu' => $memberSeed['shu'],
                    'created_at' => $now,
                    'updated_at' => $now,
                ]);
            }
        }

        // 5. Baseline Barang catalog (at least 3 items with stok >= 30)
        if (DB::table('barang')->count() < 3) {
            $items = [
                ['nama_barang' => 'Beras Premium 5kg', 'stok' => 40, 'stok_toko' => 15, 'stok_gudang' => 25, 'pkm' => 10, 'harga_modal' => 60000, 'harga_jual' => 68000, 'keuntungan' => 8000],
                ['nama_barang' => 'Minyak Goreng 1L', 'stok' => 50, 'stok_toko' => 20, 'stok_gudang' => 30, 'pkm' => 12, 'harga_modal' => 14000, 'harga_jual' => 17000, 'keuntungan' => 3000],
                ['nama_barang' => 'Gula Pasir 1kg', 'stok' => 35, 'stok_toko' => 15, 'stok_gudang' => 20, 'pkm' => 10, 'harga_modal' => 13000, 'harga_jual' => 16000, 'keuntungan' => 3000],
            ];
            foreach ($items as $item) {
                if (! DB::table('barang')->where('nama_barang', $item['nama_barang'])->exists()) {
                    DB::table('barang')->insert(array_merge($item, [
                        'updated_at' => $now,
                    ]));
                }
            }
        }
    }
}
