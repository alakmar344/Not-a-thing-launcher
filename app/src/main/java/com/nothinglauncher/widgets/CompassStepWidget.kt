package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotRingGaugeView
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import kotlin.math.roundToInt

/**
 * 2x2 Compass Rose & Step Counter tile.
 * Strictly registers sensors ONLY while attached AND visible on screen (`onVisibilityAggregated`),
 * completely unregistering when home is obscured or on another workspace page.
 */
class CompassStepWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_compass
    override val descriptionRes = R.string.element_compass_sub
    override val previewRes = R.drawable.preview_widget_compass
    override val spanX = 2
    override val spanY = 2
    override val minSpanX = 2
    override val hiddenFromPicker = true
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val appCtx = ctx.applicationContext ?: ctx
        val sm = ctx.getSystemService(SensorManager::class.java)
        val stepPrefs = appCtx.getSharedPreferences("nt_compass_steps", Context.MODE_PRIVATE)
        var stepMode = stepPrefs.getBoolean("step_mode", false)
        var azimuth = 0f
        var stepsSinceBoot = -1
        var stepBaseline = -1
        var stepDayKey = ""
        var registeredSensorType = -1
        var lastVisible = false

        lateinit var cardRoot: View
        lateinit var dot: View
        lateinit var label: TextView
        lateinit var ring: DotRingGaugeView
        lateinit var footer: TextView

        fun syncStepBaseline(total: Int) {
            val today = com.nothinglauncher.DayRolloverWatcher.currentDayKey()
            if (stepDayKey != today) {
                stepDayKey = today
                val savedDay = stepPrefs.getString("day", "").orEmpty()
                val savedBase = stepPrefs.getInt("base", -1)
                if (savedDay == today && savedBase in 0..total) {
                    stepBaseline = savedBase
                } else {
                    stepBaseline = total
                    stepPrefs.edit().putString("day", today).putInt("base", total).apply()
                }
            } else if (stepBaseline < 0 || total < stepBaseline) {
                // Device reboot reset boot-cumulative step counter.
                stepBaseline = total
                stepPrefs.edit().putString("day", today).putInt("base", total).apply()
            }
        }

        fun hasActivityRecognition(): Boolean =
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    ctx,
                    android.Manifest.permission.ACTIVITY_RECOGNITION
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        fun cardinal(deg: Float): String = when (((deg + 22.5f).toInt() % 360) / 45) {
            0 -> "N"; 1 -> "NE"; 2 -> "E"; 3 -> "SE"
            4 -> "S"; 5 -> "SW"; 6 -> "W"; else -> "NW"
        }

        fun updateReading() {
            if (!stepMode) {
                val d = ((azimuth % 360f) + 360f) % 360f
                ring.compassDegrees = d
                ring.centerText = "${d.roundToInt()}\u00B0"
                ring.subtitle = cardinal(d)
                footer.setText(R.string.compass_tap_steps)
            } else {
                ring.compassDegrees = null
                if (!hasActivityRecognition()) {
                    ring.progress01 = 0f
                    ring.highlightActive = false
                    ring.centerText = "--"
                    ring.subtitle = ctx.getString(R.string.nt_compass_perm)
                    footer.setText(R.string.nt_status_enable)
                    return
                }
                val today = if (stepsSinceBoot >= 0 && stepBaseline >= 0) {
                    (stepsSinceBoot - stepBaseline).coerceAtLeast(0)
                } else 0
                ring.progress01 = (today / 8000f).coerceIn(0f, 1f)
                ring.highlightActive = today >= 8000
                ring.centerText = if (today >= 1000) "${today / 1000}K" else today.toString()
                ring.subtitle = ctx.getString(R.string.nt_compass_steps)
                footer.text = "$today / 8000"
            }
        }

        fun bind() {
            AccentTheme.applyWidgetSurface(cardRoot, ctx, "compass", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "compass", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            AccentTheme.tintDot(dot, ctx)
            label.setTextColor(sc.textSecondary)
            footer.setTextColor(sc.textSecondary)
            ring.accentColor = accent
            ring.applySurfaceColors(sc)
            label.setText(if (!stepMode) R.string.compass_label else R.string.steps_label)
            updateReading()
        }

        val rotMatrix = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        val rotation = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                            try { ctx.display?.rotation ?: android.view.Surface.ROTATION_0 } catch (_: Throwable) { android.view.Surface.ROTATION_0 }
                        } else {
                            @Suppress("DEPRECATION")
                            try { ctx.getSystemService(android.view.WindowManager::class.java)?.defaultDisplay?.rotation ?: android.view.Surface.ROTATION_0 } catch (_: Throwable) { android.view.Surface.ROTATION_0 }
                        }
                        val (axisX, axisY) = when (rotation) {
                            android.view.Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                            android.view.Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                            android.view.Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                        }
                        SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remapped)
                        SensorManager.getOrientation(remapped, orientation)
                        val deg = Math.toDegrees(orientation[0].toDouble()).toFloat()
                        if (kotlin.math.abs(deg - azimuth) >= 1.5f) {
                            azimuth = deg
                            if (!stepMode) updateReading()
                        }
                    }
                    Sensor.TYPE_STEP_COUNTER -> {
                        val raw = event.values.firstOrNull() ?: return
                        if (!raw.isFinite() || raw < 0f) return
                        val total = raw.toInt()
                        syncStepBaseline(total)
                        stepsSinceBoot = total
                        if (stepMode) updateReading()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val prefs = com.nothinglauncher.NothingPrefs.get(ctx)
        fun updateSensorRegistration(visible: Boolean) {
            lastVisible = visible
            if (sm == null) return
            val allowSensors = visible &&
                !prefs.ultraEcoMode &&
                com.nothinglauncher.perf.VisualTier.motionAllowed(ctx)
            val desiredType = when {
                !allowSensors -> -1
                stepMode && hasActivityRecognition() -> Sensor.TYPE_STEP_COUNTER
                stepMode -> -1
                else -> Sensor.TYPE_ROTATION_VECTOR
            }
            if (desiredType == registeredSensorType) return
            if (registeredSensorType != -1) {
                sm.unregisterListener(sensorListener)
                registeredSensorType = -1
            }
            if (desiredType != -1) {
                val sensor = sm.getDefaultSensor(desiredType)
                if (sensor != null) {
                    val latencyUs = if (desiredType == Sensor.TYPE_STEP_COUNTER) 500_000 else 100_000
                    val ok = sm.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_NORMAL, latencyUs)
                    if (ok) registeredSensorType = desiredType
                }
            }
        }

        lateinit var wrapper: LifecycleFrameLayout
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                com.nothinglauncher.NothingPrefs.K_ACCENT_PALETTE,
                com.nothinglauncher.NothingPrefs.K_FOCUS_MODE,
                com.nothinglauncher.NothingPrefs.K_WIDGET_SURFACES,
                com.nothinglauncher.NothingPrefs.K_HOME_MODE -> if (wrapper.isAttachedToWindow) bind()
                com.nothinglauncher.NothingPrefs.K_ULTRA_ECO -> if (wrapper.isAttachedToWindow) {
                    updateSensorRegistration(lastVisible)
                    bind()
                }
            }
        }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        wrapper = LifecycleFrameLayout(ctx) { visible ->
            updateSensorRegistration(visible)
        }.apply {
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    prefs.addListener(prefListener)
                    stateSub?.unsubscribe()
                    stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                        com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                        com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                        com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                        com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                        com.nothinglauncher.core.LauncherStateStore.Topic.ECO,
                        com.nothinglauncher.core.LauncherStateStore.Topic.DESK,
                        com.nothinglauncher.core.LauncherStateStore.Topic.FONT,
                        com.nothinglauncher.core.LauncherStateStore.Topic.CORNER,
                    ) {
                        if (wrapper.isAttachedToWindow) wrapper.post {
                            if (wrapper.isAttachedToWindow) {
                                updateSensorRegistration(lastVisible)
                                bind()
                            }
                        }
                    }
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    stateSub?.unsubscribe()
                    stateSub = null
                    prefs.removeListener(prefListener)
                    if (registeredSensorType != -1) {
                        sm?.unregisterListener(sensorListener)
                        registeredSensorType = -1
                    }
                }
            })
        }

        cardRoot = LayoutInflater.from(ctx).inflate(R.layout.widget_vitals, wrapper, false)
        wrapper.addView(cardRoot)
        dot = cardRoot.findViewById(R.id.vitalsDot)
        label = cardRoot.findViewById(R.id.vitalsLabel)
        ring = cardRoot.findViewById(R.id.vitalsRing)
        footer = cardRoot.findViewById(R.id.vitalsFooter)

        cardRoot.setOnClickListener {
            Tactile.tick(it)
            if (stepMode && !hasActivityRecognition()) {
                val act = generateSequence(ctx) { c ->
                    (c as? android.content.ContextWrapper)?.baseContext
                }.filterIsInstance<android.app.Activity>().firstOrNull()
                if (act != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    act.requestPermissions(arrayOf(android.Manifest.permission.ACTIVITY_RECOGNITION), 1324)
                } else {
                    val details = android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", ctx.packageName, null)
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    com.nothinglauncher.Intents.start(ctx, details, it)
                }
                return@setOnClickListener
            }
            stepMode = !stepMode
            stepPrefs.edit().putBoolean("step_mode", stepMode).apply()
            updateSensorRegistration(lastVisible)
            bind()
        }
        cardRoot.setOnLongClickListener {
            if (!stepMode) return@setOnLongClickListener false
            Tactile.tick(it)
            stepMode = false
            stepPrefs.edit().putBoolean("step_mode", false).apply()
            updateSensorRegistration(lastVisible)
            bind()
            true
        }
        bind()
        return wrapper
    }
}
