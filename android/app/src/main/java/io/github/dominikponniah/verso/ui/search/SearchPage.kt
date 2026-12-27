package io.github.dominikponniah.verso.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Search
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Segmented
import io.github.dominikponniah.verso.ui.TextButton
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.describe
import io.github.dominikponniah.verso.ui.timeline.GridAnchor
import io.github.dominikponniah.verso.ui.timeline.PhotoGrid

/** Search by what is in the photos or by file name, the results in place under the field. */
@Composable
fun SearchPage(library: Library, search: Search, anchor: GridAnchor, onOpen: (Int) -> Unit) {
    val palette = LocalPalette.current
    val resources = LocalResources.current
    val focus = LocalFocusManager.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val modes = listOf(stringResource(R.string.by_content), stringResource(R.string.by_name))
    // Scrolling the results puts the keyboard away.
    LaunchedEffect(anchor.grid.isScrollInProgress) { if (anchor.grid.isScrollInProgress) focus.clearFocus() }
    Box(Modifier.fillMaxSize().background(palette.background)) {
        PhotoGrid(library, search, anchor, PaddingValues(top = top + 44.dp, bottom = bottom + 90.dp), onOpen) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Label(stringResource(R.string.search), Type.largeTitle, modifier = Modifier.padding(bottom = 10.dp))
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(palette.separator.copy(alpha = 0.16f)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Lucide.drawable.lucide_ic_search, null, 18.dp, palette.secondary)
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        if (search.text.isEmpty()) {
                            Label(stringResource(if (search.byName) R.string.prompt_name else R.string.prompt_content), color = palette.secondary)
                        }
                        BasicTextField(
                            search.text, search::write, Modifier.fillMaxWidth(), singleLine = true,
                            textStyle = Type.body.copy(color = palette.label), cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                            keyboardActions = KeyboardActions(onSearch = {
                                focus.clearFocus()
                                search.again()
                            }),
                        )
                    }
                    if (search.text.isNotEmpty()) {
                        Box(Modifier.clip(CircleShape).clickable { search.write("") }.padding(4.dp)) {
                            Icon(Lucide.drawable.lucide_ic_x, stringResource(R.string.clear), 18.dp, palette.secondary)
                        }
                    }
                }
                if (search.smart) {
                    Box(Modifier.padding(top = 10.dp).fillMaxWidth().clip(CircleShape).background(palette.separator.copy(alpha = 0.14f))) {
                        Segmented(modes, if (search.byName) 1 else 0, Modifier.fillMaxWidth()) { search.choose(it == 1) }
                    }
                }
                val note = when {
                    search.failure != null -> resources.describe(search.failure!!)
                    search.searching && search.count == 0 -> stringResource(R.string.searching)
                    search.searched && search.count == 0 -> stringResource(R.string.nothing_found)
                    else -> null
                }
                note?.let {
                    Label(it, color = if (search.failure != null) palette.destructive else palette.secondary, modifier = Modifier.padding(top = 20.dp))
                }
                if (search.failure != null) TextButton(stringResource(R.string.retry)) { search.again() }
            }
        }
    }
}
