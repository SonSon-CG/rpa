package com.son.autoclicker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import kotlin.random.Random

data class ClickPoint(val id: Int, val x: Float, val y: Float)

class AutoClickService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var isExecuting = false
    private var pointsToClick = listOf<ClickPoint>()
    private var currentIndex = 0

    companion object {
        private var instance: AutoClickService? = null
        
        fun startExecution(points: List<ClickPoint>) {
            instance?.start(points)
        }
        
        fun stopExecution() {
            instance?.stop()
        }

        fun isServiceRunning(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun start(points: List<ClickPoint>) {
        if (points.isEmpty()) return
        pointsToClick = points
        isExecuting = true
        currentIndex = 0
        runNextStep()
    }

    private fun stop() {
        isExecuting = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun runNextStep() {
        if (!isExecuting || pointsToClick.isEmpty()) return

        val point = pointsToClick[currentIndex]
        
        // 1. Random delay giữa các điểm (200ms - 500ms để quan sát rõ hơn ở V4)
        val delay = Random.nextLong(200, 501)
        
        handler.postDelayed({
            dispatchClick(point.x, point.y) {
                // Sau khi click xong, chuyển sang điểm tiếp theo
                currentIndex = (currentIndex + 1) % pointsToClick.size
                runNextStep()
            }
        }, delay)
    }

    private fun dispatchClick(x: Float, y: Float, onComplete: () -> Unit) {
        val path = Path()
        path.moveTo(x, y)
        
        val duration = Random.nextLong(40, 81)
        val gestureBuilder = GestureDescription.Builder()
        gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, duration))
        
        dispatchGesture(gestureBuilder.build(), object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                super.onCompleted(gestureDescription)
                onComplete()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                super.onCancelled(gestureDescription)
                if (isExecuting) onComplete() // Thử lại nếu bị hủy
            }
        }, null)
    }
    
    override fun onDestroy() {
        stop()
        instance = null
        super.onDestroy()
    }
}
