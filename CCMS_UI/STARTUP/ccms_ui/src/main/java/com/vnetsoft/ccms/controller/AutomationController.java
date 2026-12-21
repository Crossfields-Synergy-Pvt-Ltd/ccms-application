package com.vnetsoft.ccms.controller;

import java.util.List;

import javax.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

import com.vnetsoft.ccms.pojo.AutomationAlert;
import com.vnetsoft.ccms.pojo.AutomationGroup;
import com.vnetsoft.ccms.pojo.AutomationSchedule;
import com.vnetsoft.ccms.pojo.Status;
import com.vnetsoft.ccms.pojo.User;
import com.vnetsoft.ccms.services.UserServices;

@RestController
@RequestMapping("/automation")
public class AutomationController {
    @Autowired private AutomationService automationService;
    @Autowired private UserServices userServices;

    @RequestMapping(value = "/groups", method = RequestMethod.GET)
    public List<AutomationGroup> groups() { return automationService.groups(); }

    @RequestMapping(value = "/schedules", method = RequestMethod.GET)
    public List<AutomationSchedule> schedules() { return automationService.schedules(); }

    @RequestMapping(value = "/groups", method = RequestMethod.POST)
    public ResponseEntity<?> saveGroup(@RequestBody AutomationGroup group, HttpServletRequest request) {
        return admin(request, new Action() { public Object run() throws Exception { return automationService.saveGroup(group); } });
    }

    @RequestMapping(value = "/groups/{id}", method = RequestMethod.DELETE)
    public ResponseEntity<?> deleteGroup(@PathVariable String id, HttpServletRequest request) {
        return admin(request, new Action() { public Object run() { automationService.deleteGroup(id); return new Status(200, "Group deleted"); } });
    }

    @RequestMapping(value = "/groups/{id}/schedule", method = RequestMethod.GET)
    public AutomationSchedule schedule(@PathVariable String id) { return automationService.getSchedule(id); }

    @RequestMapping(value = "/groups/{id}/schedule", method = RequestMethod.PUT)
    public ResponseEntity<?> saveSchedule(@PathVariable final String id, @RequestBody final AutomationSchedule schedule,
            HttpServletRequest request) {
        schedule.setGroupId(id);
        return admin(request, new Action() { public Object run() { return automationService.saveSchedule(schedule); } });
    }

    @RequestMapping(value = "/groups/{id}/on", method = RequestMethod.POST)
    public ResponseEntity<?> on(@PathVariable final String id, HttpServletRequest request) { return instant(id, "ON", request); }

    @RequestMapping(value = "/groups/{id}/off", method = RequestMethod.POST)
    public ResponseEntity<?> off(@PathVariable final String id, HttpServletRequest request) { return instant(id, "OFF", request); }

    @RequestMapping(value = "/alerts", method = RequestMethod.GET)
    public List<AutomationAlert> alerts(@RequestParam(value = "status", required = false) String status) {
        return automationService.alerts(status);
    }

    @RequestMapping(value = "/alerts/{id}/acknowledge", method = RequestMethod.POST)
    public ResponseEntity<?> acknowledge(@PathVariable final String id, HttpServletRequest request) {
        return admin(request, new Action() { public Object run() { automationService.acknowledgeAlert(id); return new Status(200, "Alert acknowledged"); } });
    }

    @RequestMapping(value = "/alerts/{id}/resolve", method = RequestMethod.POST)
    public ResponseEntity<?> resolve(@PathVariable final String id, HttpServletRequest request) {
        return admin(request, new Action() { public Object run() { automationService.resolveAlert(id); return new Status(200, "Alert resolved"); } });
    }

    private ResponseEntity<?> instant(final String id, final String action, HttpServletRequest request) {
        return admin(request, new Action() { public Object run() { automationService.instant(id, action); return new Status(202, "Command queued"); } });
    }

    private ResponseEntity<?> admin(HttpServletRequest request, Action action) {
        try {
            String email = (String) request.getAttribute("authenticatedEmail");
            User user = email == null ? null : userServices.getEntityById(email);
            if (user == null || !("ADMIN".equals(user.getRole()) || "SUPER ADMIN".equals(user.getRole())))
                return new ResponseEntity<Status>(new Status(403, "Administrator privileges are required"), HttpStatus.FORBIDDEN);
            Object result = action.run();
            HttpStatus responseStatus = result instanceof Status && ((Status) result).getCode() == 202
                    ? HttpStatus.ACCEPTED : HttpStatus.OK;
            return new ResponseEntity<Object>(result, responseStatus);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<Status>(new Status(400, e.getMessage()), HttpStatus.BAD_REQUEST);
        } catch (IllegalStateException e) {
            return new ResponseEntity<Status>(new Status(409, e.getMessage()), HttpStatus.CONFLICT);
        } catch (Exception e) {
            return new ResponseEntity<Status>(new Status(500, e.toString()), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private interface Action { Object run() throws Exception; }
}
