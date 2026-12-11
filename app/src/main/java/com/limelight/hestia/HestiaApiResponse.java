package com.limelight.hestia;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Raw result of one Hestia v1 request.
 *
 * Unlike the GameStream helpers in NvHTTP, an HTTP error is not turned into
 * an exception: Hermes explains every failure in a JSON body
 * ({@code {"ok":false,"error":{"code":...,"message":...}}}) and that
 * explanation is exactly what the user needs to see.
 */
public final class HestiaApiResponse {
    private final int httpCode;
    private final String body;

    public HestiaApiResponse(int httpCode, String body) {
        this.httpCode = httpCode;
        this.body = body != null ? body : "";
    }

    public int getHttpCode() { return httpCode; }
    public String getBody() { return body; }

    public boolean isHttpSuccess() {
        return httpCode >= 200 && httpCode < 300;
    }

    /** HTTP success and a JSON object body with {@code "ok": true}. */
    public boolean isOk() {
        JsonObject obj = jsonObject();
        return isHttpSuccess() && obj != null && HestiaCapabilities.isTrue(obj, "ok");
    }

    /** The body as a JSON object, or null if it is not one. */
    public JsonObject jsonObject() {
        try {
            JsonElement element = JsonParser.parseString(body);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (JsonParseException | IllegalStateException e) {
            return null;
        }
    }

    /**
     * Short notices the host wants shown to the user, such as an HDR stream
     * that will be 8-bit and why. Empty when there are none or the host is
     * older and sends no {@code "notices"} list.
     */
    static final int MAX_NOTICES = 3;
    static final int MAX_NOTICE_LENGTH = 200;

    public List<String> getNotices() {
        JsonObject obj = jsonObject();
        if (obj == null || !obj.has("notices") || !obj.get("notices").isJsonArray()) {
            return Collections.emptyList();
        }
        List<String> notices = new ArrayList<>();
        JsonArray array = obj.getAsJsonArray("notices");
        for (JsonElement element : array) {
            if (notices.size() >= MAX_NOTICES) {
                break;
            }
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                // Host text: one line, no control characters, bounded length.
                String notice = element.getAsString().replaceAll("\\p{Cntrl}", " ").trim();
                if (notice.length() > MAX_NOTICE_LENGTH) {
                    notice = notice.substring(0, MAX_NOTICE_LENGTH - 1).trim() + "\u2026";
                }
                if (!notice.isEmpty()) {
                    notices.add(notice);
                }
            }
        }
        return notices;
    }

    /** Machine-readable error code from the body, or null. */
    public String getErrorCode() {
        JsonObject error = errorObject();
        return error != null ? HestiaCapabilities.string(error, "code") : null;
    }

    /** Host-provided (English) error explanation, or null. */
    public String getErrorMessage() {
        JsonObject error = errorObject();
        return error != null ? HestiaCapabilities.string(error, "message") : null;
    }

    /** Short human-readable failure description for logs and dialogs. */
    public String describeError() {
        String message = getErrorMessage();
        String code = getErrorCode();
        if (message != null && !message.isEmpty()) {
            return code != null ? message + " (" + code + ", HTTP " + httpCode + ")"
                    : message + " (HTTP " + httpCode + ")";
        }
        if (code != null) {
            return code + " (HTTP " + httpCode + ")";
        }
        return "HTTP " + httpCode;
    }

    private JsonObject errorObject() {
        JsonObject obj = jsonObject();
        if (obj == null || !HestiaCapabilities.isObject(obj, "error")) {
            return null;
        }
        return obj.getAsJsonObject("error");
    }
}
