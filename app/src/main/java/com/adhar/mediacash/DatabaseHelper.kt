package com.adhar.mediacash

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, "MediaCash.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        val createTable = """
            CREATE TABLE transaksi (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tanggal TEXT NOT NULL,
                jenis TEXT NOT NULL,
                kategori TEXT NOT NULL,
                keterangan TEXT,
                nominal REAL NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTable)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS transaksi")
        onCreate(db)
    }

    fun tambahTransaksi(transaksi: TransaksiModel): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("tanggal", transaksi.tanggal)
            put("jenis", transaksi.jenis)
            put("kategori", transaksi.kategori)
            put("keterangan", transaksi.keterangan)
            put("nominal", transaksi.nominal)
        }
        return db.insert("transaksi", null, values)
    }

    fun getTransaksiBulanan(tahunBulan: String): List<TransaksiModel> {
        val list = mutableListOf<TransaksiModel>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM transaksi WHERE tanggal LIKE ? ORDER BY tanggal ASC, id ASC",
            arrayOf("$tahunBulan%")
        )

        if (cursor.moveToFirst()) {
            do {
                list.add(
                    TransaksiModel(
                        id = cursor.getInt(0),
                        tanggal = cursor.getString(1),
                        jenis = cursor.getString(2),
                        kategori = cursor.getString(3),
                        keterangan = cursor.getString(4),
                        nominal = cursor.getDouble(5)
                    )
                )
            } while (cursor.moveToNext())
        }
        cursor.close()
        return list
    }

    fun hapusTransaksi(id: Int): Int {
        val db = this.writableDatabase
        return db.delete("transaksi", "id = ?", arrayOf(id.toString()))
    }

    fun updateTransaksi(transaksi: TransaksiModel): Int {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put("tanggal", transaksi.tanggal)
            put("jenis", transaksi.jenis)
            put("kategori", transaksi.kategori)
            put("keterangan", transaksi.keterangan)
            put("nominal", transaksi.nominal)
        }
        return db.update("transaksi", values, "id = ?", arrayOf(transaksi.id.toString()))
    }
}
