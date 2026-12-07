package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.khronos.webgl.Int32Array
import org.khronos.webgl.get
import kotlin.math.max
import kotlin.time.TimeSource

private const val GL_SEED_TEX_WIDTH = 1024

private const val GL_SEED_VS: String = """#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_seedTex;
uniform int u_width;
uniform int u_height;
uniform int u_nSeeds;
flat out uint v_seedId;
void main() {
  uint seedId = uint(gl_VertexID);
  if (int(seedId) >= u_nSeeds) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    v_seedId = 0u;
    return;
  }
  int tx = int(seedId % 1024u);
  int ty = int(seedId / 1024u);
  vec2 p = texelFetch(u_seedTex, ivec2(tx, ty), 0).rg;
  float px = clamp(p.x, 0.001, float(u_width) - 0.001);
  float py = clamp(p.y, 0.001, float(u_height) - 0.001);
  float x = (px / float(u_width)) * 2.0 - 1.0;
  float y = (py / float(u_height)) * 2.0 - 1.0;
  gl_Position = vec4(x, y, 0.0, 1.0);
  gl_PointSize = 1.0;
  v_seedId = seedId;
}
"""

private const val GL_SEED_FS: String = """#version 300 es
precision highp float;
precision highp int;
flat in uint v_seedId;
out vec4 fragColor;
void main() {
  float r = float((v_seedId >> 0u) & 0xFFu) / 255.0;
  float g = float((v_seedId >> 8u) & 0xFFu) / 255.0;
  float b = float((v_seedId >> 16u) & 0xFFu) / 255.0;
  float a = float((v_seedId >> 24u) & 0xFFu) / 255.0;
  fragColor = vec4(r, g, b, a);
}
"""

private const val GL_FULLSCREEN_VS: String = """#version 300 es
void main() {
  float x = float((gl_VertexID & 1) << 2) - 1.0;
  float y = float((gl_VertexID & 2) << 1) - 1.0;
  gl_Position = vec4(x, y, 0.0, 1.0);
}
"""

private const val GL_JFA_FS: String = """#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_seedTex;
uniform sampler2D u_srcIds;
uniform int u_width;
uniform int u_height;
uniform int u_step;
out vec4 fragColor;

vec2 load_seed_pos(uint seedId) {
  int tx = int(seedId % 1024u);
  int ty = int(seedId / 1024u);
  return texelFetch(u_seedTex, ivec2(tx, ty), 0).rg;
}

float dist2(vec2 a, vec2 b) {
  vec2 d = a - b;
  return dot(d, d);
}

uint decode_id(vec4 rgba) {
  uint r = uint(rgba.r * 255.0 + 0.5);
  uint g = uint(rgba.g * 255.0 + 0.5);
  uint b = uint(rgba.b * 255.0 + 0.5);
  uint a = uint(rgba.a * 255.0 + 0.5);
  return r | (g << 8u) | (b << 16u) | (a << 24u);
}

void main() {
  ivec2 gid = ivec2(gl_FragCoord.xy);
  if (gid.x >= u_width || gid.y >= u_height) {
    fragColor = vec4(1.0, 1.0, 1.0, 1.0);
    return;
  }
  vec2 p = gl_FragCoord.xy;
  uint bestId = decode_id(texelFetch(u_srcIds, gid, 0));
  float bestD2 = 3.4e38;
  if (bestId != 0xFFFFFFFFu) {
    bestD2 = dist2(p, load_seed_pos(bestId));
  }

  int s = u_step;
  ivec2 offs[8] = ivec2[8](
    ivec2(s, 0), ivec2(-s, 0), ivec2(0, s), ivec2(0, -s),
    ivec2(s, s), ivec2(s, -s), ivec2(-s, s), ivec2(-s, -s)
  );
  for (int i = 0; i < 8; i++) {
    ivec2 q = gid + offs[i];
    if (q.x < 0 || q.y < 0 || q.x >= u_width || q.y >= u_height) {
      continue;
    }
    uint cand = decode_id(texelFetch(u_srcIds, q, 0));
    if (cand != 0xFFFFFFFFu) {
      float d2 = dist2(p, load_seed_pos(cand));
      if (d2 < bestD2) {
        bestD2 = d2;
        bestId = cand;
      }
    }
  }

  float r = float((bestId >> 0u) & 0xFFu) / 255.0;
  float g = float((bestId >> 8u) & 0xFFu) / 255.0;
  float b = float((bestId >> 16u) & 0xFFu) / 255.0;
  float a = float((bestId >> 24u) & 0xFFu) / 255.0;
  fragColor = vec4(r, g, b, a);
}
"""

private const val GL_SHADE_FS: String = """#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_ids;
uniform sampler2D u_colorTex;
uniform int u_width;
uniform int u_height;
uniform int u_nSeeds;
out vec4 fragColor;

uint decode_id(vec4 rgba) {
  uint r = uint(rgba.r * 255.0 + 0.5);
  uint g = uint(rgba.g * 255.0 + 0.5);
  uint b = uint(rgba.b * 255.0 + 0.5);
  uint a = uint(rgba.a * 255.0 + 0.5);
  return r | (g << 8u) | (b << 16u) | (a << 24u);
}

void main() {
  ivec2 gid = ivec2(gl_FragCoord.xy);
  if (gid.x >= u_width || gid.y >= u_height) {
    fragColor = vec4(0.0, 0.0, 0.0, 1.0);
    return;
  }
  uint seedId = decode_id(texelFetch(u_ids, gid, 0));
  if (seedId == 0xFFFFFFFFu || int(seedId) >= u_nSeeds) {
    fragColor = vec4(0.0, 0.0, 0.0, 1.0);
    return;
  }
  int tx = int(seedId % 1024u);
  int ty = int(seedId / 1024u);
  fragColor = texelFetch(u_colorTex, ivec2(tx, ty), 0);
}
"""

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """(width, height, seedVsSrc, seedFsSrc, fullVsSrc, jfaFsSrc, shadeFsSrc) => {
  try {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const gl = canvas.getContext('webgl2', {
      alpha: true,
      antialias: false,
      depth: false,
      stencil: false,
      preserveDrawingBuffer: false,
    });
    if (!gl) return null;

    const compileShader = (type, src) => {
      const sh = gl.createShader(type);
      if (!sh) return null;
      gl.shaderSource(sh, src);
      gl.compileShader(sh);
      if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
        gl.deleteShader(sh);
        return null;
      }
      return sh;
    };

    const linkProgram = (vsSrc, fsSrc) => {
      const vs = compileShader(gl.VERTEX_SHADER, vsSrc);
      const fs = compileShader(gl.FRAGMENT_SHADER, fsSrc);
      if (!vs || !fs) {
        if (vs) gl.deleteShader(vs);
        if (fs) gl.deleteShader(fs);
        return null;
      }
      const prog = gl.createProgram();
      if (!prog) {
        gl.deleteShader(vs);
        gl.deleteShader(fs);
        return null;
      }
      gl.attachShader(prog, vs);
      gl.attachShader(prog, fs);
      gl.linkProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
        gl.deleteProgram(prog);
        return null;
      }
      return prog;
    };

    const seedProg = linkProgram(seedVsSrc, seedFsSrc);
    const jfaProg = linkProgram(fullVsSrc, jfaFsSrc);
    const shadeProg = linkProgram(fullVsSrc, shadeFsSrc);
    if (!seedProg || !jfaProg || !shadeProg) {
      if (seedProg) gl.deleteProgram(seedProg);
      if (jfaProg) gl.deleteProgram(jfaProg);
      if (shadeProg) gl.deleteProgram(shadeProg);
      return null;
    }

    const createNearestTex = () => {
      const t = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, t);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      return t;
    };

    const idsA = createNearestTex();
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, width, height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    const idsB = createNearestTex();
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, width, height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    const colorOutTex = createNearestTex();
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, width, height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);

    const makeFbo = (tex) => {
      const fb = gl.createFramebuffer();
      gl.bindFramebuffer(gl.FRAMEBUFFER, fb);
      gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0);
      if (gl.checkFramebufferStatus(gl.FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) {
        gl.deleteFramebuffer(fb);
        return null;
      }
      return fb;
    };

    const fbA = makeFbo(idsA);
    const fbB = makeFbo(idsB);
    const fbColor = makeFbo(colorOutTex);
    if (!fbA || !fbB || !fbColor) {
      if (fbA) gl.deleteFramebuffer(fbA);
      if (fbB) gl.deleteFramebuffer(fbB);
      if (fbColor) gl.deleteFramebuffer(fbColor);
      gl.deleteTexture(idsA);
      gl.deleteTexture(idsB);
      gl.deleteTexture(colorOutTex);
      gl.deleteProgram(seedProg);
      gl.deleteProgram(jfaProg);
      gl.deleteProgram(shadeProg);
      return null;
    }

    const seedTex = createNearestTex();
    const colorTex = createNearestTex();
    const vao = gl.createVertexArray();

    gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
    gl.pixelStorei(gl.PACK_ALIGNMENT, 1);
    gl.disable(gl.BLEND);
    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    gl.disable(gl.SCISSOR_TEST);
    gl.colorMask(true, true, true, true);
    gl.viewport(0, 0, width, height);

    const readBuf = new Uint8Array(width * height * 4);
    const readInt32 = new Int32Array(readBuf.buffer);

    return {
      gl,
      width,
      height,
      vao,
      seedProg,
      jfaProg,
      shadeProg,
      seedUniforms: {
        seedTex: gl.getUniformLocation(seedProg, 'u_seedTex'),
        width: gl.getUniformLocation(seedProg, 'u_width'),
        height: gl.getUniformLocation(seedProg, 'u_height'),
        nSeeds: gl.getUniformLocation(seedProg, 'u_nSeeds'),
      },
      jfaUniforms: {
        seedTex: gl.getUniformLocation(jfaProg, 'u_seedTex'),
        srcIds: gl.getUniformLocation(jfaProg, 'u_srcIds'),
        width: gl.getUniformLocation(jfaProg, 'u_width'),
        height: gl.getUniformLocation(jfaProg, 'u_height'),
        step: gl.getUniformLocation(jfaProg, 'u_step'),
      },
      shadeUniforms: {
        ids: gl.getUniformLocation(shadeProg, 'u_ids'),
        colorTex: gl.getUniformLocation(shadeProg, 'u_colorTex'),
        width: gl.getUniformLocation(shadeProg, 'u_width'),
        height: gl.getUniformLocation(shadeProg, 'u_height'),
        nSeeds: gl.getUniformLocation(shadeProg, 'u_nSeeds'),
      },
      idsA,
      idsB,
      colorOutTex,
      fbA,
      fbB,
      fbColor,
      seedTex,
      colorTex,
      texHeight: 0,
      seedUpload: null,
      colorUpload: null,
      readBuf,
      readInt32,
    };
  } catch (_e) {
    return null;
  }
}"""
)
private external fun createWebGl2State(
    width: Int,
    height: Int,
    seedVs: String,
    seedFs: String,
    fullVs: String,
    jfaFs: String,
    shadeFs: String,
): JsAny?

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(state, newTexHeight) => { const gl = state.gl; state.texHeight = newTexHeight; state.seedUpload = new Float32Array(1024 * newTexHeight * 2); state.colorUpload = new Float32Array(1024 * newTexHeight * 4); gl.bindTexture(gl.TEXTURE_2D, state.seedTex); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RG32F, 1024, newTexHeight, 0, gl.RG, gl.FLOAT, null); gl.bindTexture(gl.TEXTURE_2D, state.colorTex); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA32F, 1024, newTexHeight, 0, gl.RGBA, gl.FLOAT, null); }")
private external fun allocateWebGl2SeedTextures(state: JsAny, newTexHeight: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(state) => state.colorUpload")
private external fun getColorUploadBuffer(state: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(state) => state.seedUpload")
private external fun getSeedUploadBuffer(state: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(arr, index, value) => { arr[index] = value; }")
private external fun float32Set(arr: JsAny, index: Int, value: Float)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Int32Array(len)")
private external fun createInt32Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(arr, index, value) => { arr[index] = value; }")
private external fun int32Set(arr: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(state) => { const gl = state.gl; gl.bindTexture(gl.TEXTURE_2D, state.colorTex); gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, 1024, state.texHeight, gl.RGBA, gl.FLOAT, state.colorUpload); }")
private external fun uploadWebGl2ColorTexture(state: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """(state, seedCount, stepsArr) => {
  const gl = state.gl;
  gl.bindVertexArray(state.vao);

  gl.bindTexture(gl.TEXTURE_2D, state.seedTex);
  gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, 1024, state.texHeight, gl.RG, gl.FLOAT, state.seedUpload);

  // Pass 1: Clear idsA to 0xFFFFFFFF
  gl.bindFramebuffer(gl.FRAMEBUFFER, state.fbA);
  gl.clearColor(1.0, 1.0, 1.0, 1.0);
  gl.clear(gl.COLOR_BUFFER_BIT);

  // Pass 2: Seed splat into idsA
  gl.useProgram(state.seedProg);
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, state.seedTex);
  gl.uniform1i(state.seedUniforms.seedTex, 0);
  gl.uniform1i(state.seedUniforms.width, state.width);
  gl.uniform1i(state.seedUniforms.height, state.height);
  gl.uniform1i(state.seedUniforms.nSeeds, seedCount);
  gl.drawArrays(gl.POINTS, 0, seedCount);

  // Pass 3: JFA ping-pong A <-> B
  gl.useProgram(state.jfaProg);
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, state.seedTex);
  gl.uniform1i(state.jfaUniforms.seedTex, 0);
  gl.uniform1i(state.jfaUniforms.width, state.width);
  gl.uniform1i(state.jfaUniforms.height, state.height);

  let flip = false;
  for (let i = 0; i < stepsArr.length; i++) {
    const targetFb = !flip ? state.fbB : state.fbA;
    const srcTex = !flip ? state.idsA : state.idsB;
    gl.bindFramebuffer(gl.FRAMEBUFFER, targetFb);
    if (i === 0) {
      gl.clearColor(1.0, 1.0, 1.0, 1.0);
      gl.clear(gl.COLOR_BUFFER_BIT);
    }
    gl.activeTexture(gl.TEXTURE1);
    gl.bindTexture(gl.TEXTURE_2D, srcTex);
    gl.uniform1i(state.jfaUniforms.srcIds, 1);
    gl.uniform1i(state.jfaUniforms.step, stepsArr[i]);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    flip = !flip;
  }

  const finalIdsTex = flip ? state.idsB : state.idsA;

  // Pass 4: Shade final IDs to RGBA8 color texture
  gl.bindFramebuffer(gl.FRAMEBUFFER, state.fbColor);
  gl.useProgram(state.shadeProg);
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, finalIdsTex);
  gl.uniform1i(state.shadeUniforms.ids, 0);
  gl.activeTexture(gl.TEXTURE1);
  gl.bindTexture(gl.TEXTURE_2D, state.colorTex);
  gl.uniform1i(state.shadeUniforms.colorTex, 1);
  gl.uniform1i(state.shadeUniforms.width, state.width);
  gl.uniform1i(state.shadeUniforms.height, state.height);
  gl.uniform1i(state.shadeUniforms.nSeeds, seedCount);
  gl.drawArrays(gl.TRIANGLES, 0, 3);

  gl.readPixels(0, 0, state.width, state.height, gl.RGBA, gl.UNSIGNED_BYTE, state.readBuf);
  gl.bindFramebuffer(gl.FRAMEBUFFER, null);
  gl.bindVertexArray(null);
  return state.readInt32;
}"""
)
private external fun renderAndReadWebGl2(
    state: JsAny,
    seedCount: Int,
    stepsArr: JsAny,
): Int32Array

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """(state) => {
  const gl = state.gl;
  gl.deleteFramebuffer(state.fbA);
  gl.deleteFramebuffer(state.fbB);
  gl.deleteFramebuffer(state.fbColor);
  gl.deleteTexture(state.idsA);
  gl.deleteTexture(state.idsB);
  gl.deleteTexture(state.colorOutTex);
  gl.deleteTexture(state.seedTex);
  gl.deleteTexture(state.colorTex);
  gl.deleteVertexArray(state.vao);
  gl.deleteProgram(state.seedProg);
  gl.deleteProgram(state.jfaProg);
  gl.deleteProgram(state.shadeProg);
}"""
)
private external fun destroyWebGl2State(state: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
class WebGl2VoronoiRenderer private constructor(
    private val config: VoronoiRenderConfig,
    private val state: JsAny,
    private val stepsJs: JsAny,
) : VoronoiRenderer {

    private var texHeight: Int = 0
    private var isClosed: Boolean = false
    private var inFlight: Boolean = false
    private val cpuRgba: ByteArray = ByteArray(config.totalBytes)

    override val backendName: String = "WebGL2"
    override val width: Int get() = config.width
    override val height: Int get() = config.height
    override var seedCount: Int = 0
        private set
    override var droppedReadbackFrames: Long = 0L
        private set

    override fun uploadColors(colors: FloatArray, seedCount: Int) {
        check(!isClosed) { "WebGl2VoronoiRenderer is closed" }
        require(seedCount > 0) { "seedCount must be positive: $seedCount" }
        require(colors.size >= seedCount * 4) {
            "Expected at least ${seedCount * 4} color floats, got ${colors.size}"
        }

        val requiredHeight = max(1, (seedCount + GL_SEED_TEX_WIDTH - 1) / GL_SEED_TEX_WIDTH)
        if (requiredHeight != texHeight) {
            texHeight = requiredHeight
            allocateWebGl2SeedTextures(state, requiredHeight)
        }

        this.seedCount = seedCount
        val colorBuf = getColorUploadBuffer(state)
        val count = seedCount * 4
        for (i in 0 until count) {
            float32Set(colorBuf, i, colors[i])
        }
        uploadWebGl2ColorTexture(state)
    }

    override suspend fun renderFrameToRgba(
        positions: FloatArray,
        logicalSize: Int,
        destination: ByteArray,
    ): FrameMetrics {
        check(!isClosed) { "WebGl2VoronoiRenderer is closed" }
        require(destination.size == config.totalBytes) {
            "Expected ${config.totalBytes} destination bytes, got ${destination.size}"
        }
        val count = seedCount
        require(count > 0) { "Call uploadColors() with seedCount > 0 before rendering" }
        require(logicalSize > 0) { "logicalSize must be positive: $logicalSize" }
        require(positions.size >= count * 2) {
            "Expected at least ${count * 2} position floats, got ${positions.size}"
        }

        val totalStart = TimeSource.Monotonic.markNow()
        val scaleX = config.width.toFloat() / logicalSize.toFloat()
        val scaleY = config.height.toFloat() / logicalSize.toFloat()
        val seedBuf = getSeedUploadBuffer(state)
        val floatCount = count * 2
        var i = 0
        while (i < floatCount) {
            float32Set(seedBuf, i, positions[i] * scaleX)
            float32Set(seedBuf, i + 1, positions[i + 1] * scaleY)
            i += 2
        }

        val readbackStart = TimeSource.Monotonic.markNow()
        val intView = renderAndReadWebGl2(state, count, stepsJs)
        val intCount = destination.size / 4
        var outIdx = 0
        for (idx in 0 until intCount) {
            val word = intView[idx]
            destination[outIdx] = (word and 0xFF).toByte()
            destination[outIdx + 1] = ((word ushr 8) and 0xFF).toByte()
            destination[outIdx + 2] = ((word ushr 16) and 0xFF).toByte()
            destination[outIdx + 3] = ((word ushr 24) and 0xFF).toByte()
            outIdx += 4
        }

        val readbackMs = readbackStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
        val totalMs = totalStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
        return FrameMetrics(
            renderAndReadbackMs = totalMs,
            readbackOnlyMs = readbackMs,
            droppedReadbackFrames = droppedReadbackFrames,
        )
    }

    override fun trySubmitFrame(
        positions: FloatArray,
        logicalSize: Int,
        readbackScope: CoroutineScope,
        onFrameReady: (rgba: ByteArray, metrics: FrameMetrics) -> Unit,
        onError: (Throwable) -> Unit,
    ): Boolean {
        if (isClosed) return false
        if (inFlight) {
            droppedReadbackFrames++
            return false
        }
        inFlight = true
        readbackScope.launch {
            try {
                val metrics = renderFrameToRgba(positions, logicalSize, cpuRgba)
                if (!isClosed) {
                    onFrameReady(cpuRgba, metrics)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (!isClosed) {
                    onError(t)
                }
            } finally {
                inFlight = false
            }
        }
        return true
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        destroyWebGl2State(state)
    }

    companion object {
        fun create(
            config: VoronoiRenderConfig = VoronoiRenderConfig(),
        ): WebGl2VoronoiRenderer? {
            val state = createWebGl2State(
                width = config.width,
                height = config.height,
                seedVs = GL_SEED_VS,
                seedFs = GL_SEED_FS,
                fullVs = GL_FULLSCREEN_VS,
                jfaFs = GL_JFA_FS,
                shadeFs = GL_SHADE_FS,
            ) ?: return null

            val steps = computeJfaSteps(config.width, config.height)
            val stepsJs = createInt32Array(steps.size)
            for (i in steps.indices) {
                int32Set(stepsJs, i, steps[i])
            }
            return WebGl2VoronoiRenderer(config, state, stepsJs)
        }
    }
}
