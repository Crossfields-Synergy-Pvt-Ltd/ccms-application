package com.vnetsoft.ccms.controller;

import static org.hamcrest.Matchers.is;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.servlet.http.HttpServletRequest;

import org.junit.Before;
import org.junit.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.vnetsoft.ccms.pojo.AutomationGroup;
import com.vnetsoft.ccms.pojo.AutomationSchedule;
import com.vnetsoft.ccms.pojo.User;
import com.vnetsoft.ccms.services.UserServices;

public class AutomationControllerTest extends AbstractControllerTest {
    @Mock private AutomationService automationService;
    @Mock private UserServices userServices;
    @InjectMocks private AutomationController controller;
    private User admin;
    private User regularUser;

    @Before
    @Override
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        admin = new User(); admin.setEmail("admin@example.com"); admin.setRole("ADMIN");
        regularUser = new User(); regularUser.setEmail("user@example.com"); regularUser.setRole("USER");
        configureController(controller);
    }

    @Test
    public void adminCanQueueInstantCommand() throws Exception {
        when(userServices.getEntityById("admin@example.com")).thenReturn(admin);
        performPostWithRequestAttribute("/automation/groups/g1/on", "authenticatedEmail", "admin@example.com")
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.code", is(202)));
    }

    @Test
    public void nonAdminCannotChangeAutomation() throws Exception {
        when(userServices.getEntityById("user@example.com")).thenReturn(regularUser);
        performPostWithRequestAttribute("/automation/groups/g1/off", "authenticatedEmail", "user@example.com")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code", is(403)));
    }

    @Test
    public void anonymousCannotCreateGroup() throws Exception {
        performPost("/automation/groups", "{\"name\":\"Main Road\"}")
                .andExpect(status().isForbidden());
    }

    @Test
    public void adminCanSaveScheduleForGroup() throws Exception {
        when(userServices.getEntityById("admin@example.com")).thenReturn(admin);
        AutomationSchedule saved = new AutomationSchedule(); saved.setGroupId("g1"); saved.setOnTime("18:30"); saved.setOffTime("05:45");
        when(automationService.saveSchedule(any(AutomationSchedule.class))).thenReturn(saved);
        performPutWithRequestAttribute("/automation/groups/g1/schedule", "{\"onTime\":\"18:30\",\"offTime\":\"05:45\"}",
                "authenticatedEmail", "admin@example.com").andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions performPutWithRequestAttribute(String url, String json,
            String name, Object value) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(json).requestAttr(name, value)
                .accept(org.springframework.http.MediaType.APPLICATION_JSON));
    }
}
