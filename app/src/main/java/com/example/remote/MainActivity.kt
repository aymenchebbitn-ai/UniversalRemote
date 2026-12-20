package com.example.remote

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { RemoteScreen() } } }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("remote", Context.MODE_PRIVATE) }
    var brand by remember { mutableStateOf(Brand.valueOf(prefs.getString("brand", "ROKU")!!)) }
    var ip by remember { mutableStateOf(prefs.getString("ip", "") ?: "") }
    var psk by remember { mutableStateOf(prefs.getString("psk", "0000") ?: "0000") }
    var status by remember { mutableStateOf("") }

    val controller: TvController? = remember(brand, ip, psk) {
        prefs.edit().putString("brand", brand.name).putString("ip", ip).putString("psk", psk).apply()
        when {
            brand.needsIp && ip.isBlank() -> null
            brand == Brand.ROKU -> RokuController(ip)
            brand == Brand.SAMSUNG -> SamsungController(ip)
            brand == Brand.LG -> LgController(ip, prefs)
            brand == Brand.SONY -> SonyController(ip, psk)
            else -> IrController(ctx, brand == Brand.IR_SAMSUNG).also {
                status = if (it.available) "" else "This phone has no IR blaster."
            }
        }
    }
    DisposableEffect(controller) { onDispose { controller?.close() } }

    fun press(k: Key) { controller?.send(k) ?: run { status = "Enter the TV's IP address first." } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Universal Remote", style = MaterialTheme.typography.headlineSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Brand.values().forEach { b ->
                FilterChip(selected = b == brand, onClick = { brand = b }, label = { Text(b.label) })
            }
        }
        if (brand.needsIp) OutlinedTextField(ip, { ip = it.trim() }, label = { Text("TV IP address (e.g. 192.168.1.50)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (brand == Brand.SONY) OutlinedTextField(psk, { psk = it }, label = { Text("Pre-Shared Key (set on TV)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.error)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RBtn(Key.POWER, ::press); RBtn(Key.MUTE, ::press); RBtn(Key.HOME, ::press)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RBtn(Key.UP, ::press)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RBtn(Key.LEFT, ::press); RBtn(Key.OK, ::press); RBtn(Key.RIGHT, ::press)
            }
            RBtn(Key.DOWN, ::press)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RBtn(Key.BACK, ::press)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { RBtn(Key.VOL_UP, ::press); RBtn(Key.VOL_DOWN, ::press) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { RBtn(Key.CH_UP, ::press); RBtn(Key.CH_DOWN, ::press) }
        }
    }
}

@Composable
fun RBtn(key: Key, onPress: (Key) -> Unit) =
    FilledTonalButton(onClick = { onPress(key) }, modifier = Modifier.defaultMinSize(minWidth = 88.dp, minHeight = 56.dp)) {
        Text(key.label)
    }
