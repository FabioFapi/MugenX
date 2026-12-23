package com.rix.mugenx.feature.settings.ui

import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

/**
 * A full color picker for the theme color: a saturation/brightness panel for the chosen hue, a
 * hue bar, and the hex code, all kept in sync (dragging updates the code, a valid code moves the
 * panel). Touch, mouse, D-pad and arrow keys all work. [onConfirm] gets the opaque ARGB.
 */
@Composable
internal fun ColorPickerDialog(
    initial: Color,
    onDismiss: () -> Unit,
    onConfirm: (argb: Long) -> Unit,
) {
    var hsv by remember { mutableStateOf(Hsv.of(initial)) }
    var hexText by remember { mutableStateOf(initial.toHex()) }
    val color = hsv.toColor()

    fun fromPicker(next: Hsv) {
        hsv = next
        hexText = next.toColor().toHex()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.color_picker_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                val shadeLabel = stringResource(Res.string.color_picker_shade)
                SaturationValuePanel(
                    hsv = hsv,
                    onChange = ::fromPicker,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.6f).semantics { contentDescription = shadeLabel },
                )
                val hueLabel = stringResource(Res.string.color_picker_hue)
                HueBar(
                    hsv = hsv,
                    onChange = ::fromPicker,
                    modifier = Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = hueLabel },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { typed ->
                            val digits = typed.uppercase().filter { it in HEX_DIGITS }.take(6)
                            hexText = digits
                            parseHexColor(digits)?.let { parsed ->
                                val next = Hsv.of(parsed)
                                hsv = if (next.saturation == 0f || next.value == 0f) next.copy(hue = hsv.hue) else next
                            }
                        },
                        label = { Text(stringResource(Res.string.color_picker_hex)) },
                        prefix = { Text("#") },
                        isError = parseHexColor(hexText) == null,
                        supportingText = if (parseHexColor(hexText) == null) {
                            { Text(stringResource(Res.string.color_picker_hex_invalid)) }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                        ),
                        modifier = Modifier.weight(1f).tvTextInput(),
                    )
                    ColorSwatch(initial, stringResource(Res.string.color_picker_current))
                    ColorSwatch(color, stringResource(Res.string.color_picker_new))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(color.toArgb().toLong() and 0xFFFFFFFFL or 0xFF000000L) }) {
                Text(stringResource(Res.string.color_picker_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun ColorSwatch(color: Color, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun SaturationValuePanel(hsv: Hsv, onChange: (Hsv) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(hsv)
    val change by rememberUpdatedState(onChange)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    fun pick(position: Offset, size: IntSize) {
        val s = (position.x / size.width).coerceIn(0f, 1f)
        val v = 1f - (position.y / size.height).coerceIn(0f, 1f)
        change(current.copy(saturation = s, value = v))
    }

    Box(
        modifier = modifier
            .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(3.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hsv.hue, 1f, 1f))))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val c = current
                val next = when (event.key) {
                    Key.DirectionLeft -> c.copy(saturation = c.saturation - KEY_STEP)
                    Key.DirectionRight -> c.copy(saturation = c.saturation + KEY_STEP)
                    Key.DirectionUp -> c.copy(value = c.value + KEY_STEP)
                    Key.DirectionDown -> c.copy(value = c.value - KEY_STEP)
                    else -> return@onKeyEvent false
                }
                change(next.copy(saturation = next.saturation.coerceIn(0f, 1f), value = next.value.coerceIn(0f, 1f)))
                true
            }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pick(down.position, size)
                    drag(down.id) { moved ->
                        moved.consume()
                        pick(moved.position, size)
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(hsv.saturation * size.width, (1f - hsv.value) * size.height)
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = 11.dp.toPx(), center = center, style = Stroke(1.5.dp.toPx()))
            drawCircle(Color.White, radius = 9.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
        }
    }
}

@Composable
private fun HueBar(hsv: Hsv, onChange: (Hsv) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(hsv)
    val change by rememberUpdatedState(onChange)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val spectrum = remember { (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) } }

    fun pick(x: Float, width: Int) {
        change(current.copy(hue = (x / width).coerceIn(0f, 1f) * 360f))
    }

    Box(
        modifier = modifier
            .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(3.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(spectrum))
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val delta = when (event.key) {
                    Key.DirectionLeft -> -HUE_KEY_STEP
                    Key.DirectionRight -> HUE_KEY_STEP
                    else -> return@onKeyEvent false
                }
                change(current.copy(hue = (current.hue + delta).coerceIn(0f, 360f)))
                true
            }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pick(down.position.x, size.width)
                    drag(down.id) { moved ->
                        moved.consume()
                        pick(moved.position.x, size.width)
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val x = (hsv.hue / 360f * size.width).coerceIn(0f, size.width)
            val center = Offset(x, size.height / 2)
            val radius = size.height / 2 - 1.dp.toPx()
            drawCircle(Color.hsv(hsv.hue, 1f, 1f), radius = radius, center = center)
            drawCircle(Color.White, radius = radius, center = center, style = Stroke(3.dp.toPx()))
        }
    }
}

internal data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    fun toColor(): Color = Color.hsv(hue.coerceIn(0f, 360f) % 360f, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))

    companion object {
        fun of(color: Color): Hsv {
            val r = color.red
            val g = color.green
            val b = color.blue
            val maxC = max(r, max(g, b))
            val delta = maxC - min(r, min(g, b))
            val hue = when {
                delta == 0f -> 0f
                maxC == r -> 60f * (((g - b) / delta) % 6f)
                maxC == g -> 60f * ((b - r) / delta + 2f)
                else -> 60f * ((r - g) / delta + 4f)
            }.let { if (it < 0f) it + 360f else it }
            return Hsv(hue, if (maxC == 0f) 0f else delta / maxC, maxC)
        }
    }
}

internal fun Color.toHex(): String = (toArgb() and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

internal fun parseHexColor(text: String): Color? {
    val digits = text.trim().removePrefix("#")
    if (digits.any { it.uppercaseChar() !in HEX_DIGITS }) return null
    val full = when (digits.length) {
        3 -> digits.map { "$it$it" }.joinToString("")
        6 -> digits
        else -> return null
    }
    val rgb = full.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or rgb)
}

private const val HEX_DIGITS = "0123456789ABCDEF"
private const val KEY_STEP = 0.02f
private const val HUE_KEY_STEP = 3f
