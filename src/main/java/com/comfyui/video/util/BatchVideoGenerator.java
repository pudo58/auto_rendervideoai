package com.comfyui.video.util;

import com.comfyui.video.client.ComfyUIClient;
import com.comfyui.video.model.VideoGenerationRequest;
import com.comfyui.video.model.VideoGenerationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * Tạo nhiều video cùng lúc hoặc tuần tự từ danh sách yêu cầu.
 *
 * <p>Lưu ý: ComfyUI xử lý tuần tự theo hàng đợi,
 * nên chạy song song chỉ có nghĩa là queue nhiều job lên cùng lúc.</p>
 */
public class BatchVideoGenerator {

    private static final Logger log = LoggerFactory.getLogger(BatchVideoGenerator.class);

    private final ComfyUIClient client;

    public BatchVideoGenerator(ComfyUIClient client) {
        this.client = client;
    }

    /**
     * Tạo nhiều video tuần tự (an toàn, ổn định hơn)
     */
    public List<VideoGenerationResult> generateSequential(List<VideoGenerationRequest> requests) {
        List<VideoGenerationResult> results = new ArrayList<>();
        int total = requests.size();

        log.info("📦 Bắt đầu batch tạo {} video (tuần tự)", total);

        for (int i = 0; i < total; i++) {
            VideoGenerationRequest req = requests.get(i);
            log.info("━━━ [{}/{}] Đang xử lý: {} ━━━", i + 1, total, req.imagePath);

            VideoGenerationResult result = client.generateVideo(req);
            results.add(result);

            if (!result.isSuccess()) {
                log.warn("  ⚠ Video {} thất bại, tiếp tục batch...", i + 1);
            }
        }

        printSummary(results);
        return results;
    }

    /**
     * Queue tất cả jobs lên ComfyUI cùng lúc, rồi lấy kết quả
     * Phù hợp khi có nhiều GPU / ComfyUI workers
     */
    public List<VideoGenerationResult> generateParallel(List<VideoGenerationRequest> requests,
                                                          int maxConcurrent) {
        log.info("📦 Bắt đầu batch tạo {} video (song song, max={})", requests.size(), maxConcurrent);

        ExecutorService executor = Executors.newFixedThreadPool(maxConcurrent);
        List<Future<VideoGenerationResult>> futures = new ArrayList<>();

        for (VideoGenerationRequest req : requests) {
            futures.add(executor.submit(() -> client.generateVideo(req)));
        }

        executor.shutdown();

        List<VideoGenerationResult> results = new ArrayList<>();
        for (Future<VideoGenerationResult> f : futures) {
            try {
                results.add(f.get());
            } catch (Exception e) {
                log.error("Lỗi khi lấy kết quả: {}", e.getMessage());
                results.add(VideoGenerationResult.failed("N/A", e.getMessage()));
            }
        }

        printSummary(results);
        return results;
    }

    private void printSummary(List<VideoGenerationResult> results) {
        long success = results.stream().filter(VideoGenerationResult::isSuccess).count();
        log.info("═══════════════════════════════════════════════");
        log.info("📊 Kết quả batch: {}/{} thành công", success, results.size());
        results.forEach(r -> log.info("  {}", r));
        log.info("═══════════════════════════════════════════════");
    }
}
