package com.yugahashimoto.smacode.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yugahashimoto.smacode.runtime.RuntimeFeatureFlags
import com.yugahashimoto.smacode.runtime.platformRuntimeFeatureFlags
import com.yugahashimoto.smacode.shared.generated.resources.Res
import com.yugahashimoto.smacode.shared.generated.resources.app_name
import com.yugahashimoto.smacode.shared.generated.resources.local_runtime_disabled
import com.yugahashimoto.smacode.shared.generated.resources.local_runtime_enabled
import com.yugahashimoto.smacode.shared.generated.resources.remote_runtime_enabled
import org.jetbrains.compose.resources.stringResource

@Composable
fun SmaCodeApp(featureFlags: RuntimeFeatureFlags = platformRuntimeFeatureFlags) {
    SmaCodeTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(Res.string.app_name))
            if (featureFlags.remoteRuntimeEnabled) {
                Text(stringResource(Res.string.remote_runtime_enabled))
            }
            Text(
                stringResource(
                    if (featureFlags.localRuntimeEnabled) {
                        Res.string.local_runtime_enabled
                    } else {
                        Res.string.local_runtime_disabled
                    },
                ),
            )
        }
    }
}
