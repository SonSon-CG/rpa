package com.son.autoclicker.service

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.son.autoclicker.ui.theme.*

class MainForegroundService : Service() {

    private var windowManager: WindowManager? = null
    private var controlView: View? = null
    private var menuView: View? = null
    
    private val clickPoints = mutableStateListOf<ClickPoint>()
    private val targetViews = mutableMapOf<Int, View>()
    
    private var isPlaying by mutableStateOf(false)
    private var isMenuExpanded by mutableStateOf(false)

    companion object {
        private const val CHANNEL_ID = "AutoClickerChannelV2"
        private const val NOTIFICATION_ID = 101
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startForegroundService()
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startForegroundService() {
        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Auto Clicker RPA")
            .setContentText("Service Active")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            showControlBar()
            if (clickPoints.isEmpty()) addNewTarget()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Auto Clicker Service", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun showControlBar() {
        if (controlView != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val params = createLayoutParams(0, 100)
        val composeView = ComposeView(this).apply {
            setContent {
                AutoClickerTheme {
                    ControlBarV5(
                        isPlaying = isPlaying,
                        onDrag = { dx, dy ->
                            params.x += dx.toInt()
                            params.y += dy.toInt()
                            try { windowManager?.updateViewLayout(this@apply, params) } catch (e: Exception) {}
                        },
                        onPlayToggle = {
                            isPlaying = !isPlaying
                            if (isPlaying) {
                                AutoClickService.startExecution(clickPoints.toList())
                            } else {
                                AutoClickService.stopExecution()
                            }
                        },
                        onLogoClick = { toggleMenu() }
                    )
                }
            }
        }
        setupCompose(composeView)
        controlView = composeView
        try { windowManager?.addView(controlView, params) } catch (e: Exception) { e.printStackTrace() }
    }

    private fun toggleMenu() {
        isMenuExpanded = !isMenuExpanded
        if (isMenuExpanded) showExpandedMenu() else hideExpandedMenu()
    }

    private fun showExpandedMenu() {
        if (menuView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        val composeView = ComposeView(this).apply {
            setContent {
                AutoClickerTheme {
                    RpaExpandedMenu(onClose = { toggleMenu() }, onSave = { })
                }
            }
        }
        setupCompose(composeView)
        menuView = composeView
        try { windowManager?.addView(menuView, params) } catch (e: Exception) { e.printStackTrace() }
    }

    private fun hideExpandedMenu() {
        menuView?.let {
            try { windowManager?.removeView(it) } catch (e: Exception) {}
            menuView = null
        }
    }

    private fun addNewTarget() {
        val id = if (clickPoints.isEmpty()) 1 else clickPoints.last().id + 1
        val newPoint = ClickPoint(id, 500f, 500f)
        clickPoints.add(newPoint)

        val params = createLayoutParams(newPoint.x.toInt() - 50, newPoint.y.toInt() - 50)
        val composeView = ComposeView(this).apply {
            setContent {
                AutoClickerTheme {
                    TargetPointV4(id = id, onDrag = { dx, dy ->
                        params.x += dx.toInt()
                        params.y += dy.toInt()
                        updatePointPosition(id, params.x.toFloat() + 50, params.y.toFloat() + 50)
                        try { windowManager?.updateViewLayout(this@apply, params) } catch (e: Exception) {}
                    })
                }
            }
        }
        setupCompose(composeView)
        targetViews[id] = composeView
        try { windowManager?.addView(composeView, params) } catch (e: Exception) { e.printStackTrace() }
    }

    private fun updatePointPosition(id: Int, x: Float, y: Float) {
        val index = clickPoints.indexOfFirst { it.id == id }
        if (index != -1) clickPoints[index] = clickPoints[index].copy(x = x, y = y)
    }

    private fun createLayoutParams(x: Int, y: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
    }

    private fun setupCompose(view: ComposeView) {
        val lifecycleOwner = MyLifecycleOwner()
        lifecycleOwner.performRestore(null)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        view.setViewTreeLifecycleOwner(lifecycleOwner)
        view.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        view.setViewTreeViewModelStoreOwner(object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        })
    }

    override fun onDestroy() {
        controlView?.let { try { windowManager?.removeView(it) } catch (e: Exception) {} }
        hideExpandedMenu()
        targetViews.values.forEach { try { windowManager?.removeView(it) } catch (e: Exception) {} }
        AutoClickService.stopExecution()
        super.onDestroy()
    }
}

@Composable
fun ControlBarV5(isPlaying: Boolean, onDrag: (Float, Float) -> Unit, onPlayToggle: () -> Unit, onLogoClick: () -> Unit) {
    var isDraggingBar by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.wrapContentSize().alpha(if (isDraggingBar) 1f else AlphaIdle)
            .background(Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(50.dp).background(RpaRed, RoundedCornerShape(10.dp)).clickable { onLogoClick() }
                .pointerInput(Unit) {
                    detectDragGestures(onDragStart = { isDraggingBar = true }, onDragEnd = { isDraggingBar = false },
                        onDrag = { change, dragAmount -> change.consume(); onDrag(dragAmount.x, dragAmount.y) })
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(painter = painterResource(id = android.R.drawable.ic_menu_add), contentDescription = null, tint = Color.White)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier.size(50.dp).background(Color.White, RoundedCornerShape(10.dp)).clickable { onPlayToggle() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play),
                contentDescription = null, tint = RpaPink, modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun RpaExpandedMenu(onClose: () -> Unit, onSave: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(0.95f).padding(8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("MENU", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Close [X]", modifier = Modifier.clickable { onClose() }, color = Color.Red)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuButton("REC", Color.LightGray); MenuButton("PAUSE", Color.LightGray); MenuButton("SAVE", Color.LightGray)
                Spacer(modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("RPA", fontSize = 12.sp); Checkbox(checked = true, onCheckedChange = {})
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuButton("PLAY", Color.LightGray, isLarge = true); MenuButton("STOP", Color.LightGray, textColor = Color.Red)
                MenuButton("Bank 1", Color.LightGray, textColor = RpaPink); MenuButton("Bank 2", Color.LightGray, textColor = RpaPink)
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(0.7f)) {
                    SectionWithLabel("REG", (1..8).map { "R$it" }, RpaPink)
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionWithLabel("KM", (1..8).map { "K$it" }, RpaGold)
                }
                Column(modifier = Modifier.weight(0.3f).padding(start = 8.dp)) {
                    (1..5).forEach { MenuButton("FARM $it", Color.LightGray, textColor = RpaPink, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.height(150.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val fields = listOf("Server IP", "Server Port", "Username", "Password", "Tên tài khoản", "Mật khẩu", "SĐT", "Họ và Tên")
                items(fields.size) { index -> DataInputField(fields[index]) }
            }
        }
    }
}

@Composable
fun SectionWithLabel(label: String, items: List<String>, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
            label.forEach { Text(it.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
        LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.weight(1f).height(80.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(items.size) { index -> MenuButton(items[index], Color.LightGray, textColor = textColor, fontSize = 10.sp) }
        }
    }
}

@Composable
fun MenuButton(text: String, bgColor: Color, modifier: Modifier = Modifier, isLarge: Boolean = false, textColor: Color = Color.Black, fontSize: androidx.compose.ui.unit.TextUnit = 12.sp) {
    Box(modifier = modifier.then(if (isLarge) Modifier.width(80.dp) else Modifier).height(if (isLarge) 40.dp else 35.dp)
        .background(bgColor, RoundedCornerShape(4.dp)).clickable { }, contentAlignment = Alignment.Center
    ) { Text(text, color = textColor, fontSize = fontSize, fontWeight = FontWeight.Bold) }
}

@Composable
fun DataInputField(label: String) {
    Row(modifier = Modifier.fillMaxWidth().height(30.dp).background(Color(0xFFE0F2F1), RoundedCornerShape(4.dp))
            .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 9.sp, modifier = Modifier.weight(0.4f))
        Box(modifier = Modifier.weight(0.6f).fillMaxHeight().background(Color.White))
    }
}

@Composable
fun TargetPointV4(id: Int, onDrag: (Float, Float) -> Unit) {
    Box(modifier = Modifier.size(40.dp).background(RpaPink.copy(alpha = 0.6f), CircleShape)
            .pointerInput(Unit) { detectDragGestures { change, dragAmount -> change.consume(); onDrag(dragAmount.x, dragAmount.y) } },
        contentAlignment = Alignment.Center
    ) { Text(text = id.toString(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

class MyLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    fun handleLifecycleEvent(event: Lifecycle.Event) = lifecycleRegistry.handleLifecycleEvent(event)
    fun performRestore(savedState: Bundle?) = savedStateRegistryController.performRestore(savedState)
}
