package com.comfyui.video.model;

import java.util.List;

/**
 * Kết quả sau khi tạo video xong
 */
public class VideoGenerationResult {

    public enum Status { SUCCESS, FAILED, TIMEOUT }

    public final Status status;
    public final String promptId;
    public final List<String> outputFilePaths; // Đường dẫn local sau khi download
    public final String errorMessage;
    public final long durationMs;

    private VideoGenerationResult(Status status, String promptId,
                                   List<String> paths, String error, long durationMs) {
        this.status = status;
        this.promptId = promptId;
        this.outputFilePaths = paths;
        this.errorMessage = error;
        this.durationMs = durationMs;
    }

    public static VideoGenerationResult success(String promptId, List<String> paths, long durationMs) {
        return new VideoGenerationResult(Status.SUCCESS, promptId, paths, null, durationMs);
    }

    public static VideoGenerationResult failed(String promptId, String error) {
        return new VideoGenerationResult(Status.FAILED, promptId, List.of(), error, 0);
    }

    public static VideoGenerationResult timeout(String promptId) {
        return new VideoGenerationResult(Status.TIMEOUT, promptId, List.of(),
            "Quá thời gian chờ. Tăng GENERATION_TIMEOUT_SECONDS trong ComfyUIConfig.", 0);
    }

    public boolean isSuccess() { return status == Status.SUCCESS; }

    @Override
    public String toString() {
        return switch (status) {
            case SUCCESS  -> String.format("✅ SUCCESS | promptId=%s | files=%s | time=%.1fs",
                                promptId, outputFilePaths, durationMs / 1000.0);
            case FAILED   -> String.format("❌ FAILED  | promptId=%s | error=%s", promptId, errorMessage);
            case TIMEOUT  -> String.format("⏰ TIMEOUT | promptId=%s", promptId);
        };
    }
}
