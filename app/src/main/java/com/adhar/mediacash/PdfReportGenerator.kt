package com.adhar.mediacash

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale

class PdfReportGenerator(private val context: Context) {

    fun buatLaporanBulanan(
        periodeBulan: String,
        namaInstansi: String,
        daftarTransaksi: List<TransaksiModel>
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val formatRupiah = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
            maximumFractionDigits = 0
        }

        val titlePaint = Paint().apply {
            color = Color.parseColor("#2C3639")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#5C8374")
            textSize = 10.5f
        }
        val headerTablePaint = Paint().apply {
            color = Color.parseColor("#5C8374")
            style = Paint.Style.FILL
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellTextPaint = Paint().apply {
            color = Color.parseColor("#2C3639")
            textSize = 9f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#B0BEC5")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val zebraPaint = Paint().apply {
            color = Color.parseColor("#F4F7F5")
            style = Paint.Style.FILL
        }

        val margin = 35f
        var currentY = 40f

        val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.logo_instansi)
        if (logoBitmap != null) {
            val scaledLogo = Bitmap.createScaledBitmap(logoBitmap, 55, 55, true)
            canvas.drawBitmap(scaledLogo, margin, currentY, null)
        }

        val textStartX = margin + 68f
        canvas.drawText(namaInstansi.uppercase(), textStartX, currentY + 18f, titlePaint)
        canvas.drawText("LAPORAN KEUANGAN BULANAN ATHTV MEDIA", textStartX, currentY + 34f, subtitlePaint)
        canvas.drawText("Periode: $periodeBulan", textStartX, currentY + 49f, cellTextPaint)

        currentY += 68f
        val linePaint = Paint().apply {
            color = Color.parseColor("#5C8374")
            strokeWidth = 2f
        }
        canvas.drawLine(margin, currentY, pageWidth - margin, currentY, linePaint)
        currentY += 18f

        val colWidths = floatArrayOf(30f, 70f, 95f, 140f, 95f, 95f)
        val headers = arrayOf("No", "Tanggal", "Kategori", "Keterangan", "Pemasukan", "Pengeluaran")
        val rowHeight = 24f

        var currentX = margin
        canvas.drawRect(margin, currentY, pageWidth - margin, currentY + rowHeight, headerTablePaint)
        for (i in headers.indices) {
            canvas.drawText(headers[i], currentX + 5f, currentY + 16f, headerTextPaint)
            canvas.drawRect(currentX, currentY, currentX + colWidths[i], currentY + rowHeight, borderPaint)
            currentX += colWidths[i]
        }
        currentY += rowHeight

        var totalMasuk = 0.0
        var totalKeluar = 0.0

        daftarTransaksi.forEachIndexed { index, item ->
            if (index % 2 == 1) {
                canvas.drawRect(margin, currentY, pageWidth - margin, currentY + rowHeight, zebraPaint)
            }

            val masukStr = if (item.jenis == "PEMASUKAN") {
                totalMasuk += item.nominal
                formatRupiah.format(item.nominal)
            } else "-"

            val keluarStr = if (item.jenis == "PENGELUARAN") {
                totalKeluar += item.nominal
                formatRupiah.format(item.nominal)
            } else "-"

            val rowData = arrayOf(
                "${index + 1}",
                item.tanggal,
                item.kategori,
                if (item.keterangan.length > 22) item.keterangan.take(20) + ".." else item.keterangan,
                masukStr,
                keluarStr
            )

            currentX = margin
            for (i in rowData.indices) {
                canvas.drawText(rowData[i], currentX + 5f, currentY + 15f, cellTextPaint)
                canvas.drawRect(currentX, currentY, currentX + colWidths[i], currentY + rowHeight, borderPaint)
                currentX += colWidths[i]
            }
            currentY += rowHeight
        }

        val boldCellPaint = Paint(cellTextPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val summaryBg = Paint().apply {
            color = Color.parseColor("#E6F4EA")
            style = Paint.Style.FILL
        }

        val labelWidth = colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3]
        canvas.drawRect(margin, currentY, pageWidth - margin, currentY + rowHeight, summaryBg)
        canvas.drawRect(margin, currentY, margin + labelWidth, currentY + rowHeight, borderPaint)
        canvas.drawText("TOTAL TRANSAKSI BULAN INI", margin + 8f, currentY + 15f, boldCellPaint)

        val xMasuk = margin + labelWidth
        canvas.drawRect(xMasuk, currentY, xMasuk + colWidths[4], currentY + rowHeight, borderPaint)
        canvas.drawText(formatRupiah.format(totalMasuk), xMasuk + 5f, currentY + 15f, boldCellPaint)

        val xKeluar = xMasuk + colWidths[4]
        canvas.drawRect(xKeluar, currentY, xKeluar + colWidths[5], currentY + rowHeight, borderPaint)
        canvas.drawText(formatRupiah.format(totalKeluar), xKeluar + 5f, currentY + 15f, boldCellPaint)
        currentY += rowHeight

        val saldoAkhir = totalMasuk - totalKeluar
        canvas.drawRect(margin, currentY, margin + labelWidth, currentY + rowHeight, borderPaint)
        canvas.drawText("SALDO AKHIR KAS", margin + 8f, currentY + 15f, boldCellPaint)

        canvas.drawRect(xMasuk, currentY, pageWidth - margin, currentY + rowHeight, borderPaint)
        canvas.drawText(formatRupiah.format(saldoAkhir), xMasuk + 5f, currentY + 15f, boldCellPaint)

        pdfDocument.finishPage(page)

        val fileName = "Laporan_MediaCash_$periodeBulan.pdf"
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = File(downloadsDir, fileName)

        return try {
            pdfDocument.writeTo(FileOutputStream(file))
            pdfDocument.close()
            Toast.makeText(context, "Laporan berhasil di Downloads: $fileName", Toast.LENGTH_LONG).show()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            Toast.makeText(context, "Gagal membuat PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            null
        }
    }
}