package com.comfyui.video.workflow;

import com.comfyui.video.ComfyUIConfig;
import com.comfyui.video.model.VideoGenerationRequest;

import java.util.*;

/**
 * Tạo ra các workflow JSON tương thích với ComfyUI
 * cho từng loại model (SVD, Wan Video, AnimateDiff)
 */
public class WorkflowBuilder {

    /**
     * Chọn và build workflow phù hợp với loại yêu cầu
     */
    public static Map<String, Object> build(VideoGenerationRequest req, String uploadedImageName) {
        return switch (req.workflowType) {
            case SVD          -> buildSVDWorkflow(req, uploadedImageName);
            case WAN_VIDEO    -> buildWanVideoWorkflow(req, uploadedImageName);
            case ANIMATE_DIFF -> buildAnimateDiffWorkflow(req, uploadedImageName);
        };
    }

    // ═══════════════════════════════════════════════════════════════════
    // 1. STABLE VIDEO DIFFUSION (SVD) - img2vid
    //    Model: svd.safetensors / svd_xt.safetensors
    //    Đặc điểm: Nhanh, không cần text prompt, chuyển động tự nhiên
    // ═══════════════════════════════════════════════════════════════════
    public static Map<String, Object> buildSVDWorkflow(VideoGenerationRequest req,
                                                        String imageName) {
        long seed = req.seed < 0 ? new Random().nextLong(Long.MAX_VALUE) : req.seed;
        Map<String, Object> workflow = new LinkedHashMap<>();

        // Node 1: Load ảnh đầu vào
        workflow.put("1", node("LoadImage",
            Map.of("image", imageName, "upload", "image")
        ));

        // Node 2: Load SVD model
        workflow.put("2", node("ImageOnlyCheckpointLoader",
            Map.of("ckpt_name", ComfyUIConfig.DEFAULT_SVD_MODEL)
        ));

        // Node 3: Encode ảnh thành conditioning
        workflow.put("3", node("SVD_img2vid_Conditioning",
            Map.of(
                "width",           req.frameCount > 14 ? 1024 : ComfyUIConfig.DEFAULT_WIDTH,
                "height",          req.frameCount > 14 ? 576  : ComfyUIConfig.DEFAULT_HEIGHT,
                "video_frames",    req.frameCount,
                "motion_bucket_id", req.motionBucketId,
                "fps",             req.fps,
                "augmentation_level", req.augStrength,
                "clip_vision",     link("2", 1),
                "init_image",      link("1", 0),
                "vae",             link("2", 2)
            )
        ));

        // Node 4: KSampler
        workflow.put("4", node("KSampler",
            Map.of(
                "seed",        seed,
                "steps",       req.steps,
                "cfg",         (double) req.cfg,
                "sampler_name", "euler",
                "scheduler",   "karras",
                "denoise",     1.0,
                "model",       link("2", 0),
                "positive",    link("3", 0),
                "negative",    link("3", 1),
                "latent_image", link("3", 2)
            )
        ));

        // Node 5: Decode latent → pixel frames
        workflow.put("5", node("VAEDecode",
            Map.of("samples", link("4", 0), "vae", link("2", 2))
        ));

        // Node 6: Export video
        workflow.put("6", node("VHS_VideoCombine",
            Map.of(
                "frame_rate",     req.fps,
                "loop_count",     0,
                "filename_prefix", "SVD_output",
                "format",         "video/h264-mp4",
                "pingpong",       false,
                "save_output",    true,
                "images",         link("5", 0)
            )
        ));

        return workflow;
    }

    // ═══════════════════════════════════════════════════════════════════
    // 2. WAN VIDEO img2video
    //    Model: wan2.1_i2v_480p_14B / 1.3B
    //    Đặc điểm: Hỗ trợ text prompt, chất lượng cao nhất
    // ═══════════════════════════════════════════════════════════════════
    public static Map<String, Object> buildWanVideoWorkflow(VideoGenerationRequest req,
                                                             String imageName) {
        long seed = req.seed < 0 ? new Random().nextLong(Long.MAX_VALUE) : req.seed;
        Map<String, Object> workflow = new LinkedHashMap<>();

        // Node 1: Load ảnh
        workflow.put("1", node("LoadImage",
            Map.of("image", imageName, "upload", "image")
        ));

        // Node 2: Load Wan Video model (UNet)
        workflow.put("2", node("UNETLoader",
            Map.of("unet_name", ComfyUIConfig.DEFAULT_WAN_MODEL,
                   "weight_dtype", "fp8_e4m3fn")
        ));

        // Node 3: Load CLIP
        workflow.put("3", node("CLIPLoader",
            Map.of("clip_name", "umt5-xxl-enc-bf16.safetensors",
                   "type", "wan")
        ));

        // Node 4: Load VAE
        workflow.put("4", node("VAELoader",
            Map.of("vae_name", "wan_2.1_vae.safetensors")
        ));

        // Node 5: Positive prompt encode
        workflow.put("5", node("CLIPTextEncode",
            Map.of("text", req.prompt, "clip", link("3", 0))
        ));

        // Node 6: Negative prompt encode
        workflow.put("6", node("CLIPTextEncode",
            Map.of("text", req.negativePrompt, "clip", link("3", 0))
        ));

        // Node 7: Resize ảnh đầu vào
        workflow.put("7", node("ImageResize",
            Map.of(
                "width",   832,
                "height",  480,
                "method",  "lanczos",
                "image",   link("1", 0)
            )
        ));

        // Node 8: Wan Image To Video Conditioning
        workflow.put("8", node("WanImageToVideo",
            Map.of(
                "width",        832,
                "height",       480,
                "length",       req.frameCount,
                "batch_size",   1,
                "positive",     link("5", 0),
                "negative",     link("6", 0),
                "vae",          link("4", 0),
                "start_image",  link("7", 0)
            )
        ));

        // Node 9: Sampling - FlowMatchEulerDiscreteScheduler
        workflow.put("9", node("KSampler",
            Map.of(
                "seed",         seed,
                "steps",        req.steps,
                "cfg",          (double) req.cfg,
                "sampler_name", "euler",
                "scheduler",    "simple",
                "denoise",      1.0,
                "model",        link("2", 0),
                "positive",     link("8", 0),
                "negative",     link("8", 1),
                "latent_image", link("8", 2)
            )
        ));

        // Node 10: Decode latent
        workflow.put("10", node("VAEDecode",
            Map.of("samples", link("9", 0), "vae", link("4", 0))
        ));

        // Node 11: Export video
        workflow.put("11", node("VHS_VideoCombine",
            Map.of(
                "frame_rate",      req.fps,
                "loop_count",      0,
                "filename_prefix", "WanVideo_output",
                "format",          "video/h264-mp4",
                "pingpong",        false,
                "save_output",     true,
                "images",          link("10", 0)
            )
        ));

        return workflow;
    }

    // ═══════════════════════════════════════════════════════════════════
    // 3. ANIMATEDIFF
    //    Đặc điểm: Linh hoạt, chạy với SD 1.5 checkpoints
    // ═══════════════════════════════════════════════════════════════════
    public static Map<String, Object> buildAnimateDiffWorkflow(VideoGenerationRequest req,
                                                                String imageName) {
        long seed = req.seed < 0 ? new Random().nextLong(Long.MAX_VALUE) : req.seed;
        Map<String, Object> workflow = new LinkedHashMap<>();

        // Node 1: Load SD 1.5 checkpoint
        workflow.put("1", node("CheckpointLoaderSimple",
            Map.of("ckpt_name", "v1-5-pruned-emaonly.ckpt")
        ));

        // Node 2: Load AnimateDiff motion module
        workflow.put("2", node("ADE_LoadAnimateDiffModel",
            Map.of("model_name", "mm_sd_v15_v2.ckpt",
                   "ad_settings", "None")
        ));

        // Node 3: Apply AnimateDiff
        workflow.put("3", node("ADE_ApplyAnimateDiffModel",
            Map.of(
                "motion_model",     link("2", 0),
                "start_percent",    0.0,
                "end_percent",      1.0,
                "model",            link("1", 0)
            )
        ));

        // Node 4: Load ảnh đầu vào
        workflow.put("4", node("LoadImage",
            Map.of("image", imageName, "upload", "image")
        ));

        // Node 5: VAE Encode ảnh đầu vào (img2vid)
        workflow.put("5", node("VAEEncode",
            Map.of("pixels", link("4", 0), "vae", link("1", 2))
        ));

        // Node 6: Positive CLIP
        workflow.put("6", node("CLIPTextEncode",
            Map.of("text", req.prompt, "clip", link("1", 1))
        ));

        // Node 7: Negative CLIP
        workflow.put("7", node("CLIPTextEncode",
            Map.of("text", req.negativePrompt, "clip", link("1", 1))
        ));

        // Node 8: Empty latent for batch frames
        workflow.put("8", node("EmptyLatentImage",
            Map.of("width", 512, "height", 512, "batch_size", req.frameCount)
        ));

        // Node 9: KSampler
        workflow.put("9", node("KSampler",
            Map.of(
                "seed",         seed,
                "steps",        req.steps,
                "cfg",          (double) req.cfg,
                "sampler_name", "euler_ancestral",
                "scheduler",    "linear",
                "denoise",      0.85,
                "model",        link("3", 0),
                "positive",     link("6", 0),
                "negative",     link("7", 0),
                "latent_image", link("8", 0)
            )
        ));

        // Node 10: Decode
        workflow.put("10", node("VAEDecode",
            Map.of("samples", link("9", 0), "vae", link("1", 2))
        ));

        // Node 11: Combine thành video
        workflow.put("11", node("VHS_VideoCombine",
            Map.of(
                "frame_rate",      req.fps,
                "loop_count",      0,
                "filename_prefix", "AnimateDiff_output",
                "format",          "video/h264-mp4",
                "pingpong",        false,
                "save_output",     true,
                "images",          link("10", 0)
            )
        ));

        return workflow;
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    /** Tạo một node trong workflow */
    private static Map<String, Object> node(String classType, Map<String, Object> inputs) {
        return Map.of(
            "class_type", classType,
            "inputs", new LinkedHashMap<>(inputs)
        );
    }

    /** Tạo link từ node khác: ["nodeId", outputIndex] */
    private static List<Object> link(String nodeId, int outputIndex) {
        return List.of(nodeId, outputIndex);
    }
}
