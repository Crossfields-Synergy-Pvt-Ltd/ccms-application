package com.vnetsoft.ccms.controller;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.when;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.Before;
import org.junit.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import com.vnetsoft.ccms.pojo.DCUConfiguration;
import com.vnetsoft.ccms.pojo.HandShake;
import com.vnetsoft.ccms.pojo.Status;
import com.vnetsoft.ccms.pojo.SchedulerConfiguration;
import com.vnetsoft.ccms.services.DCUServices;
import com.vnetsoft.ccms.services.NodeServices;

public class DeviceConfigurationControllerTest extends AbstractControllerTest {

    @Mock
    private DCUServices userServices;

    @Mock
    private NodeServices nodeServices;
    @Mock
    private RestTemplate commandClient;

    @InjectMocks
    private DeviceConfigurationController controller;

    @Before
    @Override
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        ReflectionTestUtils.setField(controller, "serverHost", "localhost");
        ReflectionTestUtils.setField(controller, "commandClient", commandClient);
        when(commandClient.getForObject(any(String.class), eq(String.class))).thenReturn("OK");
        configureController(controller);
    }

    // --- lights_on ---

    @Test
    public void testTurnOnLights_ValidParams_ReturnsStatus200() throws Exception {
        HandShake mockHs = new HandShake();
        mockHs.setGateway_identifier(2043);
        mockHs.setGateway_serial_number("1905HY1P1C009534");
        mockHs.setLight_node_id(1);

        when(userServices.getHandShakeByID("1905HY1P1C009534")).thenReturn(mockHs);

        performGet("/device_conf/lights_on?device_serial_number=1905HY1P1C009534&device_identifier=2043")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(200)))
            .andExpect(jsonPath("$.message", is("success")));
    }

    @Test
    public void testTurnOnLights_HandShakeNotFound_ReturnsStatus404() throws Exception {
        when(userServices.getHandShakeByID("NONEXISTENT")).thenReturn(null);

        performGet("/device_conf/lights_on?device_serial_number=NONEXISTENT&device_identifier=1")
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    public void testTurnOnLights_EmptySerial_ReturnsBadRequest() throws Exception {
        performGet("/device_conf/lights_on?device_serial_number=&device_identifier=2043")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code", is(400)));
    }

    // --- lights_off ---

    @Test
    public void testTurnOffLights_ValidParams_ReturnsStatus200() throws Exception {
        HandShake mockHs = new HandShake();
        mockHs.setGateway_identifier(2043);
        mockHs.setGateway_serial_number("1905HY1P1C009534");
        mockHs.setLight_node_id(1);

        when(userServices.getHandShakeByID("1905HY1P1C009534")).thenReturn(mockHs);

        performGet("/device_conf/lights_off?device_serial_number=1905HY1P1C009534&device_identifier=2043")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(200)))
            .andExpect(jsonPath("$.message", is("success")));
    }

    @Test
    public void testTurnOffLights_HandShakeNotFound_ReturnsStatus404() throws Exception {
        when(userServices.getHandShakeByID("NONEXISTENT")).thenReturn(null);

        performGet("/device_conf/lights_off?device_serial_number=NONEXISTENT&device_identifier=1")
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    public void testTurnOffLights_EmptyParams_ReturnsBadRequest() throws Exception {
        performGet("/device_conf/lights_off?device_serial_number=&device_identifier=")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code", is(400)));
    }

    // --- sync_dcu_configuration ---

    @Test
    public void testSyncDcuConfig_ValidConfig_ReturnsStatus200() throws Exception {
        DCUConfiguration config = new DCUConfiguration();
        config.setDcu_id("DCU001");
        config.setApn_name("test.apn");

        HandShake mockHs = new HandShake();
        mockHs.setGateway_identifier(2043);
        mockHs.setGateway_serial_number("1905HY1P1C009534");

        when(userServices.getHandShakeByID("DCU001")).thenReturn(mockHs);
        when(userServices.addDCUConfiguration(any(DCUConfiguration.class))).thenReturn(true);

        performPost("/device_conf/sync_dcu_configuration", toJson(config))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(200)))
            .andExpect(jsonPath("$.message", is("Success")));
    }

    @Test
    public void testSyncDcuConfig_HandShakeNotFound_ReturnsError() throws Exception {
        DCUConfiguration config = new DCUConfiguration();
        config.setDcu_id("NONEXISTENT");

        when(userServices.getHandShakeByID("NONEXISTENT")).thenThrow(new RuntimeException("Not found"));

        performPost("/device_conf/sync_dcu_configuration", toJson(config))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(0)));
    }

    @Test
    public void testSyncDcuConfig_EmptyBody_ReturnsError() throws Exception {
        performPost("/device_conf/sync_dcu_configuration", "")
            .andExpect(status().is4xxClientError());
    }

    // --- sync_node_conf ---

    @Test
    public void testSyncNodeConf_ValidId_ReturnsStatus200() throws Exception {
        HandShake mockHs = new HandShake();
        mockHs.setGateway_identifier(2043);

        when(userServices.getHandShakeByID("DCU001")).thenReturn(mockHs);
        when(nodeServices.getEntityList()).thenReturn(java.util.Collections.emptyList());

        performGet("/device_conf/sync_node_conf/DCU001")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(200)));
    }

    @Test
    public void testSyncNodeConf_NonexistentId_ReturnsStatus200() throws Exception {
        when(userServices.getHandShakeByID("BAD-ID")).thenThrow(new RuntimeException("Not found"));

        performGet("/device_conf/sync_node_conf/BAD-ID")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(0)));
    }

    // --- sync_schduler_conf ---

    @Test
    public void testSyncSchedulerConf_ValidId_ReturnsStatus200() throws Exception {
        HandShake mockHs = new HandShake();
        mockHs.setGateway_identifier(2043);
        mockHs.setSchedules_name("night");

        SchedulerConfiguration schedule = new SchedulerConfiguration();
        schedule.setHandle_1_time("06:00");
        schedule.setHandle_1_status("ON");
        schedule.setTime_slot_2(true);
        schedule.setData_interval_collection("15");
        schedule.setFault_detection("");
        schedule.setTimezoneid("India Standard Time(UTC+05:30)");
        schedule.setValid_till("2030-01-01T00:00:00.000Z");
        when(userServices.getHandShakeByID("DCU001")).thenReturn(mockHs);
        when(userServices.getSchedulerConfigurationById("night")).thenReturn(schedule);

        performGet("/device_conf/sync_schduler_conf?id=DCU001")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(200)));
    }

    @Test
    public void testSyncSchedulerConf_NonexistentId_ReturnsErrorStatus() throws Exception {
        when(userServices.getHandShakeByID("BAD-ID")).thenThrow(new RuntimeException("Not found"));

        performGet("/device_conf/sync_schduler_conf?id=BAD-ID")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code", is(0)));
    }

    @Test
    public void testScheduleBufferUsesConfiguredNodeAndTimezone() {
        SchedulerConfiguration schedule = new SchedulerConfiguration();
        schedule.setData_interval_collection("15");
        schedule.setFault_detection("");
        schedule.setTimezoneid("India Standard Time(UTC+05:30)");
        schedule.setValid_till("2030-01-01T00:00:00.000Z");
        schedule.setTime_slot_1(true);
        schedule.setHandle_0_time("06:00");
        schedule.setHandle_0_status("ON");

        String buffer = DeviceConfigurationController.buildSchedulerConfBuffer(schedule, 7);

        assertTrue("The configured node ID must be present in the schedule payload",
                buffer.contains("00000007"));
        assertTrue("06:00 IST must be encoded as 00:30 UTC",
                buffer.contains("00000708"));
    }

    @Test
    public void testScheduleBufferSupportsDimAndSkipsDisabledSlots() {
        SchedulerConfiguration schedule = new SchedulerConfiguration();
        schedule.setData_interval_collection("15");
        schedule.setFault_detection("");
        schedule.setTimezoneid("UTC");
        schedule.setValid_till("2030-01-01T00:00:00.000Z");
        schedule.setTime_slot_1(true);
        schedule.setHandle_0_time("18:00");
        schedule.setHandle_0_status("DIM");
        schedule.setSchedul_0_dim_value("40");
        schedule.setTime_slot_2(false);
        schedule.setHandle_1_time("19:00");
        schedule.setHandle_1_status("ON");

        String buffer = DeviceConfigurationController.buildSchedulerConfBuffer(schedule, 9);

        assertTrue("DIM must use protocol action type 2", buffer.contains("020028"));
        assertTrue("DIM value must be serialized", buffer.contains("0028"));
        assertFalse("Disabled slot must not be serialized", buffer.contains("00010B60"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testScheduleBufferRejectsEnabledSlotWithoutAction() {
        SchedulerConfiguration schedule = new SchedulerConfiguration();
        schedule.setData_interval_collection("15");
        schedule.setTimezoneid("UTC");
        schedule.setValid_till("2030-01-01T00:00:00.000Z");
        schedule.setTime_slot_1(true);
        schedule.setHandle_0_time("06:00");

        DeviceConfigurationController.buildSchedulerConfBuffer(schedule, 1);
    }

    @Test
    public void testTimezoneConversionUsesSelectedOffset() {
        assertEquals(1800, DeviceConfigurationController.getUTCSeconds(
                "06:00", "India Standard Time(UTC+05:30)"));
        assertEquals(21600, DeviceConfigurationController.getUTCSeconds("06:00", "UTC"));
    }

}
