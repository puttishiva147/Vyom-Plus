package com.shiva.vyomplus.launcher

/* One rounded text field for every search box and folder name, drawn in the current theme. */

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*

@Composable
fun SearchBar(
    query: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    search: Boolean = true, onGo: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    val focus = LocalFocusManager.current
    BasicTextField(
        query, onChange,
        modifier.fillMaxWidth(), singleLine = true,
        textStyle = TextStyle(color = Vx.Ivory, fontFamily = Vx.font, fontSize = 14.sp),
        cursorBrush = SolidColor(LocalAccent.current),
        keyboardOptions = KeyboardOptions(imeAction = if (search) ImeAction.Search else ImeAction.Done),
        keyboardActions = KeyboardActions(
            onSearch = { if (onGo != null) onGo() else focus.clearFocus() },
            onDone = { focus.clearFocus() },
        ),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VIcon(if (search) "search" else "edit", Vx.Dim, 20.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Mono(hint, Vx.Dim, 13, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) Box(
                    Modifier.size(34.dp).clip(CircleShape).clickable { onChange("") },
                    contentAlignment = Alignment.Center,
                ) { VIcon("close", Vx.Dim, 16.dp) }
            }
        },
    )
}
