package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.BillingCalculator
import com.example.domain.InvoicePdfGenerator
import com.example.domain.WhatsAppShareHelper
import com.example.model.Invoice
import com.example.model.ShopSettings
import com.example.ui.theme.EmeraldPaid
import com.example.ui.theme.ShopMaroon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InvoiceDetailDialog(
    invoice: Invoice,
    settings: ShopSettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var manualWhatsAppNumber by remember(invoice.id) { mutableStateOf(invoice.customerMobile) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.shop_logo),
                            contentDescription = "Shop Logo",
                            modifier = Modifier.size(40.dp).clip(CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                settings.shopNameEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = ShopMaroon
                            )
                            Text(
                                invoice.invoiceNumber,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close invoice preview")
                    }
                }

                HorizontalDivider()

                val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                    .format(Date(invoice.createdAtMillis))
                Text("Date: $dateStr", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Customer: ${invoice.customerName} (${invoice.priceTier})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        invoice.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayName(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${BillingCalculator.formatQuantity(item.quantity, item.unit, settings.weightPrecision)} × ${BillingCalculator.formatInr(item.rate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.weightBreakdown.isNotBlank()) {
                                        Text(
                                            item.weightBreakdown,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    BillingCalculator.formatInr(item.lineTotal),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (invoice.gstInvoice) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Taxable Value", style = MaterialTheme.typography.bodySmall)
                        Text(BillingCalculator.formatInr(invoice.taxableValue), style = MaterialTheme.typography.bodySmall)
                    }
                    if (invoice.interstate) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("IGST", style = MaterialTheme.typography.bodySmall)
                            Text(BillingCalculator.formatInr(invoice.igstTotal), style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("CGST + SGST", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${BillingCalculator.formatInr(invoice.cgstTotal)} + ${BillingCalculator.formatInr(invoice.sgstTotal)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Grand Total", style = MaterialTheme.typography.titleMedium)
                    Text(
                        BillingCalculator.formatInr(invoice.grandTotal),
                        style = MaterialTheme.typography.titleLarge,
                        color = ShopMaroon
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid (${invoice.paymentMethod})", style = MaterialTheme.typography.bodyMedium, color = EmeraldPaid)
                    Text(BillingCalculator.formatInr(invoice.paidAmount), style = MaterialTheme.typography.bodyMedium, color = EmeraldPaid)
                }
                if (invoice.balanceAmount > 0.0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance / Udari", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        Text(
                            BillingCalculator.formatInr(invoice.balanceAmount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedTextField(
                    value = manualWhatsAppNumber,
                    onValueChange = { manualWhatsAppNumber = it },
                    label = { Text("Customer WhatsApp Number (optional)") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!feedbackMsg.isNullOrBlank()) {
                    Text(feedbackMsg!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val pdfFile = InvoicePdfGenerator.generateInvoicePdf(context, invoice, settings)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure { feedbackMsg = "PDF saved: ${pdfFile.name}" }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            val pdfFile = InvoicePdfGenerator.generateInvoicePdf(context, invoice, settings)
                            val msg = WhatsAppShareHelper.buildInvoiceMessage(invoice, settings)
                            WhatsAppShareHelper.sharePdfFile(context, pdfFile, msg)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share PDF")
                    }
                }

                Button(
                    onClick = {
                        val msg = WhatsAppShareHelper.buildInvoiceMessage(invoice, settings)
                        WhatsAppShareHelper.openWhatsAppChatWithText(context, manualWhatsAppNumber, msg)
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("whatsapp_share_button")
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send WhatsApp Bill Summary")
                }
            }
        }
    }
}
