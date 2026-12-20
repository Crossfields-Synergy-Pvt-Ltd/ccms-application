package com.vnetsoft.ccms.controller;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.RestTemplate;

import com.vnetsoft.ccms.pojo.DCUConfiguration;
import com.vnetsoft.ccms.pojo.HandShake;
import com.vnetsoft.ccms.pojo.Node;
import com.vnetsoft.ccms.pojo.SchedulerConfiguration;
import com.vnetsoft.ccms.pojo.Status;
import com.vnetsoft.ccms.services.DCUServices;
import com.vnetsoft.ccms.services.NodeServices;

@Controller
@RequestMapping("/device_conf")
public class DeviceConfigurationController {

	@Autowired
	DCUServices userServices;

	@Autowired
	NodeServices nodeServices;
	
	static final Logger logger = Logger.getLogger(DeviceConfigurationController.class);

	@Value("${ccms.server.host}")
	private String serverHost;
	@Value("${backend.http.port:8102}")
	private String serverPort = "8102";
	private RestTemplate commandClient = new RestTemplate();
	
	@RequestMapping(value = "/sync_dcu_configuration", method = RequestMethod.POST, consumes = MediaType.APPLICATION_JSON_VALUE)
	public @ResponseBody Status syncDCUConfigurations(@RequestBody DCUConfiguration obj) {

		try {
			
			if(logger.isDebugEnabled()) {
				 logger.debug(obj);
			}
			
			String tmp = String.valueOf(System.currentTimeMillis());
	    	int tt = Integer.parseInt(tmp.substring(0, 10));
	    	
	    	String file_type = Integer.toHexString(tt);
	    	
			obj.setFile_identifier(file_type);
		//	obj.setStatus("0"); // pending
			userServices.addDCUConfiguration(obj);
			
			HandShake hand_shake = userServices.getHandShakeByID(obj.getDcu_id());
			StringBuilder sb = new StringBuilder();
			
			sb.append( "http://"+serverHost+":"+serverPort+"/user/push/sys_conf?dcu_id=")
			.append( obj.getDcu_id()+ "&buffer=" )
			.append(getInformationExchangePacket(hand_shake.getGateway_identifier(), file_type))
			.append("&dcu_identifier="+hand_shake.getGateway_identifier())
			.append("&node_data=")
			.append("&file_idetifier="+file_type)
			;
			//final String uri = "http://control.msg91.com/api/sendotp.php?otp_length=&authkey=&message=&sender=&mobile=";
			final String uri = sb.toString();
			System.out.println(uri);
			try {
		    RestTemplate restTemplate = new RestTemplate();
		    String result = restTemplate.getForObject(uri, String.class);
		    System.out.println(result);
			}catch(Exception e){
				System.out.println("Exception while pushing sys sync : "+ e.getMessage());
			}
		    
		    
		    
			return new Status(200, "Success");
		} catch (Exception e) {
			return new Status(0, e.toString());
		}
	}
	
	
	@RequestMapping(value = "sync_node_conf/{id}", method = RequestMethod.GET)
	public @ResponseBody Status syncNodeConfigurations(@PathVariable("id") String id) {
		
		if(logger.isDebugEnabled()) {
			 logger.debug("NODE CONFIGURATION SYNC REQUEST FOR DEVICE : "+ id);
		}
		List<Node> node_list =  null;
		try {
			
			HandShake hand_shake = userServices.getHandShakeByID(id);
			
			node_list = nodeServices.getEntityList();
		
			StringBuffer sb = new StringBuffer();
			
			for(Node node : node_list){
				sb.append(getNodeHexData(node));
				System.out.println("NODE : "+ node);
				System.out.println("HEX : "+ getNodeHexData(node));
			}
			
			System.out.println("NODE DATA : " + sb.toString());
			
			long UTC_date = (System.currentTimeMillis()/1000);
			String node_file_id = Long.toHexString(UTC_date);
			
			String dcu_identifier = StringUtils.leftPad("" + Integer.toHexString(hand_shake.getGateway_identifier()), 8, "0");
			
			pushNodeConfData(id, dcu_identifier, node_file_id, sb.toString());
			
		} catch (Exception e) {
				logger.error("Node configuration sync failed for DCU " + id, e);
				return new Status(0, "Node configuration sync failed: " + e.getMessage());
			}
			return new Status(200, "success");
	}
	
	
	

	@RequestMapping(value = "sync_schduler_conf", method = RequestMethod.GET)
	public @ResponseBody Status syncSchedulerConfigurations(@RequestParam("id") String id) {
		
		if(logger.isDebugEnabled()) {
			 logger.debug("SCHEDULER CONFIGURATION SYNC REQUEST FOR DEVICE : "+ id);
		}
	
		SchedulerConfiguration obj = null;
		
		try {
			HandShake hand_shake = userServices.getHandShakeByID(id);
			if (hand_shake == null) {
				return new Status(0, "DCU not found: " + id);
			}
			
			obj = userServices.getSchedulerConfigurationById(hand_shake.getSchedules_name());
			if (obj == null) {
				return new Status(0, "Schedule not found: " + hand_shake.getSchedules_name());
			}
			System.out.println(obj);
			
			String buffer = buildSchedulerConfBuffer(obj, hand_shake.getLight_node_id());
			System.out.println(buffer);
			System.out.println(obj);
			
			System.out.println(getRefranceTime(obj.getHandle_1_time()));
			System.out.println(getValidTillTime(obj.getValid_till()));
			
			
			
			long UTC_date = (System.currentTimeMillis()/1000);
			String node_file_id = Long.toHexString(UTC_date);
			
			String dcu_identifier = StringUtils.leftPad("" + Integer.toHexString(hand_shake.getGateway_identifier()), 8, "0");
		
			pushSchedulerConfData(id, dcu_identifier, node_file_id, buffer.toString());
			
			
		} catch (Exception e) {
			logger.error("Schedule configuration sync failed for DCU " + id, e);
			return new Status(0, "Schedule configuration sync failed: " + e.getMessage());
		}
		return new Status(200, "success");
	}
	
	@RequestMapping(value = "sync_node_conf_all", method = RequestMethod.GET)
	public @ResponseBody Status syncNodeConfigToAllDCUs() {
		try {
			List<HandShake> handShakeList = userServices.getHandShakeList();
			int failures = 0;
			for (HandShake hs : handShakeList) {
				Status status = syncNodeConfigurations(hs.getGateway_serial_number());
				if (status.getCode() != 200) {
					failures++;
				}
			}
			if (failures > 0) {
				return new Status(0, "Node configuration sync failed for " + failures + " DCU(s)");
			}
			return new Status(200, "Sync all node config triggered for all DCUs");
		} catch (Exception e) {
			logger.error("Sync all node configuration failed", e);
			return new Status(0, e.toString());
		}
	}

	@RequestMapping(value = "sync_schduler_conf_all", method = RequestMethod.GET)
	public @ResponseBody Status syncSchedulerConfigToAllDCUs() {
		try {
			List<HandShake> handShakeList = userServices.getHandShakeList();
			int failures = 0;
			for (HandShake hs : handShakeList) {
				Status status = syncSchedulerConfigurations(hs.getGateway_serial_number());
				if (status.getCode() != 200) {
					failures++;
				}
			}
			if (failures > 0) {
				return new Status(0, "Scheduler configuration sync failed for " + failures + " DCU(s)");
			}
			return new Status(200, "Sync all scheduler config triggered for all DCUs");
		} catch (Exception e) {
			logger.error("Sync all scheduler configuration failed", e);
			return new Status(0, e.toString());
		}
	}

	@RequestMapping(value = "lights_on", method = RequestMethod.GET)
	public ResponseEntity<Status> turnOnLights(@RequestParam("device_serial_number") String device_serial_number,
			@RequestParam("device_identifier") String device_identifier) {
		if (device_serial_number == null || device_serial_number.trim().isEmpty() || device_identifier == null || device_identifier.trim().isEmpty()) {
			return new ResponseEntity<Status>(new Status(400, "Invalid DCU command parameters"), HttpStatus.BAD_REQUEST);
		}
		try {
			HandShake hand_shake = userServices.getHandShakeByID(device_serial_number.trim());
			if (hand_shake == null) return new ResponseEntity<Status>(new Status(404, "DCU not found"), HttpStatus.NOT_FOUND);
			String uri = "http://" + serverHost + ":" + serverPort + "/user/push/manuval_on?dcu_serial_number=" + device_serial_number.trim() + "&dcu_identifier=" + hand_shake.getGateway_identifier() + "&node_id=" + hand_shake.getLight_node_id();
			commandClient.getForObject(uri, String.class);
			return new ResponseEntity<Status>(new Status(200, "success"), HttpStatus.OK);
		} catch (Exception e) {
			logger.error("Unable to turn on lights for DCU " + device_serial_number, e);
			return new ResponseEntity<Status>(new Status(502, "Unable to deliver command"), HttpStatus.BAD_GATEWAY);
		}
	}

	@RequestMapping(value = "lights_off", method = RequestMethod.GET)
	public ResponseEntity<Status> turnOffLights(@RequestParam("device_serial_number") String device_serial_number,
			@RequestParam("device_identifier") String device_identifier) {
		if (device_serial_number == null || device_serial_number.trim().isEmpty() || device_identifier == null || device_identifier.trim().isEmpty()) {
			return new ResponseEntity<Status>(new Status(400, "Invalid DCU command parameters"), HttpStatus.BAD_REQUEST);
		}
		try {
			HandShake hand_shake = userServices.getHandShakeByID(device_serial_number.trim());
			if (hand_shake == null) return new ResponseEntity<Status>(new Status(404, "DCU not found"), HttpStatus.NOT_FOUND);
			String uri = "http://" + serverHost + ":" + serverPort + "/user/push/manuval_off?dcu_serial_number=" + device_serial_number.trim() + "&dcu_identifier=" + hand_shake.getGateway_identifier() + "&node_id=" + hand_shake.getLight_node_id();
			commandClient.getForObject(uri, String.class);
			return new ResponseEntity<Status>(new Status(200, "success"), HttpStatus.OK);
		} catch (Exception e) {
			logger.error("Unable to turn off lights for DCU " + device_serial_number, e);
			return new ResponseEntity<Status>(new Status(502, "Unable to deliver command"), HttpStatus.BAD_GATEWAY);
		}
	}

	private void pushSchedulerConfData(String id, String dcu_identifier,
			String node_file_id, String node_data) {
		StringBuilder sb = new StringBuilder();
		sb.append( "http://"+serverHost+":"+serverPort+"/user/push/sync_scheduler_conf?dcu_id=")
				.append(id+ "&dcu_identifier=")
				.append(dcu_identifier+ "&node_data=")
				.append(node_data+ "&file_idetifier="+node_file_id)
		;
		System.out.println(sb.toString());
		//final String uri = "http://control.msg91.com/api/sendotp.php?otp_length=&authkey=&message=&sender=&mobile=";
		final String uri = sb.toString();
		System.out.println(uri);
		
		try {
		    RestTemplate restTemplate = new RestTemplate();
		    String result = restTemplate.getForObject(uri, String.class);
		    System.out.println(result);
		}catch(Exception e){
			System.out.println("Exception while pushing sys sync : "+ e.getMessage());
		}
	}


	private static long getValidTillTime(String valid_till) throws ParseException {
		
		String myDate = valid_till.split("T")[0].trim();
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
		sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
		Date date = sdf.parse(myDate);
		long millis = date.getTime();
		return millis/1000;
	}


	
	private static  String getUTCHourMin(String hour_min) {
		String ret_hour_min = hour_min;
		try {
			 String strDateFormat = "dd-MM-yyyy HH:mm:ss";
			  DateFormat dateFormat_1 = new SimpleDateFormat(strDateFormat);
			    
			Date date =dateFormat_1.parse("27-06-2019 "+ hour_min +":00");
			SimpleDateFormat dateFormat = new SimpleDateFormat("dd-MM-yyyy HH:mm:ss");
			dateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
			
			//date = dateFormat.parse("27-06-2019 17:49:00");
			System.out.println("UTC Time is: " + dateFormat.format(date));
			Calendar utc_date = dateFormat.getCalendar();
			//System.out.println(utc_date.get(Calendar.HOUR));
			//System.out.println(utc_date.get(Calendar.MINUTE));
			ret_hour_min = (utc_date.get(Calendar.HOUR) + ":"+ utc_date.get(Calendar.MINUTE));
		} catch (Exception e) {
			System.out.println("Exception : "+ e.getMessage());
		}
		return ret_hour_min;
	}
	
	public static int getUTCSeconds(String time_satmp) {
		return getUTCSeconds(time_satmp, "India Standard Time(UTC+05:30)");
	}

	static int getUTCSeconds(String timeStamp, String timezoneId) {
		if (StringUtils.isBlank(timeStamp) || "undefined".equalsIgnoreCase(timeStamp.trim())) {
			throw new IllegalArgumentException("Schedule time is required");
		}
		String[] parts = timeStamp.trim().split(":");
		if (parts.length != 2) {
			throw new IllegalArgumentException("Invalid schedule time: " + timeStamp);
		}
		int hour = Integer.parseInt(parts[0]);
		int minute = Integer.parseInt(parts[1]);
		if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
			throw new IllegalArgumentException("Invalid schedule time: " + timeStamp);
		}
		int offsetMinutes = getTimezoneOffsetMinutes(timezoneId);
		int seconds = (hour * 3600) + (minute * 60) - (offsetMinutes * 60);
		seconds %= 86400;
		return seconds < 0 ? seconds + 86400 : seconds;
	}

	private static int getTimezoneOffsetMinutes(String timezoneId) {
		if (StringUtils.isBlank(timezoneId) || "UTC".equalsIgnoreCase(timezoneId.trim())) {
			return 0;
		}
		Matcher matcher = Pattern.compile("UTC([+-])(\\d{1,2}):(\\d{2})").matcher(timezoneId);
		if (!matcher.find()) {
			throw new IllegalArgumentException("Unsupported schedule timezone: " + timezoneId);
		}
		int minutes = Integer.parseInt(matcher.group(2)) * 60 + Integer.parseInt(matcher.group(3));
		return "+".equals(matcher.group(1)) ? minutes : -minutes;
	}
	
	
	private static int getRefranceTime(String handle_1_time) {
		int hour_in_sec = 3600;
		int ref_time = 0;
		try {
			String tmp[] = handle_1_time.split(":");
			ref_time = (Integer.parseInt(tmp[0]) * hour_in_sec) + (Integer.parseInt(tmp[1]) * 60);

			/*
			 * As per document Tip: Reference time = Converted UTC ON/OFF time
			 * into seconds. For ex: If OFF time of schedule is 6.00 a.m. then
			 * Reference time = 21600 (6 a.m. in terms of seconds in IST format)
			 * + (-19800) (UTC seconds) = 1800 seconds
			 */
		/*	if(ref_time >= 19800){
				ref_time -= 19800;
			} else {
				ref_time = 19800 - ref_time;
			}*/
			logger.debug("REFRANCE TIME : [ "+ handle_1_time + " ] "+ ref_time);
		} catch (Exception e) {
			System.out.println("EXCEPTION WHILE CONVERTING REFRANCE TIME : "+ e.getMessage());
		}
		return ref_time;
	}


	private void pushNodeConfData(String id, String dcu_identifier,
			String node_file_id, String node_data) {
		
		StringBuilder sb = new StringBuilder();
		sb.append( "http://"+serverHost+":"+serverPort+"/user/push/sync_node_conf?dcu_id=")
				.append(id+ "&dcu_identifier=")
				.append(dcu_identifier+ "&node_data=")
				.append(node_data+ "&file_idetifier="+node_file_id)
		;
		System.out.println(sb.toString());
		//final String uri = "http://control.msg91.com/api/sendotp.php?otp_length=&authkey=&message=&sender=&mobile=";
		final String uri = sb.toString();
		System.out.println(uri);
		
		try {
		    RestTemplate restTemplate = new RestTemplate();
		    String result = restTemplate.getForObject(uri, String.class);
		    System.out.println(result);
		}catch(Exception e){
			System.out.println("Exception while pushing sys sync : "+ e.getMessage());
		}
		
	}


	private String getNodeHexData(Node node) {
		StringBuffer sb = new StringBuffer();
		try {
			
			sb.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getNodeid())), 8, "0"))
			.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getType())), 2, "0"))
			.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getSubtype())), 2, "0"))
			.append(StringUtils.leftPad(Long.toHexString(Long.parseLong(node.getReserved())), 8, "0"))
			.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getSlaveid())), 2, "0"))
			.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getIo_channel_1())), 2, "0"))
			.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getIo_channel_2())), 2, "0"))
			//.append(StringUtils.leftPad(Integer.toHexString(Integer.parseInt(node.getIo_channel_3())), 2, "0"))
			
			;
		} catch (Exception e) {
			System.out.println("Exception ");
		}
		return sb.toString();
	}


	
	
	
	
	
private String getInformationExchangePacket(int i, String dcu_conf_file_type) {
		
		StringBuffer sb = new StringBuffer();
		
		try {
			
			sb.append("55AA55AA")
			.append("01")
			.append("00")
			.append(StringUtils.leftPad("" + Integer.toHexString(i),8, "0"))
			.append("3E")
			.append("02")
			.append("0006") // pay load len
			.append("01")
			/*.append("03")
			.append("57E4D904")*/
			.append("01")
			.append(dcu_conf_file_type)
			;
		} catch (Exception e) {
			System.out.println("Exception while making init command :"+ e.getMessage());
		}
		return sb.toString();
	}


static String buildSchedulerConfBuffer(SchedulerConfiguration obj, int lightNodeId) {
		if (lightNodeId <= 0) {
			throw new IllegalArgumentException("A valid light node ID is required");
		}
		if (obj == null || StringUtils.isBlank(obj.getValid_till())) {
			throw new IllegalArgumentException("Schedule validity date is required");
		}

		int meterPoolingInterval = parseRequiredInterval(obj.getData_interval_collection(), "data interval");
		int alertsPoolingInterval = parseOptionalInterval(obj.getFault_detection(), 0, "fault detection interval");
		long endDate;
		try {
			endDate = getValidTillTime(obj.getValid_till());
		} catch (ParseException e) {
			throw new IllegalArgumentException("Invalid schedule validity date: " + obj.getValid_till(), e);
		}

		StringBuffer schedule = new StringBuffer();
		schedule.append(getMeterScheduleConfBuffer(3, 30, System.currentTimeMillis(),
				endDate, 3, 0, meterPoolingInterval, 900, 1073, 100));
		appendActionSchedule(schedule, obj.isTime_slot_1(), obj.getHandle_0_time(),
				obj.getHandle_0_status(), obj.getSchedul_0_dim_value(), endDate,
				alertsPoolingInterval, obj.getTimezoneid(), lightNodeId);
		appendActionSchedule(schedule, obj.isTime_slot_2(), obj.getHandle_1_time(),
				obj.getHandle_1_status(), obj.getSchedul_1_dim_value(), endDate,
				alertsPoolingInterval, obj.getTimezoneid(), lightNodeId);
		appendActionSchedule(schedule, obj.isTime_slot_3(), obj.getHandle_2_time(),
				obj.getHandle_2_status(), obj.getSchedul_2_dim_value(), endDate,
				alertsPoolingInterval, obj.getTimezoneid(), lightNodeId);
		appendActionSchedule(schedule, obj.isTime_slot_4(), obj.getHandle_3_time(),
				obj.getHandle_3_status(), obj.getSchedul_3_dim_value(), endDate,
				alertsPoolingInterval, obj.getTimezoneid(), lightNodeId);
		appendActionSchedule(schedule, obj.isTime_slot_5(), obj.getHandle_4_time(),
				obj.getHandle_4_status(), obj.getSchedul_4_dim_value(), endDate,
				alertsPoolingInterval, obj.getTimezoneid(), lightNodeId);
		return schedule.toString();
}

private static void appendActionSchedule(StringBuffer schedule, boolean enabled, String time,
			String status, String dimValue, long endDate, int pollingInterval,
			String timezoneId, int nodeId) {
		if (!enabled) {
			return;
		}
		if (StringUtils.isBlank(time) || "undefined".equalsIgnoreCase(time.trim())) {
			throw new IllegalArgumentException("Enabled schedule slot has no time");
		}
		if (StringUtils.isBlank(status)) {
			throw new IllegalArgumentException("Enabled schedule slot has no action");
		}

		int actionType = 1;
		int actionValue;
		if ("ON".equalsIgnoreCase(status)) {
			actionValue = 1;
		} else if ("OFF".equalsIgnoreCase(status)) {
			actionValue = 0;
		} else if ("DIM".equalsIgnoreCase(status)) {
			actionType = 2;
			actionValue = parseOptionalInterval(dimValue, 0, "dim value");
			if (actionValue < 0 || actionValue > 100) {
				throw new IllegalArgumentException("Dim value must be between 0 and 100");
			}
		} else {
			throw new IllegalArgumentException("Unsupported schedule action: " + status);
		}

		int referenceTime = getUTCSeconds(time, timezoneId);
		schedule.append(getMeterScheduleConfBuffer(actionType, actionValue,
				System.currentTimeMillis(), endDate, 2, referenceTime,
				pollingInterval, 39600, 810, nodeId));
}

private static int parseRequiredInterval(String value, String field) {
		int parsed = parseOptionalInterval(value, -1, field);
		if (parsed < 1) {
			throw new IllegalArgumentException(field + " must be greater than zero");
		}
		return parsed;
}

private static int parseOptionalInterval(String value, int defaultValue, String field) {
		if (StringUtils.isBlank(value)) {
			return defaultValue;
		}
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Invalid " + field + ": " + value, e);
		}
}

private static String getSchedulerConfBuffer(SchedulerConfiguration obj) {
		
		StringBuffer sb = new StringBuffer();
		
		long end_date = 1870237380;
		
		try {
			
			/*String meter_schedule_buff = getMeterScheduleConfBuffer(3,30, System.currentTimeMillis(), 
					end_date, 3, 0, 900, 900, 1073, 100);
			
			sb.append(meter_schedule_buff);
				
			if(!obj.getHandle_1_time().equals("undefined")){
				String on = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
						end_date, 2, 21600, 60, 39600, 810, 1);
				sb.append(on);
			} else if(!obj.getHandle_2_time().equals("undefined")) {
				String off = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
						end_date, 2, 64800, 60, 39600, 810, 1);
				sb.append(off);
			}*/
			
			int meter_pooling_interval = Integer.parseInt(obj.getData_interval_collection());
			
			end_date = getValidTillTime(obj.getValid_till());
			/*
			 * system not supporting validity time .. so we are setting 01/19/1970
			 */
			//end_date = 1590863;
			System.out.println("METER POLLING INTERVAL : "+ meter_pooling_interval + " END DATE : "+ end_date);
			int alerts_pooling_interval = Integer.parseInt(obj.getFault_detection());
			
			String meter_schedule_buff = getMeterScheduleConfBuffer(3,30, System.currentTimeMillis(), 
					end_date, 3, 0,meter_pooling_interval , 900, 1073, 100);
			
			sb.append(meter_schedule_buff);
				
			if(!obj.getHandle_0_time().equals("undefined")){
				int referance_time = getUTCSeconds(obj.getHandle_0_time());
				System.out.println("REF TIME : "+ referance_time + " ALETR P I "+ alerts_pooling_interval + " STATUS : "+obj.getHandle_0_status());
				if(obj.getHandle_0_status().equalsIgnoreCase("ON")){
					String on = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(on);
				} else {
					String off = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(off);
				}
			} 
			if(!obj.getHandle_1_time().equals("undefined")){
				int referance_time = getUTCSeconds(obj.getHandle_1_time());
				System.out.println("REF TIME : "+ referance_time + " ALETR P I "+ alerts_pooling_interval + " STATUS : "+obj.getHandle_1_status());
				
				if(obj.getHandle_1_status().equalsIgnoreCase("ON")){
					String on = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(on);
				} else {
					String off = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(off);
				}
			} 
			
			if(!obj.getHandle_2_time().equals("undefined")){
				int referance_time = getUTCSeconds(obj.getHandle_2_time());
				System.out.println("REF TIME : "+ referance_time + " ALETR P I "+ alerts_pooling_interval + " STATUS : "+obj.getHandle_2_status());
				
				if(obj.getHandle_2_status().equalsIgnoreCase("ON")){
					String on = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(on);
				} else {
					String off = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(off);
				}
			} 
			
			if(!obj.getHandle_3_time().equals("undefined")){
				int referance_time = getUTCSeconds(obj.getHandle_3_time());
				System.out.println("REF TIME : "+ referance_time + " ALETR P I "+ alerts_pooling_interval + " STATUS : "+obj.getHandle_3_status());
				
				if(obj.getHandle_3_status().equalsIgnoreCase("ON")){
					String on = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(on);
				} else {
					String off = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(off);
				}
			} 
			
			if(!obj.getHandle_4_time().equals("undefined")){
				int referance_time = getUTCSeconds(obj.getHandle_4_time());
				System.out.println("REF TIME : "+ referance_time + " ALETR P I "+ alerts_pooling_interval + " STATUS : "+obj.getHandle_4_status());
				
				if(obj.getHandle_4_status().equalsIgnoreCase("ON")){
					String on = getMeterScheduleConfBuffer(1,1, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(on);
				} else {
					String off = getMeterScheduleConfBuffer(1,0, System.currentTimeMillis(), 
							end_date, 2, referance_time, alerts_pooling_interval, 39600, 810, 1);
					sb.append(off);
				}
			} 
			System.out.println(sb);
		} catch (Exception e) {
			System.out.println("Exception : "+ e.getMessage());
		}
		return sb.toString();
	}


	private static String getMeterScheduleConfBuffer(int action_type, int action_value,  long start_date, 
			long end_date, int frequency,
			int refrance_time,  int pooling_interval,	int validity_time, int opcode, int node_ids
			) {
		
		StringBuffer sb = new StringBuffer();
		String sd_hex = "00000000"; //Long.toHexString(start_date/1000);
		String ed_hex = Long.toHexString(end_date);
		try {
			sb
			.append(StringUtils.leftPad("" +  Integer.toHexString(1), 8, "0"))	// scheduler id
			.append(StringUtils.leftPad("" +  Integer.toHexString(action_type), 2, "0")) // action type 3 fixed for meter
			.append(StringUtils.leftPad("" +  Integer.toHexString(action_value), 4, "0"))	
			.append(StringUtils.leftPad("" +  sd_hex, 8, "0"))	
			.append(StringUtils.leftPad("" +  ed_hex, 8, "0"))	
			.append(StringUtils.leftPad("" +  Integer.toHexString(frequency), 2, "0"))	// frequency
			.append(StringUtils.leftPad("" +  Integer.toHexString(1), 2, "0")) // priorty 
			.append(StringUtils.leftPad("" +  Integer.toHexString(refrance_time), 8, "0"))
			.append(StringUtils.leftPad("" +  Integer.toHexString(pooling_interval), 4, "0"))
				
			.append(StringUtils.leftPad("" +  Integer.toHexString(validity_time), 4, "0"))	
			.append(StringUtils.leftPad("" +  Integer.toHexString(opcode), 4, "0"))	
			
			.append(StringUtils.leftPad("" +  Integer.toHexString(32767), 4, "0"))	// sun set
			.append(StringUtils.leftPad("" +  Integer.toHexString(32767), 4, "0"))	// sun raise
			
			.append(StringUtils.leftPad("" +  Integer.toHexString(0), 2, "0")) // group count
			.append(StringUtils.leftPad("" +  Integer.toHexString(0), 40, "0"))// group id
			.append(StringUtils.leftPad("" +  Integer.toHexString(1), 2, "0")) // node count
			.append(StringUtils.leftPad("" +  Integer.toHexString(node_ids), 8, "0"))
			.append(StringUtils.leftPad("" +  Integer.toHexString(0), 72, "0"))
			;
		} catch (Exception e) {
			System.out.println("Exception : "+ e.getMessage());
		}
		return sb.toString();
	}
	
	
}
