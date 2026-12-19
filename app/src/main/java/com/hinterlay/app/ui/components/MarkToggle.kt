package com.hinterlay.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hinterlay.app.billing.BillingManager
import com.hinterlay.app.render.ExportMark
import com.hinterlay.app.ui.findActivity

/**
 * The "Made with Hinterlay" switch, shared by the photo and video export sheets and More. Returns whether the
 * mark is on and what to call when the switch is flipped. Turning it off before the person has paid opens
 * [RemoveMarkDialog] and leaves the mark on; once a purchase goes through the mark turns off by itself.
 */
@Composable
fun rememberMarkToggle(): Pair<Boolean, (Boolean) -> Unit> {
    val context = LocalContext.current
    val paid by ExportMark.paid(context).collectAsState()
    var mark by remember { mutableStateOf(ExportMark.isOn(context)) }
    var asking by remember { mutableStateOf(false) }
    // Paid from the dialog: do what they asked for.
    LaunchedEffect(paid) {
        if (paid == true && asking) { asking = false; mark = false; ExportMark.setOn(context, false) }
    }
    if (asking) RemoveMarkDialog(onDismiss = { asking = false })
    return mark to { on ->
        if (!on && paid != true) {
            asking = true
            com.hinterlay.app.cloud.Track.event("export_mark_pay_asked")
        } else { mark = on; ExportMark.setOn(context, on) }
    }
}

/** Asks for one payment (any tip, or the lifetime pack) to remove the corner mark for good. */
@Composable
fun RemoveMarkDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val products by BillingManager.products.collectAsState()
    val message by BillingManager.message.collectAsState()
    LaunchedEffect(message) {
        message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); BillingManager.messageShown() }
    }
    fun price(id: String, fallback: String) = products[id]?.oneTimePurchaseOfferDetails?.formattedPrice ?: fallback
    fun buy(id: String) { context.findActivity()?.let { BillingManager.buy(it, id) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove the mark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "The small \"Made with Hinterlay\" mark keeps the app free. Support Hinterlay once, with any amount, and you can turn it off for good.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TonalButton("Coffee · ${price(BillingManager.TIP_SMALL, "$1")}", { buy(BillingManager.TIP_SMALL) }, Modifier.fillMaxWidth())
                TonalButton("Lunch · ${price(BillingManager.TIP_MEDIUM, "$5")}", { buy(BillingManager.TIP_MEDIUM) }, Modifier.fillMaxWidth())
                TonalButton("Big thank you · ${price(BillingManager.TIP_LARGE, "$20")}", { buy(BillingManager.TIP_LARGE) }, Modifier.fillMaxWidth())
                PrimaryButton("No mark, no ads, for life · ${price(BillingManager.LIFETIME, "$100")}", { buy(BillingManager.LIFETIME) }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { SubtleButton("Keep the mark", onDismiss) },
    )
}
