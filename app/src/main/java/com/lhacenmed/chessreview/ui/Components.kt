package com.lhacenmed.chessreview.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A raised group of related things, with an optional title. */
@Composable
fun Section(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().border(1.dp, Hairline, RoundedCornerShape(16.dp)),
    ) {
        Column(Modifier.padding(20.dp)) {
            if (title != null) {
                Text(title, fontSize = 15.sp, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Column(Modifier.padding(top = 8.dp), content = content)
            } else {
                content()
            }
        }
    }
}

/** A label with a choice of a few options beside it, or under it where the screen is too narrow for both. */
@Composable
fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, enabled: Boolean = true) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val buttons = (options.size * 80).dp
        if (maxWidth - buttons >= 120.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Options(options, selected, onSelect, enabled, Modifier.width(buttons))
            }
        } else {
            Column {
                Text(label, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                Options(options, selected, onSelect, enabled, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun <T> Options(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, enabled: Boolean, modifier: Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, (value, name) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
                label = { Text(name, fontSize = 13.sp) },
            )
        }
    }
}
