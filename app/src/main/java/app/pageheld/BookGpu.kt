package app.pageheld

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLSurface
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

internal data class BookPose(val open: Float = 0f, val yaw: Float = 0f, val pitch: Float = 0f)

internal data class BookSkin(val front: Bitmap, val back: Bitmap, val binding: Bitmap)

internal const val CLOSED_WIDTH = .16045f
internal const val CLOSED_HEIGHT = .210f
internal const val OPEN_WIDTH = .312f

/**
 * One ES3 context per active book workspace. All methods run on the same render thread. Shelf
 * images use the pbuffer once. Studio draws straight into its TextureView's window.
 */
internal class BookGpu(context: Context) {
    private val model = BookModel.load(context)
    private val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val egl: android.opengl.EGLContext
    private var buffer: EGLSurface = EGL_NO_SURFACE
    private var bw = 0
    private var bh = 0
    private val program: Int
    private val buffers = mutableMapOf<Int, Int>()
    private val uniforms = mutableMapOf<String, Int>()
    private val tex = IntArray(3)
    private val last = arrayOfNulls<Bitmap>(3)
    private data class BoardElements(val buffer: Int, val faceCount: Int)
    private val boards = mutableMapOf<Int, BoardElements>()
    private val translations = model.nodes.map { it.translation.copyOf() }
    private val rotations = model.nodes.map { floatArrayOf(0f, 0f, 0f, 1f) }
    private val weights =
        model.nodes.map { FloatArray(it.primitives.firstOrNull()?.targets?.size ?: 0) }
    private val local = model.nodes.map { FloatArray(16) }
    private val world = model.nodes.map { FloatArray(16) }
    private val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    init {
        check(eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
        val choices = arrayOfNulls<EGLConfig>(1)
        check(
            eglChooseConfig(
                display,
                intArrayOf(
                    EGL_RENDERABLE_TYPE,
                    0x40,
                    EGL_SURFACE_TYPE,
                    EGL_WINDOW_BIT or EGL_PBUFFER_BIT,
                    EGL_RED_SIZE,
                    8,
                    EGL_GREEN_SIZE,
                    8,
                    EGL_BLUE_SIZE,
                    8,
                    EGL_ALPHA_SIZE,
                    8,
                    EGL_DEPTH_SIZE,
                    24,
                    EGL_NONE,
                ),
                0,
                choices,
                0,
                1,
                IntArray(1),
                0,
            )
        )
        config = requireNotNull(choices[0])
        egl =
            eglCreateContext(
                display,
                config,
                EGL_NO_CONTEXT,
                intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE),
                0,
            )
        check(egl != EGL_NO_CONTEXT)
        pbuffer(1, 1)
        program = glCreateProgram()
        for ((type, source) in listOf(GL_VERTEX_SHADER to VERTEX, GL_FRAGMENT_SHADER to FRAGMENT)) {
            val shader = glCreateShader(type)
            glShaderSource(shader, source)
            glCompileShader(shader)
            val status = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
            check(status[0] == GL_TRUE) { glGetShaderInfoLog(shader) }
            glAttachShader(program, shader)
            glDeleteShader(shader)
        }
        glLinkProgram(program)
        val status = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, status, 0)
        check(status[0] == GL_TRUE) { glGetProgramInfoLog(program) }
        glUseProgram(program)
        val paper = model.materials[2]
        glUniform3f(uniform("paperFinish"), paper.roughness, paper.sheen, paper.specular)
        glEnable(GL_DEPTH_TEST)
        glGenTextures(tex.size, tex, 0)
    }

    private fun current(surface: EGLSurface) = check(eglMakeCurrent(display, surface, surface, egl))

    private fun pbuffer(w: Int, h: Int) {
        if (w != bw || h != bh) {
            val next =
                eglCreatePbufferSurface(
                    display,
                    config,
                    intArrayOf(EGL_WIDTH, w, EGL_HEIGHT, h, EGL_NONE),
                    0,
                )
            check(next != EGL_NO_SURFACE)
            current(next)
            if (buffer != EGL_NO_SURFACE) eglDestroySurface(display, buffer)
            buffer = next
            bw = w
            bh = h
        } else current(buffer)
    }

    fun window(surface: Surface): EGLSurface =
        eglCreateWindowSurface(display, config, surface, intArrayOf(EGL_NONE), 0).also {
            check(it != EGL_NO_SURFACE)
        }

    fun release(window: EGLSurface) {
        current(buffer)
        eglDestroySurface(display, window)
    }

    fun close() {
        current(buffer)
        // Finish pending uploads and draws before retiring the offscreen context. Some
        // Android emulator drivers drain their command queue after context destruction.
        glFinish()
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, 0)
        val ids = (buffers.values + boards.values.map { it.buffer }).toIntArray()
        glDeleteBuffers(ids.size, ids, 0)
        glDeleteTextures(tex.size, tex, 0)
        glUseProgram(0)
        glDeleteProgram(program)
        glFinish()
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        eglDestroySurface(display, buffer)
        eglDestroyContext(display, egl)
        eglTerminate(display)
        eglReleaseThread()
    }

    fun present(window: EGLSurface, w: Int, h: Int, pose: BookPose, skin: BookSkin) {
        current(window)
        draw(w, h, pose, skin, false)
        check(eglSwapBuffers(display, window))
    }

    fun snapshot(w: Int, h: Int, pose: BookPose, skin: BookSkin): Bitmap {
        pbuffer(w, h)
        draw(w, h, pose, skin, true)
        val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            copyPixelsFromBuffer(pixels)
        }
    }

    private fun uniform(name: String) =
        uniforms.getOrPut(name) { glGetUniformLocation(program, name) }

    private fun gpuBuffer(id: Int, target: Int): Int =
        buffers.getOrPut(id) {
            val out = IntArray(1)
            glGenBuffers(1, out, 0)
            val bytes = model.accessor(id)
            glBindBuffer(target, out[0])
            glBufferData(target, bytes.remaining(), bytes, GL_STATIC_DRAW)
            out[0]
        }

    private fun attribute(location: Int, id: Int, size: Int) {
        glBindBuffer(GL_ARRAY_BUFFER, gpuBuffer(id, GL_ARRAY_BUFFER))
        glEnableVertexAttribArray(location)
        glVertexAttribPointer(location, size, GL_FLOAT, false, 0, 0)
    }

    private fun upload(unit: Int, bitmap: Bitmap) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, tex[unit])
        if (last[unit] === bitmap) return
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        val wrap = if (unit == 2) GL_MIRRORED_REPEAT else GL_CLAMP_TO_EDGE
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
        glGenerateMipmap(GL_TEXTURE_2D)
        last[unit] = bitmap
    }

    private fun draw(w: Int, h: Int, pose: BookPose, skin: BookSkin, readback: Boolean) {
        glViewport(0, 0, w, h)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        upload(0, skin.front)
        upload(1, skin.back)
        upload(2, skin.binding)
        glUniform1i(uniform("frontCover"), 0)
        glUniform1i(uniform("backCover"), 1)
        glUniform1i(uniform("binding"), 2)
        val time = BookModel.CLOSED + (BookModel.OPEN - BookModel.CLOSED) * pose.open
        for (track in model.tracks) {
            val out =
                when (track.path) {
                    "translation" -> translations[track.node]
                    "rotation" -> rotations[track.node]
                    else -> weights[track.node]
                }
            track.sample(time, out)
        }
        val width = CLOSED_WIDTH + (OPEN_WIDTH - CLOSED_WIDTH) * pose.open
        val scale = min(w / width, h / CLOSED_HEIGHT)
        glUniform2f(uniform("scale"), 2 * scale / w, (if (readback) 2 else -2) * scale / h)
        glUniform1f(uniform("centerX"), .075775f * (1f - pose.open))
        val a = Math.toRadians(pose.yaw.toDouble())
        val b = Math.toRadians(pose.pitch.toDouble())
        glUniform4f(
            uniform("orbit"),
            cos(a).toFloat(),
            sin(a).toFloat(),
            cos(b).toFloat(),
            sin(b).toFloat(),
        )
        for (root in model.roots) drawNode(root, identity)
    }

    private fun drawNode(i: Int, parent: FloatArray) {
        val node = model.nodes[i]
        if (node.name == "Ribbon_Bookmark") return
        val m = local[i]
        val t = translations[i]
        val q = rotations[i]
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, t[0], t[1], t[2])
        // This asset's hinge rotation is exclusively around the glTF Z axis.
        Matrix.rotateM(m, 0, (2 * atan2(q[2], q[3]) * 180 / PI).toFloat(), 0f, 0f, 1f)
        Matrix.multiplyMM(world[i], 0, parent, 0, m, 0)
        glUniformMatrix4fv(uniform("world"), 1, false, world[i], 0)
        val side =
            when (node.name) {
                "Cover_Front" -> 1
                "Cover_Back" -> 2
                else -> 0
            }
        for (p in node.primitives) {
            attribute(0, p.pos, 3)
            attribute(1, p.normal, 3)
            attribute(2, p.uv, 2)
            var active = 0
            val influence = FloatArray(3)
            for (k in p.targets.indices) {
                val weight = weights[i][k]
                if (weight <= .00001f) continue
                check(active < 3)
                val target = p.targets[k]
                attribute(3 + 2 * active, target.first, 3)
                attribute(4 + 2 * active, target.second, 3)
                influence[active++] = weight
            }
            for (k in active until 3) {
                glDisableVertexAttribArray(3 + 2 * k)
                glDisableVertexAttribArray(4 + 2 * k)
            }
            glUniform3fv(uniform("weights"), 1, influence, 0)
            glUniform1i(uniform("material"), p.material)
            val mat = model.materials[if (p.material == 0) 1 else p.material]
            glUniform3f(uniform("finish"), mat.roughness, mat.sheen, mat.specular)
            glUniform1i(uniform("side"), side)
            if (side == 0) {
                glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, gpuBuffer(p.index, GL_ELEMENT_ARRAY_BUFFER))
                glDrawElements(GL_TRIANGLES, p.count, p.indexType, 0)
            } else {
                val board = boards.getOrPut(p.pos) { partitionBoard(p, side) }
                glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, board.buffer)
                glDrawElements(GL_TRIANGLES, board.faceCount, GL_UNSIGNED_INT, 0)
                glUniform1i(uniform("side"), 0)
                glDrawElements(GL_TRIANGLES, p.count - board.faceCount, GL_UNSIGNED_INT, board.faceCount * 4)
            }
        }
        for (child in node.children) drawNode(child, world[i])
    }

    // The exported board uses one primitive for its face, curved bevel and thickness.
    // Keep the original triangles and winding. Only triangles on the outer plane receive art.
    private fun partitionBoard(p: BookModel.Primitive, side: Int): BoardElements {
        val positions = model.accessor(p.pos).asFloatBuffer()
        val indices = model.accessor(p.index)
        fun index(i: Int) = if (p.indexType == GL_UNSIGNED_SHORT) indices.getShort(i * 2).toInt() and 65535 else indices.getInt(i * 4)
        val output = ByteBuffer.allocateDirect(p.count * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        var face = 0
        var shell = p.count
        val plane = if (side == 1) .003f else -.003f
        fun onFace(v: Int) = abs(positions[v * 3 + 1] - plane) < .00000005f
        for (i in 0 until p.count step 3) {
            val a = index(i)
            val b = index(i + 1)
            val c = index(i + 2)
            val start = if (onFace(a) && onFace(b) && onFace(c)) face.also { face += 3 }
                else { shell -= 3; shell }
            output.put(start, a)
            output.put(start + 1, b)
            output.put(start + 2, c)
        }
        check(face == shell && face in 1 until p.count)
        val id = IntArray(1)
        glGenBuffers(1, id, 0)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, id[0])
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, p.count * 4, output, GL_STATIC_DRAW)
        return BoardElements(id[0], face)
    }
}

private const val VERTEX =
    """#version 300 es
layout(location=0) in vec3 position;
layout(location=1) in vec3 normal;
layout(location=2) in vec2 texcoord;
layout(location=3) in vec3 dp0;
layout(location=4) in vec3 dn0;
layout(location=5) in vec3 dp1;
layout(location=6) in vec3 dn1;
layout(location=7) in vec3 dp2;
layout(location=8) in vec3 dn2;
uniform mat4 world;
uniform vec3 weights;
uniform vec2 scale;
uniform vec4 orbit;
uniform float centerX;
out vec2 uv;
out vec3 lightNormal;
out vec3 restPosition;
out vec3 restNormal;
vec3 rotateView(vec3 p) {
    float x = orbit.x*p.x+orbit.y*p.y;
    float y = -orbit.y*p.x+orbit.x*p.y;
    return vec3(x,orbit.z*y-orbit.w*p.z,orbit.w*y+orbit.z*p.z);
}
void main() {
    vec3 pos = position + dp0*weights.x + dp1*weights.y + dp2*weights.z;
    vec3 n = normal + dn0*weights.x + dn1*weights.y + dn2*weights.z;
    vec3 p = (world*vec4(pos,1.)).xyz;
    restPosition = position;
    restNormal = normal;
    vec3 v = rotateView(p-vec3(centerX,.0125,0.));
    gl_Position = vec4(v.x*scale.x,v.z*scale.y,-v.y*3.,1.);
    lightNormal = rotateView(mat3(world)*n);
    uv = texcoord;
}
"""

private const val FRAGMENT =
    """#version 300 es
precision highp float;
in vec2 uv;
in vec3 lightNormal;
in vec3 restPosition;
in vec3 restNormal;
uniform int material;
uniform int side;
uniform vec3 finish;
uniform vec3 paperFinish;
uniform sampler2D frontCover;
uniform sampler2D backCover;
uniform sampler2D binding;
out vec4 pixel;
void main() {
    vec3 n = normalize(lightNormal);
    vec3 base = vec3(.75,.71,.58);
    vec3 surfaceFinish = finish;
    // Binding is the exported double-sided flexible hinge. Its inward normal faces the
    // reader as the leaves open. The exposed outer spine and head/tail keep their cloth.
    if(material==0 && n.y>0. && abs(restPosition.z)<.10165) {
        float fold = 1. - .085 * exp(-28. * abs(uv.x - .5));
        base=vec3(.985,.954,.873)*fold;
        surfaceFinish=paperFinish;
    } else if(material==1 || material==0) {
        if(side==1) base=texture(frontCover,uv).rgb;
        else if(side==2) base=texture(backCover,vec2(1.-uv.x,uv.y)).rgb;
        else {
            vec3 w=pow(abs(restNormal),vec3(4.));
            w/=max(dot(w,vec3(1.)),.00001);
            vec3 p=restPosition+vec3(0.,0.,.105);
            vec2 board=vec2(.152,.210);
            base=w.x*texture(binding,p.yz/board).rgb+w.y*texture(binding,p.xz/board).rgb
                +w.z*texture(binding,p.xy/board).rgb;
        }
    } else if(material==2) base=vec3(.985,.954,.873);
    else if(material==3) base=vec3(.85,.80,.69);
    vec3 l=normalize(vec3(-.42,.86,-.32));
    float diffuse=.74+.27*max(dot(n,l),0.);
    float spec=pow(max(dot(n,normalize(l+vec3(0.,1.,0.))),0.),mix(75.,10.,surfaceFinish.x));
    float sheen=pow(1.-abs(n.y),3.)*(1.-.5*surfaceFinish.y);
    pixel=vec4(base*diffuse+vec3(surfaceFinish.z*.045*spec+.032*sheen),1.);
}
"""
