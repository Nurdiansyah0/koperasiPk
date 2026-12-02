<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('anggota')) {
            Schema::table('anggota', function (Blueprint $table) {
                if (! Schema::hasColumn('anggota', 'status_keanggotaan')) {
                    $table->string('status_keanggotaan', 20)->default('aktif')->index();
                }
                if (! Schema::hasColumn('anggota', 'tanggal_keluar')) {
                    $table->timestamp('tanggal_keluar')->nullable();
                }
            });
        }

        if (! Schema::hasTable('anggota_keluar')) {
            Schema::create('anggota_keluar', function (Blueprint $table) {
                $table->id('keluar_id');
                $table->integer('anggota_id')->index();
                $table->integer('user_id')->nullable()->index();
                $table->string('nama_lengkap', 100)->nullable();
                $table->decimal('simpanan_pokok', 15, 2)->default(0);
                $table->decimal('simpanan_wajib', 15, 2)->default(0);
                $table->decimal('saldo', 15, 2)->default(0);
                $table->decimal('shu', 15, 2)->default(0);
                $table->decimal('hutang', 15, 2)->default(0);
                $table->decimal('total_hak', 15, 2)->default(0);
                $table->decimal('total_kewajiban', 15, 2)->default(0);
                $table->decimal('pencairan_bersih', 15, 2)->default(0);
                $table->string('metode_pencairan', 20)->default('CASH');
                $table->text('alasan')->nullable();
                $table->integer('processed_by')->nullable()->index();
                $table->unsignedBigInteger('cash_adjustment_id')->nullable();
                $table->timestamp('created_at')->useCurrent();
            });
        }
    }

    public function down(): void
    {
        Schema::dropIfExists('anggota_keluar');

        if (Schema::hasTable('anggota')) {
            Schema::table('anggota', function (Blueprint $table) {
                if (Schema::hasColumn('anggota', 'tanggal_keluar')) {
                    $table->dropColumn('tanggal_keluar');
                }
                if (Schema::hasColumn('anggota', 'status_keanggotaan')) {
                    $table->dropIndex(['status_keanggotaan']);
                    $table->dropColumn('status_keanggotaan');
                }
            });
        }
    }
};
