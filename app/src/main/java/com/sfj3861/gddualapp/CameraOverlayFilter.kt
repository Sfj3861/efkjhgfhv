package com.sfj3861.gddualapp

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.pedro.encoder.input.gl.render.filters.`object`.BaseObjectFilterRender
import com.pedro.encoder.utils.gl.GlUtil

/**
 * OpenGL camera layer composited over the MediaProjection source.
 * The selected fragment shader controls circular or rectangular clipping.
 */
class CameraOverlayFilter(
    private val fragmentResource: Int,
    private val onSurfaceReady: (SurfaceTexture) -> Unit
) : BaseObjectFilterRender() {

    private var cameraTexture: SurfaceTexture? = null
    private var cameraSurface: Surface? = null

    override fun initGlFilter(context: Context?) {
        fragment = fragmentResource
        super.initGlFilter(context)
        GlUtil.createExternalTextures(streamObjectTextureId.size, streamObjectTextureId, 0)
        val texture = SurfaceTexture(streamObjectTextureId[0])
        texture.setDefaultBufferSize(640, 480)
        cameraTexture = texture
        cameraSurface = Surface(texture)
        Handler(Looper.getMainLooper()).post { onSurfaceReady(texture) }
    }

    override fun drawFilter() {
        cameraTexture?.updateTexImage()
        super.drawFilter()
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, streamObjectTextureId[0])
        GLES20.glUniform1f(uAlphaHandle, if (streamObjectTextureId[0] == -1) 0f else alpha)
    }

    override fun release() {
        super.release()
        cameraTexture?.release()
        cameraSurface?.release()
        cameraTexture = null
        cameraSurface = null
    }
}
