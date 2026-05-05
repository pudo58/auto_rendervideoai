package com.comfyui.video.model;

/**
 * Tham số để tạo video từ ảnh và prompt
 */
public class VideoGenerationRequest {

    /** Đường dẫn đến file ảnh đầu vào */
    public final String imagePath;

    /** Prompt mô tả chuyển động / nội dung video */
    public final String prompt;

    /** Negative prompt (những gì không muốn xuất hiện) */
    public final String negativePrompt;

    /** Loại workflow sẽ sử dụng */
    public final WorkflowType workflowType;

    /** Số frame video */
    public int frameCount;

    /** FPS đầu ra */
    public int fps;

    /** Seed (-1 = random) */
    public long seed;

    /** Mức độ chuyển động (1-255, chỉ dùng cho SVD) */
    public int motionBucketId;

    /** Augmentation strength */
    public float augStrength;

    /** CFG scale */
    public float cfg;

    /** Số bước sampling */
    public int steps;

    public enum WorkflowType {
        /** Stable Video Diffusion - nhanh, không cần prompt nhiều */
        SVD,
        /** Wan Video img2video - chất lượng cao, hỗ trợ prompt tốt */
        WAN_VIDEO,
        /** AnimateDiff - linh hoạt, nhiều LoRA */
        ANIMATE_DIFF
    }

    private VideoGenerationRequest(Builder builder) {
        this.imagePath = builder.imagePath;
        this.prompt = builder.prompt;
        this.negativePrompt = builder.negativePrompt;
        this.workflowType = builder.workflowType;
        this.frameCount = builder.frameCount;
        this.fps = builder.fps;
        this.seed = builder.seed;
        this.motionBucketId = builder.motionBucketId;
        this.augStrength = builder.augStrength;
        this.cfg = builder.cfg;
        this.steps = builder.steps;
    }

    // ─── Builder ──────────────────────────────────────────────────────────────

    public static Builder builder(String imagePath, String prompt) {
        return new Builder(imagePath, prompt);
    }

    public static class Builder {
        private final String imagePath;
        private final String prompt;
        private String negativePrompt = "blurry, low quality, distorted, deformed";
        private WorkflowType workflowType = WorkflowType.WAN_VIDEO;
        private int frameCount = 25;
        private int fps = 8;
        private long seed = -1L;
        private int motionBucketId = 127;
        private float augStrength = 0.0f;
        private float cfg = 2.5f;
        private int steps = 20;

        public Builder(String imagePath, String prompt) {
            this.imagePath = imagePath;
            this.prompt = prompt;
        }

        public Builder negativePrompt(String v)  { this.negativePrompt = v; return this; }
        public Builder workflowType(WorkflowType v) { this.workflowType = v; return this; }
        public Builder frameCount(int v)          { this.frameCount = v; return this; }
        public Builder fps(int v)                 { this.fps = v; return this; }
        public Builder seed(long v)               { this.seed = v; return this; }
        public Builder motionBucketId(int v)      { this.motionBucketId = v; return this; }
        public Builder augStrength(float v)       { this.augStrength = v; return this; }
        public Builder cfg(float v)               { this.cfg = v; return this; }
        public Builder steps(int v)               { this.steps = v; return this; }

        public VideoGenerationRequest build() {
            if (imagePath == null || imagePath.isBlank())
                throw new IllegalArgumentException("imagePath không được để trống");
            if (prompt == null || prompt.isBlank())
                throw new IllegalArgumentException("prompt không được để trống");
            return new VideoGenerationRequest(this);
        }
    }

    @Override
    public String toString() {
        return String.format(
            "VideoGenerationRequest{image='%s', prompt='%.50s...', workflow=%s, frames=%d, fps=%d}",
            imagePath, prompt, workflowType, frameCount, fps
        );
    }
}
