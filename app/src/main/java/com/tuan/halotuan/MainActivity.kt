package com.tuan.halotuan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    LayarSapa()
                }
            }
        }
    }
}

@Composable
fun LayarSapa() {
    var nama by remember { mutableStateOf("") }
    var sapaan by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        OutlinedTextField(
            value = nama,
            onValueChange = { nama = it },
            label = { Text("Nama") },
            singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { sapaan = "Halo, $nama!" }) { Text("Sapa") }
        Spacer(Modifier.height(16.dp))
        Text(sapaan, style = MaterialTheme.typography.headlineMedium)
    }
}
