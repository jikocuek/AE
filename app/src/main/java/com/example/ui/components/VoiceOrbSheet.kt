package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.voice.VoiceListeningState
import com.example.ui.theme.LocalAetherColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun VoiceStudioOverlay(
    voiceState: VoiceListeningState,
    voiceLanguageTag: String,
    handsFreeSend: Boolean,
    onToggleHandsFree: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onStopAndSend: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = voiceState is VoiceListeningState.Listening
    val partialText = (voiceState as? VoiceListeningState.Listening)?.partialText.orEmpty()
    val rms = (voiceState as? VoiceListeningState.Listening)?.rmsNormalized ?: 0.15f
    val aetherColors = LocalAetherColors.current

    AnimatedVisibility(
        visible = isListening,
        enter = fadeIn(tween(180)) + slideInVertically(spring()) { it / 3 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 3 },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, aetherColors.hairline),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.voice_listening_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = voiceLanguageTag == "id-ID",
                            onClick = { onSelectLanguage("id-ID") },
                            label = { Text("ID", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("voice_lang_id_chip")
                        )
                        FilterChip(
                            selected = voiceLanguageTag == "en-US",
                            onClick = { onSelectLanguage("en-US") },
                            label = { Text("EN", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("voice_lang_en_chip")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AcousticWaveformBars(
                    rmsNormalized = rms,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = partialText.ifBlank { "Ucapkan perintah atau pertanyaan Anda…" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (partialText.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.voice_hands_free_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = handsFreeSend,
                        onCheckedChange = onToggleHandsFree,
                        modifier = Modifier.testTag("voice_hands_free_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, aetherColors.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("voice_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_cancel))
                    }

                    Button(
                        onClick = onStopAndSend,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("voice_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_tap_to_send))
                    }
                }
            }
        }
    }
}

@Composable
private fun AcousticWaveformBars(
    rmsNormalized: Float,
    modifier: Modifier = Modifier
) {
    val smoothRms by animateFloatAsState(
        targetValue = rmsNormalized,
        animationSpec = tween(durationMillis = 80),
        label = "rms_smooth"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier) {
        val barCount = 24
        val totalWidth = size.width
        val maxHeight = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.48f).coerceAtLeast(3.dp.toPx())

        for (i in 0 until barCount) {
            val centerFactor = 1f - (kotlin.math.abs(i - barCount / 2f) / (barCount / 2f)) * 0.55f
            val wave = ((sin(phase + i * 0.45f) + 1f) * 0.5f)
            val amplitude = (0.18f + smoothRms * 0.82f * (0.4f + 0.6f * wave)) * centerFactor
            val barHeight = (maxHeight * amplitude).coerceIn(6.dp.toPx(), maxHeight)
            val left = i * slotWidth + (slotWidth - barWidth) / 2f
            val top = (maxHeight - barHeight) / 2f
            val color = if (i % 3 == 0) secondaryColor else primaryColor

            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
