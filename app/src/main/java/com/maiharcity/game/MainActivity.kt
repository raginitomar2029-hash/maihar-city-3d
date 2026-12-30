package com.maiharcity.game

import android.app.Activity
import android.media.AudioManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.ToneGenerator
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    private lateinit var gameView: CityGameView
    private lateinit var mapView: MiniMapView
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val audio = EngineAudio()
    private val refreshStatus = object : Runnable {
        override fun run() {
            if (!::gameView.isInitialized) return
            val renderer = gameView.cityRenderer
            mapView.update(renderer.playerX, renderer.playerZ, renderer.playerYaw)
            status.text = String.format(
                Locale.US, "%02d:%02d  •  %02d km/h  •  %s",
                renderer.cityHour, renderer.cityMinute, (abs(renderer.speed) * 3.6f).toInt(),
                if (renderer.isNight) "NIGHT" else "DAY"
            )
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)

        gameView = CityGameView(this)
        mapView = MiniMapView(this)
        status = textView("", 12, Color.WHITE, true)
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(24, 57, 62))
            addView(gameView, FrameLayout.LayoutParams(-1, -1))
        }

        val header = panel(LinearLayout.VERTICAL).apply {
            setPadding(dp(15), dp(9), dp(15), dp(9))
            addView(textView("MAIHAR  /  MADHYA PRADESH", 10, Color.rgb(242, 184, 119), true))
            addView(textView("Drive to Sharda Devi", 17, Color.WHITE, true))
            addView(status)
        }
        root.addView(header, frame(-2, -2, Gravity.TOP or Gravity.START, 14, 12, 0, 0))
        root.addView(mapView, frame(dp(132), dp(132), Gravity.TOP or Gravity.END, 0, 12, 14, 0))

        val wheel = SteeringWheelView(this) { gameView.cityRenderer.setSteering(it) }
        root.addView(wheel, frame(dp(112), dp(112), Gravity.BOTTOM or Gravity.START, 18, 0, 0, 17))
        val directions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(holdButton("LEFT", "left", true), buttonParams(dp(58), dp(43)))
            addView(holdButton("RIGHT", "right", true), buttonParams(dp(58), dp(43)))
        }
        root.addView(directions, frame(-2, -2, Gravity.BOTTOM or Gravity.START, 138, 0, 0, 16))

        val driving = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(holdButton("ACCEL", "accelerator", true), buttonParams(dp(84), dp(50)))
            val pedals = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(holdButton("BRAKE", "brake", true), buttonParams(dp(74), dp(43)))
                addView(holdButton("REV", "reverse", true), buttonParams(dp(58), dp(43)))
            }
            addView(pedals)
            addView(holdButton("HANDBRAKE", "handbrake", true), buttonParams(dp(138), dp(38)))
        }
        root.addView(driving, frame(-2, -2, Gravity.BOTTOM or Gravity.END, 0, 0, 16, 14))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(actionButton("CAM", "CHASE") {
                it.text = "CAM ${gameView.cityRenderer.nextCamera()}"
            }, buttonParams(dp(74), dp(42)))
            addView(actionButton("LIGHTS", "OFF") {
                gameView.cityRenderer.headlights = !gameView.cityRenderer.headlights
                it.text = if (gameView.cityRenderer.headlights) "LIGHTS ON" else "LIGHTS OFF"
            }, buttonParams(dp(83), dp(42)))
            addView(actionButton("HORN", "") { audio.horn() }, buttonParams(dp(64), dp(42)))
        }
        root.addView(actions, frame(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, 0, 0, 15))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::gameView.isInitialized) gameView.onResume()
        if (::gameView.isInitialized) {
            audio.start { gameView.cityRenderer.throttleForAudio }
            handler.post(refreshStatus)
        }
    }

    override fun onPause() {
        if (::gameView.isInitialized) gameView.onPause()
        handler.removeCallbacks(refreshStatus)
        audio.stop()
        super.onPause()
    }

    override fun onDestroy() {
        audio.release()
        super.onDestroy()
    }

    private fun holdButton(title: String, control: String, steering: Boolean = false) =
        textView(title, 10, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = buttonBackground()
            setOnTouchListener { _, event ->
                val pressed = event.actionMasked == MotionEvent.ACTION_DOWN ||
                    event.actionMasked == MotionEvent.ACTION_MOVE
                if (steering) {
                    gameView.cityRenderer.setSteering(
                        when (control) { "left" -> -1f; "right" -> 1f; else -> 0f }
                            .let { if (pressed) it else 0f }
                    )
                } else {
                    gameView.cityRenderer.setControl(control, pressed)
                }
                event.actionMasked != MotionEvent.ACTION_CANCEL
            }
        }

    private fun actionButton(title: String, state: String, action: (TextView) -> Unit) =
        textView(if (state.isEmpty()) title else "$title $state", 10, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = buttonBackground()
            setOnClickListener { action(this) }
        }

    private fun panel(orientation: Int) = LinearLayout(this).apply {
        this.orientation = orientation
        background = rounded(Color.argb(198, 19, 40, 43), dp(13))
    }

    private fun textView(value: String, size: Int, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun buttonBackground() = rounded(Color.argb(190, 19, 40, 43), dp(12))
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.argb(95, 255, 255, 255))
    }
    private fun frame(w: Int, h: Int, gravity: Int, l: Int, t: Int, r: Int, b: Int) =
        FrameLayout.LayoutParams(w, h, gravity).apply { setMargins(dp(l), dp(t), dp(r), dp(b)) }
    private fun buttonParams(w: Int, h: Int) = LinearLayout.LayoutParams(w, h).apply {
        setMargins(dp(3), dp(3), dp(3), dp(3))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

private class SteeringWheelView(activity: Activity, private val onSteer: (Float) -> Unit) :
    View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var steering = 0f
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) * 0.83f
        paint.color = Color.argb(175, 18, 34, 37)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = Color.argb(235, 232, 197, 144)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * 0.15f
        canvas.drawCircle(cx, cy, radius * 0.72f, paint)
        canvas.save()
        canvas.rotate(steering * 130f, cx, cy)
        paint.strokeWidth = radius * 0.12f
        canvas.drawLine(cx, cy, cx, cy - radius * 0.64f, paint)
        canvas.drawLine(cx, cy, cx - radius * 0.47f, cy + radius * 0.4f, paint)
        canvas.drawLine(cx, cy, cx + radius * 0.47f, cy + radius * 0.4f, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * 0.3f
        canvas.drawText("STEER", cx, cy + radius * 1.08f, paint)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                steering = ((event.x - cx) / cx).coerceIn(-1f, 1f)
                onSteer(steering)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                steering = 0f
                onSteer(0f)
                invalidate()
            }
        }
        return true
    }
}

private class MiniMapView(activity: Activity) : View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile private var carX = 0f
    @Volatile private var carZ = -12f
    @Volatile private var yaw = 0f
    fun update(x: Float, z: Float, heading: Float) {
        carX = x
        carZ = z
        yaw = heading
        postInvalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width, height).toFloat()
        val pad = side * 0.06f
        val left = (width - side) / 2f + pad
        val top = (height - side) / 2f + pad
        val size = side - pad * 2
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(216, 16, 31, 35)
        canvas.drawRoundRect(left, top, left + size, top + size, 14f, 14f, paint)
        val scale = size / 76f
        fun point(x: Float, z: Float) = Pair(left + size / 2 + x * scale, top + size / 2 - z * scale)
        paint.color = Color.rgb(91, 102, 88)
        paint.strokeWidth = max(3f, scale * 7)
        paint.strokeCap = Paint.Cap.BUTT
        var p = point(0f, -37f); var q = point(0f, 37f)
        canvas.drawLine(p.first, p.second, q.first, q.second, paint)
        p = point(-37f, 0f); q = point(37f, 0f)
        canvas.drawLine(p.first, p.second, q.first, q.second, paint)
        p = point(-20f, -37f); q = point(-20f, 37f)
        canvas.drawLine(p.first, p.second, q.first, q.second, paint)
        p = point(19f, -37f); q = point(19f, 37f)
        canvas.drawLine(p.first, p.second, q.first, q.second, paint)
        val landmarks = listOf(
            Triple(19f, 24f, "TEMPLE"), Triple(0f, 0f, "GHANTA"),
            Triple(-20f, 18f, "STATION")
        )
        for ((x, z, label) in landmarks) {
            val spot = point(x, z)
            paint.color = when (label) {
                "TEMPLE" -> Color.rgb(255, 194, 93)
                "GHANTA" -> Color.rgb(242, 113, 81)
                else -> Color.rgb(109, 190, 219)
            }
            canvas.drawCircle(spot.first, spot.second, max(3f, scale * 2.5f), paint)
        }
        val car = point(carX, carZ)
        paint.color = Color.WHITE
        canvas.save()
        canvas.rotate(yaw * 180f / PI.toFloat(), car.first, car.second)
        val arrow = floatArrayOf(
            car.first, car.second - 8f, car.first - 5f, car.second + 5f,
            car.first + 5f, car.second + 5f
        )
        val path = android.graphics.Path().apply {
            moveTo(arrow[0], arrow[1]); lineTo(arrow[2], arrow[3]); lineTo(arrow[4], arrow[5]); close()
        }
        canvas.drawPath(path, paint)
        canvas.restore()
        paint.color = Color.WHITE
        paint.textSize = 9f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText("LIVE MAP", left + 7f, top + 12f, paint)
    }
}

private class CityGameView(activity: Activity) : GLSurfaceView(activity) {
    val cityRenderer = CityRenderer()
    private var previousX = 0f
    private var previousY = 0f
    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(cityRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x; previousY = event.y; return true
            }
            MotionEvent.ACTION_MOVE -> {
                cityRenderer.orbit(event.x - previousX, event.y - previousY)
                previousX = event.x; previousY = event.y; return true
            }
        }
        return event.actionMasked == MotionEvent.ACTION_UP
    }
}

private class CityRenderer : GLSurfaceView.Renderer {
    @Volatile private var yawOrbit = 0f
    @Volatile private var elevation = 0.34f
    @Volatile private var steering = 0f
    @Volatile private var accelerator = false
    @Volatile private var brake = false
    @Volatile private var reverse = false
    @Volatile private var handbrake = false
    @Volatile var headlights = false
    @Volatile var playerX = 0f
        private set
    @Volatile var playerZ = -12f
        private set
    @Volatile var playerYaw = 0f
        private set
    @Volatile var speed = 0f
        private set
    @Volatile var throttleForAudio = 0f
        private set
    @Volatile var cityHour = 10
        private set
    @Volatile var cityMinute = 0
        private set
    @Volatile var isNight = false
        private set
    private var cameraMode = 0
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var matrixHandle = 0
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val modelView = FloatArray(16)
    private val mvp = FloatArray(16)
    private lateinit var cube: java.nio.FloatBuffer
    private var lastFrame = 0L
    private var elapsed = 0f
    private val random = Random(9341)
    private val traffic = List(8) { Traffic(random.nextFloat() * 70f - 35f, random.nextFloat() * 70f - 35f, random.nextBoolean()) }
    private val walkers = List(14) { Walker(random.nextFloat() * 66f - 33f, random.nextFloat() * 66f - 33f, random.nextFloat() * 6.28f) }

    fun setSteering(value: Float) { steering = value.coerceIn(-1f, 1f) }
    fun setControl(name: String, down: Boolean) {
        when (name) {
            "accelerator" -> accelerator = down
            "brake" -> brake = down
            "reverse" -> reverse = down
            "handbrake" -> handbrake = down
        }
    }
    fun nextCamera(): String {
        cameraMode = (cameraMode + 1) % 3
        return listOf("CHASE", "COCKPIT", "CINEMA")[cameraMode]
    }
    fun orbit(dx: Float, dy: Float) {
        yawOrbit -= dx * 0.006f
        elevation = (elevation + dy * 0.003f).coerceIn(0.15f, 0.8f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMvp")
        cube = ByteBuffer.allocateDirect(CUBE_VERTICES.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().put(CUBE_VERTICES).apply { position(0) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projection, 0, 52f, width.toFloat() / max(height, 1), 0.1f, 150f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrame = now
        elapsed += dt
        updateDriving(dt)
        val cycle = (elapsed / 240f * 24f + 10f) % 24f
        cityHour = cycle.toInt()
        cityMinute = ((cycle - cityHour) * 60f).toInt()
        val daylight = (0.5f + 0.5f * cos((cycle - 12f) * PI.toFloat() / 12f)).coerceIn(0.08f, 1f)
        isNight = daylight < 0.32f
        GLES20.glClearColor(
            0.035f + daylight * 0.40f, 0.055f + daylight * 0.57f,
            0.13f + daylight * 0.60f, 1f
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        setCamera()
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, cube)
        ambient = 0.42f + daylight * 0.58f
        drawCity(daylight)
        drawTraffic()
        drawWalkers()
        drawRopeway()
        drawCar(playerX, 0.48f, playerZ, playerYaw, true)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private var ambient = 1f
    private fun updateDriving(dt: Float) {
        val throttle = if (accelerator) 1f else 0f
        val reverseInput = if (reverse) 1f else 0f
        throttleForAudio = max(throttle, reverseInput * 0.7f)
        val acceleration = if (reverse) -5.5f * reverseInput else 7.5f * throttle
        speed += acceleration * dt
        if (brake) speed *= max(0f, 1f - dt * 5.5f)
        if (!accelerator && !reverse) speed *= max(0f, 1f - dt * if (handbrake) 4.5f else 0.65f)
        if (handbrake) speed *= max(0f, 1f - dt * 2.3f)
        speed = speed.coerceIn(-5f, 15f)
        if (abs(speed) > 0.12f) playerYaw += steering * dt * speed.sign() * (0.35f + abs(speed) * 0.075f)
        playerX = (playerX + sin(playerYaw) * speed * dt).coerceIn(-35f, 35f)
        playerZ = (playerZ + cos(playerYaw) * speed * dt).coerceIn(-35f, 35f)
    }

    private fun setCamera() {
        val sx = sin(playerYaw)
        val cz = cos(playerYaw)
        val eye: FloatArray
        val target: FloatArray
        when (cameraMode) {
            1 -> {
                eye = floatArrayOf(playerX + sx * 0.35f, 1.38f, playerZ + cz * 0.35f)
                target = floatArrayOf(playerX + sx * 17f, 1.3f, playerZ + cz * 17f)
            }
            2 -> {
                val angle = elapsed * 0.22f + yawOrbit
                eye = floatArrayOf(playerX + sin(angle) * 15f, 8f + elevation * 4f, playerZ + cos(angle) * 15f)
                target = floatArrayOf(playerX, 1f, playerZ)
            }
            else -> {
                val angle = playerYaw + yawOrbit
                eye = floatArrayOf(playerX - sin(angle) * 8f, 2.8f + elevation * 4f, playerZ - cos(angle) * 8f)
                target = floatArrayOf(playerX + sx * 2f, 1.15f, playerZ + cz * 2f)
            }
        }
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], target[0], target[1], target[2], 0f, 1f, 0f)
    }

    private fun drawCity(daylight: Float) {
        box(0f, -0.45f, 0f, 78f, 0.8f, 78f, 0.34f, 0.46f, 0.32f)
        box(0f, 0.015f, 0f, 8f, 0.08f, 76f, 0.18f, 0.21f, 0.22f)
        box(0f, 0.015f, 0f, 76f, 0.08f, 8f, 0.18f, 0.21f, 0.22f)
        box(-20f, 0.015f, 0f, 5f, 0.08f, 76f, 0.22f, 0.23f, 0.23f)
        box(19f, 0.015f, 0f, 5f, 0.08f, 76f, 0.22f, 0.23f, 0.23f)
        for (i in -17..17 step 4) {
            box(0f, 0.065f, i.toFloat(), 0.12f, 0.02f, 1.7f, 0.91f, 0.77f, 0.53f)
            box(i.toFloat(), 0.065f, 0f, 1.7f, 0.02f, 0.12f, 0.91f, 0.77f, 0.53f)
        }
        for (x in listOf(-29f, -11f, 11f, 29f)) {
            for (z in listOf(-28f, -13f, 13f, 29f)) {
                if (x == -11f && z == 13f || x == 11f && z == 29f) continue
                drawHouse(x, z, daylight)
            }
        }
        for (z in listOf(-31f, -23f, -14f, -5f, 6f, 15f, 25f, 33f)) {
            tree(-5.8f, z); tree(5.8f, z)
        }
        for (x in listOf(-31f, -23f, -14f, -5f, 6f, 15f, 25f, 33f)) {
            tree(x, -5.8f); tree(x, 5.8f)
        }
        drawGhantaGhar()
        drawStation()
        drawTemple()
    }

    private fun drawHouse(x: Float, z: Float, daylight: Float) {
        val seed = ((x * 9 + z * 17).toInt() and 0x7fffffff)
        val width = 3.2f + seed % 3 * 0.35f
        val depth = 3.2f + seed % 2 * 0.5f
        val height = 3.5f + seed % 4 * 0.55f
        val palettes = arrayOf(
            floatArrayOf(0.78f, 0.51f, 0.34f), floatArrayOf(0.83f, 0.70f, 0.49f),
            floatArrayOf(0.65f, 0.40f, 0.31f), floatArrayOf(0.77f, 0.68f, 0.55f)
        )
        val c = palettes[seed % palettes.size]
        box(x, height / 2, z, width, height, depth, c[0], c[1], c[2])
        box(x, height + 0.18f, z, width + 0.25f, 0.36f, depth + 0.25f, 0.58f, 0.28f, 0.19f)
        box(x, 0.52f, z - depth / 2 - 0.025f, 0.68f, 1.04f, 0.045f, 0.26f, 0.34f, 0.34f)
        val window = if (daylight < 0.32f) 0.96f else 0.48f
        for (offset in listOf(-0.9f, 0.9f)) {
            box(x + offset, 2.25f, z - depth / 2 - 0.04f, 0.42f, 0.5f, 0.05f, 0.45f, window, window * 0.7f)
        }
    }

    private fun drawGhantaGhar() {
        val x = -1.3f
        val z = 2f
        box(x, 1.6f, z, 2f, 3.2f, 2f, 0.79f, 0.66f, 0.47f)
        box(x, 3.45f, z, 2.6f, 0.7f, 2.6f, 0.79f, 0.66f, 0.47f)
        box(x, 4.15f, z, 2.2f, 0.7f, 2.2f, 0.84f, 0.69f, 0.46f)
        box(x, 4.62f, z, 1.4f, 0.35f, 1.4f, 0.79f, 0.39f, 0.22f)
        box(x, 4.88f, z, 0.25f, 0.3f, 0.25f, 0.93f, 0.75f, 0.36f)
        val faceZ = z - 1.13f
        box(x, 3.45f, faceZ, 1.35f, 1.35f, 0.12f, 0.91f, 0.83f, 0.64f)
        val hour = ((cityHour % 12) + cityMinute / 60f) * 30f
        val minute = cityMinute * 6f
        box(x, 3.45f, faceZ - 0.08f, 0.065f, 0.9f, 0.035f, 0.21f, 0.16f, 0.12f, rotationZ = hour)
        box(x, 3.45f, faceZ - 0.11f, 0.045f, 1.08f, 0.035f, 0.21f, 0.16f, 0.12f, rotationZ = minute)
        box(x, 3.45f, faceZ - 0.15f, 0.1f, 0.1f, 0.05f, 0.78f, 0.28f, 0.17f)
        box(x, 1.3f, z - 1.04f, 0.46f, 2.6f, 0.08f, 0.31f, 0.23f, 0.18f)
    }

    private fun drawStation() {
        val x = -20f
        val z = 17f
        box(x, 1.1f, z, 9f, 2.2f, 4f, 0.84f, 0.73f, 0.52f)
        box(x, 2.35f, z, 10f, 0.42f, 4.8f, 0.67f, 0.32f, 0.22f)
        box(x, 2.1f, z - 2.43f, 5f, 0.5f, 0.08f, 0.13f, 0.42f, 0.46f)
        box(x, 0.72f, z, 18f, 0.2f, 0.7f, 0.49f, 0.44f, 0.33f)
        box(x, 0.18f, z - 5f, 0.12f, 0.14f, 18f, 0.13f, 0.12f, 0.12f)
        box(x + 0.25f, 0.18f, z - 5.55f, 0.12f, 0.14f, 18f, 0.13f, 0.12f, 0.12f)
        for (n in -3..3) box(x + n * 2.6f, 0.25f, z - 5.3f, 0.12f, 0.3f, 0.4f, 0.35f, 0.3f, 0.24f)
        box(19f, 1f, -21f, 5f, 2f, 3.5f, 0.81f, 0.69f, 0.48f)
        box(19f, 2.15f, -21f, 5.6f, 0.3f, 4f, 0.7f, 0.31f, 0.2f)
    }

    private fun drawTemple() {
        val x = 19f
        val z = 24f
        box(x, 0.9f, z, 22f, 1.8f, 20f, 0.42f, 0.39f, 0.29f)
        box(x, 1.9f, z, 17f, 1.2f, 16f, 0.47f, 0.43f, 0.31f)
        box(x, 2.7f, z, 12f, 0.8f, 12f, 0.53f, 0.46f, 0.32f)
        box(x, 3.25f, z, 7f, 0.35f, 7f, 0.74f, 0.53f, 0.29f)
        box(x, 4.05f, z, 4.8f, 1.5f, 4.5f, 0.91f, 0.72f, 0.46f)
        box(x, 4.95f, z, 3.7f, 0.45f, 3.6f, 0.83f, 0.4f, 0.22f)
        box(x, 5.65f, z, 2.8f, 1f, 2.7f, 0.94f, 0.77f, 0.49f)
        box(x, 6.35f, z, 1.8f, 0.45f, 1.8f, 0.82f, 0.39f, 0.22f)
        box(x, 7f, z, 0.8f, 0.9f, 0.8f, 0.94f, 0.78f, 0.46f)
        box(x, 7.57f, z, 0.16f, 0.35f, 0.16f, 0.95f, 0.77f, 0.4f)
        box(x, 3.75f, z - 2.3f, 1f, 1.2f, 0.08f, 0.36f, 0.23f, 0.15f)
        for (step in 0..6) box(x, 0.18f + step * 0.12f, z - 4.5f - step * 0.55f, 2f, 0.18f, 0.6f, 0.83f, 0.67f, 0.46f)
    }

    private fun drawRopeway() {
        val x = 19f
        val startZ = -21f
        val endZ = 22f
        box(x, 6.2f, 0.5f, 0.08f, 0.08f, 45f, 0.29f, 0.28f, 0.25f, -9f)
        for (end in listOf(0f, 1f)) {
            val t = if (end == 0f) 0f else 1f
            val z = startZ + (endZ - startZ) * t
            val y = 2f + t * 4f
            box(x, y + 2.5f, z, 0.28f, 5f, 0.28f, 0.56f, 0.47f, 0.32f)
            box(x, y + 5f, z, 2f, 0.16f, 1.2f, 0.67f, 0.57f, 0.4f)
        }
        val t = (elapsed / 25f % 1f)
        val z = startZ + (endZ - startZ) * t
        val y = 2.5f + t * 4.2f
        box(x, y, z, 1.8f, 1.15f, 1.35f, 0.79f, 0.17f, 0.14f)
        box(x, y + 0.66f, z, 1.25f, 0.28f, 0.95f, 0.31f, 0.64f, 0.73f)
        box(x, y + 1.45f, z, 0.1f, 0.85f, 0.1f, 0.42f, 0.39f, 0.34f)
        val returnZ = endZ - (endZ - startZ) * t
        box(x + 2.3f, y, returnZ, 1.6f, 1.05f, 1.25f, 0.16f, 0.45f, 0.69f)
        box(x + 2.3f, y + 0.62f, returnZ, 1.1f, 0.25f, 0.9f, 0.35f, 0.65f, 0.72f)
    }

    private fun drawTraffic() {
        for ((index, car) in traffic.withIndex()) {
            val moving = (elapsed * (2.2f + index % 3 * 0.4f) + car.phase) % 70f - 35f
            if (car.vertical) drawCar(if (index % 2 == 0) -1.7f else 1.7f, 0.38f, moving, if (index % 2 == 0) 0f else PI.toFloat(), false)
            else drawCar(moving, 0.38f, if (index % 2 == 0) -1.7f else 1.7f, if (index % 2 == 0) PI.toFloat() / 2 else -PI.toFloat() / 2, false)
        }
    }

    private fun drawWalkers() {
        for ((index, walker) in walkers.withIndex()) {
            val phase = elapsed * 0.42f + walker.phase
            val x = walker.x + sin(phase) * 2.4f
            val z = walker.z + cos(phase) * 2.4f
            box(x, 0.66f, z, 0.34f, 1.25f, 0.27f, 0.2f + index % 3 * 0.15f, 0.35f, 0.62f)
            box(x, 1.44f, z, 0.42f, 0.42f, 0.4f, 0.74f, 0.55f, 0.38f)
            box(x - 0.13f, 0.17f, z, 0.11f, 0.4f, 0.12f, 0.16f, 0.18f, 0.19f)
            box(x + 0.13f, 0.17f, z, 0.11f, 0.4f, 0.12f, 0.16f, 0.18f, 0.19f)
        }
    }

    private fun drawCar(x: Float, y: Float, z: Float, rotation: Float, player: Boolean) {
        val body = if (player) floatArrayOf(0.12f, 0.35f, 0.61f) else floatArrayOf(0.72f, 0.2f, 0.13f)
        fun part(lateral: Float, height: Float, forward: Float, w: Float, h: Float, d: Float, r: Float, g: Float, b: Float) {
            val worldX = x + lateral * cos(rotation) + forward * sin(rotation)
            val worldZ = z - lateral * sin(rotation) + forward * cos(rotation)
            box(worldX, y + height, worldZ, w, h, d, r, g, b, rotationY = rotation)
        }
        part(0f, 0f, 0f, 1.85f, 0.74f, 3.1f, body[0], body[1], body[2])
        part(0f, 0.55f, -0.12f, 1.42f, 0.68f, 1.55f, 0.25f, 0.47f, 0.55f)
        for (side in listOf(-1f, 1f)) {
            for (front in listOf(-1f, 1f)) {
                part(side * 0.94f, -0.14f, front * 0.98f, 0.32f, 0.42f, 0.72f, 0.1f, 0.11f, 0.12f)
            }
            part(side * 0.8f, 0.12f, 1.53f, 0.31f, 0.22f, 0.08f, if (player && headlights) 1f else 0.94f, if (player && headlights) 0.93f else 0.72f, 0.42f)
        }
        part(0f, 0.2f, -1.57f, 1.15f, 0.2f, 0.08f, 0.83f, 0.12f, 0.08f)
        if (player && headlights && isNight) {
            part(0f, 0.04f, 3f, 1.2f, 0.05f, 3.3f, 0.75f, 0.69f, 0.38f)
        }
    }

    private fun tree(x: Float, z: Float) {
        box(x, 0.65f, z, 0.28f, 1.3f, 0.28f, 0.39f, 0.25f, 0.16f)
        box(x, 1.7f, z, 1.35f, 1.55f, 1.35f, 0.15f, 0.37f, 0.24f)
        box(x, 2.3f, z, 0.9f, 1.05f, 0.9f, 0.2f, 0.45f, 0.28f)
    }

    private fun box(
        x: Float, y: Float, z: Float, w: Float, h: Float, d: Float,
        r: Float, g: Float, b: Float, rotationY: Float = 0f, rotationZ: Float = 0f
    ) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        if (rotationY != 0f) Matrix.rotateM(model, 0, rotationY, 0f, 1f, 0f)
        if (rotationZ != 0f) Matrix.rotateM(model, 0, rotationZ, 0f, 0f, 1f)
        Matrix.scaleM(model, 0, w, h, d)
        Matrix.multiplyMM(modelView, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, modelView, 0)
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)
        GLES20.glUniform4f(colorHandle, r * ambient, g * ambient, b * ambient, 1f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun linkProgram(vertex: String, fragment: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragment)
        return GLES20.glCreateProgram().also { linked ->
            GLES20.glAttachShader(linked, vs)
            GLES20.glAttachShader(linked, fs)
            GLES20.glLinkProgram(linked)
            val status = IntArray(1)
            GLES20.glGetProgramiv(linked, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { "OpenGL link failed: ${GLES20.glGetProgramInfoLog(linked)}" }
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "OpenGL shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}" }
        return shader
    }

    private data class Traffic(val phase: Float, val other: Float, val vertical: Boolean)
    private data class Walker(val x: Float, val z: Float, val phase: Float)

    private fun Float.sign() = if (this < 0f) -1f else 1f

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            attribute vec3 aPosition;
            void main() { gl_Position = uMvp * vec4(aPosition, 1.0); }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """
        private val CUBE_VERTICES = floatArrayOf(
            -0.5f,-0.5f,0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f,
            -0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f,
            0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f,
            0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,0.5f,-0.5f,
            -0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f,
            -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f,
            0.5f,-0.5f,0.5f, 0.5f,-0.5f,-0.5f, 0.5f,0.5f,-0.5f,
            0.5f,-0.5f,0.5f, 0.5f,0.5f,-0.5f, 0.5f,0.5f,0.5f,
            -0.5f,0.5f,0.5f, 0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f,
            -0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f,
            -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f,
            -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f
        )
    }
}

private class EngineAudio {
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    private var tone: ToneGenerator? = null
    @Volatile private var running = false
    fun start(load: () -> Float) {
        if (running) return
        running = true
        val rate = 16000
        val minimum = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(minimum)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = audioTrack
        audioTrack.play()
        thread = Thread {
            val samples = ShortArray(512)
            var phase = 0.0
            while (running) {
                val throttle = load().coerceIn(0f, 1f)
                val frequency = 46.0 + throttle * 62.0
                for (i in samples.indices) {
                    phase += 2.0 * PI * frequency / rate
                    val harmonic = sin(phase) * 0.55 + sin(phase * 2.03) * 0.17
                    val pulse = 0.72 + 0.28 * sin(phase * 0.48)
                    samples[i] = (harmonic * pulse * (0.035 + throttle * 0.075) * Short.MAX_VALUE)
                        .toInt().toShort()
                }
                if (running) audioTrack.write(samples, 0, samples.size)
            }
        }.apply { name = "maihar-engine-audio"; isDaemon = true; start() }
    }
    fun horn() {
        val generator = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 70).also { tone = it }
        generator.startTone(ToneGenerator.TONE_DTMF_0, 280)
    }
    fun stop() {
        running = false
        thread?.join(250)
        thread = null
        track?.let {
            if (it.playState == AudioTrack.PLAYSTATE_PLAYING) it.stop()
            it.release()
        }
        track = null
    }
    fun release() {
        stop()
        tone?.release()
        tone = null
    }
}
