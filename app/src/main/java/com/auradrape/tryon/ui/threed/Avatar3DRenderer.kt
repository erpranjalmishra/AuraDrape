package com.auradrape.tryon.ui.threed

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.GarmentCategory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class Avatar3DRenderer : GLSurfaceView.Renderer {

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    @Volatile var yawDegrees: Float = 18f
    @Volatile var pitchDegrees: Float = 8f
    @Volatile var zoomDistance: Float = 3.05f
    @Volatile var autoSpinEnabled: Boolean = true
    @Volatile var isDarkCanvas: Boolean = false

    private var solidProgram = 0
    private var texProgram = 0
    private var garmentTextureId = 0

    private var pendingMeasurements: AvatarMeasurements = AvatarMeasurements()
    private var pendingCategory: GarmentCategory = GarmentCategory.FULL_DRESS
    private var pendingWaistTaper: Float = 0.80f
    private var pendingHemFlare: Float = 1.24f
    private var pendingGarmentBitmap: Bitmap? = null
    private val meshDirty = AtomicBoolean(true)
    private val textureDirty = AtomicBoolean(false)

    private var bodyVbo: MeshBuffers? = null
    private var garmentVbo: MeshBuffers? = null
    private var pedestalVbo: MeshBuffers? = null

    private var bodyVBuf: FloatBuffer? = null
    private var bodyIBuf: ShortBuffer? = null
    private var garmentVBuf: FloatBuffer? = null
    private var garmentIBuf: ShortBuffer? = null
    private var pedestalVBuf: FloatBuffer? = null
    private var pedestalIBuf: ShortBuffer? = null

    fun updateSceneState(
        measurements: AvatarMeasurements,
        category: GarmentCategory,
        waistTaper: Float,
        hemFlare: Float,
        garmentBitmap: Bitmap?,
        darkMode: Boolean
    ) {
        isDarkCanvas = darkMode
        if (pendingMeasurements != measurements ||
            pendingCategory != category ||
            pendingWaistTaper != waistTaper ||
            pendingHemFlare != hemFlare
        ) {
            pendingMeasurements = measurements
            pendingCategory = category
            pendingWaistTaper = waistTaper
            pendingHemFlare = hemFlare
            meshDirty.set(true)
        }
        if (garmentBitmap != null && garmentBitmap !== pendingGarmentBitmap) {
            pendingGarmentBitmap = garmentBitmap
            textureDirty.set(true)
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        solidProgram = buildProgram(VERTEX_SHADER, SOLID_FRAGMENT_SHADER)
        texProgram = buildProgram(VERTEX_SHADER, TEXTURED_FRAGMENT_SHADER)

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        garmentTextureId = texIds[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, garmentTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        meshDirty.set(true)
        if (pendingGarmentBitmap != null) textureDirty.set(true)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height.coerceAtLeast(1))
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 38f, ratio, 0.3f, 20f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (isDarkCanvas) {
            GLES20.glClearColor(0.05f, 0.05f, 0.07f, 1f)
        } else {
            GLES20.glClearColor(0.955f, 0.935f, 0.915f, 1f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (autoSpinEnabled) {
            yawDegrees = (yawDegrees + 0.38f) % 360f
        }

        if (meshDirty.compareAndSet(true, false)) {
            rebuildBuffers()
        }
        if (textureDirty.compareAndSet(true, false)) {
            pendingGarmentBitmap?.let { bmp ->
                if (!bmp.isRecycled) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, garmentTextureId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                }
            }
        }

        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, 0.14f, zoomDistance.coerceIn(1.8f, 5.0f),
            0f, -0.05f, 0f,
            0f, 1f, 0f
        )

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, pitchDegrees.coerceIn(-25f, 35f), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, yawDegrees, 0f, 1f, 0f)

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        // 1. Showroom glassmorphic pedestal
        pedestalVbo?.let { mesh ->
            val color = if (isDarkCanvas) floatArrayOf(0.18f, 0.14f, 0.20f, 1f) else floatArrayOf(0.84f, 0.80f, 0.77f, 1f)
            drawSolidMesh(pedestalVBuf, pedestalIBuf, mesh.indices.size, color)
        }

        // 2. Sculpted 3D Humanoid Body with active skin tone
        bodyVbo?.let { mesh ->
            val (r, g, b) = pendingMeasurements.skinTone.glRgb
            drawSolidMesh(bodyVBuf, bodyIBuf, mesh.indices.size, floatArrayOf(r, g, b, 1f))
        }

        // 3. Textured 3D Draped Dress Shell
        if (pendingGarmentBitmap != null) {
            garmentVbo?.let { mesh ->
                drawTexturedMesh(garmentVBuf, garmentIBuf, mesh.indices.size)
            }
        }
    }

    private fun rebuildBuffers() {
        val p = HumanoidMeshBuilder.buildPedestal()
        pedestalVbo = p
        pedestalVBuf = toFloatBuffer(p.vertices)
        pedestalIBuf = toShortBuffer(p.indices)

        val b = HumanoidMeshBuilder.buildHumanoidBody(pendingMeasurements)
        bodyVbo = b
        bodyVBuf = toFloatBuffer(b.vertices)
        bodyIBuf = toShortBuffer(b.indices)

        val g = HumanoidMeshBuilder.buildDrapedGarmentShell(
            m = pendingMeasurements,
            category = pendingCategory,
            waistTaper = pendingWaistTaper,
            hemFlare = pendingHemFlare
        )
        garmentVbo = g
        garmentVBuf = toFloatBuffer(g.vertices)
        garmentIBuf = toShortBuffer(g.indices)
    }

    private fun drawSolidMesh(vBuf: FloatBuffer?, iBuf: ShortBuffer?, indexCount: Int, color: FloatArray) {
        if (vBuf == null || iBuf == null) return
        GLES20.glUseProgram(solidProgram)
        bindCommonAttributes(solidProgram, vBuf)
        val uColor = GLES20.glGetUniformLocation(solidProgram, "uColor")
        GLES20.glUniform4fv(uColor, 1, color, 0)
        iBuf.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, iBuf)
    }

    private fun drawTexturedMesh(vBuf: FloatBuffer?, iBuf: ShortBuffer?, indexCount: Int) {
        if (vBuf == null || iBuf == null) return
        GLES20.glUseProgram(texProgram)
        bindCommonAttributes(texProgram, vBuf)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, garmentTextureId)
        val uTex = GLES20.glGetUniformLocation(texProgram, "uTexture")
        GLES20.glUniform1i(uTex, 0)
        iBuf.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, iBuf)
    }

    private fun bindCommonAttributes(program: Int, vBuf: FloatBuffer) {
        val strideBytes = HumanoidMeshBuilder.STRIDE_FLOATS * 4
        val aPos = GLES20.glGetAttribLocation(program, "aPosition")
        val aNorm = GLES20.glGetAttribLocation(program, "aNormal")
        val aUv = GLES20.glGetAttribLocation(program, "aTexCoord")

        vBuf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, strideBytes, vBuf)

        vBuf.position(3)
        GLES20.glEnableVertexAttribArray(aNorm)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, strideBytes, vBuf)

        if (aUv >= 0) {
            vBuf.position(6)
            GLES20.glEnableVertexAttribArray(aUv)
            GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, strideBytes, vBuf)
        }

        val uMvp = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        val uMv = GLES20.glGetUniformLocation(program, "uMvMatrix")
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uMv, 1, false, mvMatrix, 0)
    }

    private fun buildProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
    }

    private fun compileShader(type: Int, src: String): Int =
        GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
        }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr)
            position(0)
        }

    private fun toShortBuffer(arr: ShortArray): ShortBuffer =
        ByteBuffer.allocateDirect(arr.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(arr)
            position(0)
        }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uMvMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            varying vec3 vNormalView;
            varying vec2 vUv;
            void main() {
                vNormalView = normalize((uMvMatrix * vec4(aNormal, 0.0)).xyz);
                vUv = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val SOLID_FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            varying vec3 vNormalView;
            varying vec2 vUv;
            void main() {
                vec3 n = normalize(vNormalView);
                vec3 keyDir = normalize(vec3(0.45, 0.65, 0.85));
                vec3 rimDir = normalize(vec3(-0.6, 0.35, -0.45));
                float diff = max(dot(n, keyDir), 0.0);
                float rim = max(dot(n, rimDir), 0.0) * 0.25;
                float shade = 0.42 + diff * 0.56 + rim;
                gl_FragColor = vec4(clamp(uColor.rgb * shade, 0.0, 1.0), uColor.a);
            }
        """

        private const val TEXTURED_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            varying vec3 vNormalView;
            varying vec2 vUv;
            void main() {
                vec4 tex = texture2D(uTexture, vUv);
                if (tex.a < 0.14) discard;
                vec3 n = normalize(vNormalView);
                vec3 keyDir = normalize(vec3(0.38, 0.60, 0.85));
                float diff = max(dot(n, keyDir), 0.0);
                float shade = 0.52 + diff * 0.48;
                gl_FragColor = vec4(clamp(tex.rgb * shade, 0.0, 1.0), tex.a);
            }
        """
    }
}
