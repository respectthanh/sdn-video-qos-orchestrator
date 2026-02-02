package org.onosproject.videoqos;

public enum TrafficType {
    
    BEST_EFFORT(0, "Best Effort", "Default traffic with no QoS guarantees"),
    
    LOW_LATENCY(1, "Low Latency", "Real-time traffic (WebRTC, VoIP)"),
    
    HIGH_THROUGHPUT(2, "High Throughput", "Streaming traffic (QUIC, RTMP)");
    
    private final int queueId;
    private final String displayName;
    private final String description;
    
    TrafficType(int queueId, String displayName, String description) {
        this.queueId = queueId;
        this.displayName = displayName;
        this.description = description;
    }
    
    public int getQueueId() {
        return queueId;
    }
    
    public String getDisplayName() {
        return displayName;
    }
    
    public String getDescription() {
        return description;
    }
    
    @Override
    public String toString() {
        return String.format("%s (Queue %d)", displayName, queueId);
    }
}
