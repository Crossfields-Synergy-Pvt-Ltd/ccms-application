package com.vnetsoft.ccms.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.util.Arrays;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import com.vnetsoft.ccms.pojo.AutomationGroup;
import com.vnetsoft.ccms.pojo.AutomationGroupMember;
import com.vnetsoft.ccms.pojo.AutomationAlert;
import com.vnetsoft.ccms.pojo.AutomationCommandJob;
import com.vnetsoft.ccms.pojo.AutomationSchedule;
import com.vnetsoft.ccms.pojo.HandShake;
import com.vnetsoft.ccms.services.DCUServices;

public class AutomationServiceTest {
    @Mock private MongoTemplate mongoTemplate;
    @Mock private DCUServices dcuServices;
    @Mock private RestTemplate commandClient;
    private AutomationService service;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        service = new AutomationService();
        ReflectionTestUtils.setField(service, "mongoTemplate", mongoTemplate);
        ReflectionTestUtils.setField(service, "dcuServices", dcuServices);
        ReflectionTestUtils.setField(service, "commandClient", commandClient);
    }

    @Test
    public void groupUsesExistingDcuIdentifiers() throws Exception {
        HandShake hs = new HandShake(); hs.setGateway_identifier(2043); hs.setLight_node_id(7);
        when(dcuServices.getHandShakeByID("DCU-1")).thenReturn(hs);
        when(mongoTemplate.findOne(any(Query.class), any(Class.class))).thenReturn(null);
        AutomationGroup group = new AutomationGroup(); group.setName("Main Road");
        group.setMembers(Arrays.asList(new AutomationGroupMember("DCU-1", 0, 0)));
        AutomationGroup result = service.saveGroup(group);
        assertEquals(2043, result.getMembers().get(0).getDcuIdentifier());
        assertEquals(7, result.getMembers().get(0).getNodeId());
    }

    @Test
    public void loadsAllSchedulesForGroupOverview() {
        when(mongoTemplate.findAll(AutomationSchedule.class)).thenReturn(Arrays.asList(new AutomationSchedule()));
        assertEquals(1, service.schedules().size());
    }

    @Test(expected = IllegalStateException.class)
    public void dcuCannotBelongToTwoGroups() throws Exception {
        HandShake hs = new HandShake(); hs.setGateway_identifier(1); hs.setLight_node_id(1);
        AutomationGroup existing = new AutomationGroup(); existing.setId("other"); existing.setName("Other");
        when(dcuServices.getHandShakeByID("DCU-1")).thenReturn(hs);
        when(mongoTemplate.findOne(any(Query.class), any(Class.class))).thenReturn(existing);
        AutomationGroup group = new AutomationGroup(); group.setId("new"); group.setName("New");
        group.setMembers(Arrays.asList(new AutomationGroupMember("DCU-1", 1, 1)));
        service.saveGroup(group);
    }

    @Test(expected = IllegalArgumentException.class)
    public void scheduleRejectsInvalidTime() {
        AutomationGroup group = new AutomationGroup(); group.setId("g1");
        when(mongoTemplate.findById("g1", AutomationGroup.class)).thenReturn(group);
        AutomationSchedule schedule = new AutomationSchedule(); schedule.setGroupId("g1");
        schedule.setOnTime("25:00"); schedule.setOffTime("05:00");
        service.saveSchedule(schedule);
    }

    @Test
    public void instantDoesNotChangeGroupSchedule() {
        AutomationGroup group = new AutomationGroup(); group.setId("g1"); group.setName("Main");
        group.setMembers(Arrays.asList(new AutomationGroupMember("DCU-1", 1, 2)));
        when(mongoTemplate.findById("g1", AutomationGroup.class)).thenReturn(group);
        service.instant("g1", "ON");
        verify(mongoTemplate, never()).remove(any(Query.class), any(Class.class));
        verify(mongoTemplate).save(any(com.vnetsoft.ccms.pojo.AutomationCommandJob.class));
    }

    @Test
    public void dispatchesThroughActiveChannelEvenWhenMongoConnectionFlagIsStale() throws Exception {
        HandShake handshake = new HandShake();
        handshake.setGateway_identifier(2043);
        handshake.setLight_node_id(1);
        handshake.setConnection_status(0);
        when(dcuServices.getHandShakeByID("DCU-1")).thenReturn(handshake);
        when(commandClient.getForObject(any(String.class), any(Class.class))).thenReturn("DONE");

        AutomationCommandJob job = new AutomationCommandJob();
        job.setId("job-1"); job.setGroupId("g1"); job.setDcuSerialNumber("DCU-1"); job.setAction("ON");
        ReflectionTestUtils.invokeMethod(service, "dispatch", job);

        verify(commandClient).getForObject(any(String.class), any(Class.class));
        verify(mongoTemplate).updateFirst(any(Query.class), any(org.springframework.data.mongodb.core.query.Update.class),
                eq(AutomationCommandJob.class));
    }

    @Test
    public void failedServerDeliveryCreatesAnAutomationAlert() throws Exception {
        HandShake handshake = new HandShake();
        handshake.setGateway_identifier(2043);
        handshake.setLight_node_id(1);
        when(dcuServices.getHandShakeByID("DCU-1")).thenReturn(handshake);
        when(commandClient.getForObject(any(String.class), any(Class.class))).thenReturn("FAILED");
        when(mongoTemplate.findOne(any(Query.class), eq(AutomationAlert.class))).thenReturn(null);

        AutomationCommandJob job = new AutomationCommandJob();
        job.setId("job-2"); job.setGroupId("g1"); job.setDcuSerialNumber("DCU-1"); job.setAction("ON");
        ReflectionTestUtils.invokeMethod(service, "dispatch", job);

        verify(mongoTemplate).save(any(AutomationAlert.class));
    }
}
