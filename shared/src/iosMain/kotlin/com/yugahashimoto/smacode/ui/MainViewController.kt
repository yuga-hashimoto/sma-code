@file:Suppress("FunctionName")

package com.yugahashimoto.smacode.ui

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController { SmaCodeApp() }
