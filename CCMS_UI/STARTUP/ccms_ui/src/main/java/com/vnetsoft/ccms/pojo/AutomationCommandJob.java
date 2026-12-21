package com.vnetsoft.ccms.pojo;

import java.util.Date;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "automation_command_jobs")
public class AutomationCommandJob {
    @Id
    private String id;
    private String groupId;
    private String dcuSerialNumber;
    private int dcuIdentifier;
    private int nodeId;
    private String action;
    private String source;
    private String status;
    private String eventKey;
    private int retryCount;
    private Date scheduledTime;
    private Date lastAttemptAt;
    private Date nextAttemptAt;
    private String errorMessage;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getDcuSerialNumber() { return dcuSerialNumber; }
    public void setDcuSerialNumber(String dcuSerialNumber) { this.dcuSerialNumber = dcuSerialNumber; }
    public int getDcuIdentifier() { return dcuIdentifier; }
    public void setDcuIdentifier(int dcuIdentifier) { this.dcuIdentifier = dcuIdentifier; }
    public int getNodeId() { return nodeId; }
    public void setNodeId(int nodeId) { this.nodeId = nodeId; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getEventKey() { return eventKey; }
    public void setEventKey(String eventKey) { this.eventKey = eventKey; }
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public Date getScheduledTime() { return scheduledTime; }
    public void setScheduledTime(Date scheduledTime) { this.scheduledTime = scheduledTime; }
    public Date getLastAttemptAt() { return lastAttemptAt; }
    public void setLastAttemptAt(Date lastAttemptAt) { this.lastAttemptAt = lastAttemptAt; }
    public Date getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Date nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
}
