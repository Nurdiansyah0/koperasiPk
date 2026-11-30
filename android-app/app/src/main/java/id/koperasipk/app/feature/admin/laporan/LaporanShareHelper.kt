package id.koperasipk.app.feature.admin.laporan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import id.koperasipk.app.R
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.feature.admin.data.LaporanSummaryDto
import id.koperasipk.app.feature.admin.data.LaporanTransaksiResponse
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

internal object LaporanShareHelper {

    private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
    private val ROMAN_MONTHS = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")

    private fun buildOfficialLetterNumber(now: Date): String {
        val cal = Calendar.getInstance().apply { time = now }
        val day = String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH))
        val seq = SimpleDateFormat("HHmm", Locale.US).format(now)
        val romanMonth = ROMAN_MONTHS.getOrElse(cal.get(Calendar.MONTH)) { "I" }
        val year = cal.get(Calendar.YEAR)
        return "$day.$seq/LAP-KEU/PKPPK-BTH/$romanMonth/$year"
    }

    private fun resolveLiquidityMetrics(summary: LaporanSummaryDto): LiquidityExposureMetrics {
        // totalPiutangBeredar already includes pending credit orders (anggota_repo:1218) — do not double-count.
        val penopangRasio = summary.estimatedInventoryValue + summary.jaminanPerAnggota
        val rasio = if (summary.rasioEksposurPiutangPersen > 0.0) {
            summary.rasioEksposurPiutangPersen
        } else if (summary.totalPiutangBeredar > 0.0) {
            if (penopangRasio > 0.0) (summary.totalPiutangBeredar / penopangRasio) * 100.0 else 100.0
        } else {
            0.0
        }
        val status = when {
            rasio > 80.0 -> "Risiko Tinggi"
            rasio > 50.0 -> "Perhatian"
            else -> "Likuiditas Sehat"
        }
        return LiquidityExposureMetrics(
            totalEksposur = summary.totalPiutangBeredar,
            totalPenopang = penopangRasio,
            rasioPersen = rasio,
            statusLabel = status,
        )
    }

    fun buildSummaryText(
        periodLabel: String,
        filterNote: String?,
        report: LaporanTransaksiResponse,
    ): String {
        val summary = report.summary ?: LaporanSummaryDto()
        val kasPenjualanRiil = summary.totalCash + summary.totalQr + summary.totalTransfer
        val kasLikuidMasuk = kasPenjualanRiil + summary.pelunasanHutangMasuk
        val liq = resolveLiquidityMetrics(summary)
        val now = Date()
        val printedAt = SimpleDateFormat("dd MMM yyyy HH:mm", ID_LOCALE).format(now)
        val docNumber = buildOfficialLetterNumber(now)
        return buildString {
            appendLine("*KOPERASI PKPPK KARYAWAN BTH*")
            appendLine("*LAPORAN KEUANGAN & PERHITUNGAN HASIL USAHA*")
            appendLine("No. Surat: $docNumber")
            appendLine("Periode: $periodLabel")
            if (!filterNote.isNullOrBlank()) {
                appendLine("Filter Aktif: $filterNote")
            }
            appendLine("Dicetak: $printedAt • Total: ${summary.totalTransaksi} struk selesai")
            appendLine()
            appendLine("*1. Perhitungan Hasil Usaha (PHU)*")
            appendLine("- Omset Anggota: ${CurrencyFormatter.format(summary.omsetAnggota)}")
            appendLine("- Omset Umum: ${CurrencyFormatter.format(summary.omsetUmum)}")
            appendLine("- Total Pendapatan (Omset): ${CurrencyFormatter.format(summary.totalPendapatan)}")
            appendLine("- HPP: ${formatAccountingDeduction(summary.totalHpp)}")
            appendLine("- Laba Kotor: ${CurrencyFormatter.format(summary.totalLabaKotor)}")
            appendLine("- Beban Operasional: ${formatAccountingDeduction(summary.totalBebanOperasional)}")
            appendLine("- *Laba / SHU Bersih*: ${CurrencyFormatter.format(summary.totalLabaBersih)}")
            appendLine()
            appendLine("*2. Laporan Arus Kas Riil*")
            appendLine("- Kas Penjualan (Tunai/QRIS/Transfer): ${CurrencyFormatter.format(kasPenjualanRiil)}")
            appendLine("- Pelunasan Hutang Masuk: ${CurrencyFormatter.format(summary.pelunasanHutangMasuk)}")
            appendLine("- Subtotal Kas Masuk Riil: ${CurrencyFormatter.format(kasLikuidMasuk)}")
            appendLine("- Pembelian Stok (Restock): ${formatAccountingDeduction(summary.totalPembelianInventory)}")
            appendLine("- Beban Operasional: ${formatAccountingDeduction(summary.totalBebanOperasional)}")
            appendLine("- Pencairan Tarik Tunai: ${formatAccountingDeduction(summary.tarikTunaiKeluar)}")
            appendLine("- Penyesuaian Kas Historis: ${CurrencyFormatter.format(summary.historicalCashAdjustment)}")
            appendLine("- *Net Cash Flow*: ${CurrencyFormatter.format(summary.netCashFlow)}")
            appendLine()
            appendLine("*3. Posisi Piutang, Modal Barang & Kewajiban Anggota*")
            appendLine("- Piutang Anggota Beredar: ${CurrencyFormatter.format(summary.totalPiutangBeredar)}")
            appendLine("- Jaminan Offset Per-Anggota: ${CurrencyFormatter.format(summary.jaminanPerAnggota)}")
            appendLine("- Piutang Tanpa Jaminan: ${CurrencyFormatter.format(summary.piutangTanpaJaminan)}")
            appendLine("- Pesanan Pending Berjalan (${summary.transaksiPendingCount} trx): ${CurrencyFormatter.format(summary.transaksiPendingNominal)}")
            appendLine("- Modal Barang / Inventori: ${CurrencyFormatter.format(summary.estimatedInventoryValue)}")
            appendLine("- Kewajiban Saldo E-Wallet: ${CurrencyFormatter.format(summary.totalSaldoAnggota)}")
            appendLine("- Kewajiban SHU Jangka Panjang: ${CurrencyFormatter.format(summary.totalShuAnggota)}")
            appendLine("- *Rasio Eksposur Piutang*: ${String.format(Locale.US, "%.1f%%", liq.rasioPersen)} (${liq.statusLabel})")
            appendLine()
            appendLine("*4. Proyeksi Alokasi SHU*")
            appendLine("- Bagian Anggota (60% Laba Anggota): ${CurrencyFormatter.format(summary.shuAnggota60)}")
            appendLine("- Jasa Pengurus & Kasir (10% Laba Anggota): ${CurrencyFormatter.format(summary.shuPengurus10)}")
            appendLine("- Dana Cadangan & Laba Non-Anggota: ${CurrencyFormatter.format(summary.shuCadangan30)}")
        }.trim()
    }

    fun shareText(
        context: Context,
        periodLabel: String,
        filterNote: String?,
        report: LaporanTransaksiResponse,
    ) {
        val text = buildSummaryText(periodLabel, filterNote, report)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan Koperasi PKPPK Karyawan BTH ($periodLabel)")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Ringkasan Laporan"))
    }

    fun generateLaporanPdf(
        context: Context,
        periodLabel: String,
        filterNote: String?,
        report: LaporanTransaksiResponse,
    ): Uri {
        val summary = report.summary ?: LaporanSummaryDto()
        val kasPenjualanRiil = summary.totalCash + summary.totalQr + summary.totalTransfer
        val kasLikuidMasuk = kasPenjualanRiil + summary.pelunasanHutangMasuk
        val liq = resolveLiquidityMetrics(summary)
        val now = Date()
        val printedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", ID_LOCALE).format(now)
        val docNumber = buildOfficialLetterNumber(now)
        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.koperasi_logo)
        }.getOrNull()

        val document = PdfDocument()
        try {
            val pm = CorporatePdfWriter(
                document = document,
                docNumber = docNumber,
                periodLabel = periodLabel,
                filterNote = filterNote,
                printedAt = printedAt,
                totalStruk = summary.totalTransaksi,
                logoBitmap = logoBitmap,
            )

            pm.startFirstPage()

            // Corporate 4-Card KPI Strip
            val rasioColor = when {
                liq.rasioPersen > 80.0 -> Color.rgb(220, 38, 38)
                liq.rasioPersen > 50.0 -> Color.rgb(217, 119, 6)
                else -> Color.rgb(5, 150, 105)
            }
            pm.drawKpiStrip(
                listOf(
                    KpiBox(
                        label = "OMSET PENJUALAN",
                        value = CurrencyFormatter.format(summary.totalPendapatan),
                        subtext = "${summary.totalTransaksi} struk selesai",
                        accentColor = Color.rgb(29, 78, 216),
                    ),
                    KpiBox(
                        label = "LABA / SHU BERSIH",
                        value = CurrencyFormatter.format(summary.totalLabaBersih),
                        subtext = if (summary.totalLabaBersih >= 0) "Surplus usaha" else "Defisit usaha",
                        accentColor = if (summary.totalLabaBersih >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38),
                    ),
                    KpiBox(
                        label = "NET CASH FLOW",
                        value = CurrencyFormatter.format(summary.netCashFlow),
                        subtext = "Kas masuk - keluar",
                        accentColor = if (summary.netCashFlow >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38),
                    ),
                    KpiBox(
                        label = "RASIO EKSPOSUR",
                        value = String.format(Locale.US, "%.1f%%", liq.rasioPersen),
                        subtext = liq.statusLabel,
                        accentColor = rasioColor,
                    ),
                )
            )

            // 1. Perhitungan Hasil Usaha (PHU)
            pm.drawSectionHeader("1. Perhitungan Hasil Usaha (PHU)", "Uraian Akun", "Jumlah (Rp)")
            pm.drawRow("Omset Penjualan Anggota", CurrencyFormatter.format(summary.omsetAnggota), indent = 10f, stripe = true)
            pm.drawRow("Omset Pelanggan Umum", CurrencyFormatter.format(summary.omsetUmum), indent = 10f, stripe = false)
            pm.drawRow("Pendapatan Kotor (Total Omset)", CurrencyFormatter.format(summary.totalPendapatan), bold = true, topRule = true, stripe = true)
            pm.drawRow("Harga Pokok Penjualan (HPP)", formatAccountingDeduction(summary.totalHpp), indent = 10f, stripe = false)
            pm.drawRow(
                "Laba Kotor (Gross Profit)",
                CurrencyFormatter.format(summary.totalLabaKotor),
                bold = true,
                accentColor = if (summary.totalLabaKotor >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38),
                topRule = true,
                stripe = true,
            )
            pm.drawRow("Beban Operasional", formatAccountingDeduction(summary.totalBebanOperasional), indent = 10f, stripe = false)
            pm.drawRow(
                "Laba / SHU Bersih Usaha",
                CurrencyFormatter.format(summary.totalLabaBersih),
                bold = true,
                accentColor = if (summary.totalLabaBersih >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38),
                topRule = true,
                doubleBottomRule = true,
                stripe = true,
            )
            pm.addGap(12f)

            // 2. Laporan Arus Kas Riil (Rekonsiliabel)
            pm.drawSectionHeader("2. Laporan Arus Kas Riil", "Komponen Arus Kas", "Jumlah (Rp)")
            pm.drawRow("Kas Penjualan — Tunai (Cash)", CurrencyFormatter.format(summary.totalCash), indent = 10f, stripe = true)
            pm.drawRow("Kas Penjualan — QRIS", CurrencyFormatter.format(summary.totalQr), indent = 10f, stripe = false)
            pm.drawRow("Kas Penjualan — Transfer Bank", CurrencyFormatter.format(summary.totalTransfer), indent = 10f, stripe = true)
            pm.drawRow("Pelunasan Hutang Anggota Masuk", CurrencyFormatter.format(summary.pelunasanHutangMasuk), indent = 10f, stripe = false)
            pm.drawRow("Subtotal Kas Masuk Riil", CurrencyFormatter.format(kasLikuidMasuk), bold = true, topRule = true, stripe = true)
            pm.drawRow("Pembelian Stok / Restock", formatAccountingDeduction(summary.totalPembelianInventory), indent = 10f, stripe = false)
            pm.drawRow("Beban Operasional", formatAccountingDeduction(summary.totalBebanOperasional), indent = 10f, stripe = true)
            pm.drawRow("Pencairan Tarik Tunai Anggota", formatAccountingDeduction(summary.tarikTunaiKeluar), indent = 10f, stripe = false)
            pm.drawRow(
                "Penyesuaian Kas Historis (+/-)",
                if (summary.historicalCashAdjustment < 0) formatAccountingDeduction(-summary.historicalCashAdjustment)
                else CurrencyFormatter.format(summary.historicalCashAdjustment),
                indent = 10f,
                stripe = true,
            )
            pm.drawRow(
                "Arus Kas Bersih (Net Cash Flow)",
                CurrencyFormatter.format(summary.netCashFlow),
                bold = true,
                accentColor = if (summary.netCashFlow >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38),
                topRule = true,
                doubleBottomRule = true,
                stripe = false,
            )
            pm.drawRow(
                "Memo Non-Kas: Penyelesaian Saldo E-Wallet & Potong Tarik",
                CurrencyFormatter.format(summary.totalEwallet + summary.totalPotongTarikTunai),
                indent = 10f,
                stripe = true,
            )
            pm.addGap(12f)

            // 3. Posisi Piutang, Modal Barang & Kewajiban Anggota (Tanpa Double-Count)
            pm.drawSectionHeader("3. Posisi Piutang, Modal Barang & Kewajiban Anggota", "Komponen Posisi Keuangan", "Nilai / Rasio")
            pm.drawRow("Piutang Anggota Beredar (Akumulasi)", CurrencyFormatter.format(summary.totalPiutangBeredar), bold = true, stripe = true)
            pm.drawRow("Jaminan Offset Per-Anggota (MIN Hutang, Saldo+SHU)", CurrencyFormatter.format(summary.jaminanPerAnggota), indent = 10f, stripe = false)
            pm.drawRow("Piutang Tanpa Jaminan (Unsecured)", CurrencyFormatter.format(summary.piutangTanpaJaminan), indent = 10f, stripe = true)
            pm.drawRow(
                "Memo: Pesanan Pending Berjalan (${summary.transaksiPendingCount} trx)",
                CurrencyFormatter.format(summary.transaksiPendingNominal),
                indent = 10f,
                stripe = false,
            )
            pm.drawRow("Aset Persediaan — Modal Barang (per tgl cetak)", CurrencyFormatter.format(summary.estimatedInventoryValue), bold = true, topRule = true, stripe = true)
            pm.drawRow("Kewajiban Anggota — Saldo E-Wallet", CurrencyFormatter.format(summary.totalSaldoAnggota), indent = 10f, stripe = false)
            pm.drawRow("Kewajiban Jangka Panjang — Hak SHU Anggota", CurrencyFormatter.format(summary.totalShuAnggota), indent = 10f, stripe = true)
            pm.drawRow(
                "Rasio Eksposur Piutang / (Modal Barang + Offset) (${liq.statusLabel})",
                String.format(Locale.US, "%.1f%%", liq.rasioPersen),
                bold = true,
                accentColor = rasioColor,
                topRule = true,
                doubleBottomRule = true,
                stripe = false,
            )
            pm.drawRow("Penjualan Kredit (Hutang) Periode Ini", CurrencyFormatter.format(summary.totalHutang), indent = 10f, stripe = true)
            pm.drawRow("Rata-rata Nilai Struk Periode Ini", CurrencyFormatter.format(summary.avgTransaksi), indent = 10f, stripe = false)
            pm.addGap(12f)

            // 4. Proyeksi Alokasi SHU
            pm.drawSectionHeader("4. Proyeksi Alokasi Sisa Hasil Usaha (SHU)", "Pos Alokasi", "Jumlah (Rp)")
            pm.drawRow(
                "Bagian Anggota (60% dari Laba Bersih Anggota)",
                CurrencyFormatter.format(summary.shuAnggota60),
                bold = true,
                accentColor = Color.rgb(5, 150, 105),
                stripe = true,
            )
            pm.drawRow("Jasa Pengurus & Kasir (10% dari Laba Bersih Anggota)", CurrencyFormatter.format(summary.shuPengurus10), stripe = false)
            pm.drawRow("Dana Cadangan Koperasi (30% + Laba Non-Anggota)", CurrencyFormatter.format(summary.shuCadangan30), stripe = true)
            pm.addGap(12f)

            // 5. Rincian Pengeluaran Operasional (Lengkap Multi-Halaman)
            if (report.pengeluaranOperasional.isNotEmpty()) {
                pm.drawSectionHeader("5. Rincian Pengeluaran Operasional", "Tanggal • Nama & Kategori", "Nominal (Rp)")
                var totalOpex = 0.0
                report.pengeluaranOperasional.forEachIndexed { index, item ->
                    totalOpex += item.nominal
                    val tgl = DateFormatter.formatShortDate(item.tanggal)
                    val kat = item.kategori?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                    val label = "$tgl • ${item.namaPengeluaran}$kat"
                    pm.drawRow(
                        label = label,
                        value = CurrencyFormatter.format(item.nominal),
                        stripe = index % 2 == 0,
                        repeatHeaderTitle = "5. Rincian Pengeluaran Operasional (Lanjutan)",
                        repeatColLeft = "Tanggal • Nama & Kategori",
                        repeatColRight = "Nominal (Rp)",
                    )
                }
                pm.drawRow(
                    label = "Total Pengeluaran Operasional (${report.pengeluaranOperasional.size} item)",
                    value = CurrencyFormatter.format(totalOpex),
                    bold = true,
                    topRule = true,
                    doubleBottomRule = true,
                    stripe = true,
                )
                pm.addGap(12f)
            }

            // 6. Catatan & Blok Pengesahan Korporat
            pm.drawNotesAndSignatures(
                filterNote = filterNote,
                printedDateLong = SimpleDateFormat("dd MMMM yyyy", ID_LOCALE).format(now),
            )

            pm.finishCurrentPage()

            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            pruneOldReports(reportsDir)
            val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
            val pdfFile = File(reportsDir, "Laporan_Keuangan_PKPPK_$fileStamp.pdf")
            FileOutputStream(pdfFile).use { out ->
                document.writeTo(out)
            }
            return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        } finally {
            document.close()
        }
    }

    fun sharePdfUri(
        context: Context,
        periodLabel: String,
        pdfUri: Uri,
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan Resmi Koperasi PKPPK Karyawan BTH ($periodLabel)")
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan PDF Laporan"))
    }

    private fun formatAccountingDeduction(amount: Double): String {
        return if (amount >= 0.0) {
            "(${CurrencyFormatter.format(amount)})"
        } else {
            CurrencyFormatter.format(abs(amount))
        }
    }

    private fun pruneOldReports(dir: File, keepLatest: Int = 5) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(keepLatest).forEach { runCatching { it.delete() } }
    }
}

private data class LiquidityExposureMetrics(
    val totalEksposur: Double,
    val totalPenopang: Double,
    val rasioPersen: Double,
    val statusLabel: String,
)

private data class KpiBox(
    val label: String,
    val value: String,
    val subtext: String,
    val accentColor: Int,
)

private class CorporatePdfWriter(
    private val document: PdfDocument,
    private val docNumber: String,
    private val periodLabel: String,
    private val filterNote: String?,
    private val printedAt: String,
    private val totalStruk: Int,
    private val logoBitmap: Bitmap?,
) {
    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 38f
    private val rightX = pageWidth - margin
    private val contentWidth = rightX - margin
    private val bottomLimit = pageHeight - 50f

    private var pageNumber = 0
    private var currentPage: PdfDocument.Page? = null
    private var canvas: Canvas = Canvas()
    private var y = 0f

    private val brandNavy = Color.rgb(15, 23, 42)
    private val brandRoyal = Color.rgb(29, 78, 216)
    private val brandEmerald = Color.rgb(5, 150, 105)
    private val slateDark = Color.rgb(51, 65, 85)
    private val slateMuted = Color.rgb(100, 116, 139)

    private val topRibbonPaint = Paint().apply { color = brandNavy }
    private val accentRulePaint = Paint().apply {
        color = brandEmerald
        strokeWidth = 1.0f
    }
    private val kopThickRulePaint = Paint().apply {
        color = brandNavy
        strokeWidth = 2.4f
    }
    private val metaBoxBgPaint = Paint().apply { color = Color.rgb(248, 250, 252) }
    private val metaBoxBorderPaint = Paint().apply {
        color = Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
    }
    private val tableHeaderBgPaint = Paint().apply { color = Color.rgb(239, 246, 255) }
    private val zebraBgPaint = Paint().apply { color = Color.rgb(248, 250, 252) }
    private val dividerPaint = Paint().apply {
        color = Color.rgb(203, 213, 225)
        strokeWidth = 0.8f
    }
    private val strongRulePaint = Paint().apply {
        color = brandNavy
        strokeWidth = 1.3f
    }

    private val kopEntityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 15.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val kopUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandRoyal
        textSize = 9.5f
        letterSpacing = 0.06f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val kopAddressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateMuted
        textSize = 8f
    }
    private val docTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 11.5f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val docNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateDark
        textSize = 9f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val metaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateMuted
        textSize = 8.2f
    }
    private val metaValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 8.2f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val tableColPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 8.4f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val tableColRightPaint = Paint(tableColPaint).apply {
        textAlign = Paint.Align.RIGHT
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateDark
        textSize = 9.2f
    }
    private val boldLabelPaint = Paint(labelPaint).apply {
        color = brandNavy
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 9.2f
        textAlign = Paint.Align.RIGHT
        fontFeatureSettings = "tnum"
    }
    private val boldValuePaint = Paint(valuePaint).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateMuted
        textSize = 7.2f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val kpiValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.2f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }
    private val kpiSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateMuted
        textSize = 7.4f
    }
    private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateMuted
        textSize = 8f
    }
    private val signLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateDark
        textSize = 8.8f
        textAlign = Paint.Align.CENTER
    }
    private val signBoldPaint = Paint(signLabelPaint).apply {
        color = brandNavy
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(148, 163, 184)
        textSize = 7.8f
    }
    private val footerRightPaint = Paint(footerPaint).apply {
        textAlign = Paint.Align.RIGHT
    }

    fun startFirstPage() {
        pageNumber = 1
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        val page = document.startPage(pageInfo)
        currentPage = page
        canvas = page.canvas

        // Slim top corporate ribbon
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 6f, topRibbonPaint)

        // Formal White Corporate Kop Surat
        val kopTop = 20f
        val logoSize = 54f
        var textStartX = margin
        if (logoBitmap != null) {
            val logoRect = RectF(margin, kopTop, margin + logoSize, kopTop + logoSize)
            canvas.save()
            val clipPath = Path().apply { addRoundRect(logoRect, 10f, 10f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(logoBitmap, null, logoRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            textStartX = margin + logoSize + 14f
        }

        canvas.drawText("KOPERASI PKPPK KARYAWAN BTH", textStartX, kopTop + 17f, kopEntityPaint)
        canvas.drawText("UNIT USAHA TOKO & SIMPAN PINJAM KARYAWAN", textStartX, kopTop + 32f, kopUnitPaint)
        canvas.drawText(
            "Sistem Informasi Akuntansi & Pertanggungjawaban Keuangan Koperasi Terpadu",
            textStartX,
            kopTop + 45f,
            kopAddressPaint,
        )

        // Double official Kop Surat rule
        val ruleY = kopTop + logoSize + 10f
        canvas.drawLine(margin, ruleY, rightX, ruleY, kopThickRulePaint)
        canvas.drawLine(margin, ruleY + 3.2f, rightX, ruleY + 3.2f, accentRulePaint)

        // Formal Document Title & Official Surat Number
        val centerX = pageWidth / 2f
        val titleY = ruleY + 22f
        canvas.drawText("LAPORAN KEUANGAN & PERHITUNGAN HASIL USAHA (PHU)", centerX, titleY, docTitlePaint)
        val titleHalf = (docTitlePaint.measureText("LAPORAN KEUANGAN & PERHITUNGAN HASIL USAHA (PHU)") / 2f).coerceAtMost(contentWidth / 2f)
        canvas.drawLine(centerX - titleHalf, titleY + 3f, centerX + titleHalf, titleY + 3f, dividerPaint)
        canvas.drawText("Nomor Surat : $docNumber", centerX, titleY + 16f, docNumberPaint)

        // Formal 2-Column Metadata Box
        val metaTop = titleY + 24f
        val metaHeight = if (filterNote.isNullOrBlank()) 42f else 54f
        val metaRect = RectF(margin, metaTop, rightX, metaTop + metaHeight)
        canvas.drawRoundRect(metaRect, 5f, 5f, metaBoxBgPaint)
        canvas.drawRoundRect(metaRect, 5f, 5f, metaBoxBorderPaint)

        val col1LabelX = margin + 10f
        val col1ValX = margin + 62f
        val col2LabelX = margin + contentWidth * 0.54f
        val col2ValX = col2LabelX + 66f

        canvas.drawText("Perihal", col1LabelX, metaTop + 14f, metaLabelPaint)
        canvas.drawText(": Laporan Keuangan & Likuiditas", col1ValX, metaTop + 14f, metaValuePaint)
        canvas.drawText("Periode", col1LabelX, metaTop + 28f, metaLabelPaint)
        canvas.drawText(fitText(": $periodLabel", contentWidth * 0.40f, metaValuePaint), col1ValX, metaTop + 28f, metaValuePaint)
        if (!filterNote.isNullOrBlank()) {
            canvas.drawText("Filter", col1LabelX, metaTop + 42f, metaLabelPaint)
            canvas.drawText(fitText(": $filterNote", contentWidth * 0.40f, metaValuePaint), col1ValX, metaTop + 42f, metaValuePaint)
        }

        canvas.drawText("Tanggal Cetak", col2LabelX, metaTop + 14f, metaLabelPaint)
        canvas.drawText(": $printedAt", col2ValX, metaTop + 14f, metaValuePaint)
        canvas.drawText("Total Transaksi", col2LabelX, metaTop + 28f, metaLabelPaint)
        canvas.drawText(": $totalStruk struk • IDR (Internal)", col2ValX, metaTop + 28f, metaValuePaint)

        y = metaTop + metaHeight + 14f
    }

    private fun startContinuationPage() {
        finishCurrentPage()
        pageNumber += 1
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        val page = document.startPage(pageInfo)
        currentPage = page
        canvas = page.canvas

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 5f, topRibbonPaint)
        canvas.drawText("KOPERASI PKPPK KARYAWAN BTH — Laporan Keuangan ($periodLabel)", margin, 26f, sectionPaint)
        val rightMeta = Paint(metaLabelPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("No. Surat: $docNumber", rightX, 26f, rightMeta)
        canvas.drawLine(margin, 33f, rightX, 33f, kopThickRulePaint)
        canvas.drawLine(margin, 35.8f, rightX, 35.8f, accentRulePaint)
        y = 52f
    }

    fun finishCurrentPage() {
        val page = currentPage ?: return
        canvas.drawLine(margin, pageHeight - 36f, rightX, pageHeight - 36f, dividerPaint)
        canvas.drawText(
            "Koperasi PKPPK Karyawan BTH • No. Surat: $docNumber • Mata Uang: Rupiah (IDR)",
            margin,
            pageHeight - 22f,
            footerPaint,
        )
        canvas.drawText("Halaman $pageNumber", rightX, pageHeight - 22f, footerRightPaint)
        document.finishPage(page)
        currentPage = null
    }

    private fun ensureSpace(requiredHeight: Float): Boolean {
        if (y + requiredHeight > bottomLimit) {
            startContinuationPage()
            return true
        }
        return false
    }

    fun addGap(dp: Float) {
        y += dp
    }

    fun drawKpiStrip(boxes: List<KpiBox>) {
        val boxHeight = 52f
        ensureSpace(boxHeight + 14f)
        val gap = 8f
        val boxWidth = (contentWidth - gap * (boxes.size - 1)) / boxes.size
        val accentBarPaint = Paint()
        boxes.forEachIndexed { index, box ->
            val left = margin + index * (boxWidth + gap)
            val rect = RectF(left, y, left + boxWidth, y + boxHeight)
            canvas.drawRoundRect(rect, 5f, 5f, metaBoxBgPaint)
            canvas.drawRoundRect(rect, 5f, 5f, metaBoxBorderPaint)
            accentBarPaint.color = box.accentColor
            canvas.drawRect(left + 1f, y + 1f, left + boxWidth - 1f, y + 4f, accentBarPaint)
            canvas.drawText(fitText(box.label, boxWidth - 14f, kpiLabelPaint), left + 8f, y + 17f, kpiLabelPaint)
            kpiValPaint.color = box.accentColor
            canvas.drawText(fitText(box.value, boxWidth - 14f, kpiValPaint), left + 8f, y + 33f, kpiValPaint)
            canvas.drawText(fitText(box.subtext, boxWidth - 14f, kpiSubPaint), left + 8f, y + 45f, kpiSubPaint)
        }
        y += boxHeight + 14f
    }

    fun drawSectionHeader(title: String, colLeft: String, colRight: String) {
        ensureSpace(44f)
        canvas.drawText(title, margin, y, sectionPaint)
        y += 7f
        val headerRect = RectF(margin, y, rightX, y + 18f)
        canvas.drawRect(headerRect, tableHeaderBgPaint)
        canvas.drawLine(margin, y, rightX, y, strongRulePaint)
        canvas.drawLine(margin, y + 18f, rightX, y + 18f, dividerPaint)
        canvas.drawText(colLeft, margin + 6f, y + 12.5f, tableColPaint)
        canvas.drawText(colRight, rightX - 6f, y + 12.5f, tableColRightPaint)
        y += 18f
    }

    fun drawRow(
        label: String,
        value: String,
        indent: Float = 0f,
        bold: Boolean = false,
        accentColor: Int? = null,
        topRule: Boolean = false,
        doubleBottomRule: Boolean = false,
        stripe: Boolean = false,
        repeatHeaderTitle: String? = null,
        repeatColLeft: String? = null,
        repeatColRight: String? = null,
    ) {
        val rowHeight = if (doubleBottomRule) 21f else 17.5f
        val broke = ensureSpace(rowHeight + 4f)
        if (broke && repeatHeaderTitle != null && repeatColLeft != null && repeatColRight != null) {
            drawSectionHeader(repeatHeaderTitle, repeatColLeft, repeatColRight)
        }
        if (stripe) {
            canvas.drawRect(margin, y, rightX, y + rowHeight, zebraBgPaint)
        }
        if (topRule) {
            canvas.drawLine(margin, y, rightX, y, strongRulePaint)
        }

        val valP = if (bold) Paint(boldValuePaint) else Paint(valuePaint)
        if (accentColor != null) valP.color = accentColor
        val lblP = if (bold) boldLabelPaint else labelPaint

        val maxLabelWidth = contentWidth - 135f - indent
        val fittedLabel = fitText(label, maxLabelWidth, lblP)
        val textY = y + 12.2f
        canvas.drawText(fittedLabel, margin + 6f + indent, textY, lblP)
        canvas.drawText(value, rightX - 6f, textY, valP)

        y += rowHeight
        if (doubleBottomRule) {
            canvas.drawLine(margin, y - 2.8f, rightX, y - 2.8f, strongRulePaint)
            canvas.drawLine(margin, y, rightX, y, strongRulePaint)
        }
    }

    fun drawNotesAndSignatures(
        filterNote: String?,
        printedDateLong: String,
    ) {
        val requiredHeight = 148f
        ensureSpace(requiredHeight)

        canvas.drawText("Catatan & Basis Penyajian:", margin, y, boldLabelPaint)
        y += 12f
        val notes = buildList {
            add("1. PHU & Arus Kas Riil disusun dari transaksi selesai; E-Wallet dicatat sebagai penyelesaian kewajiban non-kas.")
            add("2. Rasio Eksposur = Piutang Beredar / (Modal Barang + Offset Jaminan Per-Anggota), tanpa double-count pending.")
            add("3. Hak SHU Anggota (60%) merupakan kewajiban jangka panjang (dibayarkan saat anggota keluar / RAT tahunan).")
            if (!filterNote.isNullOrBlank()) {
                add("4. Laporan ini menggunakan filter aktif: $filterNote.")
            } else {
                add("4. Dokumen resmi internal (unaudited) untuk rapat pengurus, pengawas, dan bahan RAT Koperasi PKPPK.")
            }
        }
        notes.forEach { line ->
            canvas.drawText(fitText(line, contentWidth, notePaint), margin, y, notePaint)
            y += 11.5f
        }

        y += 18f
        val leftCenter = margin + contentWidth * 0.25f
        val rightCenter = margin + contentWidth * 0.75f

        canvas.drawText("Disusun oleh,", leftCenter, y, signLabelPaint)
        canvas.drawText("Ditetapkan tanggal $printedDateLong", rightCenter, y, signLabelPaint)
        y += 12f
        canvas.drawText("Bendahara / Admin Koperasi", leftCenter, y, signBoldPaint)
        canvas.drawText("Ketua Koperasi PKPPK Karyawan BTH", rightCenter, y, signBoldPaint)
        y += 44f
        canvas.drawLine(leftCenter - 78f, y, leftCenter + 78f, y, dividerPaint)
        canvas.drawLine(rightCenter - 78f, y, rightCenter + 78f, y, dividerPaint)
        y += 12f
        canvas.drawText("Nama Terang & Tanda Tangan", leftCenter, y, notePaint.apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("Nama Terang, Tanda Tangan & Stempel", rightCenter, y, notePaint)
        notePaint.textAlign = Paint.Align.LEFT
    }

    private fun fitText(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val targetWidth = (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(10f)
        val count = paint.breakText(text, true, targetWidth, null)
        return if (count > 0) text.substring(0, count).trimEnd() + ellipsis else ellipsis
    }
}
