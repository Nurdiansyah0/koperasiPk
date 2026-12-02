<?php

namespace App\Http\Controllers;

use App\Models\User;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;

class AuthController extends Controller
{
    public function login(Request $request)
    {
        $request->validate([
            'username' => 'required|string',
            'password' => 'required|string',
        ]);

        $cleanUsername = strtolower(trim($request->username));
        $user = User::whereRaw('LOWER(username) = ?', [$cleanUsername])
            ->orWhereHas('anggota', function ($q) use ($cleanUsername) {
                $q->whereRaw('LOWER(nama_lengkap) = ?', [$cleanUsername]);
            })
            ->first();

        // Check if user exists and password is correct
        if (! $user || ! Hash::check($request->password, $user->password_hash)) {
            return response()->json([
                'success' => false,
                'message' => 'Username atau password salah',
            ], 401);
        }

        if ($user->anggota && ($user->anggota->status_keanggotaan ?? 'aktif') === 'keluar') {
            return response()->json([
                'success' => false,
                'message' => 'Keanggotaan Anda sudah berstatus keluar/nonaktif. Hubungi Pengurus Koperasi.',
            ], 403);
        }

        // Generate Sanctum token
        $token = $user->createToken('auth_token')->plainTextToken;

        // Load anggota profile and active mandates
        $user->load(['anggota', 'jabatanAktif']);
        $userData = $user->toArray();

        if ($user->anggota) {
            $userData['anggota_id'] = $user->anggota->anggota_id;
            $userData['nama_lengkap'] = $user->anggota->nama_lengkap;
            $userData['email'] = $user->anggota->email;
            $userData['no_whatsapp'] = $user->anggota->no_whatsapp;
            $userData['foto_profil'] = $user->anggota->foto_profil;
            $userData['saldo'] = (float) $user->anggota->saldo;
            $userData['hutang'] = (float) $user->anggota->hutang;
            $userData['shu'] = (float) $user->anggota->shu;
            $userData['persetujuan_shu_master_at'] = $user->anggota->persetujuan_shu_master_at;
        }

        return response()->json([
            'success' => true,
            'message' => 'Login berhasil',
            'token' => $token,
            'user' => $userData,
        ]);
    }

    public function me(Request $request)
    {
        $user = $request->user()->load(['anggota', 'jabatanAktif']);
        $userData = $user->toArray();
        if ($user->anggota) {
            $userData['anggota_id'] = $user->anggota->anggota_id;
            $userData['nama_lengkap'] = $user->anggota->nama_lengkap;
            $userData['email'] = $user->anggota->email;
            $userData['no_whatsapp'] = $user->anggota->no_whatsapp;
            $userData['foto_profil'] = $user->anggota->foto_profil;
            $userData['saldo'] = (float) $user->anggota->saldo;
            $userData['hutang'] = (float) $user->anggota->hutang;
            $userData['shu'] = (float) $user->anggota->shu;
            $userData['persetujuan_shu_master_at'] = $user->anggota->persetujuan_shu_master_at;
        }

        return response()->json([
            'success' => true,
            'user' => $userData,
        ]);
    }

    public function updateContact(Request $request)
    {
        $user = $request->user()->load(['anggota', 'jabatanAktif']);
        $anggota = $user->anggota;

        if (! $anggota) {
            return response()->json([
                'success' => false,
                'message' => 'Profil anggota tidak ditemukan',
            ], 400);
        }

        $cleanEmail = trim((string) $request->input('email', ''));
        if ($cleanEmail !== '' && (! str_contains($cleanEmail, '@') || ! str_contains($cleanEmail, '.'))) {
            return response()->json([
                'success' => false,
                'message' => 'Format email tidak valid',
            ], 400);
        }

        $cleanWa = trim((string) $request->input('no_whatsapp', ''));

        $anggota->email = $cleanEmail !== '' ? $cleanEmail : null;
        $anggota->no_whatsapp = $cleanWa !== '' ? $cleanWa : null;
        if ($request->has('foto_profil') && $request->input('foto_profil') !== null) {
            $anggota->foto_profil = (string) $request->input('foto_profil');
        }
        $anggota->save();

        $user->load(['anggota', 'jabatanAktif']);
        $userData = $user->toArray();
        $userData['anggota_id'] = $anggota->anggota_id;
        $userData['nama_lengkap'] = $anggota->nama_lengkap;
        $userData['email'] = $anggota->email;
        $userData['no_whatsapp'] = $anggota->no_whatsapp;
        $userData['foto_profil'] = $anggota->foto_profil;
        $userData['saldo'] = (float) $anggota->saldo;
        $userData['hutang'] = (float) $anggota->hutang;
        $userData['shu'] = (float) $anggota->shu;
        $userData['persetujuan_shu_master_at'] = $anggota->persetujuan_shu_master_at;

        return response()->json([
            'success' => true,
            'message' => 'Data profil berhasil diperbarui',
            'user' => $userData,
        ]);
    }

    public function logout(Request $request)
    {
        $request->user()->currentAccessToken()->delete();

        return response()->json([
            'success' => true,
            'message' => 'Logged out successfully',
        ]);
    }

    public function resetPasswordWithChallenge(Request $request)
    {
        $request->validate([
            'username' => 'required|string',
            'digit_hutang' => 'required|string',
            'digit_shu' => 'required|string',
            'password_baru' => 'required|string|min:6',
        ]);

        $cleanUsername = strtolower(trim($request->username));
        $user = User::whereRaw('LOWER(username) = ?', [$cleanUsername])
            ->orWhereHas('anggota', function ($q) use ($cleanUsername) {
                $q->whereRaw('LOWER(nama_lengkap) = ?', [$cleanUsername]);
            })
            ->first();

        if (! $user) {
            return response()->json([
                'success' => false,
                'message' => 'Username anggota tidak ditemukan',
            ], 404);
        }

        $anggota = $user->anggota;
        if (! $anggota) {
            return response()->json([
                'success' => false,
                'message' => 'Akun ini bukan akun anggota atau data buku anggota tidak terdaftar',
            ], 400);
        }

        // 1. Expected 2 digit depan hutang anggota
        $hutangInt = (int) $anggota->hutang;
        $expectedHutang = $hutangInt > 0 ? substr(str_pad((string) $hutangInt, 2, '0', STR_PAD_LEFT), 0, 2) : '00';

        // 2. Expected 3 digit belakang SHU anggota
        $shuInt = (int) $anggota->shu;
        $expectedShu = $shuInt > 0 ? substr(str_pad((string) $shuInt, 3, '0', STR_PAD_LEFT), -3) : '000';

        $inputHutang = trim((string) $request->digit_hutang);
        $inputShu = trim((string) $request->digit_shu);

        $hutangMatch = ($inputHutang === $expectedHutang);
        $shuMatch = ($inputShu === $expectedShu);

        if (! $hutangMatch && ! $shuMatch) {
            return response()->json([
                'success' => false,
                'message' => '2 digit depan hutang dan 3 digit belakang SHU tidak cocok dengan data buku anggota.',
            ], 422);
        }

        if (! $hutangMatch) {
            return response()->json([
                'success' => false,
                'message' => '2 digit depan hutang tidak sesuai dengan data buku anggota (tanyakan ke kasir/pengurus jika lupa).',
            ], 422);
        }

        if (! $shuMatch) {
            return response()->json([
                'success' => false,
                'message' => '3 digit belakang SHU tidak sesuai dengan data buku anggota (tanyakan ke kasir/pengurus jika lupa).',
            ], 422);
        }

        // Update password
        $user->password_hash = Hash::make($request->password_baru);
        $user->save();

        return response()->json([
            'success' => true,
            'message' => 'Password berhasil diperbarui! Silakan masuk menggunakan password baru Anda.',
        ]);
    }
}
