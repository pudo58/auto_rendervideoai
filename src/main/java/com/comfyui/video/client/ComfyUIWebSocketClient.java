package com.comfyui.video.client;

import com.comfyui.video.ComfyUIConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * WebSocket client để nhận tiến trình generate video real-time từ ComfyUI.
 * ComfyUI gửi các event: execution_start, progress, executing, executed, error
 */
public class ComfyUIWebSocketClient extends WebSocketClient {

    private static final Logger log = LoggerFactory.getLogger(ComfyUIWebSocketClient.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    private final String targetPromptId;
    private final CountDownLatch completionLatch = new CountDownLatch(1);
    private final AtomicBoolean executionDone = new AtomicBoolean(false);
    private final Consumer<String> onError;

    private volatile boolean completedSuccessfully = false;
    private volatile String lastError = null;

    /** Callback nhận % tiến trình (0-100) */
    private Consumer<Integer> onProgress;

    public ComfyUIWebSocketClient(String promptId, Consumer<String> onError) throws Exception {
        super(new URI(ComfyUIConfig.WS_URL + "?clientId=" + ComfyUIConfig.CLIENT_ID));
        this.targetPromptId = promptId;
        this.onError = onError;
    }

    public void setOnProgress(Consumer<Integer> callback) {
        this.onProgress = callback;
    }

    @Override
    public void onOpen(ServerHandshake handshake) {
        log.debug("WebSocket kết nối thành công tới ComfyUI");
    }

    @Override
    public void onMessage(String message) {
        try {
            JsonNode root = mapper.readTree(message);
            String type = root.path("type").asText();
            JsonNode data = root.path("data");

            switch (type) {
                case "execution_start" -> {
                    String pid = data.path("prompt_id").asText();
                    if (targetPromptId.equals(pid)) {
                        log.info("▶ Bắt đầu thực thi workflow | prompt_id={}", pid);
                    }
                }
                case "progress" -> {
                    String pid = data.path("prompt_id").asText();
                    if (targetPromptId.equals(pid)) {
                        int value = data.path("value").asInt();
                        int max   = data.path("max").asInt();
                        if (max > 0 && onProgress != null) {
                            int percent = (int) ((value * 100.0) / max);
                            onProgress.accept(percent);
                            printProgressBar(value, max);
                        }
                    }
                }
                case "executing" -> {
                    String pid = data.path("prompt_id").asText();
                    JsonNode nodeId = data.path("node");
                    if (targetPromptId.equals(pid)) {
                        if (nodeId.isNull() || nodeId.asText("").isBlank()) {
                            // null node = workflow hoàn thành
                            log.info("✅ Workflow hoàn thành!");
                            completedSuccessfully = true;
                            executionDone.set(true);
                            completionLatch.countDown();
                        } else {
                            log.info("⚙ Đang xử lý node: {}", nodeId.asText());
                        }
                    }
                }
                case "execution_error" -> {
                    String pid = data.path("prompt_id").asText();
                    if (targetPromptId.equals(pid)) {
                        lastError = data.path("exception_message").asText("Lỗi không xác định");
                        log.error("❌ Lỗi thực thi: {}", lastError);
                        executionDone.set(true);
                        completionLatch.countDown();
                        if (onError != null) onError.accept(lastError);
                    }
                }
                case "execution_cached" -> {
                    log.debug("Cache hit cho một số nodes");
                }
                default -> log.trace("WS event: {}", type);
            }
        } catch (Exception e) {
            log.warn("Lỗi parse WebSocket message: {}", e.getMessage());
        }
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        log.debug("WebSocket đóng: code={}, reason={}", code, reason);
        completionLatch.countDown(); // Tránh treo nếu WS đóng bất ngờ
    }

    @Override
    public void onError(Exception ex) {
        log.error("WebSocket error: {}", ex.getMessage());
        completionLatch.countDown();
    }

    /**
     * Chờ cho đến khi workflow hoàn thành hoặc timeout
     * @return true nếu thành công, false nếu timeout/lỗi
     */
    public boolean waitForCompletion(int timeoutSeconds) throws InterruptedException {
        boolean finished = completionLatch.await(timeoutSeconds, TimeUnit.SECONDS);
        return finished && completedSuccessfully;
    }

    public String getLastError() { return lastError; }

    /** In progress bar đẹp ra console */
    private void printProgressBar(int value, int max) {
        int width = 40;
        int filled = (int) ((value * width) / (double) max);
        int percent = (int) ((value * 100.0) / max);

        StringBuilder bar = new StringBuilder("\r  [");
        bar.append("█".repeat(filled));
        bar.append("░".repeat(width - filled));
        bar.append(String.format("] %3d%% (%d/%d steps)", percent, value, max));

        System.out.print(bar);
        if (value == max) System.out.println();
    }
}
