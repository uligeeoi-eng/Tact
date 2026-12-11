package com.takt.metronome.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, color: Color = LocalPal.current.tx, size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE
) {
    Text(text, modifier, color = color, fontSize = size, fontWeight = weight, textAlign = align, maxLines = maxLines, lineHeight = size * 1.35f)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp, align: TextAlign? = null) =
    Txt(text, modifier, LocalPal.current.mu, size, align = align)

/** Rounded surface card. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = LocalPal.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(p.sf2, p.sf)))
            .border(1.dp, p.ln, RoundedCornerShape(26.dp))
            .padding(18.dp)
    ) { content() }
}

@Composable
fun H2(text: String) = Txt(text, Modifier.padding(bottom = 6.dp), size = 18.sp, weight = FontWeight.Bold)

/** Expandable card (the "details" element of the original). */
@Composable
fun Details(title: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val p = LocalPal.current
    Card {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Txt(title, Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
            Txt(if (open) "▾" else "▸", color = p.mu, size = 18.sp)
        }
        if (open) { Column(Modifier.padding(top = 8.dp)) { content() } }
    }
}

@Composable
fun TButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, small: Boolean = false, enabled: Boolean = true
) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(17.dp)
    val bg = if (primary) Modifier.background(Brush.verticalGradient(listOf(p.hi, p.ac)), shape)
    else Modifier.background(Brush.verticalGradient(listOf(p.sf2, p.sf)), shape)
    Box(
        modifier
            .heightIn(min = if (small) 38.dp else 50.dp)
            .clip(shape)
            .then(bg)
            .border(1.dp, if (primary) p.ac else p.ln, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 14.dp else 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Txt(text, color = if (primary) p.on else if (enabled) p.tx else p.mu, weight = FontWeight.SemiBold, align = TextAlign.Center, size = if (small) 14.sp else 16.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (on) p.ac else p.sf2, shape)
            .border(1.dp, if (on) p.ac else p.ln, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Txt(text, color = if (on) p.on else p.tx, size = 14.sp, weight = if (on) FontWeight.Bold else FontWeight.Normal) }
}

/** A labelled drop-down. */
@Composable
fun <T> Select(label: String, current: T, options: List<Pair<T, String>>, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Txt(label, color = p.mu, size = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
        Box {
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(p.sf, shape).border(1.dp, p.ln, shape)
                    .clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Txt(options.firstOrNull { it.first == current }?.second ?: "", Modifier.weight(1f), maxLines = 1)
                Txt("▾", color = p.mu)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.sf2)) {
                options.forEach { (v, name) ->
                    DropdownMenuItem(
                        text = { Txt(name, color = if (v == current) p.act else p.tx, weight = if (v == current) FontWeight.Bold else FontWeight.Normal) },
                        onClick = { open = false; onPick(v) }
                    )
                }
            }
        }
    }
}

@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Column(modifier) {
        Txt(label, color = p.mu, size = 13.sp)
        Slider(
            value = value, onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = p.ac, activeTrackColor = p.ac, inactiveTrackColor = p.tr,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent
            )
        )
    }
}

@Composable
fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Txt(text, Modifier.weight(1f).padding(end = 12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = p.on, checkedTrackColor = p.ac, checkedBorderColor = p.ac,
                uncheckedThumbColor = p.mu, uncheckedTrackColor = p.sf, uncheckedBorderColor = p.ln
            )
        )
    }
}

/** Number field: applies valid values immediately, clamps into [min, max] when focus leaves. */
@Composable
fun NumField(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    var text by remember(value) { mutableStateOf(value.toString()) }
    val focus = LocalFocusManager.current
    fun commit() {
        val n = text.toIntOrNull()?.coerceIn(min, max) ?: value
        text = n.toString()
        if (n != value) onChange(n)
    }
    Column(modifier) {
        Txt(label, color = p.mu, size = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
        val shape = RoundedCornerShape(14.dp)
        BasicTextField(
            value = text,
            onValueChange = { raw ->
                val f = raw.filter { it.isDigit() }.take(3)
                text = f
                f.toIntOrNull()?.let { if (it in min..max && it != value) onChange(it) }
            },
            singleLine = true,
            textStyle = TextStyle(color = p.tx, fontSize = 16.sp),
            cursorBrush = SolidColor(p.ac),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(); focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(p.sf, shape).border(1.dp, p.ln, shape)
                .onFocusChanged { if (!it.isFocused) commit() }.padding(horizontal = 14.dp, vertical = 13.dp)
        )
    }
}

@Composable
fun TextInput(value: String, onChange: (String) -> Unit, placeholder: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value, onValueChange = { onChange(it.take(40)) }, singleLine = true,
        textStyle = TextStyle(color = p.tx, fontSize = 16.sp), cursorBrush = SolidColor(p.ac),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.heightIn(min = 50.dp).clip(shape).background(p.sf, shape).border(1.dp, p.ln, shape),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
                if (value.isEmpty()) Txt(placeholder, color = p.mu)
                inner()
            }
        }
    )
}

fun Modifier.noRipple(onClick: () -> Unit): Modifier = this.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)

@Composable
fun RowGap(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) { content() }
}
