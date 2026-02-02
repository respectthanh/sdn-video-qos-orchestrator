package org.onosproject.videoqos;

import org.onlab.packet.Ethernet;
import org.onlab.packet.IPv4;
import org.onlab.packet.TCP;
import org.onlab.packet.UDP;
import org.onosproject.net.packet.InboundPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VideoTrafficClassifier {
    
    private final Logger log = LoggerFactory.getLogger(getClass());
    
    private static final int WEBRTC_PORT_MIN = 5000;
    private static final int WEBRTC_PORT_MAX = 6000;
    private static final int RTP_PORT_MIN = 16384;
    private static final int RTP_PORT_MAX = 32767;
    
    private static final int QUIC_PORT = 443;
    
    private static final int RTMP_PORT = 1935;
    
    private static final int STUN_PORT = 3478;
    private static final int STUN_TLS_PORT = 5349;
    
    private static final int RTSP_PORT = 554;
    private static final int SIP_PORT = 5060;
    private static final int SIP_TLS_PORT = 5061;
    
    public TrafficType classify(InboundPacket packet) {
        
        if (packet == null || packet.parsed() == null) {
            log.trace("Null packet received for classification");
            return TrafficType.BEST_EFFORT;
        }
        
        Ethernet ethPacket = packet.parsed();
        
        if (ethPacket.getEtherType() != Ethernet.TYPE_IPV4) {
            log.trace("Non-IPv4 packet (EtherType: 0x{}), returning BEST_EFFORT", 
                     Integer.toHexString(ethPacket.getEtherType()));
            return TrafficType.BEST_EFFORT;
        }
        
        if (!(ethPacket.getPayload() instanceof IPv4)) {
            log.warn("IPv4 EtherType but payload is not IPv4 instance");
            return TrafficType.BEST_EFFORT;
        }
        
        IPv4 ipv4Packet = (IPv4) ethPacket.getPayload();
        
        byte protocol = ipv4Packet.getProtocol();
        
        if (protocol == IPv4.PROTOCOL_UDP) {
            return classifyUdp(ipv4Packet);
        } else if (protocol == IPv4.PROTOCOL_TCP) {
            return classifyTcp(ipv4Packet);
        }
        
        log.trace("Non-TCP/UDP protocol ({}), returning BEST_EFFORT", protocol);
        return TrafficType.BEST_EFFORT;
    }
    
    public TrafficType classify(byte protocol, int srcPort, int dstPort) {
        if (protocol == IPv4.PROTOCOL_UDP) {
            return classifyUdpPorts(srcPort, dstPort);
        } else if (protocol == IPv4.PROTOCOL_TCP) {
            return classifyTcpPorts(srcPort, dstPort);
        }
        return TrafficType.BEST_EFFORT;
    }
    
    private TrafficType classifyUdp(IPv4 ipv4Packet) {
        try {
            if (!(ipv4Packet.getPayload() instanceof UDP)) {
                log.warn("IPv4 protocol marked as UDP but payload is not UDP instance");
                return TrafficType.BEST_EFFORT;
            }
            
            UDP udpPacket = (UDP) ipv4Packet.getPayload();
            int srcPort = udpPacket.getSourcePort();
            int dstPort = udpPacket.getDestinationPort();
            
            return classifyUdpPorts(srcPort, dstPort);
            
        } catch (Exception e) {
            log.warn("Exception parsing UDP packet: {}", e.getMessage());
            return TrafficType.BEST_EFFORT;
        }
    }
    
    private TrafficType classifyUdpPorts(int srcPort, int dstPort) {
        
        if (srcPort == QUIC_PORT || dstPort == QUIC_PORT) {
            log.info("CLASSIFIED: UDP port 443 (QUIC) -> HIGH_THROUGHPUT (Queue 2)");
            return TrafficType.HIGH_THROUGHPUT;
        }
        
        if (isInRange(srcPort, WEBRTC_PORT_MIN, WEBRTC_PORT_MAX) ||
            isInRange(dstPort, WEBRTC_PORT_MIN, WEBRTC_PORT_MAX)) {
            log.info("CLASSIFIED: UDP port {}/{} (WebRTC Lab) -> LOW_LATENCY (Queue 1)", 
                    srcPort, dstPort);
            return TrafficType.LOW_LATENCY;
        }
        
        if (isInRange(srcPort, RTP_PORT_MIN, RTP_PORT_MAX) ||
            isInRange(dstPort, RTP_PORT_MIN, RTP_PORT_MAX)) {
            log.info("CLASSIFIED: UDP port {}/{} (RTP/RTCP) -> LOW_LATENCY (Queue 1)", 
                    srcPort, dstPort);
            return TrafficType.LOW_LATENCY;
        }
        
        if (srcPort == STUN_PORT || dstPort == STUN_PORT ||
            srcPort == STUN_TLS_PORT || dstPort == STUN_TLS_PORT) {
            log.info("CLASSIFIED: UDP port {}/{} (STUN/TURN) -> LOW_LATENCY (Queue 1)", 
                    srcPort, dstPort);
            return TrafficType.LOW_LATENCY;
        }
        
        if (srcPort == SIP_PORT || dstPort == SIP_PORT ||
            srcPort == SIP_TLS_PORT || dstPort == SIP_TLS_PORT) {
            log.info("CLASSIFIED: UDP port {}/{} (SIP) -> LOW_LATENCY (Queue 1)", 
                    srcPort, dstPort);
            return TrafficType.LOW_LATENCY;
        }
        
        log.debug("UDP traffic on ports {}/{} -> BEST_EFFORT (Queue 0)", srcPort, dstPort);
        return TrafficType.BEST_EFFORT;
    }
    
    private TrafficType classifyTcp(IPv4 ipv4Packet) {
        try {
            if (!(ipv4Packet.getPayload() instanceof TCP)) {
                log.warn("IPv4 protocol marked as TCP but payload is not TCP instance");
                return TrafficType.BEST_EFFORT;
            }
            
            TCP tcpPacket = (TCP) ipv4Packet.getPayload();
            int srcPort = tcpPacket.getSourcePort();
            int dstPort = tcpPacket.getDestinationPort();
            
            return classifyTcpPorts(srcPort, dstPort);
            
        } catch (Exception e) {
            log.warn("Exception parsing TCP packet: {}", e.getMessage());
            return TrafficType.BEST_EFFORT;
        }
    }
    
    private TrafficType classifyTcpPorts(int srcPort, int dstPort) {
        
        if (srcPort == RTMP_PORT || dstPort == RTMP_PORT) {
            log.info("CLASSIFIED: TCP port 1935 (RTMP) -> HIGH_THROUGHPUT (Queue 2)");
            return TrafficType.HIGH_THROUGHPUT;
        }
        
        if (srcPort == RTSP_PORT || dstPort == RTSP_PORT) {
            log.info("CLASSIFIED: TCP port 554 (RTSP) -> HIGH_THROUGHPUT (Queue 2)");
            return TrafficType.HIGH_THROUGHPUT;
        }
        
        log.debug("TCP traffic on ports {}/{} -> BEST_EFFORT (Queue 0)", srcPort, dstPort);
        return TrafficType.BEST_EFFORT;
    }
    
    private boolean isInRange(int port, int min, int max) {
        return port >= min && port <= max;
    }
    
    public boolean isWebRtcTraffic(int srcPort, int dstPort) {
        return isInRange(srcPort, WEBRTC_PORT_MIN, WEBRTC_PORT_MAX) ||
               isInRange(dstPort, WEBRTC_PORT_MIN, WEBRTC_PORT_MAX) ||
               isInRange(srcPort, RTP_PORT_MIN, RTP_PORT_MAX) ||
               isInRange(dstPort, RTP_PORT_MIN, RTP_PORT_MAX);
    }
    
    public boolean isQuicTraffic(int srcPort, int dstPort) {
        return srcPort == QUIC_PORT || dstPort == QUIC_PORT;
    }
    
    public boolean isRtmpTraffic(int srcPort, int dstPort) {
        return srcPort == RTMP_PORT || dstPort == RTMP_PORT;
    }
}
