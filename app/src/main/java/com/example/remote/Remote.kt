package com.example.remote

import android.content.Context
import android.hardware.ConsumerIrManager
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

enum class Key(val label: String) {
    POWER("⏻"), UP("▲"), DOWN("▼"), LEFT("◀"), RIGHT("▶"), OK("OK"),
    BACK("Back"), HOME("Home"), VOL_UP("Vol +"), VOL_DOWN("Vol −"),
    MUTE("Mute"), CH_UP("Ch +"), CH_DOWN("Ch −")
}

enum class Brand(val label: String, val needsIp: Boolean = true, val customIr: Boolean = false) {
    ROKU("Roku / TCL Roku TV"), SAMSUNG("Samsung (Wi-Fi)"), LG("LG webOS"),
    SONY("Sony Bravia"), IR_SAMSUNG("Samsung (IR)", false), IR_LG("LG (IR)", false),
    IR_TCL("TCL (IR)", false, true), IR_STARSAT("Starsat (IR)", false, true),
    IR_CUSTOM("Other IR device", false, true)
}

interface TvController { fun send(key: Key); fun close() {} }

private val http = OkHttpClient()

/** Generic WebSocket that queues messages until connected. */
class WsLink(
    private val url: String,
    private val onOpenCb: (WebSocket) -> Unit = {},
    private val onMsg: (WebSocket, String) -> Unit = { _, _ -> },
) {
    @Volatile private var ws: WebSocket? = null
    @Volatile private var ready = false
    private val queue = ConcurrentLinkedQueue<String>()

    fun send(s: String) {
        if (ready) ws?.send(s) else { queue.add(s); connect() }
    }
    fun markReady() { ready = true; while (true) ws?.send(queue.poll() ?: break) }
    private fun connect() {
        if (ws != null) return
        ws = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = onOpenCb(webSocket)
            override fun onMessage(webSocket: WebSocket, text: String) = onMsg(webSocket, text)
            override fun onFailure(webSocket: WebSocket, t: Throwable, r: Response?) { ws = null; ready = false }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { ws = null; ready = false }
        })
    }
    fun close() { ws?.close(1000, null); ws = null; ready = false }
    fun open() = connect()
}

class RokuController(private val ip: String) : TvController {
    override fun send(key: Key) {
        val name = when (key) {
            Key.POWER -> "Power"; Key.UP -> "Up"; Key.DOWN -> "Down"; Key.LEFT -> "Left"
            Key.RIGHT -> "Right"; Key.OK -> "Select"; Key.BACK -> "Back"; Key.HOME -> "Home"
            Key.VOL_UP -> "VolumeUp"; Key.VOL_DOWN -> "VolumeDown"; Key.MUTE -> "VolumeMute"
            Key.CH_UP -> "ChannelUp"; Key.CH_DOWN -> "ChannelDown"
        }
        val req = Request.Builder().url("http://$ip:8060/keypress/$name")
            .post(ByteArray(0).toRequestBody()).build()
        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) { response.close() }
        })
    }
}

class SamsungController(ip: String) : TvController {
    private val link: WsLink by lazy { WsLink(
        "ws://$ip:8001/api/v2/channels/samsung.remote.control?name=VW5pdmVyc2FsUmVtb3Rl",
        onMsg = { _, text -> if (text.contains("ms.channel.connect")) link.markReady() }
    ) }
    override fun send(key: Key) {
        val k = when (key) {
            Key.POWER -> "KEY_POWER"; Key.UP -> "KEY_UP"; Key.DOWN -> "KEY_DOWN"; Key.LEFT -> "KEY_LEFT"
            Key.RIGHT -> "KEY_RIGHT"; Key.OK -> "KEY_ENTER"; Key.BACK -> "KEY_RETURN"; Key.HOME -> "KEY_HOME"
            Key.VOL_UP -> "KEY_VOLUP"; Key.VOL_DOWN -> "KEY_VOLDOWN"; Key.MUTE -> "KEY_MUTE"
            Key.CH_UP -> "KEY_CHUP"; Key.CH_DOWN -> "KEY_CHDOWN"
        }
        link.send(JSONObject().put("method", "ms.remote.control").put("params", JSONObject()
            .put("Cmd", "Click").put("DataOfCmd", k).put("Option", "false")
            .put("TypeOfRemote", "SendRemoteKey")).toString())
    }
    override fun close() = link.close()
}

class LgController(ip: String, private val prefs: android.content.SharedPreferences) : TvController {
    private var pointer: WsLink? = null
    private val pending = ConcurrentLinkedQueue<Key>()
    @Volatile private var registered = false

    private val main: WsLink by lazy { WsLink(
        "ws://$ip:3000",
        onOpenCb = { ws -> ws.send(registerMsg()) },
        onMsg = { ws, text ->
            val j = JSONObject(text)
            when (j.optString("type")) {
                "registered" -> {
                    j.optJSONObject("payload")?.optString("client-key")?.let {
                        prefs.edit().putString("lg_key", it).apply()
                    }
                    registered = true
                    ws.send(JSONObject().put("type", "request").put("id", "ptr")
                        .put("uri", "ssap://com.webos.service.networkinput/getPointerInputSocket").toString())
                }
                "response" -> if (j.optString("id") == "ptr") {
                    val path = j.optJSONObject("payload")?.optString("socketPath")
                    if (!path.isNullOrEmpty()) {
                        pointer = WsLink(path, onOpenCb = { }, onMsg = { _, _ -> }).also { it.open() }
                        Thread.sleep(300); pointer?.markReady()
                        while (true) sendNav(pending.poll() ?: break)
                    }
                }
            }
            if (j.optString("type") == "registered") main.markReady()
        }
    ) }

    private fun registerMsg(): String {
        val payload = JSONObject().put("pairingType", "PROMPT").put("manifest", JSONObject()
            .put("manifestVersion", 1).put("permissions", org.json.JSONArray(listOf(
                "CONTROL_POWER", "CONTROL_AUDIO", "CONTROL_INPUT_TV", "CONTROL_INPUT_TEXT",
                "CONTROL_MOUSE_AND_KEYBOARD", "READ_INSTALLED_APPS", "LAUNCH"))))
        prefs.getString("lg_key", null)?.let { payload.put("client-key", it) }
        return JSONObject().put("type", "register").put("id", "reg").put("payload", payload).toString()
    }

    private fun ssap(uri: String) = main.send(
        JSONObject().put("type", "request").put("id", uri).put("uri", uri).toString())

    private fun sendNav(key: Key) {
        val n = when (key) {
            Key.UP -> "UP"; Key.DOWN -> "DOWN"; Key.LEFT -> "LEFT"; Key.RIGHT -> "RIGHT"
            Key.OK -> "ENTER"; Key.BACK -> "BACK"; Key.HOME -> "HOME"; else -> return
        }
        pointer?.send("type:button\nname:$n\n\n")
    }

    override fun send(key: Key) {
        when (key) {
            Key.POWER -> ssap("ssap://system/turnOff")
            Key.VOL_UP -> ssap("ssap://audio/volumeUp")
            Key.VOL_DOWN -> ssap("ssap://audio/volumeDown")
            Key.MUTE -> ssap("ssap://audio/setMute")
            Key.CH_UP -> ssap("ssap://tv/channelUp")
            Key.CH_DOWN -> ssap("ssap://tv/channelDown")
            else -> if (pointer != null) sendNav(key) else { pending.add(key); main.open() }
        }
        if (!registered) main.open()
    }
    override fun close() { main.close(); pointer?.close() }
}

class SonyController(private val ip: String, private val psk: String) : TvController {
    private val codes = mapOf(
        Key.POWER to "AAAAAQAAAAEAAAAVAw==", Key.VOL_UP to "AAAAAQAAAAEAAAASAw==",
        Key.VOL_DOWN to "AAAAAQAAAAEAAAATAw==", Key.MUTE to "AAAAAQAAAAEAAAAUAw==",
        Key.UP to "AAAAAQAAAAEAAAB0Aw==", Key.DOWN to "AAAAAQAAAAEAAAB1Aw==",
        Key.LEFT to "AAAAAQAAAAEAAAA0Aw==", Key.RIGHT to "AAAAAQAAAAEAAAAzAw==",
        Key.OK to "AAAAAQAAAAEAAABlAw==", Key.HOME to "AAAAAgAAABoAAABXAw==",
        Key.BACK to "AAAAAgAAAJcAAAAjAw==", Key.CH_UP to "AAAAAQAAAAEAAAAQAw==",
        Key.CH_DOWN to "AAAAAQAAAAEAAAARAw=="
    )
    override fun send(key: Key) {
        val code = codes[key] ?: return
        val body = """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>$code</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>"""
        val req = Request.Builder().url("http://$ip/sony/IRCC")
            .header("SOAPACTION", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"")
            .header("X-Auth-PSK", psk)
            .post(body.toRequestBody("text/xml; charset=UTF-8".toMediaType())).build()
        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) { response.close() }
        })
    }
}

/** Infrared via the phone's built-in IR blaster (NEC-style codes). */
class IrController(ctx: Context, private val samsung: Boolean) : TvController {
    private val ir = ctx.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    val available get() = ir?.hasIrEmitter() == true

    // address, then command per key. Verify against your model; codes differ between TVs.
    private val addr = if (samsung) 0x07 else 0x04
    private val cmd: Map<Key, Int> = if (samsung) mapOf(
        Key.POWER to 0x02, Key.VOL_UP to 0x07, Key.VOL_DOWN to 0x0B, Key.MUTE to 0x0F,
        Key.CH_UP to 0x12, Key.CH_DOWN to 0x10, Key.UP to 0x60, Key.DOWN to 0x61,
        Key.LEFT to 0x65, Key.RIGHT to 0x62, Key.OK to 0x68, Key.BACK to 0x58, Key.HOME to 0x79
    ) else mapOf(
        Key.POWER to 0x08, Key.VOL_UP to 0x02, Key.VOL_DOWN to 0x03, Key.MUTE to 0x09,
        Key.CH_UP to 0x00, Key.CH_DOWN to 0x01, Key.UP to 0x40, Key.DOWN to 0x41,
        Key.LEFT to 0x07, Key.RIGHT to 0x06, Key.OK to 0x44, Key.BACK to 0x28, Key.HOME to 0x7C
    )

    override fun send(key: Key) {
        val c = cmd[key] ?: return
        val hdr = if (samsung) 4500 else 9000
        val hdrSpace = if (samsung) 4500 else 4500
        val bytes = listOf(addr, if (samsung) addr else addr.inv() and 0xFF, c, c.inv() and 0xFF)
        val p = ArrayList<Int>()
        p += hdr; p += hdrSpace
        for (b in bytes) for (i in 0..7) { p += 560; p += if ((b shr i) and 1 == 1) 1690 else 560 }
        p += 560
        ir?.transmit(38000, p.toIntArray())
    }
}

/** IR remote whose codes you find and save yourself (NEC protocol). Used for TCL, Starsat, any other device. */
class CustomIrController(ctx: Context, private val prefs: android.content.SharedPreferences, private val id: String) : TvController {
    private val ir = ctx.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    val available get() = ir?.hasIrEmitter() == true

    var address: Int
        get() = prefs.getInt("ir_${id}_addr", 0)
        set(v) { prefs.edit().putInt("ir_${id}_addr", v and 0xFFFF).apply() }

    fun saved(key: Key): Int? =
        if (prefs.contains("ir_${id}_${key.name}")) prefs.getInt("ir_${id}_${key.name}", 0) else null

    fun save(key: Key, cmd: Int) { prefs.edit().putInt("ir_${id}_${key.name}", cmd and 0xFF).apply() }

    fun transmit(addr: Int, cmd: Int) {
        val c = cmd and 0xFF
        val bytes = if (addr > 0xFF) listOf(addr and 0xFF, (addr shr 8) and 0xFF, c, c.inv() and 0xFF)
                    else listOf(addr, addr.inv() and 0xFF, c, c.inv() and 0xFF)
        val p = ArrayList<Int>()
        p += 9000; p += 4500
        for (b in bytes) for (i in 0..7) { p += 560; p += if ((b shr i) and 1 == 1) 1690 else 560 }
        p += 560
        ir?.transmit(38000, p.toIntArray())
    }

    override fun send(key: Key) { saved(key)?.let { transmit(address, it) } }
}
