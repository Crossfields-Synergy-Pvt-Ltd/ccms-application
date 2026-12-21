package com.vnetsoft.ccms.pojo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "automation_schedules")
public class AutomationSchedule {
    @Id
    private String id;
    private String groupId;
    private boolean enabled = true;
    private String onTime;
    private String offTime;
    private String timezone = "UTC";
    private String daysOfWeek = "1,2,3,4,5,6,7";
    private int retryIntervalSeconds = 30;
    private int maxRetries = 5;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getOnTime() { return onTime; }
    public void setOnTime(String onTime) { this.onTime = onTime; }
    public String getOffTime() { return offTime; }
    public void setOffTime(String offTime) { this.offTime = offTime; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getDaysOfWeek() { return daysOfWeek; }
    public void setDaysOfWeek(String daysOfWeek) { this.daysOfWeek = daysOfWeek; }
    public int getRetryIntervalSeconds() { return retryIntervalSeconds; }
    public void setRetryIntervalSeconds(int retryIntervalSeconds) { this.retryIntervalSeconds = retryIntervalSeconds; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
}
