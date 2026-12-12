package com.example.olhowallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Live wallpaper: um olho estilo "DedSec" desenhado com Canvas.
 * - Segue o dedo quando a pessoa toca na tela (em áreas livres do launcher).
 * - Quando ninguém toca por um tempo, olha sozinho para os lados (idle).
 * - Tocar diretamente em cima do olho dispara uma reação: pisca rápido,
 *   dilata a pupila e mostra "TE VEJO" por um instante — é só uma animação,
 *   some sozinha depois de ~1,4s. Nada aqui impede o usuário de trocar o
 *   papel de parede quando quiser, isso é controlado pelo próprio Android.
 */
class EyeWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = EyeEngine()

    inner class EyeEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private val frameDelay = 33L // ~30 fps

        // olhar: alvo (-1..1) e posição suavizada
        private var targetX = 0f
        private var targetY = 0f
        private var lookX = 0f
        private var lookY = 0f

        private var lastMoveTime = System.currentTimeMillis()
        private var nextIdleLook = 0L

        private var blinkStart = -1000L
        private var reactUntil = 0L
        private var dilate = 0.5f

        private var w = 0
        private var h = 0
        private var cx = 0f
        private var cy = 0f
        private var eyeA = 0f // meia largura do olho
        private var eyeB = 0f // meia altura do olho

        // chuva de código ao fundo
        private val cols = 26
        private val rainY = FloatArray(cols)
        private val rainSpeed = FloatArray(cols)
        private val rainChars = CharArray(cols)
        private val charPool = "01<>/\\{}[]#$%&ABCDEF".toCharArray()

        private val bgPaint = Paint().apply { color = Color.BLACK }
        private val rainPaint = Paint().apply {
            color = Color.argb(140, 0, 255, 90)
            textSize = 30f
            isAntiAlias = true
        }
        private val scleraPaint = Paint().apply { color = Color.argb(70, 210, 255, 225); isAntiAlias = true }
        private val outlinePaint = Paint().apply {
            color = Color.argb(200, 0, 255, 120)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            isAntiAlias = true
        }
        private val irisPaint = Paint().apply { color = Color.rgb(20, 200, 120); isAntiAlias = true }
        private val pupilPaint = Paint().apply { color = Color.BLACK; isAntiAlias = true }
        private val lidPaint = Paint().apply { color = Color.BLACK; isAntiAlias = true }
        private val glintPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
        private val flashPaint = Paint().apply {
            color = Color.argb(220, 0, 255, 120)
            textSize = 48f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
        }

        private val drawRunnable = object : Runnable {
            override fun run() {
                draw()
                if (visible) handler.postDelayed(this, frameDelay)
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            for (i in 0 until cols) {
                rainY[i] = Random.nextInt(-200, 0).toFloat()
                rainSpeed[i] = Random.nextDouble(2.0, 7.0).toFloat()
                rainChars[i] = charPool.random()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width
            h = height
            cx = w / 2f
            cy = h / 2.1f
            eyeA = min(w * 0.30f, h * 0.22f)
            eyeB = eyeA * 0.55f
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(drawRunnable)
            if (visible) handler.post(drawRunnable)
        }

        // Só chega aqui para toques em áreas livres da tela inicial
        // (o launcher não repassa toques que caem em cima de ícones/widgets).
        override fun onTouchEvent(event: MotionEvent) {
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                lastMoveTime = System.currentTimeMillis()
                targetX = ((event.x - cx) / (w * 0.5f)).coerceIn(-1f, 1f)
                targetY = ((event.y - cy) / (h * 0.5f)).coerceIn(-1f, 1f)

                val dx = event.x - cx
                val dy = event.y - cy
                val noOlho = (dx * dx) / (eyeA * eyeA * 1.3f) + (dy * dy) / (eyeB * eyeB * 1.3f) <= 1f
                if (event.action == MotionEvent.ACTION_DOWN && noOlho) {
                    blinkStart = System.currentTimeMillis()
                    reactUntil = System.currentTimeMillis() + 1400
                }
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            handler.removeCallbacks(drawRunnable)
        }

        private fun blinkAbertura(now: Long): Float {
            if (blinkStart < 0) return 1f
            val fase = (now - blinkStart) / 1000f
            if (fase >= 0.34f) return 1f
            return min(1f, abs(fase / 0.17f - 1f))
        }

        private fun draw() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) render(canvas)
            } finally {
                if (canvas != null) holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun render(c: Canvas) {
            val now = System.currentTimeMillis()
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            desenharChuva(c)

            // olhar idle: se não houve toque recentemente, olha sozinho pros lados
            if (now - lastMoveTime > 2500) {
                if (now > nextIdleLook) {
                    targetX = Random.nextDouble(-1.0, 1.0).toFloat()
                    targetY = Random.nextDouble(-0.7, 0.7).toFloat()
                    nextIdleLook = now + Random.nextInt(600, 1800)
                }
            }
            lookX += (targetX - lookX) * 0.12f
            lookY += (targetY - lookY) * 0.12f

            var abertura = blinkAbertura(now)
            val reagindo = now < reactUntil
            dilate += ((if (reagindo) 0.95f else 0.5f) - dilate) * 0.12f
            if (reagindo) {
                val t = now % 500
                abertura = min(abertura, if (t < 120) 0.15f else 1f)
            }

            desenharOlho(c, abertura)

            if (reagindo) {
                flashPaint.alpha = (255 * sin(Math.PI * (now % 700) / 700.0)).toInt().coerceIn(0, 255)
                c.drawText("TE VEJO", cx, cy + eyeB * 2.8f, flashPaint)
            }
        }

        private fun desenharChuva(c: Canvas) {
            val colW = w / cols.toFloat()
            for (i in 0 until cols) {
                rainY[i] += rainSpeed[i]
                if (rainY[i] > h + 40) {
                    rainY[i] = Random.nextInt(-200, -20).toFloat()
                    rainChars[i] = charPool.random()
                    rainSpeed[i] = Random.nextDouble(2.0, 7.0).toFloat()
                }
                if (Random.nextFloat() < 0.04f) rainChars[i] = charPool.random()
                c.drawText(rainChars[i].toString(), i * colW + colW * 0.3f, rainY[i], rainPaint)
            }
        }

        private fun desenharOlho(c: Canvas, abertura: Float) {
            val ovalRect = RectF(cx - eyeA, cy - eyeB, cx + eyeA, cy + eyeB)
            val ovalPath = Path().apply { addOval(ovalRect, Path.Direction.CW) }

            c.save()
            c.clipPath(ovalPath)
            c.drawOval(ovalRect, scleraPaint)

            val irisR = eyeB * 0.78f
            val ix = cx + lookX * (eyeA - irisR) * 0.75f
            val iy = cy + lookY * (eyeB - irisR) * 0.6f

            c.drawCircle(ix, iy, irisR, irisPaint)
            val pupR = irisR * (0.32f + 0.30f * dilate)
            c.drawCircle(ix, iy, pupR, pupilPaint)
            c.drawCircle(ix - irisR * 0.3f, iy - irisR * 0.3f, irisR * 0.14f, glintPaint)

            // pálpebras fecham de cima e de baixo conforme "abertura"
            val fechado = 1f - abertura
            if (fechado > 0.01f) {
                val alturaTampa = eyeB * 2f * fechado * 0.5f
                c.drawRect(cx - eyeA, cy - eyeB, cx + eyeA, cy - eyeB + alturaTampa, lidPaint)
                c.drawRect(cx - eyeA, cy + eyeB - alturaTampa, cx + eyeA, cy + eyeB, lidPaint)
            }
            c.restore()

            c.drawOval(ovalRect, outlinePaint)
        }
    }
}
