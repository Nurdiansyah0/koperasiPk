<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('barang') && ! Schema::hasColumn('barang', 'gambar')) {
            Schema::table('barang', function (Blueprint $table) {
                $table->longText('gambar')->nullable()->after('nama_barang');
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasTable('barang') && Schema::hasColumn('barang', 'gambar')) {
            Schema::table('barang', function (Blueprint $table) {
                $table->dropColumn('gambar');
            });
        }
    }
};
