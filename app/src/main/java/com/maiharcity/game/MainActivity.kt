package com.maiharcity.game

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    private lateinit var gameView: CityGameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            (android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)

        gameView = CityGameView(this)
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(24, 57, 62))
            addView(gameView, FrameLayout.LayoutParams(-1, -1))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = roundedPanel()
            addView(label("MAIHAR  /  MADHYA PRADESH", 11, Color.rgb(242, 184, 119), true))
            addView(label("A city in miniature", 20, Color.WHITE, true))
            addView(label("A little 3D journey to Sharda Devi", 12, Color.rgb(213, 222, 211)))
        }
        root.addView(header, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            setMargins(dp(18), dp(18), dp(18), dp(18))
        })

        val hint = TextView(this).apply {
            text = "DRAG TO LOOK AROUND"
            textSize = 11f
            letterSpacing = 0.12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = roundedPanel()
        }
        root.addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(20)
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::gameView.isInitialized) gameView.onResume()
    }

    override fun onPause() {
        if (::gameView.isInitialized) gameView.onPause()
        super.onPause()
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun roundedPanel() = GradientDrawable().apply {
        setColor(Color.argb(190, 21, 48, 51))
        cornerRadius = dp(14).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

private class CityGameView(activity: Activity) : GLSurfaceView(activity) {
    private val cityRenderer = CityRenderer()
    private var previousX = 0f
    private var previousY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(cityRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - previousX
                val dy = event.y - previousY
                previousX = event.x
                previousY = event.y
                cityRenderer.orbit(dx, dy)
                return true
            }
        }
        return event.actionMasked == MotionEvent.ACTION_UP
    }
}

private class CityRenderer : GLSurfaceView.Renderer {
    @Volatile private var yaw = 0f
    @Volatile private var elevation = 0.38f
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val modelView = FloatArray(16)
    private val mvp = FloatArray(16)
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var matrixHandle = 0
    private lateinit var cube: java.nio.FloatBuffer

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        android.opengl.GLES20.glClearColor(0.44f, 0.70f, 0.70f, 1f)
        android.opengl.GLES20.glEnable(android.opengl.GLES20.GL_DEPTH_TEST)
        program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = android.opengl.GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = android.opengl.GLES20.glGetUniformLocation(program, "uColor")
        matrixHandle = android.opengl.GLES20.glGetUniformLocation(program, "uMvp")
        cube = java.nio.ByteBuffer.allocateDirect(CUBE_VERTICES.size * 4)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(CUBE_VERTICES)
            .apply { position(0) }
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, width: Int, height: Int) {
        android.opengl.GLES20.glViewport(0, 0, width, height)
        android.opengl.Matrix.perspectiveM(projection, 0, 48f, width.toFloat() / max(height, 1), 0.1f, 100f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        android.opengl.GLES20.glClear(android.opengl.GLES20.GL_COLOR_BUFFER_BIT or android.opengl.GLES20.GL_DEPTH_BUFFER_BIT)
        val distance = 19f
        val eyeX = kotlin.math.sin(yaw) * distance
        val eyeZ = kotlin.math.cos(yaw) * distance
        val eyeY = 4f + elevation * 8f
        android.opengl.Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, 0f, 1f, 0f, 0f, 1f, 0f)
        android.opengl.GLES20.glUseProgram(program)
        android.opengl.GLES20.glEnableVertexAttribArray(positionHandle)
        android.opengl.GLES20.glVertexAttribPointer(positionHandle, 3, android.opengl.GLES20.GL_FLOAT, false, 12, cube)

        box(0f, -0.25f, 0f, 42f, 0.5f, 42f, 0.42f, 0.61f, 0.43f)
        box(0f, 0.02f, 1f, 5f, 0.12f, 40f, 0.24f, 0.29f, 0.30f)
        box(-3f, 0.1f, 1f, 0.22f, 0.04f, 40f, 0.91f, 0.76f, 0.48f)
        box(3f, 0.1f, 1f, 0.22f, 0.04f, 40f, 0.91f, 0.76f, 0.48f)
        for (z in -17..17 step 4) {
            box(0f, 0.11f, z.toFloat(), 0.12f, 0.025f, 1.7f, 0.97f, 0.83f, 0.55f)
        }

        val homes = listOf(
            Home(-6f, -12f, 3f, 3f, 3.5f, 0.84f, 0.52f, 0.35f),
            Home(6f, -10f, 3.5f, 3.5f, 4.6f, 0.91f, 0.72f, 0.46f),
            Home(-7f, -4f, 4f, 3f, 4f, 0.72f, 0.42f, 0.32f),
            Home(7f, -3f, 3f, 4f, 3.7f, 0.88f, 0.61f, 0.38f),
            Home(-6f, 5f, 3.5f, 3.5f, 4.8f, 0.91f, 0.76f, 0.52f),
            Home(6f, 7f, 4f, 3f, 3.8f, 0.72f, 0.47f, 0.35f),
            Home(-7f, 13f, 3f, 3.5f, 4.2f, 0.86f, 0.59f, 0.37f),
            Home(7f, 15f, 3.5f, 3f, 5f, 0.92f, 0.73f, 0.45f)
        )
        homes.forEach { home ->
            box(home.x, home.h / 2f, home.z, home.w, home.h, home.d, home.r, home.g, home.b)
            box(home.x, home.h + 0.22f, home.z, home.w + 0.25f, 0.42f, home.d + 0.25f, 0.68f, 0.29f, 0.22f)
            box(home.x, 0.9f, home.z - home.d / 2f - 0.015f, 0.72f, 1.2f, 0.04f, 0.28f, 0.39f, 0.39f)
        }

        drawTemple()
        for (treeZ in listOf(-15f, -7f, 2f, 11f, 18f)) {
            tree(-4f, treeZ)
            tree(4f, treeZ + 1.5f)
        }
    }

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.006f
        elevation = min(0.85f, max(0.12f, elevation + dy * 0.003f))
    }

    private fun drawTemple() {
        val z = 21f
        box(0f, 0.4f, z, 7f, 0.8f, 5f, 0.77f, 0.56f, 0.31f)
        box(0f, 1.6f, z, 4.7f, 2f, 3.8f, 0.89f, 0.70f, 0.46f)
        box(0f, 2.8f, z, 3.8f, 0.5f, 3.2f, 0.78f, 0.42f, 0.23f)
        box(0f, 3.6f, z, 2.7f, 1.2f, 2.4f, 0.91f, 0.73f, 0.48f)
        box(0f, 4.45f, z, 1.8f, 0.55f, 1.7f, 0.78f, 0.39f, 0.22f)
        box(0f, 5.15f, z, 0.85f, 0.9f, 0.85f, 0.93f, 0.75f, 0.48f)
        box(0f, 5.7f, z, 0.18f, 0.45f, 0.18f, 0.98f, 0.84f, 0.53f)
        box(0f, 1f, z - 2.52f, 1.2f, 1.8f, 0.08f, 0.38f, 0.23f, 0.17f)
    }

    private fun tree(x: Float, z: Float) {
        box(x, 0.65f, z, 0.3f, 1.3f, 0.3f, 0.40f, 0.27f, 0.17f)
        box(x, 1.7f, z, 1.5f, 1.7f, 1.5f, 0.18f, 0.40f, 0.30f)
        box(x, 2.35f, z, 1f, 1f, 1f, 0.22f, 0.48f, 0.33f)
    }

    private fun box(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, r: Float, g: Float, b: Float) {
        android.opengl.Matrix.setIdentityM(model, 0)
        android.opengl.Matrix.translateM(model, 0, x, y, z)
        android.opengl.Matrix.scaleM(model, 0, w, h, d)
        android.opengl.Matrix.multiplyMM(modelView, 0, view, 0, model, 0)
        android.opengl.Matrix.multiplyMM(mvp, 0, projection, 0, modelView, 0)
        android.opengl.GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)
        android.opengl.GLES20.glUniform4f(colorHandle, r, g, b, 1f)
        android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun linkProgram(vertex: String, fragment: String): Int {
        val vertexShader = compileShader(android.opengl.GLES20.GL_VERTEX_SHADER, vertex)
        val fragmentShader = compileShader(android.opengl.GLES20.GL_FRAGMENT_SHADER, fragment)
        return android.opengl.GLES20.glCreateProgram().also { linked ->
            android.opengl.GLES20.glAttachShader(linked, vertexShader)
            android.opengl.GLES20.glAttachShader(linked, fragmentShader)
            android.opengl.GLES20.glLinkProgram(linked)
            val status = IntArray(1)
            android.opengl.GLES20.glGetProgramiv(linked, android.opengl.GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] == android.opengl.GLES20.GL_TRUE) {
                "OpenGL program link failed: ${android.opengl.GLES20.glGetProgramInfoLog(linked)}"
            }
            android.opengl.GLES20.glDeleteShader(vertexShader)
            android.opengl.GLES20.glDeleteShader(fragmentShader)
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = android.opengl.GLES20.glCreateShader(type)
        android.opengl.GLES20.glShaderSource(shader, source)
        android.opengl.GLES20.glCompileShader(shader)
        val status = IntArray(1)
        android.opengl.GLES20.glGetShaderiv(shader, android.opengl.GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == android.opengl.GLES20.GL_TRUE) {
            "OpenGL shader compile failed: ${android.opengl.GLES20.glGetShaderInfoLog(shader)}"
        }
        return shader
    }

    private data class Home(
        val x: Float, val z: Float, val w: Float, val d: Float, val h: Float,
        val r: Float, val g: Float, val b: Float
    )

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            attribute vec3 aPosition;
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
        private val CUBE_VERTICES = floatArrayOf(
            -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
             0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
             0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f,
             0.5f, -0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
             0.5f, -0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,
            -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,
            -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f
        )
    }
}
