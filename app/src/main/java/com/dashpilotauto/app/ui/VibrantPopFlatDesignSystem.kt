package com.dashpilotauto.app.ui

import androidx.compose.runtime.Composable

@Composable
fun PopFlatHomeCommandDeck(onNavigateToTab: (Int) -> Unit = {}) {
    // Eliminado el diseño experimental superpuesto para restaurar una interfaz estable y limpia
}

@Composable
fun PopFlatBottomQuickDock(
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    onCenterActionClick: () -> Unit = {}
) {
    // Eliminado el dock experimental superpuesto para evitar bloqueos de navegación entre pestañas
}
