package com.vetsoft.ccms.netty.push.schedule;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.vetsoft.ccms.netty.pojo.DeviceDownloadInitRequest;
import com.vetsoft.ccms.netty.pojo.DownloadContentRequest;

public class ScheduleConfProcessorTest {

    @Test
    public void zeroByteResponseUsesActualScheduleSize() {
        DownloadContentRequest request = request();

        String response = ScheduleConfProcessor.getSchedulerConfZeroByteResponse(request, 279);

        assertTrue(response.contains("00000117"));
    }

    @Test
    public void initResponseUsesActualScheduleDataSize() {
        DeviceDownloadInitRequest request = new DeviceDownloadInitRequest();
        request.protocol_version = "01";
        request.flag = "01";
        request.dcu_identifier = "000007FB";
        request.dsn = "3E";
        request.duc_serial_no = "31393035485931503143303039353334";
        request.file_type = "04";
        request.file_identifier = "ABCDEF12";

        String response = ScheduleConfProcessor.getSchedulerConfigurationFileInitResponse(
                request, repeat("AA", 93));

        assertTrue(response.contains("0000005d"));
    }

    private static DownloadContentRequest request() {
        DownloadContentRequest request = new DownloadContentRequest();
        request.protocol_version = "01";
        request.flag = "01";
        request.dcu_identifier = "000007FB";
        request.dsn = "3E";
        request.duc_serial_no = "31393035485931503143303039353334";
        request.file_type = "04";
        request.file_identifier = "ABCDEF12";
        request.file_offset = "0000005D";
        return request;
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }
}
