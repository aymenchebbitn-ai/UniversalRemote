package com.example.remote

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF0B0E14)
private val Surf = Color(0xFF161B26)
private val Surf2 = Color(0xFF232A3A)
private val Accent = Color(0xFF7C5CFF)
private val Accent2 = Color(0xFF00C2FF)
private val Danger = Color(0xFFFF4D6A)
private val Dim = Color(0xFF8A93A6)
private val btnBrush = Brush.verticalGradient(listOf(Surf2, Surf))
private val accentBrush = Brush.linearGradient(listOf(Accent, Accent2))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Surf)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { RemoteScreen() }
            }
        }
    }
}

@Composable
fun RoundBtn(label: String, size: Int = 64, fill: Brush = btnBrush, color: Color = Color.White,
             fontSize: Int = 18, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(fill)
            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = color, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Pill(title: String, onUp: () -> Unit, onDown: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(40.dp)).background(btnBrush).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape)
            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onUp() },
            contentAlignment = Alignment.Center) { Text("+", fontSize = 28.sp, color = Color.White) }
        Text(title, color = Dim, fontSize = 12.sp)
        Box(Modifier.size(64.dp).clip(CircleShape)
            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onDown() },
            contentAlignment = Alignment.Center) { Text("−", fontSize = 28.sp, color = Color.White) }
    }
}

@Composable
fun DPad(press: (Key) -> Unit) {
    Box(
        Modifier.size(250.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Surf2, Surf))),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { RoundBtn("▲", 64, Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))) { press(Key.UP) } }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { RoundBtn("▼", 64, Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))) { press(Key.DOWN) } }
        Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) { RoundBtn("◀", 64, Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))) { press(Key.LEFT) } }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) { RoundBtn("▶", 64, Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))) { press(Key.RIGHT) } }
        RoundBtn("OK", 92, accentBrush, fontSize = 20) { press(Key.OK) }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) accentBrush else btnBrush)
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(text, color = if (selected) Color.White else Dim, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun IrSetup(ctrl: CustomIrController) {
    var sel by remember(ctrl) { mutableStateOf(Key.POWER) }
    var addr by remember(ctrl) { mutableStateOf("%02X".format(ctrl.address)) }
    var cmd by remember(ctrl, sel) { mutableStateOf("%02X".format(ctrl.saved(sel) ?: 0)) }
    var msg by remember(ctrl) { mutableStateOf("") }
    fun addrInt() = (addr.toIntOrNull(16) ?: 0) and 0xFFFF
    fun cmdInt() = (cmd.toIntOrNull(16) ?: 0) and 0xFF
    fun send() { ctrl.address = addrInt(); ctrl.transmit(addrInt(), cmdInt()) }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surf).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("IR code setup", fontWeight = FontWeight.Bold, color = Color.White)
        Text("1) Pick a button.  2) Point the phone at the device.  3) Tap Next until it reacts.  4) Tap Save.",
            color = Dim, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key.values().forEach { k ->
                Chip(k.label + if (ctrl.saved(k) != null) " ✓" else "", k == sel) { sel = k }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(addr, { addr = it.filter { c -> c.isLetterOrDigit() }.take(4) },
                label = { Text("Address (hex)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(cmd, { cmd = it.filter { c -> c.isLetterOrDigit() }.take(2) },
                label = { Text("Command (hex)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("◀ Prev", false) { cmd = "%02X".format((cmdInt() + 255) and 0xFF); send() }
            Chip("Send", false) { send() }
            Chip("Next ▶", false) { cmd = "%02X".format((cmdInt() + 1) and 0xFF); send() }
            Chip("Address +", false) { addr = "%02X".format((addrInt() + 1) and 0xFFFF); cmd = "00"; send() }
            Chip("Save", true) { ctrl.address = addrInt(); ctrl.save(sel, cmdInt()); msg = "Saved ${sel.label} = ${cmd.uppercase()}" }
        }
        if (msg.isNotEmpty()) Text(msg, color = Accent2, fontSize = 12.sp)
    }
}

@Composable
fun RemoteScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("remote", Context.MODE_PRIVATE) }
    var brand by remember { mutableStateOf(runCatching { Brand.valueOf(prefs.getString("brand", "ROKU")!!) }.getOrDefault(Brand.ROKU)) }
    var ip by remember { mutableStateOf(prefs.getString("ip", "") ?: "") }
    var psk by remember { mutableStateOf(prefs.getString("psk", "0000") ?: "0000") }
    var status by remember { mutableStateOf("") }

    val controller: TvController? = remember(brand, ip, psk) {
        prefs.edit().putString("brand", brand.name).putString("ip", ip).putString("psk", psk).apply()
        status = ""
        when {
            brand.needsIp && ip.isBlank() -> null
            brand == Brand.ROKU -> RokuController(ip)
            brand == Brand.SAMSUNG -> SamsungController(ip)
            brand == Brand.LG -> LgController(ip, prefs)
            brand == Brand.SONY -> SonyController(ip, psk)
            brand.customIr -> CustomIrController(ctx, prefs, brand.name).also {
                if (!it.available) status = "This phone has no IR blaster."
            }
            else -> IrController(ctx, brand == Brand.IR_SAMSUNG).also {
                if (!it.available) status = "This phone has no IR blaster."
            }
        }
    }
    DisposableEffect(controller) { onDispose { controller?.close() } }

    fun press(k: Key) {
        if (controller == null) status = "Enter the TV's IP address first." else controller.send(k)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF7C5CFF))) {
                Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.fillMaxSize())
            }
            Text("Universal Remote", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Brand.values().forEach { b -> Chip(b.label, b == brand) { brand = b } }
        }
        if (brand.needsIp) OutlinedTextField(ip, { ip = it.trim() },
            label = { Text("TV IP address, e.g. 192.168.1.50") }, singleLine = true,
            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
        if (brand == Brand.SONY) OutlinedTextField(psk, { psk = it },
            label = { Text("Pre-Shared Key (set on TV)") }, singleLine = true,
            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status, color = Danger, fontSize = 13.sp)
        (controller as? CustomIrController)?.let { IrSetup(it) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("⏻", 64, Brush.linearGradient(listOf(Danger, Color(0xFFFF8A5C))), fontSize = 24) { press(Key.POWER) }
            RoundBtn("Mute", 64, fontSize = 13) { press(Key.MUTE) }
            RoundBtn("Home", 64, fontSize = 13) { press(Key.HOME) }
        }
        DPad(::press)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Pill("VOL", { press(Key.VOL_UP) }, { press(Key.VOL_DOWN) })
            RoundBtn("Back", 72, fontSize = 14) { press(Key.BACK) }
            Pill("CH", { press(Key.CH_UP) }, { press(Key.CH_DOWN) })
        }
        Spacer(Modifier.height(12.dp))
    }
}
