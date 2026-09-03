package me.w1ndy.utils.render.post.shaderhands;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import me.w1ndy.utils.render.others.RenderSampler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

public final class ShaderHandsRenderer {
    private static final int MASK_W = 256;
    private static final int MASK_H = 144;
    private static final int MASK_ALPHA_THRESHOLD = 110;
    private static final float MASK_DEPTH_MIN = 0.2f;
    private static final float MASK_DEPTH_MAX = 2.0f;

    private static final Identifier VERTEX = ShaderHandsRenderer.id("post/shaderhands/shaderhands");
    private static final Identifier PASSTHROUGH_SHADER = ShaderHandsRenderer.id("post/shaderhands/passthrough");
    private static final Identifier HANDMASK_SHADER = ShaderHandsRenderer.id("post/shaderhands/handmask");
    private static final Identifier PASSTHROUGH_PIPELINE_ID = ShaderHandsRenderer.id("pipeline/post/shaderhands/passthrough");
    private static final Identifier HANDMASK_PIPELINE_ID = ShaderHandsRenderer.id("pipeline/post/shaderhands/handmask");

    private static RenderPipeline passthroughPipeline;
    private static RenderPipeline handMaskPipeline;

    private static SimpleFramebuffer handFbo;
    private static SimpleFramebuffer maskGrid;
    private static GpuBuffer maskReadBuffer;
    private static volatile int[] handMaskCpu;
    private static volatile boolean handMaskValid;

    private static int targetWidth = -1;
    private static int targetHeight = -1;
    private static GpuTextureView prevColorOverride;
    private static GpuTextureView prevDepthOverride;
    private static boolean capturing;
    private static boolean sceneReady;
    private static boolean handReady;
    private static boolean disabledAfterError;

    private ShaderHandsRenderer() {
    }

    private static Identifier id(String string) {
        return Identifier.of((String)"w1ndy", (String)string);
    }

    private static void reset() {
        sceneReady = false;
        handReady = false;
    }

    public static void clear() {
        ShaderHandsRenderer.closeTargets();
        ShaderHandsRenderer.closeBuffers();
        ShaderHandsRenderer.reset();
    }

    private static void init() {
        if (disabledAfterError) {
            return;
        }
        try {
            if (passthroughPipeline == null) {
                passthroughPipeline = RenderPipelines.register((RenderPipeline)RenderPipeline.builder((RenderPipeline.Snippet[])new RenderPipeline.Snippet[0]).withLocation(PASSTHROUGH_PIPELINE_ID).withVertexShader(VERTEX).withFragmentShader(PASSTHROUGH_SHADER).withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES).withSampler("HandTex").withBlend(new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA)).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false).build());
            }
            if (handMaskPipeline == null) {
                handMaskPipeline = RenderPipelines.register((RenderPipeline)RenderPipeline.builder((RenderPipeline.Snippet[])new RenderPipeline.Snippet[0]).withLocation(HANDMASK_PIPELINE_ID).withVertexShader(VERTEX).withFragmentShader(HANDMASK_SHADER).withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES).withSampler("HandTex").withSampler("HandDepth").withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false).build());
            }
        }
        catch (Throwable throwable) {
            ShaderHandsRenderer.fail();
        }
    }

    private static SimpleFramebuffer destroy(SimpleFramebuffer simpleFramebuffer) {
        if (simpleFramebuffer != null) {
            simpleFramebuffer.delete();
        }
        return null;
    }

    private static void fail() {
        disabledAfterError = true;
        if (capturing) {
            RenderSystem.outputColorTextureOverride = prevColorOverride;
            RenderSystem.outputDepthTextureOverride = prevDepthOverride;
            capturing = false;
        }
        ShaderHandsRenderer.closeTargets();
        ShaderHandsRenderer.closeBuffers();
        ShaderHandsRenderer.reset();
    }

    private static GpuBuffer closeBuffer(GpuBuffer gpuBuffer) {
        if (gpuBuffer != null) {
            gpuBuffer.close();
        }
        return null;
    }

    public static void captureScene() {
        Framebuffer framebuffer;
        if (disabledAfterError) {
            return;
        }
        MinecraftClient minecraftClient = MinecraftClient.getInstance();
        Framebuffer framebuffer2 = framebuffer = minecraftClient != null ? minecraftClient.getFramebuffer() : null;
        if (framebuffer == null || framebuffer.getColorAttachment() == null || framebuffer.getColorAttachmentView() == null) {
            return;
        }
        ShaderHandsRenderer.init();
        if (passthroughPipeline == null || handMaskPipeline == null || !ShaderHandsRenderer.ensureTargets(framebuffer.textureWidth, framebuffer.textureHeight)) {
            return;
        }
        try {
            RenderPass renderPass;
            CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
            if (handFbo != null && (renderPass = commandEncoder.createRenderPass(() -> "w1ndy:shader_hands_clear", handFbo.getColorAttachmentView(), OptionalInt.of(0), handFbo.getDepthAttachmentView(), OptionalDouble.of(1.0))) != null) {
                renderPass.close();
            }
            handReady = false;
            sceneReady = true;
        }
        catch (Throwable throwable) {
            ShaderHandsRenderer.fail();
        }
    }

    public static boolean beginHandCapture() {
        Framebuffer framebuffer;
        if (disabledAfterError || !sceneReady) {
            return false;
        }
        MinecraftClient minecraftClient = MinecraftClient.getInstance();
        Framebuffer framebuffer2 = framebuffer = minecraftClient != null ? minecraftClient.getFramebuffer() : null;
        if (framebuffer == null) {
            return false;
        }
        ShaderHandsRenderer.init();
        if (!ShaderHandsRenderer.ensureTargets(framebuffer.textureWidth, framebuffer.textureHeight) || handFbo == null) {
            return false;
        }
        try {
            prevColorOverride = RenderSystem.outputColorTextureOverride;
            prevDepthOverride = RenderSystem.outputDepthTextureOverride;
            RenderSystem.outputColorTextureOverride = handFbo.getColorAttachmentView();
            RenderSystem.outputDepthTextureOverride = handFbo.getDepthAttachmentView();
            capturing = true;
            return true;
        }
        catch (Throwable throwable) {
            ShaderHandsRenderer.fail();
            return false;
        }
    }

    public static void endHandCapture() {
        if (!capturing) {
            return;
        }
        RenderSystem.outputColorTextureOverride = prevColorOverride;
        RenderSystem.outputDepthTextureOverride = prevDepthOverride;
        prevColorOverride = null;
        prevDepthOverride = null;
        capturing = false;
        handReady = true;
    }

    public static boolean isCapturing() {
        return capturing;
    }

    public static void compositePlain() {
        Framebuffer framebuffer;
        if (disabledAfterError || !handReady) {
            handReady = false;
            return;
        }
        MinecraftClient minecraftClient = MinecraftClient.getInstance();
        Framebuffer framebuffer2 = framebuffer = minecraftClient != null ? minecraftClient.getFramebuffer() : null;
        if (framebuffer == null || framebuffer.getColorAttachmentView() == null || passthroughPipeline == null || handFbo == null) {
            handReady = false;
            return;
        }
        try {
            CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass renderPass = commandEncoder.createRenderPass(() -> "w1ndy:shader_hands_plain", framebuffer.getColorAttachmentView(), OptionalInt.empty());){
                renderPass.setPipeline(passthroughPipeline);
                renderPass.bindTexture("HandTex", handFbo.getColorAttachmentView(), RenderSampler.linear());
                renderPass.draw(0, 6);
            }
        }
        catch (Throwable throwable) {
            ShaderHandsRenderer.fail();
        }
        finally {
            handReady = false;
        }
    }

    public static void updateHandMask() {
        if (disabledAfterError || handFbo == null || handMaskPipeline == null || handFbo.getDepthAttachmentView() == null) {
            return;
        }
        try {
            if (maskGrid == null) {
                maskGrid = new SimpleFramebuffer("w1ndy_hand_mask_grid", 256, 144, false);
            }
            CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass renderPass = commandEncoder.createRenderPass(() -> "w1ndy:hand_mask_grid", maskGrid.getColorAttachmentView(), OptionalInt.of(0));){
                renderPass.setPipeline(handMaskPipeline);
                renderPass.bindTexture("HandTex", handFbo.getColorAttachmentView(), RenderSampler.linear());
                renderPass.bindTexture("HandDepth", handFbo.getDepthAttachmentView(), RenderSampler.linear());
                renderPass.draw(0, 6);
            }
            GpuTexture maskGridTex = maskGrid.getColorAttachment();
            if (maskGridTex == null) {
                return;
            }
            int n = maskGridTex.getFormat().pixelSize();
            int n2 = 36864 * n;
            if (maskReadBuffer == null || maskReadBuffer.isClosed()) {
                maskReadBuffer = RenderSystem.getDevice().createBuffer(() -> "w1ndy:hand_mask_read", 9, (long)n2);
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(maskGridTex, maskReadBuffer, 0L, () -> {
                try {
                    CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                    try (GpuBuffer.MappedView mappedView = encoder.mapBuffer(maskReadBuffer, true, false);){
                        ByteBuffer byteBuffer = mappedView.data();
                        int[] nArray = new int[36864];
                        for (int i = 0; i < 144; ++i) {
                            for (int j = 0; j < 256; ++j) {
                                nArray[i * 256 + j] = byteBuffer.getInt((j + i * 256) * n);
                            }
                        }
                        handMaskCpu = nArray;
                        handMaskValid = true;
                    }
                }
                catch (Throwable throwable) {
                }
            }, 0);
        }
        catch (Throwable throwable) {
        }
    }

    public static float handDepthAt(float f, float f2, float f3, float f4) {
        int[] nArray = handMaskCpu;
        if (!handMaskValid || nArray == null || f3 < 0.5f || f4 < 0.5f) {
            return -1.0f;
        }
        int n = Math.max(0, Math.min(255, (int)(f / f3 * 256.0f)));
        int n2 = Math.max(0, Math.min(143, (int)(f2 / f4 * 144.0f)));
        int n3 = 143 - n2;
        int n4 = nArray[n3 * 256 + n];
        if ((n4 >>> 24 & 0xFF) < 110) {
            return -1.0f;
        }
        int n5 = n4 & 0xFF;
        if (n5 <= 0 || n5 >= 255) {
            return -1.0f;
        }
        return 0.2f + (float)n5 / 255.0f * 1.8f;
    }

    public static boolean isHandCoveredAt(float f, float f2, float f3, float f4) {
        int[] nArray = handMaskCpu;
        if (!handMaskValid || nArray == null || f3 < 0.5f || f4 < 0.5f) {
            return false;
        }
        int n = Math.max(0, Math.min(255, (int)(f / f3 * 256.0f)));
        int n2 = Math.max(0, Math.min(143, (int)(f2 / f4 * 144.0f)));
        int n3 = 143 - n2;
        int n4 = nArray[n3 * 256 + n];
        return (n4 >>> 24 & 0xFF) >= 110;
    }

    private static void closeBuffers() {
        maskReadBuffer = ShaderHandsRenderer.closeBuffer(maskReadBuffer);
    }

    private static void closeTargets() {
        handFbo = ShaderHandsRenderer.destroy(handFbo);
        maskGrid = ShaderHandsRenderer.destroy(maskGrid);
        handMaskValid = false;
        targetWidth = -1;
        targetHeight = -1;
    }

    private static boolean ensureTargets(int n, int n2) {
        GpuDevice gpuDevice = RenderSystem.tryGetDevice();
        if (gpuDevice == null || n <= 0 || n2 <= 0) {
            return false;
        }
        if (handFbo != null && targetWidth == n && targetHeight == n2) {
            return true;
        }
        ShaderHandsRenderer.closeTargets();
        handFbo = new SimpleFramebuffer("w1ndy_shader_hands_hand", n, n2, true);
        targetWidth = n;
        targetHeight = n2;
        return true;
    }
}
