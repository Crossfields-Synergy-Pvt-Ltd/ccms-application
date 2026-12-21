var automationControllers = angular.module('automationControllers', []);

automationControllers.controller('automationControllers', function($scope, $rootScope, automationFactory, dcuFactory, inform) {
    $scope.groups = [];
    $scope.dcus = [];
    $scope.alerts = [];
    $scope.view = 'groups';
    $scope.group = {name: '', description: '', enabled: true, members: []};
    $scope.schedule = {enabled: true, timezone: 'Asia/Kolkata', daysOfWeek: '1,2,3,4,5,6,7', retryIntervalSeconds: 30, maxRetries: 5};
    $scope.timezones = [
        'Asia/Kolkata', 'UTC', 'Asia/Dubai', 'Asia/Singapore', 'Asia/Tokyo',
        'Australia/Sydney', 'Europe/London', 'Europe/Berlin',
        'America/New_York', 'America/Los_Angeles'
    ];

    function notify(message, type) { if (inform && inform.add) inform.add(message, {ttl: 4000, type: type || 'danger'}); }
    function parseTime(value) {
        if (!value || angular.isDate(value)) return value;
        var parts = String(value).split(':');
        if (parts.length !== 2) return value;
        return new Date(1970, 0, 1, parseInt(parts[0], 10), parseInt(parts[1], 10), 0, 0);
    }
    function formatTime(value) {
        if (!angular.isDate(value)) return value;
        var hours = value.getHours();
        var minutes = value.getMinutes();
        return (hours < 10 ? '0' : '') + hours + ':' + (minutes < 10 ? '0' : '') + minutes;
    }
    function dcuSerial(dcu) {
        return dcu && (dcu.gateway_serial_number || dcu.serial_number || dcu.id);
    }
    $scope.dcuLabel = function(dcu) { return (dcu && dcu.name) || dcuSerial(dcu) || 'Unknown DCU'; };
    $scope.memberLabel = function(member) {
        if (member && member.dcuName) return member.dcuName;
        var dcu = ($scope.dcus || []).filter(function(item) { return dcuSerial(item) === (member && member.dcuSerialNumber); })[0];
        return dcu ? $scope.dcuLabel(dcu) : ((member && member.dcuSerialNumber) || 'Unknown DCU');
    };
    function dcuQueryParams() {
        var privilege = $rootScope.privilege || {};
        return '?district=' + encodeURIComponent(privilege.district || 'ALL')
            + '&mandal=' + encodeURIComponent(privilege.mandal || 'ALL')
            + '&gp=' + encodeURIComponent(privilege.gp || 'ALL');
    }
    function refresh() {
        automationFactory.groups().then(function(r) {
            $scope.groups = r.data || [];
            automationFactory.schedules().then(function(scheduleResponse) {
                var schedules = {};
                (scheduleResponse.data || []).forEach(function(schedule) { schedules[schedule.groupId] = schedule; });
                $scope.groups.forEach(function(group) {
                    group.schedule = schedules[group.id] || null;
                    group.scheduleEnabled = !!(group.schedule && group.schedule.enabled);
                });
            });
        });
        automationFactory.alerts('OPEN').then(function(r) { $scope.alerts = r.data || []; });
        dcuFactory.getAllHandShake(dcuQueryParams()).then(function(r) { $scope.dcus = r.data || []; })
            .catch(function() { $scope.dcus = []; notify('Unable to load DCUs for automation.'); });
    }
    $scope.newGroup = function() {
        $scope.selectedGroup = null;
        $scope.view = 'groups';
        $scope.selectedDcu = null;
        $scope.selectedDcus = [];
        $scope.group = {name: '', description: '', enabled: true, members: []};
        $scope.schedule = {enabled: true, timezone: 'Asia/Kolkata', daysOfWeek: '1,2,3,4,5,6,7', retryIntervalSeconds: 30, maxRetries: 5};
    };
    $scope.selectGroup = function(group) {
        $scope.selectedGroup = group;
        $scope.selectedDcus = [];
        $scope.group = angular.copy(group);
        $scope.loadSchedule(group);
        $scope.view = 'schedule';
    };
    $scope.backToGroups = function() {
        $scope.newGroup();
    };
    $scope.isAvailableDcu = function(dcu) {
        var serial = dcuSerial(dcu);
        if (!serial) return false;
        if (($scope.group.members || []).some(function(member) { return member.dcuSerialNumber === serial; })) return false;
        return !$scope.groups.some(function(item) {
            return item.id !== ($scope.group && $scope.group.id) && (item.members || []).some(function(member) {
                return member.dcuSerialNumber === serial;
            });
        });
    };
    $scope.loadSchedule = function(group) {
        $scope.selectedGroup = group;
        automationFactory.schedule(group.id).then(function(r) {
            $scope.schedule = r.data || {};
            $scope.schedule.groupId = group.id;
            if ($scope.schedule.enabled === undefined) $scope.schedule.enabled = true;
            if ($scope.schedule.timezone === undefined || $scope.schedule.timezone === null || $scope.schedule.timezone === '') $scope.schedule.timezone = 'Asia/Kolkata';
            if ($scope.schedule.daysOfWeek === undefined || $scope.schedule.daysOfWeek === null || $scope.schedule.daysOfWeek === '') $scope.schedule.daysOfWeek = '1,2,3,4,5,6,7';
            if ($scope.schedule.retryIntervalSeconds === undefined || $scope.schedule.retryIntervalSeconds === null) $scope.schedule.retryIntervalSeconds = 30;
            if ($scope.schedule.maxRetries === undefined || $scope.schedule.maxRetries === null) $scope.schedule.maxRetries = 5;
            $scope.schedule.onTime = parseTime($scope.schedule.onTime);
            $scope.schedule.offTime = parseTime($scope.schedule.offTime);
            $scope.selectedGroup.schedule = angular.copy($scope.schedule);
            $scope.selectedGroup.scheduleEnabled = !!$scope.schedule.enabled;
        });
    };
    $scope.addDcu = function(dcu) {
        var serial = dcuSerial(dcu);
        if (!serial) return;
        if (!$scope.isAvailableDcu(dcu)) return notify('This DCU already belongs to a group.', 'warning');
        $scope.group.members.push({dcuSerialNumber: serial, dcuName: $scope.dcuLabel(dcu)});
        $scope.selectedDcu = null;
    };
    $scope.bulkAddDcus = function(dcus) {
        (dcus || []).forEach(function(dcu) {
            var serial = dcuSerial(dcu);
            if (serial && $scope.isAvailableDcu(dcu)) {
                $scope.group.members.push({dcuSerialNumber: serial, dcuName: $scope.dcuLabel(dcu)});
            }
        });
        $scope.selectedDcus = [];
    };
    $scope.removeMember = function(index) { $scope.group.members.splice(index, 1); };
    $scope.saveGroup = function() {
        automationFactory.saveGroup($scope.group).then(function(response) {
            if (response && response.data) {
                $scope.selectedGroup = response.data;
                $scope.group = angular.copy(response.data);
            }
            notify('Automation group saved.', 'success'); refresh();
        })
            .catch(function(error) { notify(error.status === 409 ? error.data.message : 'Unable to save automation group.'); });
    };
    $scope.toggleSchedule = function(group) {
        if (!group.schedule) return $scope.selectGroup(group);
        var payload = angular.copy(group.schedule);
        payload.groupId = group.id;
        payload.enabled = !group.scheduleEnabled;
        automationFactory.saveSchedule(group.id, payload).then(function(response) {
            group.schedule = response.data || payload;
            group.scheduleEnabled = group.schedule.enabled;
            notify('Group schedule ' + (group.scheduleEnabled ? 'enabled.' : 'disabled.'), 'success');
        }).catch(function() { notify('Unable to change group schedule.'); });
    };
    $scope.deleteGroup = function() {
        if (!$scope.selectedGroup || !window.confirm('Delete this group and its automatic schedule?')) return;
        automationFactory.deleteGroup($scope.selectedGroup.id).then(function() {
            notify('Automation group deleted.', 'success');
            $scope.newGroup();
            refresh();
        }).catch(function() { notify('Unable to delete automation group.'); });
    };
    $scope.saveSchedule = function() {
        if (!$scope.selectedGroup) return notify('Select a group first.', 'warning');
        var payload = angular.copy($scope.schedule);
        payload.groupId = $scope.selectedGroup.id;
        payload.onTime = formatTime(payload.onTime);
        payload.offTime = formatTime(payload.offTime);
        automationFactory.saveSchedule($scope.selectedGroup.id, payload).then(function(response) {
            $scope.schedule = response.data || payload;
            $scope.schedule.onTime = parseTime($scope.schedule.onTime);
            $scope.schedule.offTime = parseTime($scope.schedule.offTime);
            $scope.selectedGroup.schedule = angular.copy(response.data || payload);
            $scope.selectedGroup.scheduleEnabled = !!payload.enabled;
            notify('Automation schedule saved.', 'success');
        })
            .catch(function() { notify('Unable to save automation schedule.'); });
    };
    $scope.instant = function(group, action) {
        if (!group || !window.confirm('Send ' + action + ' to this group?')) return;
        var call = action === 'ON' ? automationFactory.on(group.id) : automationFactory.off(group.id);
        call.then(function() { notify(action + ' command queued.', 'success'); }).catch(function() { notify('Unable to queue command.'); });
    };
    $scope.acknowledge = function(alert) { automationFactory.acknowledge(alert.id).then(refresh); };
    $scope.resolve = function(alert) { automationFactory.resolve(alert.id).then(refresh); };
    $scope.openGroupAlerts = function(group) { $scope.alertGroup = group; };
    $scope.closeGroupAlerts = function() { $scope.alertGroup = null; };
    $scope.groupAlerts = function(groupId) {
        return ($scope.alerts || []).filter(function(alert) { return alert.groupId === groupId; });
    };
    refresh();
});
