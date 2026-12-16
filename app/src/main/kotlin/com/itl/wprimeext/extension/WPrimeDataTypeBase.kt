package com.itl.wprimeext.extension

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.unit.ColorProvider
import com.itl.wprimeext.ui.WPrimeGlanceView
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.glance.color.ColorProvider as DayNightColorProvider

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
abstract class WPrimeDataTypeBase(
    extension: String,
    typeId: String,
    private val runtime: WPrimeRuntime,
) : DataTypeImpl(extension, typeId) {
    private val glance = GlanceRemoteViews()

    abstract fun getDisplayText(snapshot: WPrimeSnapshot): String

    abstract fun getFieldLabel(): String

    abstract fun getStreamValue(snapshot: WPrimeSnapshot): Double

    override fun startStream(emitter: Emitter<StreamState>) {
        val shared = runtime
        val job = CoroutineScope(Dispatchers.IO).launch {
            shared.state.map { snapshot ->
                when {
                    snapshot.rideState == WPrimeRideState.IDLE -> StreamState.Idle

                    snapshot.rideState == WPrimeRideState.RECORDING && !snapshot.sensorAvailable -> StreamState.NotAvailable

                    else -> StreamState.Streaming(
                        DataPoint(dataTypeId, values = mapOf(DataType.Field.SINGLE to getStreamValue(snapshot))),
                    )
                }
            }.distinctUntilChanged().collect { streamState ->
                emitter.onNext(streamState)
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    @SuppressLint("RestrictedApi")
    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            emitter.onNext(UpdateGraphicConfig(showHeader = false))
            val source = if (config.preview) {
                previewDataFlow().map { it to 0 }
            } else {
                runtime.state.combine(runtime.themeVersion) { snapshot, themeVersion -> snapshot to themeVersion }
            }
            var lastRenderMs: Long? = null
            source.map { (snapshot, themeVersion) ->
                RenderState(snapshot, getDisplayText(snapshot), themeVersion)
            }.distinctUntilChanged { old, new -> old.key() == new.key() }.conflate().collect { render ->
                val remaining = lastRenderMs?.let { it + 1000L - SystemClock.elapsedRealtime() } ?: 0L
                if (remaining > 0L) delay(remaining)
                val data = render.snapshot
                val presentation = data.presentation()
                val backgroundColor = presentation.backgroundColor?.let(::ColorProvider)
                    ?: DayNightColorProvider(day = Color.White, night = Color.Black)
                val textColor = presentation.textColor?.let(::ColorProvider)
                    ?: DayNightColorProvider(day = Color.Black, night = Color.White)
                withContext(Dispatchers.Main) {
                    val view = glance.compose(context, DpSize.Unspecified) {
                        WPrimeGlanceView(
                            value = render.text,
                            fieldLabel = getFieldLabel(),
                            backgroundColor = backgroundColor,
                            textColor = textColor,
                            currentPower = data.currentPower.toInt(), criticalPower = data.criticalPower.toInt(),
                            wPrimeJoules = data.wPrimeJoules, anaerobicCapacity = data.anaerobicCapacity,
                            textSize = config.textSize, alignment = config.alignment,
                            showArrow = presentation.showArrow, viewSize = config.viewSize,
                        )
                    }.remoteViews
                    emitter.updateView(view)
                    lastRenderMs = SystemClock.elapsedRealtime()
                }
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    private data class RenderState(val snapshot: WPrimeSnapshot, val text: String, val themeVersion: Int) {
        fun key(): List<Any> {
            val presentation = snapshot.presentation()
            val powerDelta = snapshot.currentPower.toInt() - snapshot.criticalPower.toInt()
            val arrow = if (!presentation.showArrow || (snapshot.percentage >= 99.5 && powerDelta < 0)) {
                0
            } else {
                ((powerDelta / 150f).coerceIn(-1f, 1f) * 90f / 15f).roundToInt()
            }
            return listOf(text, presentation, arrow, themeVersion)
        }
    }

    private fun previewDataFlow(): Flow<WPrimeSnapshot> {
        val engine = WPrimeEngine()
        engine.setRideState(WPrimeRideState.RECORDING, 0L)
        engine.updatePower(380.0, 0L)
        val snapshot = engine.updatePower(380.0, 15_000L)
        return flowOf(snapshot)
    }
}
