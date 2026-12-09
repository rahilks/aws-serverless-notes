package com.rahil.notes.data

import com.rahil.notes.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

/** Retrofit description of the Notes API (API Gateway -> Lambda -> DynamoDB). */
interface NotesApi {
    @GET("notes")
    suspend fun list(): NotesPage

    @POST("notes")
    suspend fun create(@Body draft: NoteDraft): Note

    @PUT("notes/{id}")
    suspend fun update(@Path("id") id: String, @Body draft: NoteDraft): Note

    @DELETE("notes/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun create(baseUrl: String, client: OkHttpClient = defaultClient()): NotesApi =
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(NotesApi::class.java)

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
                }
            }
            .build()
    }
}
