package com.dashpilotauto.app.engine

data class BubbleAdaptiveLayout(
    val panelWidthDp: Int,
    val panelHeightDp: Int,
    val vertical: Boolean
) {

    companion object {

        fun calculate(
            screenWidthDp: Int,
            screenHeightDp: Int,
            bubbleSizeDp: Int,
            preferredPanelWidthDp: Int,
            preferVertical: Boolean
        ): BubbleAdaptiveLayout {

            val screenWidth =
                screenWidthDp.coerceAtLeast(180)

            val screenHeight =
                screenHeightDp.coerceAtLeast(180)

            val bubbleWidth =
                bubbleSizeDp.coerceIn(48, 92) + 16

            val availableWidth =
                screenWidth - 24

            val horizontalSpace =
                availableWidth - bubbleWidth - 6

            val vertical =
                preferVertical ||
                    horizontalSpace < 220

            val widthLimit = if (vertical) {
                availableWidth
            } else {
                horizontalSpace
            }

            val panelWidth =
                preferredPanelWidthDp
                    .coerceIn(220, 380)
                    .coerceAtMost(widthLimit)

            val availableHeight = if (vertical) {
                screenHeight - bubbleWidth - 75
            } else {
                screenHeight - 40
            }

            return BubbleAdaptiveLayout(
                panelWidthDp =
                    panelWidth.coerceIn(156, 380),

                panelHeightDp =
                    availableHeight.coerceIn(
                        120,
                        520
                    ),

                vertical = vertical
            )
        }
    }
}
