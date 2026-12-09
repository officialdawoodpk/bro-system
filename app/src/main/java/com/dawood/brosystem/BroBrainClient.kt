package com.dawood.brosystem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
object BroBrainClient {
    private const val API_URL = "https://bro-controller.vercel.app/api"
    private const val TOKEN = ""
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    fun ask(text: String): JSONObject {
        val payload = JSONObject().put("text", text).toString()
        val req = Request.Builder().url(API_URL).addHeader("Authorization", "Bearer $TOKEN").addHeader("Content-Type", "application/json").post(payload.toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { res -> return JSONObject(res.body?.string() ?: "{}") }
    }
}
