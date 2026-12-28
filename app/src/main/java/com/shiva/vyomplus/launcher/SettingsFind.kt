package com.shiva.vyomplus.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The option picked in the settings search, so its control can show itself. Empty when nothing was searched. */
internal val LocalFind = compositionLocalOf { "" }

/** Outlines a control and scrolls to it when it is the one that was searched for. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Found(label: String, content: @Composable ColumnScope.() -> Unit) {
    val wanted = LocalFind.current
    val hit = wanted.isNotEmpty() && label.length >= 4 && (wanted.contains(label, true) || label.contains(wanted, true))
    val into = remember { BringIntoViewRequester() }
    LaunchedEffect(hit) { if (hit) { delay(320); into.bringIntoView() } }
    val mark = if (!hit) Modifier else Modifier
        .background(LocalAccent.current.copy(alpha = .16f), RoundedCornerShape(14.dp))
        .border(1.5.dp, LocalAccent.current, RoundedCornerShape(14.dp)).padding(10.dp)
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(into).then(mark), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}
