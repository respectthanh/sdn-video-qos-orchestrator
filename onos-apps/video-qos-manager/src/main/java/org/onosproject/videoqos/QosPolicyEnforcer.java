package org.onosproject.videoqos;

import org.onlab.packet.Ethernet;
import org.onlab.packet.IPv4;
import org.onlab.packet.IpPrefix;
import org.onlab.packet.MacAddress;
import org.onlab.packet.TpPort;
import org.onosproject.core.ApplicationId;
import org.onosproject.net.DeviceId;
import org.onosproject.net.Host;
import org.onosproject.net.HostId;
import org.onosproject.net.PortNumber;
import org.onosproject.net.flow.DefaultFlowRule;
import org.onosproject.net.flow.DefaultTrafficSelector;
import org.onosproject.net.flow.DefaultTrafficTreatment;
import org.onosproject.net.flow.FlowRule;
import org.onosproject.net.flow.FlowRuleService;
import org.onosproject.net.flow.TrafficSelector;
import org.onosproject.net.flow.TrafficTreatment;
import org.onosproject.net.flowobjective.DefaultForwardingObjective;
import org.onosproject.net.flowobjective.FlowObjectiveService;
import org.onosproject.net.flowobjective.ForwardingObjective;
import org.onosproject.net.host.HostService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;

public class QosPolicyEnforcer {
    
    private final Logger log = LoggerFactory.getLogger(getClass());
    
    private static final int PRIORITY_QOS_RULE = 40000;      
    private static final int PRIORITY_DEFAULT = 10000;        
    
    private static final int FLOW_TIMEOUT = 0;     
    private static final int HARD_TIMEOUT = 600;   
    
    private final FlowRuleService flowRuleService;
    private final FlowObjectiveService flowObjectiveService;
    private final HostService hostService;
    private final ApplicationId appId;
    
    private final Set<FlowRule> installedRules = new HashSet<>();
    
    public QosPolicyEnforcer(FlowRuleService flowRuleService,
                             FlowObjectiveService flowObjectiveService,
                             HostService hostService,
                             ApplicationId appId) {
        this.flowRuleService = flowRuleService;
        this.flowObjectiveService = flowObjectiveService;
        this.hostService = hostService;
        this.appId = appId;
    }
    
    public void installQosFlowRule(DeviceId deviceId,
                                    MacAddress srcMac,
                                    MacAddress dstMac,
                                    IpPrefix srcIp,
                                    IpPrefix dstIp,
                                    byte protocol,
                                    int srcPort,
                                    int dstPort,
                                    PortNumber outputPort,
                                    TrafficType trafficType) {
        
        try {
            
            if (deviceId == null || outputPort == null || trafficType == null) {
                log.error("Cannot install flow rule: null parameters");
                return;
            }
            
            TrafficSelector.Builder selectorBuilder = DefaultTrafficSelector.builder()
                    .matchEthType(Ethernet.TYPE_IPV4);
            
            if (srcMac != null) {
                selectorBuilder.matchEthSrc(srcMac);
            }
            if (dstMac != null) {
                selectorBuilder.matchEthDst(dstMac);
            }
            if (srcIp != null) {
                selectorBuilder.matchIPSrc(srcIp);
            }
            if (dstIp != null) {
                selectorBuilder.matchIPDst(dstIp);
            }
            
            if (protocol == IPv4.PROTOCOL_UDP) {
                selectorBuilder.matchIPProtocol(IPv4.PROTOCOL_UDP);
                if (srcPort > 0) {
                    selectorBuilder.matchUdpSrc(TpPort.tpPort(srcPort));
                }
                if (dstPort > 0) {
                    selectorBuilder.matchUdpDst(TpPort.tpPort(dstPort));
                }
            } else if (protocol == IPv4.PROTOCOL_TCP) {
                selectorBuilder.matchIPProtocol(IPv4.PROTOCOL_TCP);
                if (srcPort > 0) {
                    selectorBuilder.matchTcpSrc(TpPort.tpPort(srcPort));
                }
                if (dstPort > 0) {
                    selectorBuilder.matchTcpDst(TpPort.tpPort(dstPort));
                }
            }
            
            TrafficSelector selector = selectorBuilder.build();
            
            TrafficTreatment treatment = DefaultTrafficTreatment.builder()
                    .setQueue(trafficType.getQueueId())
                    .setOutput(outputPort)
                    .build();
            
            FlowRule flowRule = DefaultFlowRule.builder()
                    .forDevice(deviceId)
                    .withSelector(selector)
                    .withTreatment(treatment)
                    .withPriority(PRIORITY_QOS_RULE)
                    .fromApp(appId)
                    .makePermanent()  
                    .build();
            
            flowRuleService.applyFlowRules(flowRule);
            installedRules.add(flowRule);
            
            String protoName = (protocol == IPv4.PROTOCOL_UDP) ? "UDP" : "TCP";
            log.info("✓ INSTALLED QoS Rule on {}: {} {}:{} -> {}:{} => Queue {} ({}) out port {}",
                    deviceId, protoName, srcIp, srcPort, dstIp, dstPort,
                    trafficType.getQueueId(), trafficType.getDisplayName(), outputPort);
            
        } catch (Exception e) {
            log.error("Failed to install QoS flow rule: {}", e.getMessage(), e);
        }
    }
    
    public void installProactivePortRule(DeviceId deviceId,
                                          byte protocol,
                                          int dstPort,
                                          PortNumber outputPort,
                                          TrafficType trafficType) {
        
        TrafficSelector.Builder selectorBuilder = DefaultTrafficSelector.builder()
                .matchEthType(Ethernet.TYPE_IPV4);
        
        if (protocol == IPv4.PROTOCOL_UDP) {
            selectorBuilder.matchIPProtocol(IPv4.PROTOCOL_UDP)
                          .matchUdpDst(TpPort.tpPort(dstPort));
        } else if (protocol == IPv4.PROTOCOL_TCP) {
            selectorBuilder.matchIPProtocol(IPv4.PROTOCOL_TCP)
                          .matchTcpDst(TpPort.tpPort(dstPort));
        }
        
        TrafficSelector selector = selectorBuilder.build();
        
        TrafficTreatment treatment = DefaultTrafficTreatment.builder()
                .setQueue(trafficType.getQueueId())
                .setOutput(outputPort)
                .build();
        
        FlowRule flowRule = DefaultFlowRule.builder()
                .forDevice(deviceId)
                .withSelector(selector)
                .withTreatment(treatment)
                .withPriority(PRIORITY_QOS_RULE)
                .fromApp(appId)
                .makePermanent()  
                .build();
        
        flowRuleService.applyFlowRules(flowRule);
        installedRules.add(flowRule);
        
        log.info("Installed proactive QoS rule on {}: port {} -> Queue {} ({})",
                deviceId, dstPort, trafficType.getQueueId(), trafficType.getDisplayName());
    }
    
    public void installQosObjective(DeviceId deviceId,
                                     TrafficSelector selector,
                                     TrafficType trafficType,
                                     PortNumber outputPort) {
        
        TrafficTreatment treatment = DefaultTrafficTreatment.builder()
                .setQueue(trafficType.getQueueId())
                .setOutput(outputPort)
                .build();
        
        ForwardingObjective forwardingObjective = DefaultForwardingObjective.builder()
                .withSelector(selector)
                .withTreatment(treatment)
                .withPriority(PRIORITY_QOS_RULE)
                .withFlag(ForwardingObjective.Flag.VERSATILE)
                .fromApp(appId)
                .makeTemporary(FLOW_TIMEOUT)
                .add();
        
        flowObjectiveService.forward(deviceId, forwardingObjective);
        
        log.info("Installed QoS forwarding objective on {}: {} -> Queue {}",
                deviceId, selector, trafficType.getQueueId());
    }
    
    public TrafficTreatment createQosTreatment(TrafficType trafficType, PortNumber outputPort) {
        return DefaultTrafficTreatment.builder()
                .setQueue(trafficType.getQueueId())
                .setOutput(outputPort)
                .build();
    }
    
    public TrafficTreatment createQueueOnlyTreatment(TrafficType trafficType) {
        return DefaultTrafficTreatment.builder()
                .setQueue(trafficType.getQueueId())
                .build();
    }
    
    public PortNumber findOutputPort(DeviceId deviceId, MacAddress dstMac) {
        HostId hostId = HostId.hostId(dstMac);
        Host host = hostService.getHost(hostId);
        
        if (host != null && host.location().deviceId().equals(deviceId)) {
            return host.location().port();
        }
        
        return PortNumber.FLOOD;
    }
    
    public void removeAllRules() {
        log.info("Removing {} QoS flow rules", installedRules.size());
        
        for (FlowRule rule : installedRules) {
            flowRuleService.removeFlowRules(rule);
        }
        installedRules.clear();
        
        log.info("All QoS flow rules removed");
    }
    
    public int getInstalledRuleCount() {
        return installedRules.size();
    }
}
