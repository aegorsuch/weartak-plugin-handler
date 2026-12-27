package com.weartak.plugin.handler.service

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.SystemClock
import com.weartak.plugin.handler.BuildConfig
import com.weartak.plugin.handler.MainActivity
import com.weartak.plugin.handler.monitor.HandlerRuntime
import com.weartak.plugin.handler.monitor.HarnessMotionStream
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleEvent
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleMachine
import com.weartak.plugin.sdk.model.PluginLifecycleState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HandlerPluginBinderTest {
    private val lifecycle = PluginLifecycleMachine()
    private val context = RuntimeEnvironment.getApplication()
    private val binder = HandlerPluginBinder(lifecycle, context)

    @After
    fun clearRuntime() = HandlerRuntime.stop()

    @Test
    fun exposesDistinctLauncherAndPluginNames() {
        val suffix = if (BuildConfig.DEBUG) " Dev" else ""
        val packageManager = context.packageManager
        val appLabel = packageManager.getApplicationLabel(context.applicationInfo).toString()
        val activity = packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertEquals("WearTAK Plugin Handler$suffix", appLabel)
        assertEquals("WearTAK Plugin Handler$suffix", activity.loadLabel(packageManager).toString())
        assertEquals("Handler$suffix", binder.getPluginInfo().displayName)
        assertEquals("Handler$suffix", binder.getSettingsSchema().title)
    }

    @Test
    fun exposesVariantIdentityAndBindPermission() {
        val expectedPackage = if (BuildConfig.DEBUG) {
            "com.weartak.plugin.handler.dev"
        } else {
            "com.weartak.plugin.handler"
        }
        val expectedPermission = if (BuildConfig.DEBUG) {
            "com.weartak.wearos.dev.permission.BIND_PLUGIN"
        } else {
            "com.weartak.plugin.permission.BIND_PLUGIN"
        }
        val service = context.packageManager.getServiceInfo(
            ComponentName(context, HandlerPluginService::class.java), PackageManager.GET_META_DATA,
        )
        assertEquals(expectedPackage, context.packageName)
        assertEquals(expectedPackage, binder.getPluginInfo().pluginId)
        assertEquals(expectedPackage, binder.getPluginInfo().packageName)
        assertEquals(expectedPermission, service.permission)
        assertEquals(
            if (BuildConfig.DEBUG) "Handler Dev" else "Handler",
            service.metaData.getString("com.weartak.plugin.DISPLAY_NAME"),
        )
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS,
        )
        if (BuildConfig.DEBUG) {
            assertEquals(true, packageInfo.requestedPermissions.contains(expectedPermission))
            assertFalse(packageInfo.permissions.orEmpty().any { it.name == expectedPermission })
        } else {
            assertEquals(true, packageInfo.permissions.orEmpty().any { it.name == expectedPermission })
        }
    }

    @Test
    fun publishesOnlyFreshEnabledScore_thenDropsItWhenStopped() {
        val key = "handler_exertion_fraction"
        lifecycle.dispatch(PluginLifecycleEvent.BIND_ATTACHED)
        binder.initializePlugin(null, null)
        binder.startPlugin()
        assertEquals(PluginLifecycleState.RUNNING, binder.getStatus().state)
        assertFalse(binder.getStatus().extras.containsKey(key))
        HandlerRuntime.start()
        assertFalse(binder.getStatus().extras.containsKey(key))
        val stream = HarnessMotionStream(40f)
        repeat(751) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(40))
            val now = SystemClock.elapsedRealtimeNanos()
            stream.onSample(now, now, 0f, 0f, 9.81f, reliable = true)
        }
        HandlerRuntime.update(stream)
        assertEquals(0.0, binder.getStatus().extras.getDouble(key, -1.0), 0.0001)
        ShadowSystemClock.advanceBy(Duration.ofMillis(250))
        assertEquals(0.0, binder.getStatus().extras.getDouble(key, -1.0), 0.0001)
        ShadowSystemClock.advanceBy(Duration.ofMillis(1))
        assertFalse(binder.getStatus().extras.containsKey(key))
        HandlerRuntime.stop()
        HandlerRuntime.update(stream)
        assertFalse(binder.getStatus().extras.containsKey(key))
    }
}
