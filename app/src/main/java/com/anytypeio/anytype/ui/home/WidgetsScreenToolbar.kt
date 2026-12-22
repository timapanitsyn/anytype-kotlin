package com.anytypeio.anytype.ui.home


import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_ui.common.DefaultPreviews
import com.anytypeio.anytype.core_ui.widgets.CircularFabButton
import com.anytypeio.anytype.core_ui.views.BodyRegular
import com.anytypeio.anytype.localization.R as Loc

@Composable
fun HomeScreenToolbar(
    modifier: Modifier = Modifier,
    onBackButtonClicked: () -> Unit,
    onSpaceSettingsClicked: () -> Unit,
    onReorderSectionsClicked: () -> Unit = {},
    onManageSectionsClicked: () -> Unit = {},
    onReorderDone: () -> Unit = {},
    isReordering: Boolean = false,
    buttonSize: Dp = dimensionResource(com.anytypeio.anytype.core_ui.R.dimen.nav_fab_button_size),
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CircularFabButton(
            iconRes = R.drawable.ic_default_top_back,
            onClick = onBackButtonClicked,
            contentDescription = stringResource(R.string.content_desc_back_button),
            size = buttonSize,
            showBorder = false,
            elevation = 2.dp,
            iconSize = 24.dp,
            backgroundColor = colorResource(id = R.color.background_secondary),
        )
        if (isReordering) {
            TextButton(
                onClick = onReorderDone,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = colorResource(R.color.background_secondary),
                    contentColor = colorResource(R.color.text_primary)
                )
            ) {
                Text(text = stringResource(Loc.string.done), style = BodyRegular)
            }
        } else {
            var expanded by remember { mutableStateOf(false) }
            Box {
                CircularFabButton(
                    iconRes = R.drawable.ic_space_list_dots,
                    onClick = { expanded = true },
                    contentDescription = stringResource(R.string.space_settings),
                    size = buttonSize,
                    showBorder = false,
                    elevation = 2.dp,
                    iconSize = 24.dp,
                    backgroundColor = colorResource(id = R.color.background_secondary),
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = colorResource(R.color.background_secondary),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    DropdownMenuItem(text = { ToolbarMenuLabel(Loc.string.space_settings) }, onClick = {
                        expanded = false
                        onSpaceSettingsClicked()
                    })
                    DropdownMenuItem(text = { ToolbarMenuLabel(Loc.string.reorder_sections_title) }, onClick = {
                        expanded = false
                        onReorderSectionsClicked()
                    })
                    DropdownMenuItem(text = { ToolbarMenuLabel(Loc.string.manage_sections_title) }, onClick = {
                        expanded = false
                        onManageSectionsClicked()
                    })
                }
            }
        }
    }
}

@Composable
private fun ToolbarMenuLabel(label: Int) {
    Text(
        text = stringResource(label),
        color = colorResource(R.color.text_primary),
        style = BodyRegular
    )
}

@DefaultPreviews
@Composable
fun HomeScreenToolbarPreview() {
    HomeScreenToolbar(
        onBackButtonClicked = {},
        onSpaceSettingsClicked = {}
    )
}
