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
                if (! Schema::hasColumn('anggota', 'no_whatsapp')) {
                    $table->string('no_whatsapp', 30)->nullable();
                }
                if (! Schema::hasColumn('anggota', 'foto_profil')) {
                    $table->text('foto_profil')->nullable();
                }
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasTable('anggota')) {
            Schema::table('anggota', function (Blueprint $table) {
                if (Schema::hasColumn('anggota', 'no_whatsapp')) {
                    $table->dropColumn('no_whatsapp');
                }
                if (Schema::hasColumn('anggota', 'foto_profil')) {
                    $table->dropColumn('foto_profil');
                }
            });
        }
    }
};
