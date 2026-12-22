package com.adhar.mediacash

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.NumberFormat
import java.util.*

class TransaksiAdapter(
    private var listTransaksi: List<TransaksiModel>,
    private val onItemClick: (TransaksiModel) -> Unit,       // Untuk Edit (Klik biasa)
    private val onItemLongClick: (TransaksiModel) -> Unit    // Untuk Hapus (Tekan lama)
) : RecyclerView.Adapter<TransaksiAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvKategori: TextView = view.findViewById(R.id.tvKategori)
        val tvKeterangan: TextView = view.findViewById(R.id.tvKeterangan)
        val tvTanggal: TextView = view.findViewById(R.id.tvTanggal)
        val tvNominal: TextView = view.findViewById(R.id.tvNominal)
        val tvBadgeIcon: TextView = view.findViewById(R.id.tvBadgeIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_transaksi, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val transaksi = listTransaksi[position]
        holder.tvKategori.text = transaksi.kategori
        holder.tvKeterangan.text = transaksi.keterangan
        holder.tvTanggal.text = transaksi.tanggal

        val formatRupiah = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
            maximumFractionDigits = 0
        }

        if (transaksi.jenis == "PEMASUKAN") {
            holder.tvNominal.text = "+ " + formatRupiah.format(transaksi.nominal)
            holder.tvNominal.setTextColor(android.graphics.Color.parseColor("#2E5A44"))
            holder.tvBadgeIcon.text = "📥"
        } else {
            holder.tvNominal.text = "- " + formatRupiah.format(transaksi.nominal)
            holder.tvNominal.setTextColor(android.graphics.Color.parseColor("#C0392B"))
            holder.tvBadgeIcon.text = "📤"
        }

        // Klik biasa untuk Edit
        holder.itemView.setOnClickListener {
            onItemClick(transaksi)
        }

        // Tekan lama (Long Click) untuk Hapus
        holder.itemView.setOnLongClickListener {
            onItemLongClick(transaksi)
            true
        }
    }

    override fun getItemCount(): Int = listTransaksi.size

    fun updateData(newList: List<TransaksiModel>) {
        listTransaksi = newList
        notifyDataSetChanged()
    }
}