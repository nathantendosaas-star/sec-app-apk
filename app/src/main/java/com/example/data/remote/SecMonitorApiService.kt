package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Body
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Header
import java.io.IOException
import java.util.concurrent.TimeUnit

interface SecMonitorApiService {
    @GET("health")
    suspend fun getHealth(): HealthResponse

    @GET("config")
    suspend fun getConfig(): MonitorConfig

    @GET("filings")
    suspend fun getAllFilings(
        @Query("days") days: Int
    ): FilingsResponse

    @POST("gemini/chat")
    suspend fun sendAssistantChat(@Header("Authorization") authorization: String, @Body request: AssistantChatRequest): AssistantChatResponse

    @GET("reports/sync")
    suspend fun getDailyReports(@Header("Authorization") authorization: String, @Query("since") sinceEpochMs: Long): DailyReportsResponse

    @GET("filings/{ticker}")
    suspend fun getCompanyFilings(
        @Path("ticker") ticker: String,
        @Query("days") days: Int
    ): FilingsResponse
}

object NetworkClient {

    private class GetRetryInterceptor(
        private val maxAttempts: Int = 2
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (request.method != "GET") {
                return chain.proceed(request)
            }
            var attempt = 0
            var lastException: IOException? = null
            while (attempt < maxAttempts) {
                attempt++
                try {
                    val response = chain.proceed(request)
                    if (response.isSuccessful || response.code !in 500..599 || attempt >= maxAttempts) {
                        return response
                    }
                    response.close()
                } catch (e: IOException) {
                    lastException = e
                    if (attempt >= maxAttempts) {
                        throw e
                    }
                }
            }
            throw lastException ?: IOException("Network request failed after retries")
        }
    }

    fun createMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createApiService(baseUrl: String = BuildConfig.API_BASE_URL): SecMonitorApiService {
        require(baseUrl.startsWith("https://")) {
            "API base URL must use HTTPS"
        }

        val okHttpBuilder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
            .addInterceptor(GetRetryInterceptor(maxAttempts = 2))

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            okHttpBuilder.addInterceptor(logger)
        }

        return Retrofit.Builder()
            .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
            .client(okHttpBuilder.build())
            .addConverterFactory(MoshiConverterFactory.create(createMoshi()))
            .build()
            .create(SecMonitorApiService::class.java)
    }
}
