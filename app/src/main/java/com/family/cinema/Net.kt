package com.family.cinema

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import kotlin.concurrent.thread

data class Member(val id: Int, val name: String, val dp: String?, val seat: Int, val micOn: Boolean = false)

data class Playback(val url: String?, val position: Double, val rate: Float, val playing: Boolean, val receivedAt: Long)

data class Message(val id: Int, val name: String, val text: String, val at: Long)

class Net(context: Context) {
    private val prefs = context.getSharedPreferences("cinema", Context.MODE_PRIVATE)
    private val http = OkHttpClient()
    private val main = Handler(Looper.getMainLooper())
    private val base = (BuildConfig.SERVER_URL.ifBlank { "https://family-cinema-t8fy.onrender.com" }).trimEnd('/')
    private var socket: Socket? = null

    var token by mutableStateOf(prefs.getString("token", null))
        private set
    var members by mutableStateOf(listOf<Member>())
        private set
    var playback by mutableStateOf<Playback?>(null)
        private set
    var messages by mutableStateOf(listOf<Message>())
        private set
    var reactions by mutableStateOf(listOf(0, 0, 0, 0))
        private set
    var burst by mutableStateOf(Pair(0, 0L))
        private set
    var connected by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    val link: Socket? get() = socket
    var micOn by mutableStateOf(false)
    var speaking by mutableStateOf(setOf<Int>())
    val volumes = androidx.compose.runtime.mutableStateMapOf<Int, Float>()

    val myId: Int get() = prefs.getInt("id", 0)

    private fun send(method: String, path: String, body: JSONObject, auth: String?): JSONObject {
        val request = Request.Builder().url(base + path)
            .method(method, body.toString().toRequestBody("application/json".toMediaType()))
        if (auth != null) request.header("Authorization", "Bearer $auth")
        http.newCall(request.build()).execute().use { response ->
            val json = JSONObject(response.body!!.string())
            if (!response.isSuccessful) throw IllegalStateException(json.optString("error"))
            return json
        }
    }

    fun login(name: String, password: String, dp: String?) {
        if (busy) return
        busy = true
        error = null
        thread {
            try {
                val json = send("POST", "/api/login", JSONObject().put("name", name).put("password", password), null)
                val newToken = json.getString("token")
                val me = json.getJSONObject("me")
                if (dp != null) runCatching { send("PUT", "/api/me/dp", JSONObject().put("dp", dp), newToken) }
                main.post {
                    prefs.edit().putString("token", newToken).putInt("id", me.getInt("id")).apply()
                    token = newToken
                    toast = "Khush aamdeed, ${me.getString("name")}"
                    busy = false
                    connect()
                }
            } catch (e: Exception) {
                main.post {
                    error = when {
                        e is IllegalStateException && !e.message.isNullOrBlank() -> e.message
                        else -> "Sirf server pe registered naam aur password se login hota hai"
                    }
                    busy = false
                }
            }
        }
    }

    fun connect() {
        val current = token ?: return
        if (socket != null) return
        val options = IO.Options().apply { auth = mapOf("token" to current) }
        val s = IO.socket(URI.create(base), options)
        s.on(Socket.EVENT_CONNECT) { main.post { connected = true } }
        s.on(Socket.EVENT_DISCONNECT) { args ->
            main.post {
                connected = false
                if (args.firstOrNull() == "io server disconnect") logout()
            }
        }
        s.on(Socket.EVENT_CONNECT_ERROR) { args ->
            val message = (args.firstOrNull() as? JSONObject)?.optString("message")
            if (message == "unauthorized") main.post { logout() }
        }
        s.on("state") { args ->
            val array = (args[0] as JSONObject).getJSONArray("members")
            val list = (0 until array.length()).map { i ->
                val m = array.getJSONObject(i)
                Member(m.getInt("id"), m.getString("name"), if (m.isNull("dp")) null else m.getString("dp"),
                    if (m.isNull("seat")) 0 else m.getInt("seat"), m.optBoolean("micOn", false))
            }
            main.post { members = list }
        }
        s.on("movie") { args ->
            val m = args[0] as JSONObject
            val next = Playback(if (m.isNull("url")) null else m.getString("url"), m.getDouble("position"),
                m.getDouble("rate").toFloat(), m.getBoolean("playing"), android.os.SystemClock.elapsedRealtime())
            main.post { playback = next }
        }
        s.on("chat") { args ->
            val a = args[0] as org.json.JSONArray
            val list = (0 until a.length()).map { i ->
                val m = a.getJSONObject(i)
                Message(m.getInt("id"), m.getString("name"), m.getString("text"), m.getLong("at"))
            }
            main.post { messages = list }
        }
        s.on("reactions") { args ->
            val a = args[0] as org.json.JSONArray
            val list = (0 until a.length()).map { a.getInt(it) }
            main.post { reactions = list }
        }
        s.on("reaction") { args ->
            val i = args[0] as Int
            main.post { burst = Pair(i, android.os.SystemClock.elapsedRealtime()) }
        }
        s.on("joined") { args ->
            val name = args[0] as String
            main.post { toast = "$name aa gaye" }
        }
        s.on("voice:mute") { main.post { micOn = false; toast = "Owner ne mic band kiya" } }
        socket = s
        s.connect()
    }

    fun takeSeat(seat: Int) {
        if (!connected) return
        socket?.emit("seat:take", arrayOf<Any>(seat), Ack { args ->
            val ok = (args.firstOrNull() as? JSONObject)?.optBoolean("ok") == true
            main.post { toast = if (ok) "Seat $seat aap ki hai" else "Seat abhi bhar gayi" }
        })
    }

    fun react(i: Int) {
        if (connected) socket?.emit("react", i)
    }

    fun sendChat(text: String, sent: () -> Unit) {
        if (!connected) {
            toast = "Message nahi gaya"
            return
        }
        socket?.emit("chat:send", arrayOf<Any>(text), Ack { args ->
            val ok = (args.firstOrNull() as? JSONObject)?.optBoolean("ok") == true
            main.post { if (ok) sent() else toast = "Message nahi gaya" }
        })
    }

    fun leaveSeat() {
        socket?.emit("leave")
    }

    fun logout() {
        socket?.off()
        socket?.disconnect()
        socket = null
        prefs.edit().clear().apply()
        members = emptyList()
        playback = null
        messages = emptyList()
        micOn = false
        speaking = emptySet()
        connected = false
        token = null
    }
}
