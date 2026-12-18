package com.example.data.api

import android.content.Context
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

object SharedNetworkClient {
    private val sharedConnectionPool = ConnectionPool(8, 2, TimeUnit.MINUTES)

    @Volatile
    private var apiDiskCache: Cache? = null

    @Volatile
    private var mapLibreDiskCache: Cache? = null

    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (apiDiskCache == null) {
            synchronized(this) {
                if (apiDiskCache == null) {
                    runCatching {
                        val cacheDir = File(appCtx.cacheDir, "roadguide_http_cache")
                        apiDiskCache = Cache(cacheDir, 16L * 1024L * 1024L)
                    }
                }
            }
        }
    }

    fun httpClient(
        connectTimeoutSec: Long,
        readTimeoutSec: Long,
        writeTimeoutSec: Long = 10L,
        userAgent: String,
        acceptHeader: String = "application/json",
        enableDiskCache: Boolean = true
    ): OkHttpClient {
        val headerInterceptor = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", userAgent)
                .header("Accept", acceptHeader)
                .build()
            chain.proceed(req)
        }
        return baseClient.newBuilder()
            .apply {
                if (enableDiskCache) {
                    apiDiskCache?.let { cache(it) }
                }
            }
            .addInterceptor(headerInterceptor)
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSec, TimeUnit.SECONDS)
            .build()
    }

    fun forMapLibre(context: Context): OkHttpClient {
        val appCtx = context.applicationContext
        if (mapLibreDiskCache == null) {
            synchronized(this) {
                if (mapLibreDiskCache == null) {
                    runCatching {
                        val cacheDir = File(appCtx.cacheDir, "maplibre_http_cache")
                        mapLibreDiskCache = Cache(cacheDir, 24L * 1024L * 1024L)
                    }
                }
            }
        }
        val uaInterceptor = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "RoadGuide-Android/1.0 (Kazan MapLibre)")
                .build()
            chain.proceed(req)
        }
        return baseClient.newBuilder()
            .apply { mapLibreDiskCache?.let { cache(it) } }
            .addInterceptor(uaInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
