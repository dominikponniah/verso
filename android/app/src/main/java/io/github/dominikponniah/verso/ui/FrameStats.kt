package io.github.dominikponniah.verso.ui

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window

/** The frame times of the window, measured by the system, for the debug build's scroll test. */
object FrameStats {
    private val durations = ArrayList<Long>()
    private var late = 0
    private val thread by lazy { HandlerThread("frames").apply { start() } }
    private var listener: Window.OnFrameMetricsAvailableListener? = null

    class Result(val frames: Int, val median: Double, val p90: Double, val p99: Double, val worst: Double, val late: Int)

    fun start(window: Window) {
        stop(window)
        synchronized(durations) {
            durations.clear()
            late = 0
        }
        val added = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            synchronized(durations) {
                durations.add(total)
                if (total > metrics.getMetric(FrameMetrics.DEADLINE)) late++
            }
        }
        window.addOnFrameMetricsAvailableListener(added, Handler(thread.looper))
        listener = added
    }

    fun stop(window: Window): Result? {
        val added = listener ?: return null
        window.removeOnFrameMetricsAvailableListener(added)
        listener = null
        synchronized(durations) {
            if (durations.isEmpty()) return null
            val sorted = durations.sorted()
            fun at(share: Double) = sorted[((sorted.size - 1) * share).toInt()] / 1e6
            return Result(sorted.size, at(0.5), at(0.9), at(0.99), at(1.0), late)
        }
    }
}
