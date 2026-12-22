package com.adhar.mediacash

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface OpenRouterApiService {
    @POST("chat/completions")
    suspend fun getAiResponse(
        @Header("Authorization") authHeader: String,
        @Header("HTTP-Referer") referer: String = "https://mediacash.app",
        @Header("X-Title") title: String = "MediaCash AI Assistant",
        @Body request: OpenRouterRequest
    ): Response<OpenRouterResponse>
}
