# Group-Based DCU Automation

## Automation command dispatch fix

Fix branch: `fix/automation-command-dispatch-status`

Automation instant and scheduled commands now follow the same active-channel
behavior as Monitor & Control. The automation dispatcher no longer rejects a
DCU only because MongoDB's `connection_status` value is stale or is not exactly
`1`. It still requires the DCU handshake record and lets the Netty server
determine whether the live channel is available.

The Netty manual ON/OFF send method now returns a real delivery result:

```text
active channel found and packet written → DONE
missing/inactive channel or send error → FAILED
```

The server REST endpoint returns that result to the automation service. An
automation command job is marked `SUCCESS` only for `DONE`; a `FAILED` result
enters the normal retry path and creates an automation alert. This prevents the
dashboard from reporting a successful command when no active Netty channel
accepted the packet.

### Automation logging

The automation service writes structured lifecycle logs for both automatic and
instant commands. Events include:

```text
AUTOMATION_INSTANT_REQUEST
AUTOMATION_COMMAND_QUEUED
AUTOMATION_COMMAND_SENDING
AUTOMATION_COMMAND_SUCCESS
AUTOMATION_COMMAND_FAILED
AUTOMATION_ALERT_CREATED
```

Command events include `jobId`, `groupId`, `dcuSerialNumber`, `action`,
`source`, status, and retry count where applicable. Failure and alert events
also include a sanitized failure reason. The server logs the final manual
command result with `action`, `dcuSerialNumber`, and `delivered=true|false`.

Example:

```text
AUTOMATION_COMMAND_SUCCESS jobId=... groupId=... dcuSerialNumber=... action=ON source=INSTANT status=SUCCESS
```

These events allow an administrator to trace a command from the dashboard
request through queueing, dispatch, delivery, retry, and alert creation.

## Production DCU dropdown fix

Fix branch: `fix/automation-dcu-dropdown-query-params`

The automation page must load DCUs through `/dcu/handshake_list` with the
required `district`, `mandal`, and `gp` query parameters. Calling the endpoint
with only `?` causes production to return an invalid or empty response, leaving
the automation DCU selector empty even though DCUs are visible in the DCU table.

The page now uses the logged-in user's privilege filters and falls back to
`ALL` when a privilege is not set:

```text
?district=<district>&mandal=<mandal>&gp=<gp>
```

DCU loading failures are also reported to the administrator instead of being
silently displayed as an empty selector. DCU records continue to use the
existing identifier fallback order documented below:
`gateway_serial_number`, then `serial_number`, then `id`.

## Overview

The Automation page controls DCUs through the existing direct ON/OFF command
path. It does not download the native DCU schedule configuration. This keeps
automatic operation independent from an instant ON/OFF action.

The feature supports one group per DCU, administrator-only configuration,
group schedules, instant commands, persistent command jobs, retries, and
admin alerts for disconnected or failed DCUs.

## Dashboard

Open `#/automation` from the new **DCU Automation** navigation item.

The page uses a two-step flow:

1. The first view shows group creation, DCU assignment, and an overview table
   containing every group, its DCU count, schedule times, and automatic-control
   enable/disable switch.
2. Select **Configure** on a group to open its schedule, group details,
   membership, and alerts. Use **Back to groups & DCUs** to
   return to the first view. The table is the only place with the automatic
   control switch and the immediate ON/OFF buttons.

The page provides:

- Group creation and membership configuration.
- A table showing group details, DCU count, schedule status, ON/OFF times, and
  timezone.
- Group ON/OFF time and timezone configuration.
- One automatic-control enable/disable switch in the table. Disabling it saves
  `enabled: false`, and the scheduler will not execute that schedule.
- Immediate ON and OFF buttons in each table row. These only queue commands and
  do not change the automatic schedule.
- A bell icon with the open-alert count for each group. Clicking it opens a
  group-specific alert popup with acknowledge and resolve actions.

Only users with role `ADMIN` or `SUPER ADMIN` can create or modify groups,
schedules, send instant commands, or change alerts. The API enforces this
server-side; hiding the page controls is not the security boundary.

## DCU identity

The feature reuses the existing `handshake_info` DCU record. A group member is
resolved from the existing DCU identifier using this fallback order:

```text
gateway_serial_number → serial_number → id
```

The selected identifier is stored with the current:

```text
dcuSerialNumber  = selected existing DCU serial identifier
dcuIdentifier    = gateway_identifier
nodeId           = light_node_id
```

The dashboard displays the existing DCU `name` value, such as `CSA0001`, in
the selector and group member list for readability. The 16-digit gateway
serial remains stored internally and is used for the existing DCU command
protocol.

The actual identifiers are refreshed from the handshake record when a group is
saved. The command is sent with the existing ON/OFF protocol and the stored
node ID; the native schedule-sync endpoint is not used.

## Creating a group and schedule

The UI performs these operations:

1. Select **DCU Automation**.
2. Enter a group name and add an available DCU. A DCU already assigned to
   another group is excluded because each DCU can belong to one group only.
3. Save the group.
4. Select **Configure** for the saved group.
5. Edit the group name, description, DCU membership, ON time, OFF time,
   timezone, active days, retry interval, and maximum retries.
6. Select **Save automatic schedule**. The selected group ID is included in
   the request, so the schedule is saved for that group.
7. Return to the groups table. Use its single automatic-control switch to
   enable or disable the saved schedule.
8. Use the row ON/OFF buttons only when an immediate one-time action is needed;
   these actions do not disable or replace the saved schedule.

The **Configure** view has no second schedule switch and no immediate-command
panel. This prevents duplicate controls and keeps runtime actions in the table.

### Bulk DCU assignment

Inside **Configure**, use **Bulk add DCUs** to select multiple available DCUs
from the multi-select list and add them with one action. The same one-group-per-
DCU rule is applied to every selected device. DCUs already in the current group
or another group are excluded from the available list, and the existing CSA
display name is used in the selector and member chips.

Bulk assignment only updates the in-page group draft. Select **Save group
configuration** to persist the complete membership change.

ON and OFF times use the browser time picker and are submitted as `HH:mm`.
Timezone is selected from the dashboard dropdown and defaults to
`Asia/Kolkata`.

When returning to the table, the editor draft is cleared so a new group can be
created without refreshing the page. The **Back to groups & DCUs** button is
available from the Configure view. Existing groups can be deleted from that
view.

The corresponding API requests are:

### Create a group

```http
POST /automation/groups
Content-Type: application/json
Authorization: <token>
```

```json
{
  "name": "Main Road",
  "description": "Main road lighting",
  "enabled": true,
  "members": [
    {"dcuSerialNumber": "DCU-001"},
    {"dcuSerialNumber": "DCU-002"}
  ]
}
```

The backend fills `dcuIdentifier` and `nodeId` from the existing DCU handshake.
If either DCU belongs to another group, the request returns HTTP `409`.

### Load schedules for the overview table

```http
GET /automation/schedules
Authorization: <token>
```

The dashboard uses this bulk endpoint to associate schedule status and times
with the group table without making one schedule request per DCU.

### Create or update a schedule

```http
PUT /automation/groups/<group-id>/schedule
Content-Type: application/json
Authorization: <token>
```

```json
{
  "enabled": true,
  "onTime": "18:30",
  "offTime": "05:45",
  "timezone": "Asia/Kolkata",
  "daysOfWeek": "1,2,3,4,5,6,7",
  "retryIntervalSeconds": 30,
  "maxRetries": 5
}
```

Times use `HH:mm`. The browser time picker handles the colon, so administrators
do not need to type it manually. Days use ISO day numbers: Monday is `1`, Sunday is `7`.
The OFF event is correctly evaluated on the following day when the OFF time is
earlier than the ON time.

## How an automation job is created

There are two job creation paths.

### Automatic job

The scheduler checks enabled schedules every 10 seconds. When a group event is
due, it creates one `automation_command_jobs` document per group member.

For a group with two DCUs at 18:30, the result is conceptually:

```json
{
  "groupId": "main-road-id",
  "dcuSerialNumber": "DCU-001",
  "dcuIdentifier": 2043,
  "nodeId": 1,
  "action": "ON",
  "source": "AUTOMATIC",
  "status": "QUEUED"
}
```

and a corresponding job for `DCU-002`.

The event key is based on schedule, local date/minute, and action. This makes
the event idempotent and prevents duplicate jobs when the scheduler checks the
same minute more than once or the application restarts.

### Instant job

The administrator can queue an immediate action with:

```http
POST /automation/groups/<group-id>/on
Authorization: <token>
```

or:

```http
POST /automation/groups/<group-id>/off
Authorization: <token>
```

The response is HTTP `202` with `Command queued`. One job per DCU is created
with `source: "INSTANT"`. This does not disable automation, change the ON/OFF
times, or remove the next automatic event.

## Dispatch for 1,000+ DCUs

The scheduler creates jobs persistently and dispatches them through a bounded
32-worker pool. The dashboard request never waits for all DCUs to finish.

Each job moves through:

```text
QUEUED → SENDING → SUCCESS
                  ↘ RETRYING → SUCCESS
                  ↘ EXHAUSTED
```

Before dispatch, the service checks the current handshake record. A missing or
non-connected DCU is treated as disconnected. The existing server ON/OFF
command is then sent with the DCU serial, gateway identifier, and node ID.

The queue is persistent, so a server restart does not lose already-created
jobs. The event key prevents duplicate automatic jobs. The worker pool provides
bounded concurrency instead of opening a blocking request loop for all 1,000+
devices.

## Alerts

Failures are stored in `automation_alerts` and shown in the Automation page.
Alert types include:

```text
DCU_DISCONNECTED
DCU_COMMAND_FAILED
```

An alert records the group, DCU, action, reason, and creation time. The alert
key is the command-job ID, so retry attempts update the same operational
incident instead of producing duplicate alerts.

Alert endpoints:

```http
GET  /automation/alerts?status=OPEN
POST /automation/alerts/<alert-id>/acknowledge
POST /automation/alerts/<alert-id>/resolve
```

The groups table shows a bell icon and open-alert count for each group. Clicking
the icon opens a popup filtered to that group. Acknowledge and resolve actions
refresh the open-alert list.


The normal operational flow is:

```text
DCU disconnected or command fails
  → command job becomes RETRYING or EXHAUSTED
  → automation alert is created
  → administrator acknowledges and resolves it
```

## MongoDB collections

```text
automation_groups
automation_schedules
automation_command_jobs
automation_alerts
```

Group members are embedded in `automation_groups`; they reference existing DCU
records and do not duplicate the DCU handshake document.

## Verification

Backend tests cover:

- Administrator-only mutation and instant command access.
- Rejection of anonymous and non-admin mutation.
- Resolution of gateway identifier and node ID from existing DCU data.
- Rejection of assigning a DCU to multiple groups.
- Schedule time validation.
- Instant commands not deleting or changing schedules.
- Dispatch using the active Netty channel despite a stale MongoDB connection flag.
- Failed server delivery producing retries and automation alerts.

Frontend tests cover:

- Automation API paths.
- Bulk schedule loading for the overview table.
- Instant ON request behavior.
- Table schedule enable/disable behavior.
- Group alert popup filtering and close behavior.
- Automation page defaults.
- Group member add/remove behavior.
- Bulk DCU assignment and duplicate-membership protection.
- Legacy DCU identifier fallback behavior.
- Back-navigation draft reset and `HH:mm` time conversion.

The current implementation uses the existing ON/OFF command path and does not
modify ports, container names, deployment files, or the native DCU schedule
protocol.
