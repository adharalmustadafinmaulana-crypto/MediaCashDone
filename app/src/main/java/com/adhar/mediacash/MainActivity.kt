package com.adhar.mediacash

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var pdfGenerator: PdfReportGenerator
    private lateinit var adapter: TransaksiAdapter

    private val calendar = Calendar.getInstance()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.getDefault())

    // Variabel penampung ID jika sedang dalam mode Edit
    private var idTransaksiDiEdit: Int? = null

    // Filter & Pencarian
    private var currentFilterType = "SEMUA" // SEMUA, PEMASUKAN, PENGELUARAN
    private var searchQuery = ""

    private val kategoriPemasukan = arrayOf("WiFi", "Sewa Alat", "Job Media", "Lain-lain")
    private val kategoriPengeluaran = arrayOf("Operasional", "Service", "Instalasi", "Lain-lain")

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCamera()
        } else {
            Toast.makeText(this, "Izin kamera diperlukan untuk memotret struk", Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val bitmap = result.data?.extras?.get("data") as? Bitmap
            if (bitmap != null) {
                processReceiptBitmap(bitmap)
            } else {
                Toast.makeText(this, "Gagal mengambil foto struk", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun launchCamera() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        cameraLauncher.launch(intent)
    }

    private fun processReceiptBitmap(bitmap: Bitmap) {
        Toast.makeText(this, "Sedang membaca struk dengan OCR...", Toast.LENGTH_SHORT).show()
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                parseReceiptAndFillForm(visionText.text)
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal membaca teks pada struk: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun parseReceiptAndFillForm(ocrText: String) {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        
        var storeName = "Belanja Struk"
        for (i in 0 until minOf(3, lines.size)) {
            val line = lines[i]
            if (line.length > 3 && !line.matches(Regex("^[0-9.,/\\s-]+$"))) {
                storeName = line
                break
            }
        }

        var extractedNominal = 0.0
        val totalKeywords = listOf("total", "jumlah", "bayar", "cash", "tunai", "grand total", "subtotal")
        
        for (line in lines) {
            val lower = line.lowercase()
            if (totalKeywords.any { lower.contains(it) }) {
                val numbers = extractNumbers(line)
                if (numbers.isNotEmpty()) {
                    extractedNominal = numbers.maxOrNull() ?: 0.0
                    break
                }
            }
        }

        if (extractedNominal == 0.0) {
            val allNumbers = mutableListOf<Double>()
            for (line in lines) {
                allNumbers.addAll(extractNumbers(line))
            }
            if (allNumbers.isNotEmpty()) {
                extractedNominal = allNumbers.maxOrNull() ?: 0.0
            }
        }

        runOnUiThread {
            val etNominal = findViewById<EditText>(R.id.etNominal)
            val etKeterangan = findViewById<EditText>(R.id.etKeterangan)
            val rgJenis = findViewById<RadioGroup>(R.id.rgJenis)
            val layoutTransaksi = findViewById<LinearLayout>(R.id.layoutTransaksi)
            val layoutCatat = findViewById<ScrollView>(R.id.layoutCatat)
            val layoutLaporan = findViewById<LinearLayout>(R.id.layoutLaporan)
            val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)

            // Switch to Catat form
            layoutTransaksi.visibility = View.GONE
            layoutLaporan.visibility = View.GONE
            layoutCatat.visibility = View.VISIBLE
            bottomNavigation.selectedItemId = R.id.nav_tambah

            rgJenis.check(R.id.rbPengeluaran)

            if (extractedNominal > 0) {
                etNominal.setText(extractedNominal.toLong().toString())
            }
            etKeterangan.setText("Struk: $storeName")

            AlertDialog.Builder(this)
                .setTitle("Struk Berhasil Dibaca")
                .setMessage("Toko/Keterangan: $storeName\nNominal Terdeteksi: Rp ${if (extractedNominal > 0) String.format("%,d", extractedNominal.toLong()).replace(',', '.') else "Tidak ditemukan"}\n\nData telah dimasukkan ke form.")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun extractNumbers(text: String): List<Double> {
        val regex = Regex("[0-9]{1,3}(?:[.,][0-9]{3})*(?:[.,][0-9]+)?|[0-9]+")
        val results = mutableListOf<Double>()
        for (match in regex.findAll(text)) {
            val clean = match.value.replace(".", "").replace(",", ".")
            clean.toDoubleOrNull()?.let { results.add(it) }
        }
        return results
    }

    private fun getBudgetLimit(): Double {
        val prefs = getSharedPreferences("MediaCashPrefs", MODE_PRIVATE)
        return prefs.getFloat("budget_limit", 5000000f).toDouble()
    }

    private fun showBudgetSettingDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(getBudgetLimit().toLong().toString())
        }

        AlertDialog.Builder(this)
            .setTitle("⚙️ Atur Batas Budget Bulanan")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val value = input.text.toString().toDoubleOrNull() ?: 5000000.0
                getSharedPreferences("MediaCashPrefs", MODE_PRIVATE).edit()
                    .putFloat("budget_limit", value.toFloat())
                    .apply()
                Toast.makeText(this, "Batas budget berhasil diperbarui", Toast.LENGTH_SHORT).show()
                filterAndDisplayTransactions()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun tampilkanDialogAi() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_ai_assistant, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        val etInput = dialogView.findViewById<EditText>(R.id.etAiInput)
        val btnKirim = dialogView.findViewById<Button>(R.id.btnKirimAiDialog)
        val progressBar = dialogView.findViewById<ProgressBar>(R.id.progressAi)
        val tvResult = dialogView.findViewById<TextView>(R.id.tvAiResult)
        val btnSalin = dialogView.findViewById<Button>(R.id.btnSalinAi)
        val btnTutup = dialogView.findViewById<Button>(R.id.btnCloseAi)

        // Pre-fill prompt ringkasan keuangan bulan aktif
        val periodeAktif = monthFormat.format(calendar.time)
        val list = dbHelper.getTransaksiBulanan(periodeAktif)
        var totalMasuk = 0.0
        var totalKeluar = 0.0
        for (t in list) {
            if (t.jenis == "PEMASUKAN") totalMasuk += t.nominal else totalKeluar += t.nominal
        }
        etInput.setText("Analisis keuangan periode $periodeAktif (Masuk: Rp $totalMasuk, Keluar: Rp $totalKeluar). Berikan 3 saran penghematan terbaik.")

        fun kirimPrompt(prompt: String) {
            if (prompt.isEmpty()) {
                Toast.makeText(this, "Masukkan pertanyaan terlebih dahulu", Toast.LENGTH_SHORT).show()
                return
            }

            progressBar.visibility = View.VISIBLE
            tvResult.text = "🤖 AI sedang memproses permintaan..."
            btnKirim.isEnabled = false

            val systemPrompt = """
Instruksi Sistem untuk AI:
Kamu adalah asisten keuangan cerdas untuk aplikasi MediaCash. Pengguna dapat meminta kamu mencatat pemasukan atau pengeluaran.
Jika pengguna meminta mencatat keuangan (misalnya: "catat pengeluaran bensin 50rb", "tambah pemasukan sewa alat 1 juta", dll), berikan baris pertama dengan format khusus ini:
ACTION: [PEMASUKAN/PENGELUARAN] | [Kategori: WiFi/Sewa Alat/Job Media/Operasional/Service/Instalasi/Lain-lain] | [Nominal angka murni tanpa Rp atau titik] | [Keterangan] | [Tanggal YYYY-MM-DD]
Dan di baris berikutnya berikan konfirmasi ramah kepada pengguna.
Jika pengguna hanya bertanya atau meminta analisis biasa, jawab secara normal tanpa baris ACTION.

Perintah Pengguna: $prompt
            """.trimIndent()

            OpenRouterClient.requestCompletion(systemPrompt, object : OpenRouterClient.AiCallback {
                override fun onSuccess(result: String) {
                    if (result.contains("ACTION:", ignoreCase = true)) {
                        try {
                            val actionLine = result.lines().find { it.contains("ACTION:", ignoreCase = true) } ?: ""
                            val cleanLine = actionLine.substringAfter("ACTION:").trim()
                            val parts = cleanLine.split("|").map { it.trim() }
                            if (parts.size >= 5) {
                                val jenis = if (parts[0].uppercase().contains("PEMASUKAN")) "PEMASUKAN" else "PENGELUARAN"
                                val kategori = parts[1]
                                val nominal = parts[2].replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: 0.0
                                val keterangan = parts[3]
                                val tanggal = parts[4]

                                if (nominal > 0) {
                                    val transaksi = TransaksiModel(
                                        tanggal = tanggal.ifEmpty { dateFormat.format(Calendar.getInstance().time) },
                                        jenis = jenis,
                                        kategori = kategori,
                                        keterangan = keterangan,
                                        nominal = nominal
                                    )
                                    dbHelper.tambahTransaksi(transaksi)
                                    runOnUiThread {
                                        filterAndDisplayTransactions()
                                        Toast.makeText(this@MainActivity, "✨ Transaksi berhasil dicatat otomatis oleh AI!", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            // ignore parsing exceptions
                        }
                    }

                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        tvResult.text = result
                        btnKirim.isEnabled = true
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        tvResult.text = "⚠️ Terjadi Kendala:\n$error\n\nSilakan klik 'Kirim ke AI' untuk mencoba lagi."
                        btnKirim.isEnabled = true
                    }
                }
            })
        }

        btnKirim.setOnClickListener {
            val prompt = etInput.text.toString().trim()
            kirimPrompt(prompt)
        }

        btnSalin.setOnClickListener {
            val textToCopy = tvResult.text.toString()
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = android.content.ClipData.newPlainText("Hasil AI", textToCopy)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "Teks berhasil disalin ke clipboard", Toast.LENGTH_SHORT).show()
        }

        btnTutup.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun shareMonthlySummary() {
        val periodeAktif = monthFormat.format(calendar.time)
        val list = dbHelper.getTransaksiBulanan(periodeAktif)
        if (list.isEmpty()) {
            Toast.makeText(this, "Belum ada transaksi di bulan $periodeAktif", Toast.LENGTH_SHORT).show()
            return
        }

        var totalPemasukan = 0.0
        var totalPengeluaran = 0.0
        for (item in list) {
            if (item.jenis == "PEMASUKAN") totalPemasukan += item.nominal
            else totalPengeluaran += item.nominal
        }
        val totalSaldo = totalPemasukan - totalPengeluaran
        val formatRupiah = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }

        val sb = StringBuilder()
        sb.append("📊 *LAPORAN KAS OPERASIONAL ATHTV MEDIA*\n")
        sb.append("📅 Periode: $periodeAktif\n\n")
        sb.append("📥 Total Pemasukan: ${formatRupiah.format(totalPemasukan)}\n")
        sb.append("📤 Total Pengeluaran: ${formatRupiah.format(totalPengeluaran)}\n")
        sb.append("💰 Saldo Kas Bersih: ${formatRupiah.format(totalSaldo)}\n\n")
        sb.append("📝 *Daftar Transaksi:*\n")
        for ((index, t) in list.withIndex()) {
            val tanda = if (t.jenis == "PEMASUKAN") "+" else "-"
            sb.append("${index + 1}. [${t.tanggal}] ${t.kategori} ($tanda ${formatRupiah.format(t.nominal)}) - ${t.keterangan}\n")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Kas ATHTV MEDIA - $periodeAktif")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(intent, "Bagikan Laporan Kas via"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dbHelper = DatabaseHelper(this)
        pdfGenerator = PdfReportGenerator(this)

        val rgJenis = findViewById<RadioGroup>(R.id.rgJenis)
        val etTanggal = findViewById<EditText>(R.id.etTanggal)
        val spKategori = findViewById<Spinner>(R.id.spKategori)
        val etNominal = findViewById<EditText>(R.id.etNominal)
        val etKeterangan = findViewById<EditText>(R.id.etKeterangan)
        val btnSimpan = findViewById<Button>(R.id.btnSimpan)
        val btnCetakPdf = findViewById<Button>(R.id.btnCetakPdf)
        val btnBagikanLaporan = findViewById<Button>(R.id.btnBagikanLaporan)
        val btnKameraStruk = findViewById<Button>(R.id.btnKameraStruk)
        val btnAturAnggaran = findViewById<Button>(R.id.btnAturAnggaran)
        val btnBagikanHeader = findViewById<Button>(R.id.btnBagikanHeader)
        val btnAiAssistant = findViewById<Button>(R.id.btnAiAssistant)
        val rvTransaksi = findViewById<RecyclerView>(R.id.rvTransaksi)
        val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        val etCari = findViewById<EditText>(R.id.etCari)

        val btnFilterSemua = findViewById<Button>(R.id.btnFilterSemua)
        val btnFilterPemasukan = findViewById<Button>(R.id.btnFilterPemasukan)
        val btnFilterPengeluaran = findViewById<Button>(R.id.btnFilterPengeluaran)

        // Referensi Halaman Kontainer
        val layoutTransaksi = findViewById<LinearLayout>(R.id.layoutTransaksi)
        val layoutCatat = findViewById<ScrollView>(R.id.layoutCatat)
        val layoutLaporan = findViewById<LinearLayout>(R.id.layoutLaporan)

        btnAiAssistant.setOnClickListener {
            tampilkanDialogAi()
        }

        etTanggal.setText(dateFormat.format(calendar.time))

        etTanggal.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    calendar.set(year, month, day)
                    etTanggal.setText(dateFormat.format(calendar.time))
                    filterAndDisplayTransactions()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        fun updateSpinnerKategori(isPemasukan: Boolean) {
            val items = if (isPemasukan) kategoriPemasukan else kategoriPengeluaran
            val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
            spKategori.adapter = spinnerAdapter
        }

        updateSpinnerKategori(true)
        rgJenis.setOnCheckedChangeListener { _, checkedId ->
            updateSpinnerKategori(checkedId == R.id.rbPemasukan)
        }

        // Setup Filter Buttons
        fun updateFilterButtonsUI() {
            btnFilterSemua.setBackgroundColor(if (currentFilterType == "SEMUA") android.graphics.Color.parseColor("#2E5A44") else android.graphics.Color.parseColor("#DDDDDD"))
            btnFilterSemua.setTextColor(if (currentFilterType == "SEMUA") android.graphics.Color.WHITE else android.graphics.Color.parseColor("#333333"))

            btnFilterPemasukan.setBackgroundColor(if (currentFilterType == "PEMASUKAN") android.graphics.Color.parseColor("#2E5A44") else android.graphics.Color.parseColor("#DDDDDD"))
            btnFilterPemasukan.setTextColor(if (currentFilterType == "PEMASUKAN") android.graphics.Color.WHITE else android.graphics.Color.parseColor("#333333"))

            btnFilterPengeluaran.setBackgroundColor(if (currentFilterType == "PENGELUARAN") android.graphics.Color.parseColor("#C0392B") else android.graphics.Color.parseColor("#DDDDDD"))
            btnFilterPengeluaran.setTextColor(if (currentFilterType == "PENGELUARAN") android.graphics.Color.WHITE else android.graphics.Color.parseColor("#333333"))
        }

        btnFilterSemua.setOnClickListener {
            currentFilterType = "SEMUA"
            updateFilterButtonsUI()
            filterAndDisplayTransactions()
        }

        btnFilterPemasukan.setOnClickListener {
            currentFilterType = "PEMASUKAN"
            updateFilterButtonsUI()
            filterAndDisplayTransactions()
        }

        btnFilterPengeluaran.setOnClickListener {
            currentFilterType = "PENGELUARAN"
            updateFilterButtonsUI()
            filterAndDisplayTransactions()
        }

        etCari.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString() ?: ""
                filterAndDisplayTransactions()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnAturAnggaran.setOnClickListener { showBudgetSettingDialog() }
        btnBagikanHeader.setOnClickListener { shareMonthlySummary() }
        btnBagikanLaporan.setOnClickListener { shareMonthlySummary() }

        // Setup RecyclerView Transaksi
        rvTransaksi.layoutManager = LinearLayoutManager(this)
        adapter = TransaksiAdapter(
            emptyList(),
            onItemClick = { transaksiDipilih ->
                idTransaksiDiEdit = transaksiDipilih.id
                if (transaksiDipilih.jenis == "PEMASUKAN") {
                    rgJenis.check(R.id.rbPemasukan)
                } else {
                    rgJenis.check(R.id.rbPengeluaran)
                }
                etTanggal.setText(transaksiDipilih.tanggal)
                etNominal.setText(transaksiDipilih.nominal.toString())
                etKeterangan.setText(transaksiDipilih.keterangan)

                layoutTransaksi.visibility = View.GONE
                layoutLaporan.visibility = View.GONE
                layoutCatat.visibility = View.VISIBLE
                bottomNavigation.selectedItemId = R.id.nav_tambah
                Toast.makeText(this, "Mode Edit: Ubah data lalu klik simpan", Toast.LENGTH_SHORT).show()
            },
            onItemLongClick = { transaksiDihapus ->
                AlertDialog.Builder(this)
                    .setTitle("Hapus Transaksi")
                    .setMessage("Apakah Anda yakin ingin menghapus transaksi ${transaksiDihapus.kategori}?")
                    .setPositiveButton("Hapus") { _, _ ->
                        if (transaksiDihapus.id != null) {
                            dbHelper.hapusTransaksi(transaksiDihapus.id)
                            Toast.makeText(this, "Transaksi berhasil dihapus", Toast.LENGTH_SHORT).show()
                            filterAndDisplayTransactions()
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        )
        rvTransaksi.adapter = adapter

        // Tombol Kamera Struk
        btnKameraStruk.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                launchCamera()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        // Tombol Simpan Transaksi
        btnSimpan.setOnClickListener {
            val nominalText = etNominal.text.toString()
            if (nominalText.isEmpty()) {
                Toast.makeText(this, "Masukkan nominal terlebih dahulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val jenis = if (rgJenis.checkedRadioButtonId == R.id.rbPemasukan) "PEMASUKAN" else "PENGELUARAN"
            val nominalTransaksi = nominalText.toDouble()
            val periodeAktif = monthFormat.format(calendar.time)

            val prosesSimpanData = {
                if (idTransaksiDiEdit == null) {
                    val transaksiBaru = TransaksiModel(
                        tanggal = etTanggal.text.toString(),
                        jenis = jenis,
                        kategori = spKategori.selectedItem.toString(),
                        keterangan = etKeterangan.text.toString().ifEmpty { "-" },
                        nominal = nominalTransaksi
                    )
                    dbHelper.tambahTransaksi(transaksiBaru)
                    Toast.makeText(this, "Transaksi berhasil dicatat", Toast.LENGTH_SHORT).show()
                } else {
                    val idEdit: Int = idTransaksiDiEdit ?: 0
                    val transaksiEdit = TransaksiModel(
                        id = idEdit,
                        tanggal = etTanggal.text.toString(),
                        jenis = jenis,
                        kategori = spKategori.selectedItem.toString(),
                        keterangan = etKeterangan.text.toString().ifEmpty { "-" },
                        nominal = nominalTransaksi
                    )
                    dbHelper.updateTransaksi(transaksiEdit)
                    Toast.makeText(this, "Transaksi berhasil diperbarui", Toast.LENGTH_SHORT).show()
                    idTransaksiDiEdit = null
                }

                etNominal.text.clear()
                etKeterangan.text.clear()
                filterAndDisplayTransactions()

                layoutCatat.visibility = View.GONE
                layoutLaporan.visibility = View.GONE
                layoutTransaksi.visibility = View.VISIBLE
                bottomNavigation.selectedItemId = R.id.nav_beranda
            }

            val batasBudgetMaksimal = getBudgetLimit()
            val totalPengeluaranBulanIni = dbHelper.getTransaksiBulanan(periodeAktif)
                .filter { it.jenis == "PENGELUARAN" && it.id != idTransaksiDiEdit }
                .sumOf { it.nominal }

            val formatRupiahLimit = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
                maximumFractionDigits = 0
            }

            if (jenis == "PENGELUARAN" && (totalPengeluaranBulanIni + nominalTransaksi) > batasBudgetMaksimal) {
                AlertDialog.Builder(this)
                    .setTitle("⚠️ Peringatan Over-Budgeting!")
                    .setMessage("Pengeluaran bulan ini telah melewati batas anggaran maksimal (${formatRupiahLimit.format(batasBudgetMaksimal)})!\n\nTetap ingin melanjutkan?")
                    .setPositiveButton("Simpan") { _, _ -> prosesSimpanData() }
                    .setNegativeButton("Batal", null)
                    .show()
            } else {
                prosesSimpanData()
            }
        }

        // Tombol Cetak PDF
        btnCetakPdf.setOnClickListener {
            val periodeAktif = monthFormat.format(calendar.time)
            val dataBulanIni = dbHelper.getTransaksiBulanan(periodeAktif)

            if (dataBulanIni.isEmpty()) {
                Toast.makeText(this, "Belum ada transaksi di bulan $periodeAktif", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            pdfGenerator.buatLaporanBulanan(
                periodeBulan = periodeAktif,
                namaInstansi = "ATHTV MEDIA",
                daftarTransaksi = dataBulanIni
            )
        }

        // Pengaturan Perpindahan Halaman via Navigasi Bawah
        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_beranda -> {
                    layoutCatat.visibility = View.GONE
                    layoutLaporan.visibility = View.GONE
                    layoutTransaksi.visibility = View.VISIBLE
                    true
                }
                R.id.nav_tambah -> {
                    layoutTransaksi.visibility = View.GONE
                    layoutLaporan.visibility = View.GONE
                    layoutCatat.visibility = View.VISIBLE
                    true
                }
                R.id.nav_laporan -> {
                    layoutTransaksi.visibility = View.GONE
                    layoutCatat.visibility = View.GONE
                    layoutLaporan.visibility = View.VISIBLE
                    true
                }
                else -> false
            }
        }

        filterAndDisplayTransactions()
    }

    private fun filterAndDisplayTransactions() {
        val periodeAktif = monthFormat.format(calendar.time)
        val list = dbHelper.getTransaksiBulanan(periodeAktif)

        var totalPemasukan = 0.0
        var totalPengeluaran = 0.0
        for (item in list) {
            if (item.jenis == "PEMASUKAN") {
                totalPemasukan += item.nominal
            } else {
                totalPengeluaran += item.nominal
            }
        }
        val totalSaldo = totalPemasukan - totalPengeluaran

        val formatRupiah = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }

        findViewById<TextView>(R.id.tvPeriodeAktif).text = "Saldo Kas Aktif ($periodeAktif)"
        findViewById<TextView>(R.id.tvSaldoTotal).text = formatRupiah.format(totalSaldo)
        findViewById<TextView>(R.id.tvTotalPemasukan).text = formatRupiah.format(totalPemasukan)
        findViewById<TextView>(R.id.tvTotalPengeluaran).text = formatRupiah.format(totalPengeluaran)

        // Filter list berdasarkan jenis & query pencarian
        val filteredList = list.filter { item ->
            val matchType = when (currentFilterType) {
                "PEMASUKAN" -> item.jenis == "PEMASUKAN"
                "PENGELUARAN" -> item.jenis == "PENGELUARAN"
                else -> true
            }
            val matchSearch = searchQuery.isEmpty() ||
                item.keterangan.contains(searchQuery, ignoreCase = true) ||
                item.kategori.contains(searchQuery, ignoreCase = true) ||
                item.tanggal.contains(searchQuery, ignoreCase = true)

            matchType && matchSearch
        }

        adapter.updateData(filteredList)
    }
}
