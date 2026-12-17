package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLockMode
import com.example.ui.theme.TellmeDarkBg
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeDarkSoftMint
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeThemeColors

@Composable
fun AppLockGateScreen(
    mode: AppLockMode,
    errorMessage: String?,
    onClearError: () -> Unit,
    onVerifySecret: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Consume hardware Back press while locked so user cannot bypass lock screen
    BackHandler(enabled = true) {}

    var pinDigits by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val bgBrush = if (TellmeThemeColors.isDark) {
        Brush.verticalGradient(listOf(TellmeDarkBg, TellmeDarkSoftMint, TellmeDarkBg))
    } else {
        Brush.verticalGradient(listOf(TellmeDarkGreen, Color(0xFF065F46), TellmeDarkBg))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
            .testTag("app_lock_gate_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = TellmeSendGreen.copy(alpha = 0.22f),
                modifier = Modifier
                    .size(72.dp)
                    .border(1.5.dp, TellmeGlassHighlight, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Kunci Aplikasi",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Tellme Terkunci",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (mode == AppLockMode.PIN_6) {
                    "Masukkan PIN 6 digit Anda untuk membuka aplikasi"
                } else {
                    "Masukkan Password Anda untuk membuka aplikasi"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFA7F3D0),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (mode == AppLockMode.PIN_6) {
                // 6-dot PIN indicators
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(6) { idx ->
                        val filled = idx < pinDigits.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) TellmeSendGreen else Color.White.copy(alpha = 0.18f)
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (filled) Color.White else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFFCA5A5),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(26.dp))

                // Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { key ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, TellmeGlassHighlight, CircleShape)
                                        .clickable {
                                            onClearError()
                                            when (key) {
                                                "C" -> pinDigits = ""
                                                "DEL" -> if (pinDigits.isNotEmpty()) {
                                                    pinDigits = pinDigits.dropLast(1)
                                                }
                                                else -> if (pinDigits.length < 6) {
                                                    val next = pinDigits + key
                                                    pinDigits = next
                                                    if (next.length == 6) {
                                                        onVerifySecret(next)
                                                        pinDigits = ""
                                                    }
                                                }
                                            }
                                        }
                                        .testTag("applock_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (key == "DEL") {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                contentDescription = "Hapus",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = if (key == "C") 18.sp else 24.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                onClearError()
                                passwordInput = it
                            },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = "Tampilkan password"
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (passwordInput.isNotEmpty()) {
                                        onVerifySecret(passwordInput)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("applock_password_input")
                        )

                        if (!errorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeErrorRed
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = { onVerifySecret(passwordInput) },
                            enabled = passwordInput.isNotEmpty(),
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("applock_unlock_button")
                        ) {
                            Text("Buka Kunci", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockSetupDialog(
    initialMode: AppLockMode,
    onDismiss: () -> Unit,
    onConfirmSave: (AppLockMode, String) -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var secret by remember { mutableStateOf("") }
    var confirmSecret by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Atur Kunci Aplikasi",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == AppLockMode.PIN_6,
                        onClick = {
                            mode = AppLockMode.PIN_6
                            secret = ""
                            confirmSecret = ""
                            validationError = null
                        },
                        label = { Text("PIN 6 Digit") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TellmeSoftMintBg,
                            selectedLabelColor = TellmeDarkGreen
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = mode == AppLockMode.PASSWORD,
                        onClick = {
                            mode = AppLockMode.PASSWORD
                            secret = ""
                            confirmSecret = ""
                            validationError = null
                        },
                        label = { Text("Password") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TellmeSoftMintBg,
                            selectedLabelColor = TellmeDarkGreen
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = secret,
                    onValueChange = { input ->
                        validationError = null
                        secret = if (mode == AppLockMode.PIN_6) {
                            input.filter { it.isDigit() }.take(6)
                        } else {
                            input
                        }
                    },
                    label = {
                        Text(if (mode == AppLockMode.PIN_6) "PIN Baru (6 angka)" else "Password Baru (min. 4 karakter)")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (mode == AppLockMode.PIN_6) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("applock_setup_secret_input")
                )

                OutlinedTextField(
                    value = confirmSecret,
                    onValueChange = { input ->
                        validationError = null
                        confirmSecret = if (mode == AppLockMode.PIN_6) {
                            input.filter { it.isDigit() }.take(6)
                        } else {
                            input
                        }
                    },
                    label = {
                        Text(if (mode == AppLockMode.PIN_6) "Konfirmasi PIN" else "Konfirmasi Password")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (mode == AppLockMode.PIN_6) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("applock_setup_confirm_input")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeErrorRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = when {
                        mode == AppLockMode.PIN_6 && (secret.length != 6 || !secret.all { it.isDigit() }) ->
                            "PIN harus tepat 6 digit angka"
                        mode == AppLockMode.PASSWORD && secret.length < 4 ->
                            "Password minimal 4 karakter"
                        secret != confirmSecret ->
                            "Konfirmasi tidak cocok"
                        else -> null
                    }
                    if (err != null) {
                        validationError = err
                    } else {
                        onConfirmSave(mode, secret)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                modifier = Modifier.testTag("applock_setup_save_button")
            ) {
                Text("Simpan", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
