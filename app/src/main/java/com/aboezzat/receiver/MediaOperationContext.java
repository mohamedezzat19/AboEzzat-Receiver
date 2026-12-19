package com.aboezzat.receiver;

/** One identity and state snapshot for a single inbound media-share workflow. */
final class MediaOperationContext {
    private final String operationId = java.util.UUID.randomUUID().toString();
    private final String sourceUrl;
    private volatile String platform = "unknown", title = "", videoUrl = "", audioUrl = "";
    private volatile String selectedQuality = "unknown", action = "", stage = "استلام المشاركة";
    private volatile long updatedAt = System.currentTimeMillis();
    MediaOperationContext(String sourceUrl) { this.sourceUrl = sourceUrl == null ? "" : sourceUrl; }
    String getOperationId() { return operationId; }
    String getSourceUrl() { return sourceUrl; }
    String getStage() { return stage; }
    String getPlatform() { return platform; }
    String getTitle() { return title; }
    String getVideoUrl() { return videoUrl; }
    String getAudioUrl() { return audioUrl; }
    String getSelectedQuality() { return selectedQuality; }
    String getAction() { return action; }
    long getUpdatedAt() { return updatedAt; }
    synchronized void markStage(String value) { stage = value == null ? "unknown" : value; updatedAt = System.currentTimeMillis(); }
    synchronized void setExtractedMedia(String video, String audio, String sourcePlatform, String mediaTitle) {
        videoUrl = video == null ? "" : video; audioUrl = audio == null ? "" : audio;
        platform = sourcePlatform == null ? "unknown" : sourcePlatform;
        title = mediaTitle == null ? "" : mediaTitle; stage = "تم استخراج الوسائط"; updatedAt = System.currentTimeMillis();
    }
    synchronized void setSelectedMedia(String video, String audio, String quality, String selectedAction) {
        if (video != null) videoUrl = video; if (audio != null) audioUrl = audio;
        selectedQuality = quality == null ? "unknown" : quality;
        action = selectedAction == null ? "" : selectedAction; updatedAt = System.currentTimeMillis();
    }
}
