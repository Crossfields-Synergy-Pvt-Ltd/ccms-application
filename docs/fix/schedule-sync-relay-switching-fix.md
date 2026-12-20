# Schedule Sync Relay Switching Fix

## Problem

The dashboard could show node and schedule configuration as complete while a
box failed to switch at the scheduled time. The schedule payload used a
hardcoded node ID, timezone conversion was fixed to India, inactive slots were
not consistently respected, and a schedule could be sent while a node download
was still in progress.

The old configuration status also used `DONE`, although it only represented
completion of the file download and not relay execution.

## Implemented changes

### CCMS UI schedule generation

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/controller/DeviceConfigurationController.java`

- Uses the DCU handshake `light_node_id` when generating every light schedule
  record instead of hardcoding node ID `1`.
- Converts schedule times using the saved timezone offset rather than always
  subtracting the India offset.
- Uses UTC for validity-date serialization to avoid host timezone differences.
- Respects `time_slot_1` through `time_slot_5` and omits disabled slots.
- Rejects enabled slots with missing times or actions before sending a partial
  configuration.
- Handles empty fault-detection intervals without aborting light schedule
  generation.
- Serializes ON, OFF, and DIM actions using the protocol action type and DIM
  value. DIM values are validated to the range 0–100.
- Initializes new schedule action statuses in
  `app/schedules/schedules-controllers.js` so active slots have an explicit
  default action.

### SERVER transfer flow

`SERVER/ccms/src/main/java/com/vetsoft/ccms/netty/server/ServerHandler.java`

- Holds a schedule request when the same DCU still has a pending node
  configuration download.
- Releases the queued schedule after the node download reaches its final
  response, using the active DCU channel.

`SERVER/ccms/src/main/java/com/vetsoft/ccms/netty/push/ConfigurationDownloadHandler.java`

- Changes configuration completion status from `DONE` to `DOWNLOADED`.
- Releases any schedule waiting behind a completed node download.

`DOWNLOADED` intentionally means file transfer completed. It does not claim
that the DCU has executed the relay action; a device acknowledgement/event is
still required for that stronger guarantee.

## Tests added or updated

### CCMS UI

`DeviceConfigurationControllerTest` now verifies:

- configured node ID is encoded in the schedule payload;
- India and UTC timezone conversions produce different, correct reference
  times;
- disabled slots are omitted;
- DIM action type and value are serialized;
- missing actions are rejected;
- an empty fault-detection interval does not prevent schedule generation.

### SERVER

`ScheduleConfProcessorTest` verifies that schedule init and final download
responses use the actual schedule data size rather than a hardcoded size.

## Verification commands

```bash
cd CCMS_UI/STARTUP/ccms_ui
mvn -q -Dtest=DeviceConfigurationControllerTest test

cd SERVER/ccms
mvn -q -Dtest=ScheduleConfProcessorTest,UIConfControllerTest test
```

The targeted suites pass. SERVER tests may print a Log4j warning in local
environments where `/home/CCMS/roadmap/logs` does not exist; this does not fail
the tests.

The complete Maven suites also pass:

- CCMS UI: 104 tests, 0 failures, 0 errors.
- SERVER: 95 tests, 0 failures, 0 errors.

## Deployment note

This changes application code only. Rebuild and redeploy both custom images:

- `ccms_ui` for schedule payload generation;
- `server` for status naming and node-to-schedule sequencing.

No Docker ports, container names, context paths, or external NPM settings need
to change.

