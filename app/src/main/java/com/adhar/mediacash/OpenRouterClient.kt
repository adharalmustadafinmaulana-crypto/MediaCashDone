package com.adhar.mediacash

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object OpenRouterClient {
    // 💡 Catatan: Pindahkan API_KEY dan MODEL_ID ke local.properties / BuildConfig sebelum upload ke GitHub.
    private const val API_URL = "https://openrouter.ai/api/v1/chat/completions"
    private const val API_KEY = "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"
    private const val MODEL_ID = "nvidia/nemotron-3-ultra-550b-a55b:free"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    interface AiCallback {
        fun onSuccess(result: String)
        fun onError(error: String)
    }

    fun requestCompletion(prompt: String, callback: AiCallback) {
        val jsonBody = JSONObject().apply {
            put("model", MODEL_ID)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val body = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(API_URL)
            .addHeader("Authorization", "Bearer $API_KEY")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://mediacash.app")
            .addHeader("X-Title", "MediaCash AI")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                val errMsg = if (e.message?.contains("timeout", ignoreCase = true) == true) {
                    "Waktu permintaan habis (Timeout). Silakan periksa koneksi dan coba lagi."
                } else {
                    "Kesalahan jaringan: ${e.localizedMessage}"
                }
                callback.onError(errMsg)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val responseBody = response.body?.string() ?: ""
                    val responseCode = response.code
                    if (responseCode == 429) {
                        callback.onError("Terlalu banyak permintaan (Rate Limit 429). Mohon tunggu beberapa saat sebelum mencoba kembali.")
                        return
                    }
                    if (!response.isSuccessful) {
                        callback.onError("Gagal dari server (Kode $responseCode): $responseBody")
                        return
                    }

                    val jsonRoot = JSONObject(responseBody)
                    val choices = jsonRoot.optJSONArray("choices")
                    if (choices != null && choices.length() > 0) {
                        val firstChoice = choices.getJSONObject(0)
                        val message = firstChoice.optJSONObject("message")
                        val content = message?.optString("content") ?: "Tidak ada respons teks."
                        callback.onSuccess(content.trim())
                    } else {
                        callback.onError("Format respons AI tidak valid.")
                    }
                } catch (e: Exception) {
                    callback.onError("Gagal memparsing respons: ${e.localizedMessage}")
                }
            }
        })
    }
}
