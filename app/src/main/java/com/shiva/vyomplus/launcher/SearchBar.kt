package com.shiva.vyomplus.launcher

/* One rounded text field for every search box and folder name, drawn in the current theme. */

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.shiva.vyomplus.ui.*

@Composable
fun SearchBar(
    query: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    search: Boolean = true, autoFocus: Boolean = false, onGo: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    val changed by rememberUpdatedState(onChange)
    val go by rememberUpdatedState(onGo)
    var box by remember { mutableStateOf<EditText?>(null) }
    fun keyboard() {
        val field = box ?: return
        field.requestFocus()
        field.post { field.context.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
    }
    val ink = Vx.Ivory.toArgb()
    val dim = Vx.Dim.toArgb()
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).clickable { keyboard() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The magnifier is a button too: it opens the first match, like the keyboard's search key.
        Box(
            Modifier.size(36.dp).clip(CircleShape).clickable { if (query.isNotBlank() && onGo != null) onGo() else keyboard() },
            contentAlignment = Alignment.Center,
        ) { VIcon(if (search) "search" else "edit", if (query.isEmpty()) Vx.Dim else LocalAccent.current, 22.dp) }
        Spacer(Modifier.width(4.dp))
        AndroidView(
            factory = { context ->
                EditText(context).apply {
                    background = null
                    isSingleLine = true
                    textSize = 15f
                    setPadding(0, 0, 0, 0)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    imeOptions = (if (search) EditorInfo.IME_ACTION_SEARCH else EditorInfo.IME_ACTION_DONE) or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    setText(query)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) { changed(s?.toString().orEmpty()) }
                    })
                    setOnEditorActionListener { view, _, _ ->
                        val then = go
                        if (search && then != null) then()
                        else {
                            view.clearFocus()
                            view.context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
                        }
                        true
                    }
                    box = this
                    if (autoFocus) post { keyboard() }
                }
            },
            modifier = Modifier.weight(1f),
            update = { field ->
                if (field.text.toString() != query) { field.setText(query); field.setSelection(field.text.length) }
                field.hint = hint
                field.setTextColor(ink)
                field.setHintTextColor(dim)
            },
        )
        if (query.isNotEmpty()) Box(
            Modifier.size(34.dp).clip(CircleShape).clickable { onChange("") },
            contentAlignment = Alignment.Center,
        ) { VIcon("close", Vx.Dim, 16.dp) }
    }
}
