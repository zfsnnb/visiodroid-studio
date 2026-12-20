package com.zfsn.visiodroidstudio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object ClientIpFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    // 主备顺序：HTTPS 优先，国内兜底
    private val endpoints = listOf(
        "https://icanhazip.com",
        "https://checkip.amazonaws.com",
        "http://ip.3322.net"
    )

    suspend fun fetchPublicIp(): String? = withContext(Dispatchers.IO) {
        for (url in endpoints) {
            try {
                val response = client.newCall(Request.Builder().url(url).build()).execute()
                val ip = response.body?.string()?.trim()
                response.close()
                if (!ip.isNullOrBlank() && ip.length <= 45) {
                    if (ip.matches(Regex("^[0-9a-fA-F.:]+$"))) return@withContext ip
                }
            } catch (_: Exception) {
                // 尝试下一个
            }
        }
        null
    }
}
