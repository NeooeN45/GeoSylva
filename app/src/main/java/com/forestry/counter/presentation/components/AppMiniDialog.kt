package com.forestry.counter.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.quintessences.geosylva.cartography.ui.dialog.*

@Composable
fun AppMiniDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = true,
    icon: ImageVector? = null,
    description: String? = null,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    neutralText: String? = null,
    onNeutral: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    confirmIsDestructive: Boolean = false,
    dismissColor: Color? = null,
    bodyOwnsScroll: Boolean = false,
    warning: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val kind = when {
        confirmIsDestructive -> GeoDialogKind.SENSITIVE
        dismissText.isNullOrBlank() -> GeoDialogKind.INFO
        else -> GeoDialogKind.EDIT
    }
    GeoContextDialog(
        kind = kind,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        bodyOwnsScroll = bodyOwnsScroll,
        icon = icon?.let { { Icon(it, contentDescription = null) } },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .then(if (animationsEnabled) Modifier.animateContentSize() else Modifier),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!description.isNullOrBlank()) {
                    if (confirmIsDestructive && warning.isNullOrBlank()) {
                        GeoDialogNotice(sensitive = true) { Text(description) }
                    } else {
                        Text(description)
                    }
                }
                content?.invoke(this)
                if (!warning.isNullOrBlank()) {
                    GeoDialogNotice(sensitive = true) { Text(warning) }
                }
            }
        },
        confirmButton = {
            GeoDialogConfirmButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmText) }
        },
        dismissButton = {
            if (!neutralText.isNullOrBlank() && onNeutral != null) {
                GeoDialogDismissButton(onClick = onNeutral) { Text(neutralText) }
            }
            if (!dismissText.isNullOrBlank()) {
                GeoDialogDismissButton(onClick = onDismiss ?: onDismissRequest, color = dismissColor) {
                    Text(dismissText)
                }
            }
        },
    )
}
