package com.vnetsoft.ccms.controller;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.apache.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import com.vnetsoft.ccms.pojo.AutomationAlert;
import com.vnetsoft.ccms.pojo.AutomationCommandJob;
import com.vnetsoft.ccms.pojo.AutomationGroup;
import com.vnetsoft.ccms.pojo.AutomationGroupMember;
import com.vnetsoft.ccms.pojo.AutomationSchedule;
import com.vnetsoft.ccms.pojo.HandShake;
import com.vnetsoft.ccms.services.DCUServices;

/** Persistent group automation coordinator. It deliberately uses the existing ON/OFF protocol. */
@Component
public class AutomationService {
    private static final Logger logger = Logger.getLogger(AutomationService.class);
    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH:mm");

    @Autowired private MongoTemplate mongoTemplate;
    @Autowired private DCUServices dcuServices;
    private final ExecutorService dispatcher = Executors.newFixedThreadPool(32);
    private final RestTemplate commandClient = new RestTemplate();

    @Value("${ccms.server.host:localhost}") private String serverHost;
    @Value("${backend.http.port:8102}") private String serverPort;

    public List<AutomationGroup> groups() {
        return mongoTemplate.findAll(AutomationGroup.class);
    }

    public List<AutomationSchedule> schedules() {
        return mongoTemplate.findAll(AutomationSchedule.class);
    }

    public AutomationGroup getGroup(String id) {
        return mongoTemplate.findById(id, AutomationGroup.class);
    }

    public AutomationGroup saveGroup(AutomationGroup group) throws Exception {
        if (group == null || group.getName() == null || group.getName().trim().isEmpty())
            throw new IllegalArgumentException("Group name is required");
        List<AutomationGroupMember> members = group.getMembers() == null
                ? new ArrayList<AutomationGroupMember>() : group.getMembers();
        Set<String> seen = new HashSet<String>();
        for (AutomationGroupMember member : members) {
            if (member.getDcuSerialNumber() == null || member.getDcuSerialNumber().trim().isEmpty())
                throw new IllegalArgumentException("DCU serial number is required");
            if (!seen.add(member.getDcuSerialNumber()))
                throw new IllegalArgumentException("A DCU cannot be added twice to one group");
            HandShake handshake = dcuServices.getHandShakeByID(member.getDcuSerialNumber());
            if (handshake == null)
                throw new IllegalArgumentException("DCU does not exist: " + member.getDcuSerialNumber());
            Query assigned = new Query(Criteria.where("members.dcuSerialNumber").is(member.getDcuSerialNumber()));
            AutomationGroup existing = mongoTemplate.findOne(assigned, AutomationGroup.class);
            if (existing != null && !existing.getId().equals(group.getId()))
                throw new IllegalStateException("DCU already belongs to group " + existing.getName());
            member.setDcuIdentifier(handshake.getGateway_identifier());
            member.setNodeId(handshake.getLight_node_id());
        }
        Date now = new Date();
        if (group.getId() == null || group.getId().trim().isEmpty()) {
            group.setId(UUID.randomUUID().toString());
            group.setCreatedAt(now);
        }
        group.setUpdatedAt(now);
        group.setMembers(members);
        mongoTemplate.save(group);
        return group;
    }

    public void deleteGroup(String id) {
        mongoTemplate.remove(new Query(Criteria.where("_id").is(id)), AutomationGroup.class);
        mongoTemplate.remove(new Query(Criteria.where("groupId").is(id)), AutomationSchedule.class);
    }

    public AutomationSchedule saveSchedule(AutomationSchedule schedule) {
        if (schedule == null || schedule.getGroupId() == null)
            throw new IllegalArgumentException("Group is required");
        if (getGroup(schedule.getGroupId()) == null)
            throw new IllegalArgumentException("Group does not exist");
        validateTime(schedule.getOnTime());
        validateTime(schedule.getOffTime());
        try { ZoneId.of(schedule.getTimezone()); } catch (Exception e) {
            throw new IllegalArgumentException("Invalid timezone: " + schedule.getTimezone());
        }
        if (schedule.getId() == null || schedule.getId().trim().isEmpty())
            schedule.setId(UUID.randomUUID().toString());
        AutomationSchedule current = mongoTemplate.findOne(
                new Query(Criteria.where("groupId").is(schedule.getGroupId())), AutomationSchedule.class);
        if (current != null && !current.getId().equals(schedule.getId())) schedule.setId(current.getId());
        mongoTemplate.save(schedule);
        return schedule;
    }

    public AutomationSchedule getSchedule(String groupId) {
        return mongoTemplate.findOne(new Query(Criteria.where("groupId").is(groupId)), AutomationSchedule.class);
    }

    public List<AutomationAlert> alerts(String status) {
        Query query = status == null || status.trim().isEmpty() ? new Query()
                : new Query(Criteria.where("status").is(status));
        return mongoTemplate.find(query, AutomationAlert.class);
    }

    public void acknowledgeAlert(String id) { updateAlert(id, "ACKNOWLEDGED"); }
    public void resolveAlert(String id) { updateAlert(id, "RESOLVED"); }

    private void updateAlert(String id, String status) {
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(id)),
                new Update().set("status", status).set("updatedAt", new Date()), AutomationAlert.class);
    }

    public void instant(String groupId, String action) {
        AutomationGroup group = requireGroup(groupId);
        logger.info("AUTOMATION_INSTANT_REQUEST groupId=" + groupId + " action=" + action);
        enqueue(group, action, "INSTANT", new Date(), "instant-" + UUID.randomUUID());
    }

    @Scheduled(fixedDelay = 10000)
    public void tick() {
        Date now = new Date();
        for (AutomationSchedule schedule : mongoTemplate.find(
                new Query(Criteria.where("enabled").is(true)), AutomationSchedule.class)) {
            AutomationGroup group = getGroup(schedule.getGroupId());
            if (group == null || !group.isEnabled()) continue;
            ZonedDateTime local = ZonedDateTime.now(ZoneId.of(schedule.getTimezone()));
            String minute = local.format(MINUTE);
            String action = null;
            if (isEnabledDay(schedule, local.getDayOfWeek())) {
                if (matches(schedule.getOnTime(), local)) action = "ON";
                if (matches(schedule.getOffTime(), local)) action = "OFF";
            }
            if (action != null) enqueue(group, action, "AUTOMATIC", now,
                    schedule.getId() + "-" + minute + "-" + action);
        }
        dispatchReadyJobs();
    }

    private boolean matches(String time, ZonedDateTime local) {
        if (time == null || time.trim().isEmpty()) return false;
        return time.equals(String.format("%02d:%02d", local.getHour(), local.getMinute()));
    }

    private boolean isEnabledDay(AutomationSchedule schedule, DayOfWeek day) {
        if (schedule.getDaysOfWeek() == null || schedule.getDaysOfWeek().trim().isEmpty()) return false;
        for (String value : schedule.getDaysOfWeek().split(",")) {
            try {
                if (Integer.parseInt(value.trim()) == day.getValue()) return true;
            } catch (NumberFormatException ignored) { }
        }
        return false;
    }

    private void enqueue(AutomationGroup group, String action, String source, Date scheduled, String eventKey) {
        for (AutomationGroupMember member : group.getMembers() == null
                ? Collections.<AutomationGroupMember>emptyList() : group.getMembers()) {
            Query existing = new Query(Criteria.where("eventKey").is(eventKey)
                    .and("dcuSerialNumber").is(member.getDcuSerialNumber()));
            if (mongoTemplate.findOne(existing, AutomationCommandJob.class) != null) continue;
            AutomationCommandJob job = new AutomationCommandJob();
            // Deterministic IDs make repeated scheduler ticks/restarts idempotent.
            job.setId(eventKey + "::" + member.getDcuSerialNumber());
            job.setGroupId(group.getId()); job.setDcuSerialNumber(member.getDcuSerialNumber());
            job.setDcuIdentifier(member.getDcuIdentifier()); job.setNodeId(member.getNodeId());
            job.setAction(action); job.setSource(source); job.setStatus("QUEUED");
            job.setScheduledTime(scheduled); job.setEventKey(eventKey);
            mongoTemplate.save(job);
            logger.info(jobLog("AUTOMATION_COMMAND_QUEUED", job, "status=QUEUED"));
        }
        dispatchReadyJobs();
    }

    private void dispatchReadyJobs() {
        Date now = new Date();
        Query query = new Query(new Criteria().orOperator(
                Criteria.where("status").is("QUEUED"),
                new Criteria().andOperator(Criteria.where("status").is("RETRYING"),
                        Criteria.where("nextAttemptAt").lte(now))));
        for (final AutomationCommandJob job : mongoTemplate.find(query, AutomationCommandJob.class)) {
            mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(job.getId()).and("status").is(job.getStatus())),
                    new Update().set("status", "SENDING"), AutomationCommandJob.class);
            dispatcher.submit(new Runnable() { public void run() { dispatch(job); } });
        }
    }

    private void dispatch(AutomationCommandJob job) {
        logger.info(jobLog("AUTOMATION_COMMAND_SENDING", job, "status=SENDING"));
        try {
            HandShake handshake = dcuServices.getHandShakeByID(job.getDcuSerialNumber());
            if (handshake == null)
                throw new IllegalStateException("DCU is disconnected");
            String command = job.getAction().equals("ON") ? "manuval_on" : "manuval_off";
            String uri = "http://" + serverHost + ":" + serverPort + "/user/push/" + command
                    + "?dcu_serial_number=" + URLEncoder.encode(job.getDcuSerialNumber(), "UTF-8")
                    + "&dcu_identifier=" + handshake.getGateway_identifier()
                    + "&node_id=" + handshake.getLight_node_id();
            String result = commandClient.getForObject(uri, String.class);
            if (!"DONE".equalsIgnoreCase(result == null ? "" : result.trim()))
                throw new IllegalStateException("DCU command was not delivered: " + result);
            mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(job.getId())),
                    new Update().set("status", "SUCCESS").set("lastAttemptAt", new Date()), AutomationCommandJob.class);
            logger.info(jobLog("AUTOMATION_COMMAND_SUCCESS", job, "status=SUCCESS"));
        } catch (Exception e) {
            fail(job, e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private void fail(AutomationCommandJob job, String message) {
        int retries = job.getRetryCount() + 1;
        AutomationSchedule schedule = getSchedule(job.getGroupId());
        int maxRetries = schedule == null || schedule.getMaxRetries() < 1 ? 5 : schedule.getMaxRetries();
        int retryInterval = schedule == null || schedule.getRetryIntervalSeconds() < 1
                ? 30 : schedule.getRetryIntervalSeconds();
        boolean exhausted = retries >= maxRetries;
        String nextStatus = exhausted ? "EXHAUSTED" : "RETRYING";
        Update update = new Update().set("retryCount", retries).set("lastAttemptAt", new Date())
                .set("errorMessage", message).set("status", nextStatus);
        if (!exhausted) update.set("nextAttemptAt", new Date(System.currentTimeMillis() + retryInterval * 1000L));
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(job.getId())), update, AutomationCommandJob.class);
        logger.error(jobLog("AUTOMATION_COMMAND_FAILED", job,
                "status=" + nextStatus + " retryCount=" + retries + " reason=" + sanitizeLogValue(message)));
        createAlert(job, message);
    }

    private void createAlert(AutomationCommandJob job, String message) {
        String key = job.getId();
        Query query = new Query(Criteria.where("alertKey").is(key));
        AutomationAlert existing = mongoTemplate.findOne(query, AutomationAlert.class);
        if (existing != null) return;
        AutomationAlert alert = new AutomationAlert();
        alert.setId(UUID.randomUUID().toString()); alert.setAlertKey(key);
        alert.setType(message.toLowerCase().contains("disconnect") ? "DCU_DISCONNECTED" : "DCU_COMMAND_FAILED");
        alert.setGroupId(job.getGroupId()); alert.setDcuSerialNumber(job.getDcuSerialNumber());
        alert.setAction(job.getAction()); alert.setMessage(message); alert.setCreatedAt(new Date()); alert.setUpdatedAt(new Date());
        mongoTemplate.save(alert);
        logger.error(jobLog("AUTOMATION_ALERT_CREATED", job,
                "alertId=" + alert.getId() + " alertType=" + alert.getType() + " reason=" + sanitizeLogValue(message)));
    }

    private String jobLog(String event, AutomationCommandJob job, String details) {
        return event + " jobId=" + job.getId()
                + " groupId=" + job.getGroupId()
                + " dcuSerialNumber=" + job.getDcuSerialNumber()
                + " action=" + job.getAction()
                + " source=" + job.getSource()
                + " " + details;
    }

    private String sanitizeLogValue(String value) {
        return value == null ? "unknown" : value.replace('\n', ' ').replace('\r', ' ');
    }

    private AutomationGroup requireGroup(String id) {
        AutomationGroup group = getGroup(id);
        if (group == null) throw new IllegalArgumentException("Group does not exist");
        return group;
    }

    private void validateTime(String value) {
        if (value == null || !value.matches("^([01]\\d|2[0-3]):[0-5]\\d$"))
            throw new IllegalArgumentException("Time must use HH:mm format");
    }
}
