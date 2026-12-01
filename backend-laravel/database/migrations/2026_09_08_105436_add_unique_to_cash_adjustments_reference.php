<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('cash_adjustments') && ! Schema::hasIndex('cash_adjustments', ['reference'], 'unique')) {
            Schema::table('cash_adjustments', function (Blueprint $table) {
                $table->unique('reference');
            });
        }
    }

    public function down(): void
    {
        Schema::table('cash_adjustments', function (Blueprint $table) {
            $table->dropUnique(['reference']);
        });
    }
};
