package com.voiceludo.app.billing

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// "Purchases & Bills" screen: Play Store se packs kharido aur apne bills (receipts) dekho.
@Composable
fun PlayBillingScreen(navController: NavController) {
    val context = LocalContext.current
    val activity = context as? Activity
    LaunchedEffect(Unit) {
        PlayBillingManager.start(context)
        BackendClient.billingReceipts()
    }
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2B1B5A), Color(0xFF14103A))))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "\u2039", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { navController.popBackStack() }.padding(end = 10.dp)
            )
            Text("Purchases & Bills", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(12.dp))
        PlayBillingManager.notice?.let {
            Text(it, color = Color(0xFFFFD84A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }

        Text("Packs", color = Color(0xFFE0D6FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        PlayBillingManager.packs.forEach { p ->
            PackRow(p, enabled = activity != null && !PlayBillingManager.busy && p.available) {
                if (activity != null) PlayBillingManager.buy(activity, p.productId)
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(12.dp))
        Text("Bills", color = Color(0xFFE0D6FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        val receipts = PlayBillingManager.receipts
        LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (receipts.isEmpty()) {
                item { Text("Abhi koi bill nahi", color = Color(0xFFB8B8D8), fontSize = 13.sp) }
            } else {
                items(receipts) { ReceiptRow(it) }
            }
        }
    }
}

@Composable
private fun PackRow(p: PlayBillingManager.PackView, enabled: Boolean, onBuy: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))
            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
            Text(if (p.available) p.price else "Play Store par available nahi", color = Color(0xFFB8B8D8), fontSize = 12.sp)
        }
        Box(
            Modifier.clip(RoundedCornerShape(20.dp))
                .background(if (enabled) Color(0xFFFFC107) else Color(0x33FFFFFF))
                .clickable(enabled = enabled) { onBuy() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Buy", color = if (enabled) Color.Black else Color(0x99FFFFFF), fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun ReceiptRow(r: ServerMessage.BillingReceipt) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.label.ifBlank { r.productId }, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${r.currency} ${"%.2f".format(r.price)}", color = Color(0xFFFFC107), fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(4.dp))
        Text("${r.status} · ${r.time}", color = Color(0xFFB8B8D8), fontSize = 12.sp)
        Text("Order: ${r.orderId}", color = Color(0xFF8F8FB0), fontSize = 11.sp)
    }
}
