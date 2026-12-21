# Schedule Payload Uses a Hardcoded Epoch Start Date

## Summary

Generated DCU schedules do not have a real start date. The schedule builder
passes `System.currentTimeMillis()` into the schedule-record serializer, but
the serializer ignores that value and always writes `00000000` for the start
date.

`00000000` represents Unix epoch time: `1970-01-01 00:00:00 UTC`.

## Location

File:

`CCMS_UI/STARTUP/ccms_ui/src/main/java/com/vnetsoft/ccms/controller/DeviceConfigurationController.java`

The schedule record method accepts a `start_date` argument, but replaces it
with a constant:

```java
String sd_hex = "00000000"; //Long.toHexString(start_date/1000);
```

The same method is used for the meter record and each enabled ON/OFF/DIM action
record.

## Current behavior

The UI only asks the operator for a schedule validity end date (`valid_till`).
The generated schedule therefore has this effective validity range:

```text
Start date: 1970-01-01 00:00:00 UTC
End date:   selected valid_till date at 00:00:00 UTC
```

The end date is converted to UTC by `getValidTillTime()` and serialized into
the schedule payload.

## Additional payload defect: duplicate schedule IDs

Every generated schedule record also uses schedule ID `1`. The serializer
hardcodes the ID instead of assigning a unique ID to each schedule record:

```java
.append(StringUtils.leftPad("" + Integer.toHexString(1), 8, "0"))
```

This ID is used for the meter record and every enabled ON/OFF/DIM action
record. The protocol defines `ScheduleId` as a unique identifier for each
schedule. A DCU that treats the ID as the record key may overwrite or collapse
records with the same ID. This could allow one action, such as OFF, to work
while another action, such as ON, is ignored.

Each record should receive a distinct schedule ID, and the generated payload
should be decoded and tested to confirm that IDs are unique.

## Impact

The DCU can successfully download the schedule file and the server can mark it
as `DOWNLOADED`, while the DCU may reject, ignore, or fail to arm the schedule
because its start date is invalid or outside the firmware's accepted schedule
window.

This can result in the relay not switching at the configured time even though
schedule synchronization appears successful.

## Recommended fix

Serialize a real start timestamp instead of the hardcoded epoch value. The
minimum change would be to use the supplied argument:

```java
String sd_hex = Long.toHexString(start_date / 1000);
```

The preferred behavior should be defined explicitly as either:

- the current UTC timestamp when the schedule is generated; or
- a user-provided schedule start date, if the product needs future-dated
  schedules.

The value should be bounded and validated against `valid_till` before the
payload is sent.

## Verification required

After rebuilding the `ccms_ui` image, inspect the generated schedule payload
and confirm that the four-byte start-date field is no longer `00000000`. Verify
that the DCU accepts the schedule and switches the configured node at the
expected time.
