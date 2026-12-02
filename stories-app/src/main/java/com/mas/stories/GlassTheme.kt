package com.mas.stories

// Glass theme kit copied from the MAS STORE app (Ui.kt) so this app looks and feels the same.
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalDark = compositionLocalOf { true }

@Composable fun accent(): Color = if (LocalDark.current) Color(0xFF5CD6FF) else Color(0xFF2F63F5)
@Composable fun bgColor(): Color = if (LocalDark.current) Color.Black else Color.White
@Composable fun textColor(): Color = if (LocalDark.current) Color(0xFFF2F6FF) else Color(0xFF0E1426)
@Composable fun subColor(): Color = if (LocalDark.current) Color(0xFF9FB0D8).copy(alpha = 0.92f) else Color(0xFF0E1426).copy(alpha = 0.58f)
@Composable fun hairline(): Color = if (LocalDark.current) Color(0xFF8FB4FF).copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.07f)

val Grad = Brush.horizontalGradient(listOf(Color(0xFF22C7EA), Color(0xFF4F8CFF), Color(0xFF9B6BFF)))
val Good = Color(0xFF4ADE80)
val Bad = Color(0xFFFF6B6B)
val Warn = Color(0xFFFFB84D)

/** Press feedback: springy scale-down, no ripple. (from the store) */
fun Modifier.pressScale(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    this.graphicsLayer { scaleX = s; scaleY = s }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

object RevealClock { @Volatile var t = System.currentTimeMillis() }

/** Fade + rise entrance, staggered by index. (from the store) */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val fresh = System.currentTimeMillis() - RevealClock.t < 1200
    val a = remember { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            kotlinx.coroutines.delay((index.coerceAtMost(4) * 18).toLong())
            a.animateTo(1f, tween(170))
        }
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 28f }) { content() }
}

/** Frosted glass surface. (from the store) */
@Composable
fun Modifier.glass(radius: Int = 20, strong: Boolean = false): Modifier = glassShape(RoundedCornerShape(radius.dp), strong)

@Composable
fun Modifier.glassShape(shape: Shape, strong: Boolean = false): Modifier {
    val dark = LocalDark.current
    val fill = if (dark) Brush.linearGradient(
        listOf(
            Color(0xFFBFD2FF).copy(alpha = if (strong) 0.20f else 0.14f),
            Color(0xFF7C8CFF).copy(alpha = if (strong) 0.09f else 0.05f),
            Color(0xFF5CD6FF).copy(alpha = 0.07f),
        )
    ) else Brush.linearGradient(
        listOf(Color(0xFFF4F6FA).copy(alpha = if (strong) 0.98f else 0.92f), Color(0xFFEAEEF5).copy(alpha = if (strong) 0.95f else 0.80f))
    )
    val stroke = Brush.linearGradient(
        if (dark) listOf(Color.White.copy(alpha = 0.55f), Color(0xFF5CD6FF).copy(alpha = 0.14f), Color(0xFF9B6BFF).copy(alpha = 0.34f))
        else listOf(Color(0xFFD5DAE4), Color(0xFFE6E9F0), Color(0xFFD0D6E2))
    )
    return this.clip(shape).background(fill).drawWithContent {
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.35f), Color.Transparent),
                startY = 0f, endY = size.height * 0.42f
            )
        )
        drawContent()
    }.border(BorderStroke(1.dp, stroke), shape)
}

/** Gradient primary button, same feel as the store's download button. */
@Composable
fun GButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) Grad else Brush.horizontalGradient(listOf(subColor().copy(alpha = 0.25f), subColor().copy(alpha = 0.25f))))
            .pressScale { if (enabled) onClick() }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

/** Small secondary glass button. */
@Composable
fun GChip(label: String, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val c = if (color == Color.Unspecified) accent() else color
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.16f))
            .border(0.8.dp, c.copy(alpha = 0.55f), RoundedCornerShape(50))
            .pressScale(onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) { Text(label, color = c, fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
}

/** Status pill. */
@Composable
fun Pill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/** Section header with a small icon. */
@Composable
fun SectionTitle(icon: String, title: String, sub: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        Text(icon, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = textColor(), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            if (sub != null) Text(sub, color = subColor(), fontSize = 12.sp)
        }
    }
}

/** Glass text field matching the store's surfaces. */
@Composable
fun GField(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false, num: Boolean = false) {
    val dark = LocalDark.current
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
            .border(0.8.dp, hairline(), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        if (value.isEmpty()) Text(hint, color = subColor(), fontSize = 14.sp)
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = TextStyle(color = textColor(), fontSize = 14.sp),
            cursorBrush = SolidColor(accent()), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = if (num) KeyboardType.Number else KeyboardType.Text),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None
        )
    }
}

/** Bottom dock, same pill style as the store. */
@Composable
fun DockBar(items: List<Pair<String, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 56.dp, end = 56.dp, top = 2.dp, bottom = 8.dp)
            .glass(18, strong = true).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val sel = selected == i
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .pressScale { onSelect(i) }.padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(icon, fontSize = 12.sp)
                if (sel) {
                    Spacer(Modifier.width(4.dp))
                    Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

/** Big stat card for dashboards. */
@Composable
fun StatCard(icon: String, value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.glass(18).padding(16.dp)) {
        Text(icon, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(value, color = accent(), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = subColor(), fontSize = 12.sp)
    }
}

/** Page header in the store's typography. */
@Composable
fun PageHeader(kicker: String, title: String, sub: String) {
    Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
        Text(kicker, color = accent(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Text(title, color = textColor(), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(sub, color = subColor(), fontSize = 13.sp)
    }
}
