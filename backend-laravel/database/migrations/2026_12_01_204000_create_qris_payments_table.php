<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (! Schema::hasTable('qris_payments')) {
            Schema::create('qris_payments', function (Blueprint $table) {
                $table->id();
                $table->string('order_code', 64)->unique();
                $table->integer('user_id')->index();
                $table->string('username', 100)->default('');
                $table->decimal('nominal_pokok', 15, 2);
                $table->integer('kode_unik');
                $table->decimal('total_bayar', 15, 2);
                $table->string('status', 20)->default('pending')->index();
                $table->string('catatan', 255)->default('');
                $table->string('expired_at', 32);
                $table->string('paid_at', 32)->nullable();
                $table->string('created_at', 32);
            });
        }
    }

    public function down(): void
    {
        Schema::dropIfExists('qris_payments');
    }
};
