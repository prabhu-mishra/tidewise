package tidewise.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The height of a box for text, and of a button beside it. */
val FIELD = 48.dp

/** A box for text. Its [name] stands above it and [help] below. With a [tall] height it takes many lines. */
@Composable
fun Field(
    text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, name: String? = null, hint: String = "", help: String? = null,
    wrong: Boolean = false, tall: Dp? = null, onDone: (() -> Unit)? = null, inner: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
    val colors = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.bodySmall
    val shape = if (tall == null) MaterialTheme.shapes.control else MaterialTheme.shapes.medium
    // Not from the interactions: those miss a box that has the focus from the start.
    var focused by remember { mutableStateOf(false) }
    val mark = if (wrong) colors.error else colors.primary
    if (name != null) Text(name, Modifier.padding(start = 4.dp).clearAndSetSemantics { }, style = small, color = colors.onSurfaceVariant)
    BasicTextField(
        text, onChange, singleLine = tall == null, cursorBrush = SolidColor(LocalSea.current.link),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = if (onDone == null) KeyboardOptions.Default else KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = inner.onFocusChanged { focused = it.isFocused }.fillMaxWidth().semantics { if (name != null) contentDescription = name; if (wrong) error(help.orEmpty()) },
        decorationBox = { typing ->
            Box(
                Modifier.fillMaxWidth().height(tall ?: FIELD).material(Part.FIELD, shape)
                    .then(if (focused || wrong) Modifier.border(2.dp, mark, shape) else Modifier)
                    .padding(horizontal = 18.dp, vertical = if (tall == null) 0.dp else 14.dp),
                if (tall == null) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (text.isEmpty()) Text(hint, color = colors.onSurfaceVariant, maxLines = if (tall == null) 1 else 3, overflow = TextOverflow.Ellipsis)
                typing()
            }
        },
    )
    if (help != null) Text(help, Modifier.padding(start = 4.dp), style = small, color = if (wrong) colors.error else colors.onSurfaceVariant)
}
