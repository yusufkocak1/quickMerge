package com.quickmerge.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.quickmerge.app.AppContainer
import com.quickmerge.app.QuickMergeApp

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as QuickMergeApp).container
