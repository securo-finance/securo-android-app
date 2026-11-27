package com.usesecuro.core.ui.permission

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun PermissionDialogsDeniedPreview() {
    SecuroTheme {
        val state = remember {
            PermissionState(Manifest.permission.CAMERA, PermissionStatus.DENIED) {}.apply { showDialog = true }
        }
        PermissionDialogs(
            state = state,
            title = "Allow the camera?",
            rationale = "Securo uses the camera to attach receipts to transactions.",
        )
    }
}

@PreviewLightDark
@Composable
private fun PermissionDialogsPermanentlyDeniedPreview() {
    SecuroTheme {
        val state = remember {
            PermissionState(Manifest.permission.CAMERA, PermissionStatus.PERMANENTLY_DENIED) {}.apply { showDialog = true }
        }
        PermissionDialogs(
            state = state,
            title = "Allow the camera?",
            rationale = "Securo uses the camera to attach receipts to transactions.",
        )
    }
}
