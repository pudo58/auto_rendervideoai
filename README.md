# 🎬 ComfyUI Video Generator (Java)

Tự động tạo video từ ảnh + prompt bằng Java, kết nối với ComfyUI backend.

## ✨ Tính năng

- **3 loại model hỗ trợ**: Wan Video, Stable Video Diffusion (SVD), AnimateDiff
- **Real-time progress** qua WebSocket (hiển thị thanh tiến trình)
- **Batch generation**: tạo nhiều video tuần tự hoặc song song
- **Builder pattern** API dễ dùng
- **Tự động download** video về local sau khi xong

---

## 📋 Yêu cầu

### Phần mềm
- Java 17+
- Maven 3.8+
- [ComfyUI](https://github.com/comfyanonymous/ComfyUI) đang chạy

### ComfyUI Custom Nodes (cần cài)
```bash
# Vào thư mục custom_nodes của ComfyUI
cd ComfyUI/custom_nodes

# VideoHelperSuite (xuất video mp4)
git clone https://github.com/Kosinkadink/ComfyUI-VideoHelperSuite

# (nếu dùng AnimateDiff)
git clone https://github.com/Kosinkadink/ComfyUI-AnimateDiff-Evolved
```

### Models cần download

| Model | Loại | Tải tại |
|-------|------|---------|
| `wan2.1_i2v_480p_14B_fp8_e4m3fn.safetensors` | Wan Video | HuggingFace |
| `svd_xt.safetensors` | SVD | Stability AI |
| `mm_sd_v15_v2.ckpt` | AnimateDiff | HuggingFace |
| `umt5-xxl-enc-bf16.safetensors` | Wan Text Encoder | HuggingFace |
| `wan_2.1_vae.safetensors` | Wan VAE | HuggingFace |

---

## 🚀 Cách chạy

### 1. Khởi động ComfyUI
```bash
cd ComfyUI
python main.py --listen 0.0.0.0 --port 8188
```

### 2. Build project
```bash
mvn clean package -q
```

### 3. Chỉnh cấu hình trong `ComfyUIConfig.java`
```java
public static final String SERVER_URL = "http://127.0.0.1:8188"; // URL ComfyUI
public static final String OUTPUT_DIR = "./output_videos";        // Nơi lưu video
```

### 4. Chạy
```bash
java -jar target/comfyui-video-generator-1.0.0.jar
```

---

## 💻 Cách dùng trong code

### Tạo 1 video đơn giản
```java
try (ComfyUIClient client = new ComfyUIClient()) {
    VideoGenerationRequest req = VideoGenerationRequest
        .builder("./input/photo.jpg", "A person walking on a beach at sunset")
        .workflowType(WorkflowType.WAN_VIDEO)
        .frameCount(49)   // 49 frames ≈ 6s @ 8fps
        .fps(8)
        .steps(20)
        .build();

    VideoGenerationResult result = client.generateVideo(req);
    
    if (result.isSuccess()) {
        System.out.println("Video tại: " + result.outputFilePaths);
    }
}
```

### Batch generation
```java
BatchVideoGenerator batch = new BatchVideoGenerator(client);
List<VideoGenerationRequest> jobs = List.of(req1, req2, req3);
List<VideoGenerationResult> results = batch.generateSequential(jobs);
```

---

## 📁 Cấu trúc project

```
src/main/java/com/comfyui/video/
├── Main.java                     # Entry point + ví dụ
├── ComfyUIConfig.java            # Cấu hình server, model
├── client/
│   ├── ComfyUIClient.java        # REST API client chính
│   └── ComfyUIWebSocketClient.java  # WebSocket theo dõi tiến trình
├── model/
│   ├── VideoGenerationRequest.java  # Tham số yêu cầu
│   ├── VideoGenerationResult.java   # Kết quả trả về
│   ├── PromptRequest.java           # Payload gửi ComfyUI
│   └── PromptResponse.java          # Response từ ComfyUI
├── workflow/
│   └── WorkflowBuilder.java      # Xây dựng workflow JSON cho từng model
└── util/
    └── BatchVideoGenerator.java  # Tạo nhiều video
```

---

## 🔧 Cấu hình nâng cao

### Điều chỉnh chất lượng video
```java
.frameCount(81)          // Số frame (25/49/81/121...)
.fps(8)                  // FPS output
.steps(30)               // Nhiều bước = chất lượng cao hơn, chậm hơn
.cfg(3.0f)               // Guidance scale
.seed(12345L)            // Seed cố định để tái tạo
.motionBucketId(127)     // SVD: 1=ít chuyển động, 255=nhiều chuyển động
```

### Wan Video - Prompt tips
- Mô tả **chuyển động cụ thể**: "slowly walking", "camera panning left"
- Thêm **chất lượng**: "4K, cinematic, sharp details"
- **Negative prompt**: "blurry, distorted, deformed, ugly"

---

## ❓ Troubleshooting

| Lỗi | Nguyên nhân | Giải pháp |
|-----|------------|-----------|
| `Connection refused` | ComfyUI chưa chạy | Chạy `python main.py` |
| `Node error: VHS_VideoCombine` | Thiếu VideoHelperSuite | Cài custom node |
| `Model not found` | Thiếu file model | Download model vào đúng thư mục |
| `CUDA out of memory` | VRAM không đủ | Dùng model nhỏ hơn (1.3B thay 14B) |
| `Timeout` | Video quá dài | Tăng `GENERATION_TIMEOUT_SECONDS` |
