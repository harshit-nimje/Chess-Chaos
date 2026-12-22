package com.pixelchess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// publishable key, safe to ship; never put the secret key here
const val SERVER = "https://vliklkkstpofkcmiuhne.supabase.co"
const val SERVER_KEY = "sb_publishable_l3H-_k6OCZ1g6vOpayVlyw_vwLYI6ur"

data class Duel(val room: String, val key: String, val host: Boolean)

suspend fun rpc(act: String, d: Duel? = null, room: String? = d?.room, arg: List<Int> = emptyList()): JSONObject? =
    withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("$SERVER/rest/v1/rpc/duel").openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.doOutput = true
            c.setRequestProperty("apikey", SERVER_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("act", act).put("room", room).put("key", d?.key).put("arg", JSONArray(arg))
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        }.getOrNull() // null = network trouble, the caller retries
    }

fun JSONArray.ints() = List(length()) { getInt(it) }
