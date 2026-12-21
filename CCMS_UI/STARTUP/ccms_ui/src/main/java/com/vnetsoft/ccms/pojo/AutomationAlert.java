package com.vnetsoft.ccms.pojo;

import java.util.Date;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "automation_alerts")
public class AutomationAlert {
    @Id
    private String id;
    private String alertKey;
    private String type;
    private String groupId;
    private String dcuSerialNumber;
    private String action;
    private String message;
    private String status = "OPEN";
    private Date createdAt;
    private Date updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getAlertKey() { return alertKey; }
    public void setAlertKey(String alertKey) { this.alertKey = alertKey; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getDcuSerialNumber() { return dcuSerialNumber; }
    public void setDcuSerialNumber(String dcuSerialNumber) { this.dcuSerialNumber = dcuSerialNumber; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}
