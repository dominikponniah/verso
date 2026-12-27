package io.github.dominikponniah.verso.ui

import io.github.dominikponniah.verso.R
import com.composables.icons.lucide.R as Lucide
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun Label(text: String, style: TextStyle = Type.body, color: Color = LocalPalette.current.label, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, style = style.copy(color = color), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** A grouped list's box. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalPalette.current.group), content = content)
}

@Composable
fun Separator() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(LocalPalette.current.separator))
}

@Composable
fun FieldRow(
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardType,
    last: Boolean,
    onDone: () -> Unit = {},
    secret: Boolean = false,
) {
    val palette = LocalPalette.current
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        textStyle = Type.body.copy(color = palette.label),
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Label(placeholder, color = palette.secondary)
                field()
            }
        },
    )
}

@Composable
fun FilledButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) palette.accent else palette.accent.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 50.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, Type.headline, Color.White)
    }
}

@Composable
fun TextButton(text: String, color: Color = LocalPalette.current.accent, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Label(text, color = color)
    }
}

/** A row with an iPhone's switch. */
@Composable
fun SwitchRow(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val place by animateDpAsState(if (on) 22.dp else 2.dp, label = "switch")
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(text, modifier = Modifier.weight(1f))
        Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(if (on) Color(0xFF34C759) else LocalPalette.current.separator)) {
            Box(Modifier.offset(x = place, y = 2.dp).size(27.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** A sheet's title in the middle and its blue close button. */
@Composable
fun SheetHeader(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp).height(44.dp), contentAlignment = Alignment.Center) {
        Label(title, Type.headline)
        val close = stringResource(R.string.done)
        Box(
            Modifier.align(Alignment.CenterEnd).size(44.dp).clip(CircleShape).background(LocalPalette.current.accent)
                .clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = close },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.drawable.lucide_ic_x, null, 22.dp, Color.White)
        }
    }
}
