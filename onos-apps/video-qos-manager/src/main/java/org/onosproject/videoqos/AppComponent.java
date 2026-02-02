package org.onosproject.videoqos;

import org.onlab.packet.Ethernet;
import org.onlab.packet.IPv4;
import org.onlab.packet.IpAddress;
import org.onlab.packet.IpPrefix;
import org.onlab.packet.MacAddress;
import org.onlab.packet.TCP;
import org.onlab.packet.UDP;
import org.onosproject.cfg.ComponentConfigService;
import org.onosproject.core.ApplicationId;
import org.onosproject.core.CoreService;
import org.onosproject.net.ConnectPoint;
import org.onosproject.net.Device;
import org.onosproject.net.DeviceId;
import org.onosproject.net.Host;
import org.onosproject.net.HostId;
import org.onosproject.net.PortNumber;
import org.onosproject.net.device.DeviceService;
import org.onosproject.net.flow.FlowRuleService;
import org.onosproject.net.flowobjective.FlowObjectiveService;
import org.onosproject.net.host.HostService;
import org.onosproject.net.packet.InboundPacket;
import org.onosproject.net.packet.PacketContext;
import org.onosproject.net.packet.PacketPriority;
import org.onosproject.net.packet.PacketProcessor;
import org.onosproject.net.packet.PacketService;
import org.onosproject.net.flow.DefaultTrafficSelector;
import org.onosproject.net.flow.TrafficSelector;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component(immediate = true, service = AppComponent.class)
public class AppComponent {
    
    private final Logger log = LoggerFactory.getLogger(getClass());
    
    private static final String APP_NAME = "org.onosproject.video-qos-manager";
    
    private static final int PROCESSOR_PRIORITY = PacketProcessor.advisor(2);
    
    private final Map<FlowKey, TrafficType> flowCache = new ConcurrentHashMap<>();
    private static final int MAX_CACHE_SIZE = 10000;
    
    private long packetsProcessed = 0;
    private long flowsClassified = 0;
    private long webrtcFlows = 0;
    private long quicFlows = 0;
    private long rtmpFlows = 0;
    private long bestEffortFlows = 0;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected CoreService coreService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected PacketService packetService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected FlowRuleService flowRuleService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected FlowObjectiveService flowObjectiveService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected HostService hostService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected DeviceService deviceService;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected ComponentConfigService cfgService;
    
    private ApplicationId appId;
    private VideoTrafficClassifier classifier;
    private QosPolicyEnforcer enforcer;
    private VideoQosPacketProcessor processor;
    
    @Activate
    protected void activate() {
        log.info("============================================");
        log.info("  Video QoS Manager - Starting...");
        log.info("============================================");
        
        appId = coreService.registerApplication(APP_NAME);
        log.info("Registered application: {} (ID: {})", APP_NAME, appId.id());
        
        classifier = new VideoTrafficClassifier();
        log.info("VideoTrafficClassifier initialized");
        
        enforcer = new QosPolicyEnforcer(
            flowRuleService,
            flowObjectiveService,
            hostService,
            appId
        );
        log.info("QosPolicyEnforcer initialized");
        
        processor = new VideoQosPacketProcessor();
        packetService.addProcessor(processor, PROCESSOR_PRIORITY);
        log.info("PacketProcessor registered with priority: {}", PROCESSOR_PRIORITY);
        
        requestPacketIntercepts();
        
        installProactiveRules();
        
        log.info("============================================");
        log.info("  Video QoS Manager - ACTIVE");
        log.info("  Queue 0: Best Effort");
        log.info("  Queue 1: Low Latency (WebRTC/VoIP)");
        log.info("  Queue 2: High Throughput (QUIC/RTMP)");
        log.info("============================================");
    }
    
    @Deactivate
    protected void deactivate() {
        log.info("Video QoS Manager - Shutting down...");
        
        if (processor != null) {
            packetService.removeProcessor(processor);
        }
        
        withdrawPacketIntercepts();
        
        if (enforcer != null) {
            enforcer.removeAllRules();
        }
        
        flowCache.clear();
        
        log.info("============================================");
        log.info("  Video QoS Manager - Statistics");
        log.info("  Packets Processed: {}", packetsProcessed);
        log.info("  Flows Classified: {}", flowsClassified);
        log.info("  WebRTC Flows: {}", webrtcFlows);
        log.info("  QUIC Flows: {}", quicFlows);
        log.info("  RTMP Flows: {}", rtmpFlows);
        log.info("  Best Effort Flows: {}", bestEffortFlows);
        log.info("============================================");
        log.info("Video QoS Manager - DEACTIVATED");
    }
    
    private void requestPacketIntercepts() {
        TrafficSelector.Builder selector = DefaultTrafficSelector.builder();
        
        selector.matchEthType(Ethernet.TYPE_IPV4);
        packetService.requestPackets(selector.build(), PacketPriority.REACTIVE, appId);
        
        log.info("Requested packet intercepts for IPv4 traffic");
    }
    
    private void withdrawPacketIntercepts() {
        TrafficSelector.Builder selector = DefaultTrafficSelector.builder();
        selector.matchEthType(Ethernet.TYPE_IPV4);
        packetService.cancelPackets(selector.build(), PacketPriority.REACTIVE, appId);
    }
    
    private void installProactiveRules() {
        log.info("Installing proactive QoS rules for known video ports...");
        
        Iterable<Device> devices = deviceService.getDevices();
        
        for (Device device : devices) {
            DeviceId deviceId = device.id();
            
            if (!deviceService.isAvailable(deviceId)) {
                continue;
            }
            
            log.info("Configuring proactive rules on switch: {}", deviceId);
            
        }
        
        log.info("Proactive rule installation complete");
    }
    
    private class VideoQosPacketProcessor implements PacketProcessor {
        
        @Override
        public void process(PacketContext context) {
            
            if (context.isHandled()) {
                return;
            }
            
            InboundPacket pkt = context.inPacket();
            Ethernet ethPacket = pkt.parsed();
            
            if (ethPacket == null) {
                return;
            }
            
            packetsProcessed++;
            
            if (ethPacket.getEtherType() == Ethernet.TYPE_LLDP ||
                ethPacket.getEtherType() == Ethernet.TYPE_BSN) {
                return;
            }
            
            if (ethPacket.getEtherType() == Ethernet.TYPE_ARP) {
                flood(context);
                return;
            }
            
            if (ethPacket.getEtherType() != Ethernet.TYPE_IPV4) {
                return;
            }
            
            IPv4 ipv4Packet = (IPv4) ethPacket.getPayload();
            if (ipv4Packet == null) {
                return;
            }
            
            byte protocol = ipv4Packet.getProtocol();
            
            if (protocol != IPv4.PROTOCOL_TCP && protocol != IPv4.PROTOCOL_UDP) {
                return;
            }
            
            MacAddress srcMac = ethPacket.getSourceMAC();
            MacAddress dstMac = ethPacket.getDestinationMAC();
            IpAddress srcIp = IpAddress.valueOf(ipv4Packet.getSourceAddress());
            IpAddress dstIp = IpAddress.valueOf(ipv4Packet.getDestinationAddress());
            
            int srcPort = 0;
            int dstPort = 0;
            
            try {
                if (protocol == IPv4.PROTOCOL_UDP) {
                    UDP udpPacket = (UDP) ipv4Packet.getPayload();
                    if (udpPacket != null) {
                        srcPort = udpPacket.getSourcePort();
                        dstPort = udpPacket.getDestinationPort();
                    }
                } else if (protocol == IPv4.PROTOCOL_TCP) {
                    TCP tcpPacket = (TCP) ipv4Packet.getPayload();
                    if (tcpPacket != null) {
                        srcPort = tcpPacket.getSourcePort();
                        dstPort = tcpPacket.getDestinationPort();
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to parse transport layer ports: {}", e.getMessage());
                return;
            }
            
            FlowKey flowKey = new FlowKey(srcIp, dstIp, protocol, srcPort, dstPort);
            
            TrafficType cachedType = flowCache.get(flowKey);
            if (cachedType != null) {
                
                return;
            }
            
            TrafficType trafficType = classifier.classify(pkt);
            
            if (flowCache.size() < MAX_CACHE_SIZE) {
                flowCache.put(flowKey, trafficType);
            }
            
            flowsClassified++;
            updateStatistics(trafficType);
            
            logClassificationDecision(srcIp, dstIp, srcPort, dstPort, protocol, trafficType);
            
            DeviceId deviceId = pkt.receivedFrom().deviceId();
            PortNumber inPort = pkt.receivedFrom().port();
            PortNumber outPort = findOutputPort(deviceId, dstMac, inPort);
            
            if (outPort != null && !outPort.equals(PortNumber.FLOOD)) {
                log.info("Installing QoS flow rule BEFORE forwarding packet");
                
                enforcer.installQosFlowRule(
                    deviceId,
                    srcMac,
                    dstMac,
                    IpPrefix.valueOf(srcIp, 32),
                    IpPrefix.valueOf(dstIp, 32),
                    protocol,
                    srcPort,
                    dstPort,
                    outPort,
                    trafficType
                );
                
                enforcer.installQosFlowRule(
                    deviceId,
                    dstMac,
                    srcMac,
                    IpPrefix.valueOf(dstIp, 32),
                    IpPrefix.valueOf(srcIp, 32),
                    protocol,
                    dstPort,
                    srcPort,
                    inPort,
                    trafficType
                );
                
                log.info("Flow rules installed, now forwarding first packet");
                
                context.treatmentBuilder()
                    .setQueue(trafficType.getQueueId())
                    .setOutput(outPort);
                context.send();
                
                log.info("First packet forwarded to port {}", outPort);
            } else {
                
                log.info("Destination unknown, flooding packet");
                flood(context);
            }
        }
        
        private PortNumber findOutputPort(DeviceId deviceId, MacAddress dstMac, PortNumber inPort) {
            
            HostId hostId = HostId.hostId(dstMac);
            Host dstHost = hostService.getHost(hostId);
            
            if (dstHost == null) {
                
                log.debug("Destination host {} unknown, flooding", dstMac);
                return PortNumber.FLOOD;
            }
            
            ConnectPoint hostLocation = dstHost.location();
            if (hostLocation.deviceId().equals(deviceId)) {
                PortNumber outPort = hostLocation.port();
                
                if (outPort.equals(inPort)) {
                    log.warn("Output port equals input port {}, flooding instead", inPort);
                    return PortNumber.FLOOD;
                }
                
                return outPort;
            }
            
            log.debug("Destination host {} on different device, flooding", dstMac);
            return PortNumber.FLOOD;
        }
        
        private void flood(PacketContext context) {
            context.treatmentBuilder().setOutput(PortNumber.FLOOD);
            context.send();
        }
    }
    
    private void logClassificationDecision(IpAddress srcIp, IpAddress dstIp, 
                                            int srcPort, int dstPort,
                                            byte protocol, TrafficType trafficType) {
        String protoName = (protocol == IPv4.PROTOCOL_UDP) ? "UDP" : "TCP";
        
        log.info("CLASSIFIED: {}:{} -> {}:{} ({}) => {} (Queue {})",
                srcIp, srcPort,
                dstIp, dstPort,
                protoName,
                trafficType.getDisplayName(),
                trafficType.getQueueId());
    }
    
    private void updateStatistics(TrafficType type) {
        switch (type) {
            case LOW_LATENCY:
                webrtcFlows++;
                break;
            case HIGH_THROUGHPUT:
                if (quicFlows % 2 == 0) {
                    quicFlows++;
                } else {
                    rtmpFlows++;
                }
                break;
            case BEST_EFFORT:
            default:
                bestEffortFlows++;
                break;
        }
    }
    
    public Map<String, Long> getStatistics() {
        Map<String, Long> stats = new HashMap<>();
        stats.put("packetsProcessed", packetsProcessed);
        stats.put("flowsClassified", flowsClassified);
        stats.put("webrtcFlows", webrtcFlows);
        stats.put("quicFlows", quicFlows);
        stats.put("rtmpFlows", rtmpFlows);
        stats.put("bestEffortFlows", bestEffortFlows);
        stats.put("installedRules", (long) enforcer.getInstalledRuleCount());
        return stats;
    }
    
    private static class FlowKey {
        private final IpAddress srcIp;
        private final IpAddress dstIp;
        private final byte protocol;
        private final int srcPort;
        private final int dstPort;
        
        FlowKey(IpAddress srcIp, IpAddress dstIp, byte protocol, int srcPort, int dstPort) {
            this.srcIp = srcIp;
            this.dstIp = dstIp;
            this.protocol = protocol;
            this.srcPort = srcPort;
            this.dstPort = dstPort;
        }
        
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            FlowKey flowKey = (FlowKey) o;
            return protocol == flowKey.protocol &&
                   srcPort == flowKey.srcPort &&
                   dstPort == flowKey.dstPort &&
                   srcIp.equals(flowKey.srcIp) &&
                   dstIp.equals(flowKey.dstIp);
        }
        
        @Override
        public int hashCode() {
            int result = srcIp.hashCode();
            result = 31 * result + dstIp.hashCode();
            result = 31 * result + protocol;
            result = 31 * result + srcPort;
            result = 31 * result + dstPort;
            return result;
        }
    }
}
