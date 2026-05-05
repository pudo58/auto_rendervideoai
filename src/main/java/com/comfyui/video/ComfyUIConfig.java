package com.comfyui.video;

/**
 * Cấu hình kết nối tới ComfyUI server
 */
public class ComfyUIConfig {

    // ═══════════════════════════════════════════════════════════
    //  ⚙️  THAY ĐỔI CÁC GIÁ TRỊ NÀY CHO PHÙ HỢP VỚI SERVER CỦA BẠN
    // ═══════════════════════════════════════════════════════════

    /** URL của ComfyUI server (mặc định chạy local) */
    public static final String SERVER_URL = "http://127.0.0.1:8188";

    /** WebSocket URL để nhận progress real-time */
    public static final String WS_URL = "ws://127.0.0.1:8188/ws";

    /** Client ID duy nhất (UUID) */
    public static final String CLIENT_ID = java.util.UUID.randomUUID().toString();

    /** Thư mục lưu video kết quả */
    public static final String OUTPUT_DIR = "./output_videos";

    /** Timeout chờ video hoàn thành (giây) */
    public static final int GENERATION_TIMEOUT_SECONDS = 600;

    /** Polling interval khi không dùng WebSocket (ms) */
    public static final int POLLING_INTERVAL_MS = 2000;

    // ═══════════════════════════════════════════════════════════
    //  📹  CẤU HÌNH VIDEO MẶC ĐỊNH
    // ═══════════════════════════════════════════════════════════

    /** Số frame của video */
    public static final int DEFAULT_FRAME_COUNT = 25;

    /** FPS của video output */
    public static final int DEFAULT_FPS = 8;

    /** Chiều rộng video (pixel) */
    public static final int DEFAULT_WIDTH = 768;

    /** Chiều cao video (pixel) */
    public static final int DEFAULT_HEIGHT = 512;

    /** Motion bucket ID - điều chỉnh mức độ chuyển động (1-255) */
    public static final int DEFAULT_MOTION_BUCKET_ID = 127;

    /** Augmentation cond (độ nhiễu thêm vào) */
    public static final float DEFAULT_AUG_STRENGTH = 0.0f;

    /** CFG Scale cho sampling */
    public static final float DEFAULT_CFG = 2.5f;

    /** Số bước sampling */
    public static final int DEFAULT_STEPS = 20;

    /** Model SVD mặc định */
    public static final String DEFAULT_SVD_MODEL = "svd_xt.safetensors";

    /** Model Wan Video (img2video) */
    public static final String DEFAULT_WAN_MODEL = "wan2.1_i2v_480p_14B_fp8_e4m3fn.safetensors";
}
