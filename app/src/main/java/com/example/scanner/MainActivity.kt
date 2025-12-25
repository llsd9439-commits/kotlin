package com.example.scanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PortScannerScreen(lifecycleScope)
                }
            }
        }
    }
}

//проверки по сигнатурам не будеь, я хз как это сделать)))
private val knownServices = mapOf(
    20 to "FTP",
    21 to "FTP",
    22 to "SSH",
    23 to "Telnet",
    25 to "SMTP",
    53 to "DNS",
    80 to "HTTP",
    110 to "POP3",
    143 to "IMAP",
    443 to "HTTPS",
    993 to "IMAPS",
    995 to "POP3S",
    3306 to "MySQL",
    5432 to "PostgreSQL",
    3389 to "RDP",
    5900 to "VNC",
    8080 to "HTTP Alternate",
    8443 to "HTTPS Alternate",
    1723 to "PPTP",
    5060 to "SIP",
    5061 to "SIPS",
    25565 to "Minecraft",
    27015 to "Steam",
    2082 to "cPanel",
    2083 to "cPanel",
    2086 to "WHM",
    2087 to "WHM"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortScannerScreen(scope: CoroutineScope) {
    var host by remember { mutableStateOf("") }
    var startPortText by remember { mutableStateOf("1") }
    var endPortText by remember { mutableStateOf("1000") }
    var result by remember { mutableStateOf("результаты появятся здесь") }
    var isScanning by remember { mutableStateOf(false) }
    var scannedCount by remember { mutableIntStateOf(0) }
    var totalPorts by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("XDSCANNER", style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("ip или домен") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = startPortText,
                onValueChange = { if (it.all { char -> char.isDigit() }) startPortText = it },
                label = { Text("от") },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )

            OutlinedTextField(
                value = endPortText,
                onValueChange = { if (it.all { char -> char.isDigit() }) endPortText = it },
                label = { Text("до") },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
        }

        Button(
            onClick = {
                if (host.isBlank()) {
                    result = "введите ip или хост"
                    return@Button
                }

                val start = startPortText.toIntOrNull() ?: 1
                val end = endPortText.toIntOrNull() ?: 1000
                val total = (end - start + 1).coerceAtLeast(1)

                scannedCount = 0
                totalPorts = total

                scanPorts(
                    scope = scope,
                    host = host.trim(),
                    startPort = start.coerceIn(1, 65535),
                    endPort = end.coerceIn(1, 65535),
                    onProgress = { scanned -> scannedCount = scanned },
                    onUpdate = { result = it },
                    onStart = { isScanning = true },
                    onFinish = { isScanning = false }
                )
            },
            enabled = !isScanning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isScanning) "сканируется..." else "старт")
        }

        if (isScanning) {
            Column {
                LinearProgressIndicator(
                    progress = { if (totalPorts > 0) scannedCount.toFloat() / totalPorts.toFloat() else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "проверено: $scannedCount / $totalPorts портов",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Text(
                text = result,
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

private fun scanPorts(
    scope: CoroutineScope,
    host: String,
    startPort: Int,
    endPort: Int,
    onProgress: (Int) -> Unit,
    onUpdate: (String) -> Unit,
    onStart: () -> Unit,
    onFinish: () -> Unit
) {
    scope.launch(Dispatchers.IO) {
        onStart()
        onUpdate("сканируется $host с $startPort по $endPort...")

        val openPorts = mutableListOf<Int>()
        val jobs = mutableListOf<Job>()
        var scanned = 0

        for (port in startPort..endPort) {
            val job = launch {
                if (isPortOpen(host, port)) {
                    synchronized(openPorts) {
                        openPorts.add(port)
                    }
                }
            }
            jobs.add(job)

            if (jobs.size >= 100) {
                jobs.joinAll()
                jobs.clear()
            }

            scanned++
            withContext(Dispatchers.Main) {
                onProgress(scanned)
            }
        }

        jobs.joinAll()

        withContext(Dispatchers.Main) {
            if (openPorts.isEmpty()) {
                onUpdate("открытых портов не найдено в диапазоне $startPort–$endPort")
            } else {
                val sorted = openPorts.sorted()
                val lines = sorted.map { port ->
                    val service = knownServices[port] ?: "неизвестный сервис"
                    "$port — $service"
                }

                onUpdate(
                    "открыто портов: ${sorted.size}\n\n" +
                            lines.joinToString("\n")
                )
            }
            onFinish()
        }
    }
}

private suspend fun isPortOpen(host: String, port: Int, timeout: Int = 5000): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            Socket().use { socket ->
                socket.soTimeout = timeout
                socket.connect(InetSocketAddress(host, port), timeout)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}