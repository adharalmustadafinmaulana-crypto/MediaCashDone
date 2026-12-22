package com.adhar.mediacash

data class TransaksiModel(
    val id: Int = 0,
    val tanggal: String,
    val jenis: String,
    val kategori: String,
    val keterangan: String,
    val nominal: Double
)