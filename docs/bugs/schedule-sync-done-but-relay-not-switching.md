# Schedule Sync Reports DONE but Relay Does Not Switch at the Scheduled Time

## Scope

This report covers the flow where a user clicks **Sync Node Config**, then
**Sync Schedule Config**, sees both entries as `DONE` in the configuration table,
but the connected box does not switch at the configured time.

## Summary

The `DONE` status currently confirms only that the DCU completed downloading the
configuration file. It does not confirm that the schedule was accepted, armed,
associated with the intended node, or executed by the relay.

There is also a confirmed payload defect: every generated schedule action is
sent to node ID `1`, regardless of the node configured for the box. A schedule
can therefore download successfully while targeting the wrong node.

## Confirmed findings

### 1. Schedule actions always target node ID `1` — Critical

`DeviceConfigurationController.getMeterScheduleConfBuffer()` writes a node
count of `1` and then hardcodes the node ID passed by every schedule call as
`1`:

- `DeviceConfigurationController.java:485-555` generates the schedule actions.
- `DeviceConfigurationController.java:591-594` serializes the node count and
  node ID.
- All schedule calls pass the final argument `1`.

If the actual light node ID is not `1`, the DCU can receive and complete the
download but the scheduled command will not operate the intended box.

### 2. `DONE` means download completion, not execution

The schedule status is changed to `DONE` when the DCU sends a non-zero-offset
schedule download request:

`SERVER/ccms/src/main/java/com/vetsoft/ccms/netty/push/ConfigurationDownloadHandler.java:86-99`

The configuration details endpoint copies this value directly into the table:

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/dao/ControllerDaoImpl.java:149-184`

There is no acknowledgement here that the DCU accepted the schedule, enabled
the schedule engine, or switched the relay at the scheduled time.

### 3. The configured timezone is ignored

`getUTCSeconds()` always subtracts `19,800` seconds, the India UTC offset:

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/controller/DeviceConfigurationController.java:320-338`

The saved `timezoneid` is not used while generating the schedule payload. Any
timezone other than India can therefore produce an incorrect execution time.

### 4. Disabled fault detection can prevent schedule records from being built

The generator always parses `fault_detection` at line 478, even when the UI has
disabled fault detection and the field is empty. If parsing fails, the broad
catch returns the partially generated buffer before the ON/OFF records are
added:

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/controller/DeviceConfigurationController.java:470-483`

The file may still be downloaded and eventually marked `DONE`, while the
actual switching records are absent.

### 5. DIM and incomplete action states are not represented end-to-end

The generator only distinguishes `ON` from all other values. `DIM` is therefore
serialized as `OFF`, and dim values are ignored:

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/controller/DeviceConfigurationController.java:485-555`

Missing action statuses can also result in null handling failures. The broader
schedule action issues are documented in:

`docs/bugs/dcu-light-switchpoint-schedule-flow-bugs.md:151-198`

### 6. Node and schedule sync are not sequenced

The two UI actions make independent HTTP requests:

- `CCMS_UI/STARTUP/ccms_ui/src/main/webapp/app/dcu/dcu-factory.js:31-38`
- `CCMS_UI/STARTUP/ccms_ui/src/main/webapp/app/dcu/dcu-controllers.js:186-191`

The schedule request does not wait for node configuration download completion.
If the DCU does not serialize configuration transfers internally, the two
inform/download flows can race.

## Current flow

```text
User clicks Sync Node Config
  -> UI calls /device_conf/sync_node_conf/{dcu}
  -> SERVER sends node configuration-change packet
  -> node file is downloaded
  -> user clicks Sync Schedule Config
  -> UI calls /device_conf/sync_schduler_conf?id={dcu}
  -> schedule data is generated and sent
  -> schedule file is downloaded
  -> status is set to DONE
```

The final `DONE` state stops at file transfer. It does not cover relay
execution.

## Impact

- A user can reasonably interpret two `DONE` rows as proof that timed switching
  is configured correctly.
- The schedule may target a node that does not exist or is not the intended box.
- Schedules may execute at the wrong local time.
- Invalid or incomplete schedule payloads can be reported as successfully
  synchronized.
- There is no reliable server-side evidence distinguishing download success from
  device execution failure.

## Recommended fixes

1. Generate schedule node IDs from the intended DCU/node configuration instead
   of passing a hardcoded `1`.
2. Make the status model explicit, for example `PENDING`, `DOWNLOADED`,
   `ACCEPTED`, `EXECUTED`, and `FAILED`.
3. Add a device acknowledgement or status/event correlation for schedule
   acceptance and relay execution.
4. Apply the selected `timezoneid` when converting schedule times.
5. Treat disabled fault detection as a valid case without parsing an empty
   value.
6. Implement DIM serialization or reject DIM until the protocol path supports
   it.
7. Serialize node and schedule sync per DCU, or make the device-side download
   flow explicitly queue configuration requests.
8. Add tests that decode generated schedule bytes and verify node ID, action,
   reference time, validity date, and status transitions.

## Verification needed on a live device

For the reported DCU, compare:

1. The node ID in the node configuration file.
2. The node ID in each schedule record.
3. The configured local time, selected timezone, and serialized reference time.
4. The schedule file's validity timestamp.
5. SERVER logs for the schedule download and any DCU acknowledgement/event at
   the expected switching time.

If the configured node ID is not `1`, the hardcoded node-ID defect is sufficient
to explain the observed behavior.

## Test coverage gap

Existing sync tests assert HTTP success and response codes, but do not validate
the generated binary schedule payload or actual relay execution:

`CCMS_UI/STARTUP/ccms_ui/src/test/java/com/vnetsoft/ccms/controller/DeviceConfigurationControllerTest.java:153-203`

