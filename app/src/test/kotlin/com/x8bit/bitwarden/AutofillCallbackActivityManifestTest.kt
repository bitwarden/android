package com.x8bit.bitwarden

import android.content.ComponentName
import com.bitwarden.ui.platform.base.BaseRobolectricTest
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class AutofillCallbackActivityManifestTest : BaseRobolectricTest() {

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `autofill callback activity is not available to other apps`() {
        val activityInfo = context.packageManager.getActivityInfo(
            ComponentName(context, AutofillCallbackActivity::class.java),
            0,
        )

        assertFalse(activityInfo.exported)
    }
}
