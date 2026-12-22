package com.anytypeio.anytype.ui.widgets.types

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anytypeio.anytype.core_ui.R as CoreR
import com.anytypeio.anytype.localization.R as Loc
import com.anytypeio.anytype.core_ui.foundation.noRippleClickable
import com.anytypeio.anytype.core_ui.views.BodySemiBold
import com.anytypeio.anytype.core_ui.views.Caption1Regular

@Composable
fun DiscussionsWidgetCard(unreadCount: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp)
            .background(colorResource(CoreR.color.dashboard_card_background), RoundedCornerShape(24.dp))
            .noRippleClickable(onClick = onClick)
            .height(52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(CoreR.drawable.ic_chat_outline_24),
            contentDescription = null,
            modifier = Modifier.padding(end = 12.dp).size(18.dp)
        )
        Text(
            text = stringResource(Loc.string.section_discussions),
            style = BodySemiBold,
            color = colorResource(CoreR.color.text_primary),
            modifier = Modifier.weight(1f)
        )
        if (unreadCount > 0) {
            Text(
                text = unreadCount.toString(),
                style = Caption1Regular,
                color = colorResource(CoreR.color.control_accent),
                modifier = Modifier
                    .background(colorResource(CoreR.color.shape_transparent), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
