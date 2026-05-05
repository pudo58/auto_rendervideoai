package com.comfyui.video.client;

import com.comfyui.video.ComfyUIConfig;
import com.comfyui.video.model.PromptRequest;
import com.comfyui.video.model.PromptResponse;
import com.comfyui.video.model.VideoGenerationRequest;
import com.comfyui.video.model.VideoGenerationResult;
import com.comfyui.video.workflow.WorkflowBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Client chính để tương tác với ComfyUI REST API.
 *
 * <p>Luồng xử lý:</p>
 * <ol>
 *   <li>Upload ảnh lên ComfyUI qua POST /upload/image</li>
 *   <li>Build workflow JSON theo loại model</li>
 *   <li>Queue prompt qua POST /prompt</li>
 *   <li>Theo dõi tiến trình qua WebSocket</li>
 *   <li>Lấy kết quả qua GET /history/{prompt_id}</li>
 *   <li>Download video về local</li>
 * </ol>
 */
public class ComfyUIClient implements Closeable {

    private static final Logger log = LoggerFactory.getLogger(ComfyUIClient.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final MediaType JSON_TYPE = MediaType.parse("application/json");

    private final OkHttpClient http;
    private final String serverUrl;

    public ComfyUIClient() {
        this(ComfyUIConfig.SERVER_URL);
    }

    public ComfyUIClient(String serverUrl) {
        this.serverUrl = serverUrl;
        this.http = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build();

        // Tạo thư mục output nếu chưa có
        try { Files.createDirectories(Paths.get(ComfyUIConfig.OUTPUT_DIR)); }
        catch (IOException e) { log.warn("Không thể tạo output dir: {}", e.getMessage()); }
    }

    // ═══════════════════════════════════════════════════════════════════
    // PUBLIC: Tạo video từ ảnh + prompt
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Entry point chính: nhận request, trả về kết quả sau khi video được tạo xong.
     */
    public VideoGenerationResult generateVideo(VideoGenerationRequest req) {
        long startTime = System.currentTimeMillis();
        log.info("═══════════════════════════════════════════════");
        log.info("🎬 Bắt đầu tạo video");
        log.info("   Ảnh    : {}", req.imagePath);
        log.info("   Prompt : {}", req.prompt);
        log.info("   Model  : {}", req.workflowType);
        log.info("   Frames : {} @ {}fps", req.frameCount, req.fps);
        log.info("═══════════════════════════════════════════════");

        String promptId = null;
        try {
            // 1. Upload ảnh
            String uploadedName = uploadImage(req.imagePath);
            log.info("📤 Ảnh đã upload: {}", uploadedName);

            // 2. Build workflow
            Map<String, Object> workflow = WorkflowBuilder.build(req, uploadedName);

            // 3. Queue prompt
            promptId = queuePrompt(workflow);
            log.info("📋 Đã queue prompt | id={}", promptId);

            // 4. Theo dõi qua WebSocket
            boolean success = waitForCompletion(promptId);
            if (!success) {
                return VideoGenerationResult.timeout(promptId);
            }

            // 5. Lấy danh sách file output từ history
            List<Map<String, String>> outputFiles = getOutputFiles(promptId);
            if (outputFiles.isEmpty()) {
                return VideoGenerationResult.failed(promptId, "Không tìm thấy file output trong history");
            }

            // 6. Download các file về local
            List<String> localPaths = downloadOutputFiles(outputFiles);
            long elapsed = System.currentTimeMillis() - startTime;

            VideoGenerationResult result = VideoGenerationResult.success(promptId, localPaths, elapsed);
            log.info("{}", result);
            return result;

        } catch (Exception e) {
            log.error("Lỗi trong quá trình tạo video: {}", e.getMessage(), e);
            return VideoGenerationResult.failed(promptId != null ? promptId : "N/A", e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // STEP 1: Upload ảnh lên ComfyUI
    // ═══════════════════════════════════════════════════════════════════

    public String uploadImage(String imagePath) throws IOException {
        File imageFile = new File(imagePath);
        if (!imageFile.exists()) {
            throw new FileNotFoundException("Không tìm thấy file ảnh: " + imagePath);
        }

        String mimeType = detectMimeType(imagePath);
        RequestBody body = new MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.getName(),
                RequestBody.create(imageFile, MediaType.parse(mimeType)))
            .addFormDataPart("overwrite", "true")
            .addFormDataPart("type", "input")
            .build();

        Request request = new Request.Builder()
            .url(serverUrl + "/upload/image")
            .post(body)
            .build();

        try (Response response = http.newCall(request).execute()) {
            assertSuccess(response, "Upload ảnh thất bại");
            JsonNode json = mapper.readTree(response.body().string());

            // Response: {"name": "xxx.png", "subfolder": "", "type": "input"}
            String name = json.path("name").asText();
            String subfolder = json.path("subfolder").asText("");
            return subfolder.isBlank() ? name : subfolder + "/" + name;
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // STEP 2-3: Queue workflow prompt
    // ═══════════════════════════════════════════════════════════════════

    public String queuePrompt(Map<String, Object> workflow) throws IOException {
        PromptRequest req = new PromptRequest(workflow, ComfyUIConfig.CLIENT_ID);
        String json = mapper.writeValueAsString(req);

        Request request = new Request.Builder()
            .url(serverUrl + "/prompt")
            .post(RequestBody.create(json, JSON_TYPE))
            .header("Content-Type", "application/json")
            .build();

        try (Response response = http.newCall(request).execute()) {
            assertSuccess(response, "Queue prompt thất bại");
            PromptResponse promptResponse = mapper.readValue(
                response.body().string(), PromptResponse.class);

            if (promptResponse.hasErrors()) {
                throw new IOException("Workflow có lỗi node: " + promptResponse.nodeErrors);
            }

            return promptResponse.promptId;
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // STEP 4: Theo dõi tiến trình qua WebSocket
    // ═══════════════════════════════════════════════════════════════════

    private boolean waitForCompletion(String promptId) throws Exception {
        log.info("🔌 Kết nối WebSocket để theo dõi tiến trình...");

        ComfyUIWebSocketClient ws = new ComfyUIWebSocketClient(promptId, 
            err -> log.error("WebSocket báo lỗi: {}", err));
        
        ws.setOnProgress(pct -> {
            if (pct % 10 == 0) log.debug("Progress: {}%", pct);
        });

        ws.connectBlocking(10, TimeUnit.SECONDS);
        boolean ok = ws.waitForCompletion(ComfyUIConfig.GENERATION_TIMEOUT_SECONDS);
        ws.close();

        if (!ok && ws.getLastError() != null) {
            throw new IOException("Lỗi từ ComfyUI: " + ws.getLastError());
        }

        return ok;
    }

    // ═══════════════════════════════════════════════════════════════════
    // STEP 5: Lấy thông tin file output từ /history
    // ═══════════════════════════════════════════════════════════════════

    public List<Map<String, String>> getOutputFiles(String promptId) throws IOException {
        Request request = new Request.Builder()
            .url(serverUrl + "/history/" + promptId)
            .get()
            .build();

        try (Response response = http.newCall(request).execute()) {
            assertSuccess(response, "Lấy history thất bại");
            JsonNode root = mapper.readTree(response.body().string());
            JsonNode promptNode = root.path(promptId);

            List<Map<String, String>> files = new ArrayList<>();
            JsonNode outputs = promptNode.path("outputs");

            // Duyệt tất cả nodes và tìm các file video/gif/image
            outputs.fields().forEachRemaining(entry -> {
                JsonNode nodeOutput = entry.getValue();

                // Tìm video outputs (VHS_VideoCombine tạo ra key "gifs" hoặc "videos")
                for (String key : List.of("gifs", "videos", "images")) {
                    JsonNode filesArray = nodeOutput.path(key);
                    if (filesArray.isArray()) {
                        filesArray.forEach(f -> {
                            Map<String, String> fileInfo = new HashMap<>();
                            fileInfo.put("filename",  f.path("filename").asText());
                            fileInfo.put("subfolder", f.path("subfolder").asText(""));
                            fileInfo.put("type",      f.path("type").asText("output"));
                            files.add(fileInfo);
                        });
                    }
                }
            });

            return files;
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // STEP 6: Download video về máy local
    // ═══════════════════════════════════════════════════════════════════

    public List<String> downloadOutputFiles(List<Map<String, String>> outputFiles) throws IOException {
        List<String> localPaths = new ArrayList<>();

        for (Map<String, String> fileInfo : outputFiles) {
            String filename  = fileInfo.get("filename");
            String subfolder = fileInfo.getOrDefault("subfolder", "");
            String type      = fileInfo.getOrDefault("type", "output");

            // URL: /view?filename=xxx&subfolder=yyy&type=output
            HttpUrl url = Objects.requireNonNull(HttpUrl.parse(serverUrl + "/view"))
                .newBuilder()
                .addQueryParameter("filename",  filename)
                .addQueryParameter("subfolder", subfolder)
                .addQueryParameter("type",      type)
                .build();

            Request request = new Request.Builder().url(url).get().build();

            try (Response response = http.newCall(request).execute()) {
                assertSuccess(response, "Download file thất bại: " + filename);

                Path localPath = Paths.get(ComfyUIConfig.OUTPUT_DIR, filename);
                try (InputStream is = response.body().byteStream();
                     OutputStream os = Files.newOutputStream(localPath)) {
                    is.transferTo(os);
                }

                log.info("💾 Video đã lưu: {}", localPath.toAbsolutePath());
                localPaths.add(localPath.toAbsolutePath().toString());
            }
        }

        return localPaths;
    }

    // ═══════════════════════════════════════════════════════════════════
    // UTILITY
    // ═══════════════════════════════════════════════════════════════════

    /** Kiểm tra server ComfyUI có đang chạy không */
    public boolean isServerAlive() {
        try {
            Request req = new Request.Builder().url(serverUrl + "/system_stats").get().build();
            try (Response res = http.newCall(req).execute()) {
                return res.isSuccessful();
            }
        } catch (Exception e) {
            return false;
        }
    }

    /** Lấy danh sách model đang có trên server */
    public List<String> getAvailableModels(String modelType) throws IOException {
        // modelType: "checkpoints", "unet", "vae", "loras", ...
        Request req = new Request.Builder()
            .url(serverUrl + "/object_info")
            .get()
            .build();

        try (Response res = http.newCall(req).execute()) {
            assertSuccess(res, "Lấy object_info thất bại");
            JsonNode root = mapper.readTree(res.body().string());
            List<String> models = new ArrayList<>();
            
            // Tìm trong CheckpointLoaderSimple hoặc UNETLoader
            JsonNode loaderNode = root.path("CheckpointLoaderSimple")
                .path("input").path("required").path("ckpt_name").path(0);
            
            if (loaderNode.isArray()) {
                loaderNode.forEach(m -> models.add(m.asText()));
            }
            return models;
        }
    }

    private void assertSuccess(Response response, String msg) throws IOException {
        if (!response.isSuccessful()) {
            String body = response.body() != null ? response.body().string() : "";
            throw new IOException(String.format("%s | HTTP %d: %s", msg, response.code(), body));
        }
    }

    private String detectMimeType(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".png"))  return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif"))  return "image/gif";
        return "image/jpeg";
    }

    @Override
    public void close() {
        http.dispatcher().executorService().shutdown();
        http.connectionPool().evictAll();
    }
}
