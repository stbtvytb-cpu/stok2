package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductionSheet(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, price: Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Input Bahan Jadi",
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup input bahan jadi")
                }
            }

            ProductionFormContent(
                isSaving = isSaving,
                onConfirm = onConfirm,
            )
        }
    }
}

@Composable
fun ProductionFormContent(
    isSaving: Boolean,
    onConfirm: (name: String, price: Long) -> Unit,
) {
    var targetName by remember { mutableStateOf("") }
    var targetPriceText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = targetName,
            onValueChange = {
                if (it.length <= 100) targetName = it
                validationError = null
            },
            label = { Text("Nama Bahan Jadi *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("production_new_name_input"),
        )

        OutlinedTextField(
            value = targetPriceText,
            onValueChange = { input ->
                targetPriceText = input.filter { it.isDigit() }
                validationError = null
            },
            label = { Text("Harga (Rp)") },
            prefix = { Text("Rp ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("production_new_price_input"),
        )

        if (validationError != null) {
            Text(
                text = validationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Button(
            onClick = {
                val cleanName = targetName.trim()
                val parsedPrice = targetPriceText.ifBlank { "0" }.toLongOrNull()

                validationError = when {
                    cleanName.isEmpty() -> "Nama bahan jadi wajib diisi."
                    parsedPrice == null || parsedPrice !in 0L..100_000_000_000L -> "Harga tidak valid."
                    else -> null
                }

                if (validationError == null) {
                    onConfirm(cleanName, parsedPrice ?: 0L)
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("production_confirm_button"),
        ) {
            Icon(Icons.Filled.Factory, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isSaving) "Menyimpan..." else "Simpan Bahan Jadi",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
