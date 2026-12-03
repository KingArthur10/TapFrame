package dev.tapframe.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tapframe.app.AppViewModel
import dev.tapframe.app.TextRaster
import dev.tapframe.protocol.Ink
import dev.tapframe.render.PhotoPipeline
import dev.tapframe.render.TextAlignment
import dev.tapframe.render.TextFont
import dev.tapframe.render.TextItem
import dev.tapframe.render.TextOverlay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PW = PhotoPipeline.PORTRAIT_W.toFloat()
private const val PH = PhotoPipeline.PORTRAIT_H.toFloat()
/** How close (panel pixels) a dragged caption's center gets pulled onto the frame's center lines. */
private const val CENTER_SNAP = 5f

/**
 * Captions: the frame preview with the text drawn exactly as it will be stamped (panel pixels,
 * solid inks). Tap a caption to select it, drag to move (it snaps to the center lines), pinch to
 * resize and twist to rotate (it snaps to every 45°). The controls below edit the selected caption.
 */
@Composable
internal fun TextScreen(vm: AppViewModel) {
    var selectedId by remember { mutableStateOf(vm.texts.lastOrNull()?.id) }
    val selected = vm.texts.firstOrNull { it.id == selectedId }
    var guideX by remember { mutableStateOf(false) }
    var guideY by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(0.95f).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().aspectRatio(CARD_ASPECT, matchHeightConstraintsFirst = true)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(Unit) {
                        val scale = size.width / PW
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val hit = hitTest(vm.texts, down.position.x / scale, down.position.y / scale)
                            if (hit != null) selectedId = hit.id
                            val start = vm.texts.firstOrNull { it.id == selectedId }
                            // Unsnapped values: snapping applies to what's shown, so the caption can be pulled free again.
                            var rawX = start?.x ?: 0f; var rawY = start?.y ?: 0f
                            var rawAngle = start?.angle ?: 0f; var rawSize = start?.size ?: 0f
                            var changed = false
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.none { it.pressed }) break
                                val item = vm.texts.firstOrNull { it.id == selectedId } ?: continue
                                if (event.changes.none { it.positionChanged() }) continue
                                val multi = event.changes.count { it.pressed } > 1
                                // One finger moves only a caption it started on; two fingers work anywhere.
                                if (!multi && hit == null) continue
                                val pan = event.calculatePan()
                                rawX = (rawX + pan.x / scale).coerceIn(0f, PW)
                                rawY = (rawY + pan.y / scale).coerceIn(0f, PH)
                                if (multi) {
                                    rawSize = (rawSize * event.calculateZoom()).coerceIn(TextItem.SIZE)
                                    rawAngle += event.calculateRotation()
                                }
                                val x = TextOverlay.snap(rawX, PW / 2, CENTER_SNAP)
                                val y = TextOverlay.snap(rawY, PH / 2, CENTER_SNAP)
                                guideX = x == PW / 2; guideY = y == PH / 2
                                vm.updateText(item.copy(x = x, y = y, size = rawSize, angle = TextOverlay.snapAngle(rawAngle)))
                                event.changes.forEach { it.consume() }
                                changed = true
                            }
                            guideX = false; guideY = false
                            if (!changed && hit == null) selectedId = null
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val bg = vm.textBackground
                if (bg == null) CircularProgressIndicator(Modifier.size(24.dp)) else Picture(bg, Modifier.fillMaxSize())
                vm.textOverlay?.let { Picture(it, Modifier.fillMaxSize()) }
                Canvas(Modifier.fillMaxSize()) {
                    val s = size.width / PW
                    val guide = Color(0xFF00B0FF)
                    if (guideX) drawLine(guide, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2f)
                    if (guideY) drawLine(guide, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2f)
                    selected?.let { item ->
                        val (w, h) = TextRaster.size(item)
                        val c = Offset(item.x * s, item.y * s)
                        rotate(item.angle, pivot = c) {
                            val pad = 3.dp.toPx()
                            drawRect(
                                guide, topLeft = Offset(c.x - w * s / 2 - pad, c.y - h * s / 2 - pad),
                                size = androidx.compose.ui.geometry.Size(w * s + 2 * pad, h * s + 2 * pad),
                                style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                            )
                        }
                    }
                }
            }
        }
        Text(
            "Tap text to select it, drag to move. Pinch to resize, twist with two fingers to rotate.",
            Modifier.fillMaxWidth().padding(horizontal = 16.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1.05f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { selectedId = vm.addText().id }, Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add text")
                }
                OutlinedButton(onClick = { selected?.let { vm.removeText(it.id); selectedId = vm.texts.lastOrNull()?.id } }, Modifier.weight(1f), enabled = selected != null) {
                    Icon(Icons.Filled.Delete, null); Spacer(Modifier.width(6.dp)); Text("Delete")
                }
            }
            if (selected == null) {
                Text(
                    if (vm.texts.isEmpty()) "Add text to put a caption on the photo." else "Tap a caption on the picture to edit it.",
                    Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                TextControls(selected, vm::updateText)
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = { vm.back() }, Modifier.fillMaxWidth().padding(16.dp)) {
            Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text("Done")
        }
    }
}

@Composable
private fun TextControls(item: TextItem, set: (TextItem) -> Unit) {
    OutlinedTextField(
        value = item.text, onValueChange = { set(item.copy(text = it)) },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Text") }, minLines = 1, maxLines = 4,
    )
    Text("Font", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextFont.entries.forEach { f -> FilterChip(selected = item.font == f, onClick = { set(item.copy(font = f)) }, label = { Text(f.label) }) }
        FilterChip(selected = item.bold, onClick = { set(item.copy(bold = !item.bold)) }, label = { Text("Bold") })
    }
    LabeledSlider("Size", item.size, TextItem.SIZE, "%.0f px") { set(item.copy(size = it.roundToInt().toFloat())) }
    InkRow("Color", item.ink, allowNone = false) { set(item.copy(ink = it!!)) }
    InkRow("Outline", item.outline, allowNone = true) { set(item.copy(outline = it)) }
    if ('\n' in item.text) ChipRow("Lines", TextAlignment.entries.map { it.label to it }, item.align) { set(item.copy(align = it)) }

    Text("Position", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val cx = item.x == PW / 2; val cy = item.y == PH / 2
        FilterChip(selected = cx && cy, onClick = { set(item.copy(x = PW / 2, y = PH / 2)) }, label = { Text("Center") })
        FilterChip(selected = cx, onClick = { set(item.copy(x = PW / 2)) }, label = { Text("Center across") })
        FilterChip(selected = cy, onClick = { set(item.copy(y = PH / 2)) }, label = { Text("Center up-down") })
    }

    Text("Rotation", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (a in listOf(0f, 90f, 180f, -90f)) {
            val label = "${if (a < 0) (a + 360).toInt() else a.toInt()}°"
            FilterChip(selected = item.angle == a, onClick = { set(item.copy(angle = a)) }, label = { Text(label) })
        }
        OutlinedButton(onClick = { set(item.copy(angle = TextOverlay.normalize(nextQuarter(item.angle)))) }) {
            Icon(Icons.Filled.RotateRight, null); Spacer(Modifier.width(4.dp)); Text("90°")
        }
    }
    LabeledSlider("Angle", item.angle, -180f..180f, "%+.0f°") { set(item.copy(angle = TextOverlay.snapAngle(it.roundToInt().toFloat()))) }
}

/** The next multiple of 90° clockwise from [angle]. */
private fun nextQuarter(angle: Float): Float = (Math.floorDiv(angle.roundToInt(), 90) + 1) * 90f

@Composable
private fun InkRow(label: String, selected: Ink?, allowNone: Boolean, onSelect: (Ink?) -> Unit) {
    Text(label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (allowNone) FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("None") })
        Ink.entries.forEach { ink ->
            val ring = if (ink == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF000000 or ink.rgb.toLong()))
                    .border(if (ink == selected) 3.dp else 1.dp, ring, CircleShape)
                    .clickable { onSelect(ink) },
                contentAlignment = Alignment.Center,
            ) {
                if (ink == selected) Icon(Icons.Filled.Check, ink.name, tint = if (ink == Ink.WHITE || ink == Ink.YELLOW) Color.Black else Color.White)
            }
        }
    }
}

/** The topmost caption under (x, y) in panel pixels, with a little slack for small text. */
private fun hitTest(items: List<TextItem>, x: Float, y: Float): TextItem? = items.lastOrNull { item ->
    if (item.text.isBlank()) return@lastOrNull false
    val (w, h) = TextRaster.size(item)
    val rad = Math.toRadians(-item.angle.toDouble())
    val dx = x - item.x; val dy = y - item.y
    val lx = dx * cos(rad) - dy * sin(rad); val ly = dx * sin(rad) + dy * cos(rad)
    val slack = 12f
    abs(lx) <= w / 2 + slack && abs(ly) <= h / 2 + slack
}
