package com.vnetsoft.ccms.pojo;

public class AutomationGroupMember {
    private String dcuSerialNumber;
    private int dcuIdentifier;
    private int nodeId;

    public AutomationGroupMember() { }

    public AutomationGroupMember(String dcuSerialNumber, int dcuIdentifier, int nodeId) {
        this.dcuSerialNumber = dcuSerialNumber;
        this.dcuIdentifier = dcuIdentifier;
        this.nodeId = nodeId;
    }

    public String getDcuSerialNumber() { return dcuSerialNumber; }
    public void setDcuSerialNumber(String dcuSerialNumber) { this.dcuSerialNumber = dcuSerialNumber; }
    public int getDcuIdentifier() { return dcuIdentifier; }
    public void setDcuIdentifier(int dcuIdentifier) { this.dcuIdentifier = dcuIdentifier; }
    public int getNodeId() { return nodeId; }
    public void setNodeId(int nodeId) { this.nodeId = nodeId; }
}
