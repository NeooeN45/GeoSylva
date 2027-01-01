package com.quintessences.geosylva.cartography.ui.dialog

import android.view.WindowManager.LayoutParams
import org.junit.Assert.assertEquals
import org.junit.Test

class DialogSoftInputModeTest {
    @Test fun conserve_la_visibilite_et_la_navigation_pendant_les_recompositions() {
        val states = listOf(
            LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED, LayoutParams.SOFT_INPUT_STATE_UNCHANGED,
            LayoutParams.SOFT_INPUT_STATE_HIDDEN, LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN,
            LayoutParams.SOFT_INPUT_STATE_VISIBLE, LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE,
        )
        val adjustments = listOf(
            LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED, LayoutParams.SOFT_INPUT_ADJUST_PAN,
            LayoutParams.SOFT_INPUT_ADJUST_RESIZE, LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
        )
        for (state in states) for (adjustment in adjustments) {
            for (navigation in listOf(0, LayoutParams.SOFT_INPUT_IS_FORWARD_NAVIGATION)) {
                val expected = state or navigation or LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                val result = dialogSoftInputMode(state or navigation or adjustment)
                assertEquals(expected, result)
                assertEquals(result, dialogSoftInputMode(result))
            }
        }
    }
}
