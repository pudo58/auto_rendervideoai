package com.comfyui.video.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

// ─── Request / Response models ────────────────────────────────────────────────

/** Request gửi workflow lên ComfyUI */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PromptRequest {

    @JsonProperty("prompt")
    public Map<String, Object> prompt;

    @JsonProperty("client_id")
    public String clientId;

    public PromptRequest(Map<String, Object> prompt, String clientId) {
        this.prompt = prompt;
        this.clientId = clientId;
    }
}
