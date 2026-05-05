package com.comfyui.video;

import com.comfyui.video.client.ComfyUIClient;
import com.comfyui.video.model.VideoGenerationRequest;
import com.comfyui.video.model.VideoGenerationRequest.WorkflowType;
import com.comfyui.video.model.VideoGenerationResult;
import com.comfyui.video.util.BatchVideoGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * ╔══════════════════════════════════════════════════════════════╗
 * ║           ComfyUI Video Generator - Entry Point              ║
 * ║  Tự động tạo video từ ảnh + prompt qua ComfyUI API           ║
 * ╚══════════════════════════════════════════════════════════════╝
 *
 * Yêu cầu:
 *  1. ComfyUI đang chạy tại http://127.0.0.1:8188
 *  2. Đã cài custom node: ComfyUI-VideoHelperSuite (VHS_VideoCombine)
 *  3. Đã download model phù hợp (SVD, WanVideo, hoặc AnimateDiff)
 *
 * Cách chạy:
 *  mvn package
 *  java -jar target/comfyui-video-generator-1.0.0.jar
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) throws Exception {

        log.info("╔══════════════════════════════════════════╗");
        log.info("║   ComfyUI Video Generator v1.0           ║");
        log.info("╚══════════════════════════════════════════╝");

        try (ComfyUIClient client = new ComfyUIClient()) {

            // ── Kiểm tra server ──────────────────────────────────────
            if (!client.isServerAlive()) {
                log.error("❌ Không thể kết nối ComfyUI tại {}", ComfyUIConfig.SERVER_URL);
                log.error("   Hãy khởi động ComfyUI trước: python main.py --listen");
                System.exit(1);
            }
            log.info("✅ Đã kết nối ComfyUI tại {}", ComfyUIConfig.SERVER_URL);

            // ────────────────────────────────────────────────────────
            // VÍ DỤ 1: Tạo 1 video với Wan Video (chất lượng cao)
            // ────────────────────────────────────────────────────────
            example1_WanVideo(client);

            // ────────────────────────────────────────────────────────
            // VÍ DỤ 2: Tạo video với Stable Video Diffusion (nhanh)
            // ────────────────────────────────────────────────────────
            // example2_SVD(client);

            // ────────────────────────────────────────────────────────
            // VÍ DỤ 3: Batch - tạo nhiều video tuần tự
            // ────────────────────────────────────────────────────────
            // example3_Batch(client);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // Ví dụ 1: Wan Video img2video - hỗ trợ prompt mạnh
    // ══════════════════════════════════════════════════════════════════
    static void example1_WanVideo(ComfyUIClient client) {
        VideoGenerationRequest request = VideoGenerationRequest
            .builder(
                "./input/my_photo.jpg",               // ← Đổi thành đường dẫn ảnh của bạn
                "A beautiful woman walking in a cherry blossom park, " +
                "petals falling gently, soft breeze, cinematic motion, 4K"
            )
            .negativePrompt("blurry, distorted face, bad anatomy, ugly, deformed")
            .workflowType(WorkflowType.WAN_VIDEO)
            .frameCount(81)     // 81 frames ≈ 10 giây @ 8fps
            .fps(8)
            .steps(20)
            .cfg(2.5f)
            .seed(-1L)          // -1 = random seed
            .build();

        VideoGenerationResult result = client.generateVideo(request);

        if (result.isSuccess()) {
            log.info("🎉 Video được tạo tại:");
            result.outputFilePaths.forEach(p -> log.info("   → {}", p));
        } else {
            log.error("💥 Thất bại: {}", result.errorMessage);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // Ví dụ 2: Stable Video Diffusion - nhanh, không cần prompt nhiều
    // ══════════════════════════════════════════════════════════════════
    static void example2_SVD(ComfyUIClient client) {
        VideoGenerationRequest request = VideoGenerationRequest
            .builder(
                "./input/landscape.png",
                ""  // SVD không cần text prompt
            )
            .workflowType(WorkflowType.SVD)
            .frameCount(25)           // SVD standard = 25 frames
            .fps(7)
            .motionBucketId(127)      // 127 = chuyển động trung bình
            .augStrength(0.0f)
            .steps(25)
            .cfg(2.5f)
            .build();

        VideoGenerationResult result = client.generateVideo(request);
        log.info("Kết quả SVD: {}", result);
    }

    // ══════════════════════════════════════════════════════════════════
    // Ví dụ 3: Batch - tạo nhiều video từ danh sách
    // ══════════════════════════════════════════════════════════════════
    static void example3_Batch(ComfyUIClient client) {
        List<VideoGenerationRequest> jobs = List.of(
            VideoGenerationRequest.builder("./input/img1.jpg",
                "Waves crashing on a rocky shore, dramatic lighting, stormy sky")
                .workflowType(WorkflowType.WAN_VIDEO).frameCount(49).build(),

            VideoGenerationRequest.builder("./input/img2.jpg",
                "A cat playing with a ball of yarn, playful, living room setting")
                .workflowType(WorkflowType.SVD).frameCount(25).build(),

            VideoGenerationRequest.builder("./input/img3.png",
                "Time-lapse of clouds moving over mountains, golden hour")
                .workflowType(WorkflowType.WAN_VIDEO).frameCount(81).steps(25).build()
        );

        BatchVideoGenerator batch = new BatchVideoGenerator(client);
        List<VideoGenerationResult> results = batch.generateSequential(jobs);

        log.info("✅ Hoàn thành batch: {}/{} thành công",
            results.stream().filter(VideoGenerationResult::isSuccess).count(),
            results.size());
    }
}
