package com.comfyui.video.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/** Response sau khi queue prompt thành công */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PromptResponse {

    @JsonProperty("prompt_id")
    public String promptId;

    @JsonProperty("number")
    public int number;

    @JsonProperty("node_errors")
    public Map<String, Object> nodeErrors;

    public boolean hasErrors() {
        return nodeErrors != null && !nodeErrors.isEmpty();
    }
}
