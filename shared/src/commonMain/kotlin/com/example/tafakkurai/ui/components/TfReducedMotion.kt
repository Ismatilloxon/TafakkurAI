package com.example.tafakkurai.ui.components

import androidx.compose.runtime.Composable

/** True when the person asked the system to reduce motion; animations then cross-fade or stop. */
@Composable
expect fun rememberReducedMotion(): Boolean
