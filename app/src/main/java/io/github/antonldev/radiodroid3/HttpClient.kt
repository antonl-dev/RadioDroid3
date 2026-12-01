package io.github.antonldev.radiodroid3

import okhttp3.OkHttpClient

object HttpClient {
    @JvmStatic
    val instance: OkHttpClient = OkHttpClient()
}
